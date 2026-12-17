package com.sfit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "sfit.users.admin.password=admin-test-password",
        "sfit.security.jwt-secret=test-jwt-signing-secret-for-admin",
        "sfit.security.credential-encryption-secret=test-encryption-secret-longer-than-32-characters"
})
class AdminCredentialsControllerTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void adminCanManageEncryptedTryOnCredentials() throws Exception {
        String login = mockMvc.perform(post("/api/admin/session")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"Shyam","password":"admin-test-password"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(login).get("token").asText();

        String secret = "hf_test_provider_secret";
        String saved = mockMvc.perform(put("/api/admin/api-keys")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"huggingFaceToken":"hf_test_provider_secret"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.huggingFaceConfigured").value(true))
                .andExpect(jsonPath("$.replicateConfigured").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        JsonNode response = objectMapper.readTree(saved);
        org.junit.jupiter.api.Assertions.assertFalse(saved.contains(secret));
        org.junit.jupiter.api.Assertions.assertTrue(response.get("huggingFaceMasked").asText().contains("..."));
        org.junit.jupiter.api.Assertions.assertEquals(1, response.get("tokenCount").asInt());
        org.junit.jupiter.api.Assertions.assertEquals("PRIMARY",
                response.get("huggingFaceTokens").get(0).get("role").asText());
        org.junit.jupiter.api.Assertions.assertEquals("Token 1",
                response.get("huggingFaceTokens").get(0).get("name").asText());

        mockMvc.perform(post("/api/admin/api-keys/tokens")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"huggingFaceToken":"hf_second_provider_secret","name":"Backup key"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenCount").value(2))
                .andExpect(jsonPath("$.huggingFaceTokens[1].role").value("PRIMARY"))
                .andExpect(jsonPath("$.huggingFaceTokens[1].name").value("Backup key"))
                .andExpect(jsonPath("$.huggingFaceTokens[1].customName").value(true));

        mockMvc.perform(put("/api/admin/api-keys/tokens/2")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Garment model backup","huggingFaceToken":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.huggingFaceTokens[1].name").value("Garment model backup"))
                .andExpect(jsonPath("$.huggingFaceTokens[1].masked").value("hf_se...cret"));

        mockMvc.perform(put("/api/admin/api-keys/tokens/2")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","huggingFaceToken":"hf_replaced_provider_secret"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.huggingFaceTokens[1].name").value("Token 2"))
                .andExpect(jsonPath("$.huggingFaceTokens[1].customName").value(false))
                .andExpect(jsonPath("$.huggingFaceTokens[1].masked").value("hf_re...cret"));

        mockMvc.perform(get("/api/admin/api-keys")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.huggingFaceConfigured").value(true))
                .andExpect(jsonPath("$.tokenCount").value(2))
                .andExpect(jsonPath("$.huggingFaceMasked", not(containsString(secret))));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                                "/api/admin/api-keys/tokens/2")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenCount").value(1));

        mockMvc.perform(put("/api/admin/api-keys")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"huggingFaceToken":""}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.huggingFaceConfigured").value(false));
    }

    @Test
    void wrongAdminPasswordIsRejected() throws Exception {
        mockMvc.perform(post("/api/admin/session")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"Shyam","password":"wrong"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void apiKeyManagementRequiresAdminAuthentication() throws Exception {
        mockMvc.perform(get("/api/admin/api-keys"))
                .andExpect(status().isUnauthorized());
    }
}
