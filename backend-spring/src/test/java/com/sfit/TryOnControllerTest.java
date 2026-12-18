package com.sfit;

import com.sfit.service.HuggingFaceClientService;
import com.sfit.model.AppAccount;
import com.sfit.repository.AppAccountRepository;
import com.sfit.security.JwtTokenService;
import com.sfit.service.GenerationQuotaService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "sfit.dotenv.enabled=false",
        "huggingface.api.token=hf_test_token_12345"
})
@AutoConfigureMockMvc
class TryOnControllerTest {

    private static final Path UPLOAD_ROOT = createUploadRoot();

    @DynamicPropertySource
    static void configureUploadRoot(DynamicPropertyRegistry registry) {
        registry.add("app.upload.dir", () -> UPLOAD_ROOT.toString());
    }

    @AfterAll
    static void cleanUploadRoot() throws IOException {
        if (Files.exists(UPLOAD_ROOT)) {
            try (Stream<Path> paths = Files.walk(UPLOAD_ROOT)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    private static Path createUploadRoot() {
        try {
            return Files.createTempDirectory("sfit-tryon-uploads-");
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppAccountRepository accountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private GenerationQuotaService quotaService;

    @MockBean
    private HuggingFaceClientService huggingFaceClientService;

    private String userToken;
    private String adminToken;

    @BeforeEach
    void setUpAccount() {
        AppAccount account = accountRepository.findById("tryon_test_user")
                .orElseGet(() -> new AppAccount("tryon_test_user", "tryon-test", "", "Try-On Test"));
        account.setPasswordHash(passwordEncoder.encode("test-password"));
        account.setGenerationCount(0);
        account.setCooldownUntil(null);
        accountRepository.save(account);
        userToken = "Bearer " + jwtTokenService.generateToken(account.getId(), account.getUsername(), "USER");

        AppAccount admin = accountRepository.findById("tryon_test_admin")
                .orElseGet(() -> new AppAccount("tryon_test_admin", "tryon-admin", "", "Try-On Admin", "ADMIN"));
        admin.setPasswordHash(passwordEncoder.encode("test-password"));
        admin.setGenerationCount(0);
        admin.setCooldownUntil(null);
        accountRepository.save(admin);
        adminToken = "Bearer " + jwtTokenService.generateToken(admin.getId(), admin.getUsername(), "ADMIN");
    }

    @Test
    void testTryOnMultipartSuccess() throws Exception {
        when(huggingFaceClientService.runVirtualTryOn(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("data:image/png;base64,bW9jay1pbWFnZQ==");

        MockMultipartFile frontFile = new MockMultipartFile(
                "front", "person.jpg", "image/jpeg", new byte[]{1, 2, 3, 4});

        mockMvc.perform(multipart("/api/try-on")
                .file(frontFile)
                .header("Authorization", userToken)
                .param("productId", "myntra_men_1")
                .param("preferredSize", "L")
                .param("garmentImage", "https://pngimg.com/uploads/dress_shirt/dress_shirt_PNG8117.png")
                .param("garmentName", "Navy Shirt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.recommendedSize").value("L"))
                .andExpect(jsonPath("$.angles.front.url").value("data:image/png;base64,bW9jay1pbWFnZQ=="))
                .andExpect(jsonPath("$.angles.front.userUrl").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.angles.back").exists())
                .andExpect(header().string("Cache-Control", "no-store"));
        assertUploadRootIsEmpty();
    }

    @Test
    void failedGenerationLeavesNoUploadedFilesBehind() throws Exception {
        when(huggingFaceClientService.runVirtualTryOn(anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new IllegalStateException("provider unavailable"));
        MockMultipartFile frontFile = new MockMultipartFile(
                "front", "person.jpg", "image/jpeg", new byte[]{1, 2, 3, 4});

        mockMvc.perform(multipart("/api/try-on")
                        .file(frontFile)
                        .header("Authorization", userToken)
                        .param("productId", "myntra_men_1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
        assertUploadRootIsEmpty();
    }

    @Test
    void legacyUploadPathsAreNeverAccessible() throws Exception {
        mockMvc.perform(get("/uploads/tryon_test_user/front.jpg")
                        .header("Authorization", userToken))
                .andExpect(status().isForbidden());
    }

    private void assertUploadRootIsEmpty() throws IOException {
        try (Stream<Path> paths = Files.list(UPLOAD_ROOT)) {
            org.junit.jupiter.api.Assertions.assertEquals(0, paths.count());
        }
    }

    @Test
    void testTryOnMissingFrontPhotoReturnsBadRequest() throws Exception {
        mockMvc.perform(multipart("/api/try-on")
                .header("Authorization", userToken)
                .param("productId", "myntra_men_1")
                .param("preferredSize", "M"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void tryOnRequiresAuthentication() throws Exception {
        mockMvc.perform(multipart("/api/try-on")
                .param("productId", "myntra_men_1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminTryOnDoesNotConsumeUserQuota() throws Exception {
        when(huggingFaceClientService.runVirtualTryOn(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("https://huggingface.co/mock-tryon-output.png");
        MockMultipartFile frontFile = new MockMultipartFile(
                "front", "person.jpg", "image/jpeg", new byte[]{1, 2, 3, 4});

        mockMvc.perform(multipart("/api/try-on")
                        .file(frontFile)
                        .header("Authorization", adminToken)
                        .param("productId", "myntra_men_1")
                        .param("preferredSize", "L"))
                .andExpect(status().isOk());

        AppAccount admin = accountRepository.findById("tryon_test_admin").orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(0, admin.getGenerationCount());
    }

    @Test
    void blocksTryOnDuringCooldownAndReturnsRetryAfter() throws Exception {
        quotaService.consumeAttempt("tryon_test_user");
        quotaService.consumeAttempt("tryon_test_user");
        quotaService.consumeAttempt("tryon_test_user");
        MockMultipartFile frontFile = new MockMultipartFile(
                "front", "person.jpg", "image/jpeg", new byte[]{1, 2, 3, 4});

        mockMvc.perform(multipart("/api/try-on")
                        .file(frontFile)
                        .header("Authorization", userToken)
                        .param("productId", "myntra_men_1"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.message").value("You have used all 3 generations. Try again after the five-minute cooldown."));
    }
}
