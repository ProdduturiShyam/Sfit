package com.sfit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "sfit.dotenv.enabled=false",
        "huggingface.api.token=hf_test_token_9999",
        "replicate.api.token="
})
@AutoConfigureMockMvc
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetHealth() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("online"))
                .andExpect(jsonPath("$.app").value("SFit – AI Virtual Try-On for Clothes"))
                .andExpect(jsonPath("$.databaseEngine").exists())
                .andExpect(jsonPath("$.activeTryOnProvider").value("HUGGINGFACE"))
                .andExpect(jsonPath("$.huggingFaceApiTokenStatus").value("Valid Format Loaded"))
                .andExpect(jsonPath("$.huggingFaceTokenMasked").value("hf_te...9999"))
                .andExpect(jsonPath("$.replicateApiTokenStatus").exists())
                .andExpect(jsonPath("$.replicateTokenMasked").exists());
    }
}
