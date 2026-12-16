package com.sfit;

import com.sfit.service.ReplicateClientService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "sfit.dotenv.enabled=false",
        "huggingface.api.token=",
        "replicate.api.mock-enabled=false"
})
@AutoConfigureMockMvc
class TryOnControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ReplicateClientService replicateClientService;

    @Test
    void testTryOnMultipartSuccess() throws Exception {
        when(replicateClientService.runVirtualTryOn(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("https://replicate.delivery/mock-tryon-output.png");

        MockMultipartFile frontFile = new MockMultipartFile(
                "front", "person.jpg", "image/jpeg", new byte[]{1, 2, 3, 4});

        mockMvc.perform(multipart("/api/try-on")
                .file(frontFile)
                .param("productId", "myntra_men_1")
                .param("preferredSize", "L")
                .param("garmentImage", "https://pngimg.com/uploads/dress_shirt/dress_shirt_PNG8117.png")
                .param("garmentName", "Navy Shirt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.recommendedSize").value("L"))
                .andExpect(jsonPath("$.angles.front.url").value("https://replicate.delivery/mock-tryon-output.png"))
                .andExpect(jsonPath("$.angles.front.userUrl").exists())
                .andExpect(jsonPath("$.angles.back").exists());
    }

    @Test
    void testTryOnMissingFrontPhotoReturnsBadRequest() throws Exception {
        mockMvc.perform(multipart("/api/try-on")
                .param("productId", "myntra_men_1")
                .param("preferredSize", "M"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }
}
