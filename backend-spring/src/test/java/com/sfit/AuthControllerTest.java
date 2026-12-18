package com.sfit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sfit.dto.auth.GenerationQuotaResponse;
import com.sfit.model.AppAccount;
import com.sfit.repository.AccessRequestRepository;
import com.sfit.repository.AppAccountRepository;
import com.sfit.repository.GenerationUsageEventRepository;
import com.sfit.service.GenerationQuotaService;
import com.sfit.security.JwtTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTest {

    private static final String USER_PASSWORD = "IntegrationOnly-User1";
    private static final String ADMIN_PASSWORD = "IntegrationOnly-Admin";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppAccountRepository accountRepository;

    @Autowired
    private GenerationUsageEventRepository usageEventRepository;

    @Autowired
    private AccessRequestRepository accessRequestRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private GenerationQuotaService quotaService;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUpAccounts() {
        accessRequestRepository.deleteAll();
        AppAccount user = accountRepository.findByUsernameIgnoreCase("user1")
                .orElseGet(() -> new AppAccount("sfit_user1", "user1", "", "User 1"));
        user.setPasswordHash(passwordEncoder.encode(USER_PASSWORD));
        user.setGenerationCount(0);
        user.setCooldownUntil(null);
        user.setEnabled(true);
        user.setDeleted(false);
        accountRepository.save(user);

        AppAccount admin = accountRepository.findByUsernameIgnoreCase("shyam")
                .orElseGet(() -> new AppAccount("sfit_admin_user", "shyam", "", "Shyam", "ADMIN"));
        admin.setPasswordHash(passwordEncoder.encode(ADMIN_PASSWORD));
        admin.setRole("ADMIN");
        admin.setEnabled(true);
        admin.setDeleted(false);
        accountRepository.save(admin);
    }

    @Test
    void userLoginIssuesJwtAndReturnsQuota() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"User1\",\"password\":\"" + USER_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.user.username").value("user1"))
                .andExpect(jsonPath("$.user.role").value("USER"))
                .andExpect(jsonPath("$.quota.limit").value(3))
                .andExpect(jsonPath("$.quota.remaining").value(3))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        String token = json.get("token").asText();
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.username").value("user1"))
                .andExpect(jsonPath("$.quota.remaining").value(3));
    }

    @Test
    void invalidCredentialsAreRejectedWithoutRevealingWhetherUsernameExists() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"User1\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username or password."));
    }

    @Test
    void adminLoginHasAdminRoleAndNoGenerationQuota() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Shyam\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.quota").doesNotExist())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        String token = json.get("token").asText();
        mockMvc.perform(get("/api/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$..username", hasItem("user1")));
        mockMvc.perform(get("/api/auth/quota").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limit").value(0));
        mockMvc.perform(get("/api/admin/stats").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void userCanRequestAccessAndShyamApprovalEnablesUsernameOrEmailLogin() throws Exception {
        MvcResult requestResult = mockMvc.perform(post("/api/auth/access-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"new-member","email":"New.Member@example.com","password":"request-user-password"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.email").value("new.member@example.com"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();
        String requestId = objectMapper.readTree(requestResult.getResponse().getContentAsString())
                .get("id").asText();

        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Shyam\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(get("/api/admin/access-requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username").value("new-member"));

        mockMvc.perform(post("/api/admin/access-requests/" + requestId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        AppAccount approved = accountRepository.findByEmailIgnoreCase("new.member@example.com").orElseThrow();
        assertTrue(passwordEncoder.matches("request-user-password", approved.getPasswordHash()));
        assertEquals(3, approved.getGenerationLimit());
        assertEquals(5, approved.getCooldownMinutes());
        assertEquals(approved.getId(),
                accessRequestRepository.findById(requestId).orElseThrow().getAccountId());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"NEW.MEMBER@EXAMPLE.COM","password":"request-user-password"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.username").value("new-member"))
                .andExpect(jsonPath("$.quota.limit").value(3));

        quotaService.consumeAttempt(approved.getId());
        quotaService.consumeAttempt(approved.getId());
        quotaService.consumeAttempt(approved.getId());
        mockMvc.perform(get("/api/admin/users/" + approved.getId() + "/usage-history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].outcome").value("ACCEPTED"));
    }

    @Test
    void onlyShyamCanApproveOrRejectAccessRequests() throws Exception {
        MvcResult requestResult = mockMvc.perform(post("/api/auth/access-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"pending-member","email":"pending@example.com","password":"request-user-password"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String requestId = objectMapper.readTree(requestResult.getResponse().getContentAsString())
                .get("id").asText();
        String legacyAdminToken = jwtTokenService.generateToken("sfit-admin", null, "ADMIN");

        mockMvc.perform(post("/api/admin/access-requests/" + requestId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + legacyAdminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void nonAdminCannotManageAccounts() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"User1\",\"password\":\"" + USER_PASSWORD + "\"}"))
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        mockMvc.perform(get("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + json.get("token").asText()))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanCreateEditResetAndRemoveUserAccounts() throws Exception {
        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Shyam\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString())
                .get("token").asText();

        MvcResult created = mockMvc.perform(post("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"managed-user\",\"email\":\"managed@example.com\",\"displayName\":\"Managed User\",\"password\":\"strong-test-password\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.generationsRemaining").value(3))
                .andExpect(jsonPath("$.generationLimit").value(3))
                .andExpect(jsonPath("$.cooldownMinutes").value(5))
                .andReturn();
        String id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/admin/users/" + id + "/name")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Updated User\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Updated User"));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/admin/users/" + id + "/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"managed-user\",\"email\":\"updated@example.com\",\"displayName\":\"Updated User\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("updated@example.com"));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/admin/users/" + id + "/limits")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"generationLimit\":2,\"cooldownMinutes\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generationLimit").value(2))
                .andExpect(jsonPath("$.cooldownMinutes").value(10));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/admin/users/" + id + "/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"new-strong-password\"}"))
                .andExpect(status().isOk());

        quotaService.consumeAttempt(id);
        mockMvc.perform(get("/api/admin/users/" + id + "/usage-history")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].outcome").value("ACCEPTED"));
        mockMvc.perform(post("/api/admin/users/" + id + "/quota/reset")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generationsRemaining").value(2));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"UPDATED@example.com\",\"password\":\"new-strong-password\"}"))
                .andExpect(status().isOk());

        MvcResult userLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"updated@example.com\",\"password\":\"new-strong-password\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String oldUserToken = objectMapper.readTree(userLogin.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/admin/users/" + id + "/enabled")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"updated@example.com\",\"password\":\"new-strong-password\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/admin/users/" + id + "/enabled")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/admin/users/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldUserToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"managed-user\",\"password\":\"new-strong-password\"}"))
                .andExpect(status().isUnauthorized());
        assertFalse(accountRepository.existsById(id));
        assertTrue(usageEventRepository.findTop100ByAccountIdOrderByOccurredAtDesc(id).isEmpty());
        mockMvc.perform(get("/api/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + id + "')]", hasSize(0)));
    }

    @Test
    void primaryAdminCanPromoteAndDemoteCoAdminsButCoAdminsCannotManageRoles() throws Exception {
        String id = "sfit_user_co_admin_test";
        accountRepository.deleteById(id);
        AppAccount target = new AppAccount(
                id,
                "co-admin-test",
                passwordEncoder.encode("co-admin-test-password"),
                "Co-admin Test");
        accountRepository.saveAndFlush(target);

        MvcResult userLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"co-admin-test","password":"co-admin-test-password"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String oldUserToken = objectMapper.readTree(userLogin.getResponse().getContentAsString())
                .get("token").asText();

        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Shyam\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(patch("/api/admin/users/" + id + "/role")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"CO_ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CO_ADMIN"));

        mockMvc.perform(get("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + oldUserToken))
                .andExpect(status().isUnauthorized());

        MvcResult coAdminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"co-admin-test","password":"co-admin-test-password"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("CO_ADMIN"))
                .andReturn();
        String coAdminToken = objectMapper.readTree(coAdminLogin.getResponse().getContentAsString())
                .get("token").asText();

        mockMvc.perform(get("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + id + "')].role", org.hamcrest.Matchers.contains("CO_ADMIN")));
        mockMvc.perform(get("/api/admin/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAdminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/api-keys")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAdminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/access-requests")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAdminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/users/" + id + "/role")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"USER\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/admin/users/sfit_admin_user/role")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"CO_ADMIN\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/admin/users/" + id + "/role")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"USER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"));
        mockMvc.perform(get("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + coAdminToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void generationAttemptsAreIndependentAndCooldownResetsAfterFiveMinutes() {
        AppAccount secondUser = accountRepository.findByUsernameIgnoreCase("user2")
                .orElseGet(() -> new AppAccount("sfit_user2", "user2", passwordEncoder.encode("test-user2"), "User 2"));
        secondUser.setGenerationCount(0);
        secondUser.setCooldownUntil(null);
        accountRepository.save(secondUser);

        quotaService.consumeAttempt("sfit_user1");
        quotaService.consumeAttempt("sfit_user1");
        GenerationQuotaResponse thirdAttempt = quotaService.consumeAttempt("sfit_user1");
        assertEquals(0, thirdAttempt.remaining());
        assertNotNull(thirdAttempt.cooldownUntil());

        GenerationQuotaResponse secondUserQuota = quotaService.getStatus(secondUser.getId());
        assertEquals(3, secondUserQuota.remaining());
        GenerationQuotaResponse duringCooldown = quotaService.consumeAttempt("sfit_user1");
        assertEquals(0, duringCooldown.remaining());
        assertEquals(3, duringCooldown.limit());

        AppAccount expired = accountRepository.findById("sfit_user1").orElseThrow();
        expired.setGenerationCount(3);
        expired.setCooldownUntil(Instant.now().minusSeconds(1));
        accountRepository.save(expired);
        GenerationQuotaResponse afterReset = quotaService.consumeAttempt("sfit_user1");
        assertEquals(2, afterReset.remaining());
        assertEquals(0, afterReset.retryAfterSeconds());
    }
}
