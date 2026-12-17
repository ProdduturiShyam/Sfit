package com.sfit;

import com.sfit.garment.SafeHttpFetcher;
import com.sfit.garment.UrlSafety;
import com.sfit.security.JwtTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class GarmentExtractControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @MockBean
    private SafeHttpFetcher safeHttpFetcher;

    @Test
    void testExtractMyntraProductSuccess() throws Exception {
        String url = "https://www.myntra.com/tshirts/roadster/roadster-men-blue-solid-round-neck-t-shirt/1723852/buy";
        String html = new String(new ClassPathResource("fixtures/myntra-tshirt.html").getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        when(safeHttpFetcher.fetch(eq(url), any(UrlSafety.Policy.class)))
                .thenReturn(new SafeHttpFetcher.FetchResult(html, URI.create(url)));

        mockMvc.perform(authenticatedPost("/api/extract-url")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"" + url + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.isFashion").value(true))
                .andExpect(jsonPath("$.productName").value("Men Blue Solid Round Neck T-shirt"))
                .andExpect(jsonPath("$.category").value("upper_body"))
                .andExpect(jsonPath("$.garmentImage").isNotEmpty());
    }

    @Test
    void testExtractRejectsNonFashionProduct() throws Exception {
        String url = "https://www.amazon.in/dp/IPHONE16PRO";
        String html = "<html><head><title>Apple iPhone 16 Pro Smartphone 256GB</title>"
                + "<meta property=\"og:image\" content=\"https://cdn.example.com/phone.jpg\"></head><body></body></html>";
        when(safeHttpFetcher.fetch(eq(url), any(UrlSafety.Policy.class)))
                .thenReturn(new SafeHttpFetcher.FetchResult(html, URI.create(url)));

        mockMvc.perform(authenticatedPost("/api/extract-url")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"" + url + "\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.isFashion").value(false));
    }

    @Test
    void testExtractRejectsSsrfAttempt() throws Exception {
        String url = "http://127.0.0.1/admin";
        when(safeHttpFetcher.fetch(eq(url), any(UrlSafety.Policy.class)))
                .thenThrow(new IllegalArgumentException("That link resolves to a private or reserved network address."));

        mockMvc.perform(authenticatedPost("/api/extract-url")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"" + url + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void testExtractRequiresUrl() throws Exception {
        mockMvc.perform(authenticatedPost("/api/extract-url")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder authenticatedPost(String path) {
        return post(path).header("Authorization", "Bearer " + jwtTokenService.generateToken("extract-test-user", "user1", "USER"));
    }
}
