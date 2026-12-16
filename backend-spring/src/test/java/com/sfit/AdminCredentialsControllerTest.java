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
        "sfit.admin.username=Shyam",
        "sfit.admin.password=admin-test-password",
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
                .andReturn().getResponse().getContentAsString();
        JsonNode response = objectMapper.readTree(saved);
        org.junit.jupiter.api.Assertions.assertFalse(saved.contains(secret));
        org.junit.jupiter.api.Assertions.assertTrue(response.get("huggingFaceMasked").asText().contains("..."));

        mockMvc.perform(get("/api/admin/api-keys")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.huggingFaceConfigured").value(true))
                .andExpect(jsonPath("$.huggingFaceMasked", not(containsString(secret))));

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
