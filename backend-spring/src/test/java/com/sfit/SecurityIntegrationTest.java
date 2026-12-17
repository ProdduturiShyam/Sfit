package com.sfit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sfit.security.JwtTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void healthIsPublicButProductApiRequiresAuth() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"));

        mockMvc.perform(get("/api/products"))
                .andExpect(status().isUnauthorized());

        String userToken = "Bearer " + jwtTokenService.generateToken("usr_catalog", "user1", "USER");
        mockMvc.perform(get("/api/products").header(HttpHeaders.AUTHORIZATION, userToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    void allowsConfiguredVercelCorsOriginsAndRejectsUntrustedOrigin() throws Exception {
        mockMvc.perform(get("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenService.generateToken("cors_user", "user1", "USER"))
                        .header(HttpHeaders.ORIGIN, "https://virtual-try-on-liard.vercel.app"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://virtual-try-on-liard.vercel.app"));

        mockMvc.perform(get("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenService.generateToken("cors_user", "user1", "USER"))
                        .header(HttpHeaders.ORIGIN, "https://virtual-try-on-preview.vercel.app"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://virtual-try-on-preview.vercel.app"));

        mockMvc.perform(get("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenService.generateToken("cors_user", "user1", "USER"))
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com"))
                .andExpect(status().isForbidden());
    }

    @Test
    void protectedAndAdminEndpointsRejectUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/orders"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/h2-console"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidJwtTokenIsRejected() throws Exception {
        mockMvc.perform(get("/api/orders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void enforcesOrderOwnershipBetweenUsers() throws Exception {
        String userAToken = "Bearer " + jwtTokenService.generateToken("usr_alice", "9000000001", "USER");
        String userBToken = "Bearer " + jwtTokenService.generateToken("usr_bob", "9000000002", "USER");

        String checkoutJson = """
            {
              "items": [
                {
                  "id": "myntra_men_1",
                  "name": "HIGHLANDER Men Slim Fit Navy Shirt",
                  "selectedSize": "L",
                  "price": 599.0,
                  "quantity": 1
                }
              ]
            }
            """;

        MvcResult createResult = mockMvc.perform(post("/api/checkout")
                .header(HttpHeaders.AUTHORIZATION, userAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(checkoutJson))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String orderId = createdJson.get("orderId").asText();

        // Owner can view their own order
        mockMvc.perform(get("/api/orders/" + orderId)
                .header(HttpHeaders.AUTHORIZATION, userAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.orderId").value(orderId));

        // Different user gets 403 Forbidden (IDOR protection)
        mockMvc.perform(get("/api/orders/" + orderId)
                .header(HttpHeaders.AUTHORIZATION, userBToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        // Different user does not see Alice's order in their own list
        mockMvc.perform(get("/api/orders")
                .header(HttpHeaders.AUTHORIZATION, userBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void enforcesAdminRoleOnAdminEndpoints() throws Exception {
        String userToken = "Bearer " + jwtTokenService.generateToken("usr_regular", "9000000003", "USER");
        String adminToken = "Bearer " + jwtTokenService.generateToken("usr_admin", "9000000004", "ADMIN");

        mockMvc.perform(get("/api/admin/orders")
                .header(HttpHeaders.AUTHORIZATION, userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/stats")
                .header(HttpHeaders.AUTHORIZATION, userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/orders")
                .header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/admin/stats")
                .header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
