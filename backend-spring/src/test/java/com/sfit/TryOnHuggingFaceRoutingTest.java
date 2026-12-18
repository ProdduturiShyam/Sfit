package com.sfit;

import com.sfit.service.HuggingFaceClientService;
import com.sfit.model.AppAccount;
import com.sfit.repository.AppAccountRepository;
import com.sfit.security.JwtTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "sfit.dotenv.enabled=false",
        "huggingface.api.token=hf_test_token_12345"
})
@AutoConfigureMockMvc
class TryOnHuggingFaceRoutingTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppAccountRepository accountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokenService;

    @MockBean
    private HuggingFaceClientService huggingFaceClientService;

    private String userToken;

    @BeforeEach
    void setUpAccount() {
        AppAccount account = accountRepository.findById("hf_route_test_user")
                .orElseGet(() -> new AppAccount("hf_route_test_user", "hf-route-test", "", "Hugging Face Route Test"));
        account.setPasswordHash(passwordEncoder.encode("test-password"));
        account.setGenerationCount(0);
        account.setCooldownUntil(null);
        accountRepository.save(account);
        userToken = "Bearer " + jwtTokenService.generateToken(account.getId(), account.getUsername(), "USER");
    }

    @Test
    void routesTryOnToHuggingFaceWhenHfTokenIsConfigured() throws Exception {
        when(huggingFaceClientService.runVirtualTryOn(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("data:image/png;base64,iVBORw0KGgoAAAANSUhEUg==");

        MockMultipartFile frontFile = new MockMultipartFile(
                "front", "person.jpg", "image/jpeg", new byte[]{1, 2, 3, 4});

        mockMvc.perform(multipart("/api/try-on")
                        .file(frontFile)
                        .header("Authorization", userToken)
                        .param("productId", "myntra_men_1")
                        .param("preferredSize", "L")
                        .param("garmentImage", "https://pngimg.com/uploads/dress_shirt/dress_shirt_PNG8117.png")
                        .param("garmentName", "Peter England Formal White Executive Shirt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.angles.front.url").value("data:image/png;base64,iVBORw0KGgoAAAANSUhEUg=="))
                .andExpect(jsonPath("$.angles.front.title").value(containsString("Hugging Face IDM-VTON AI")))
                .andExpect(jsonPath("$.fitSummaryNote").value(containsString("Hugging Face IDM-VTON AI")))
                .andExpect(header().string("Cache-Control", "no-store"));
    }
}
