package com.sfit;

import com.sfit.config.TryOnTokenResolver;
import com.sfit.dto.tryon.TryOnResponse;
import com.sfit.exception.TryOnProviderException;
import com.sfit.service.HuggingFaceClientService;
import com.sfit.service.TryOnService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TryOnServiceTest {

    @Mock
    private HuggingFaceClientService huggingFaceClientService;

    @Mock
    private TryOnTokenResolver tokenResolver;

    private TryOnService service;

    @BeforeEach
    void setUp() {
        service = new TryOnService(huggingFaceClientService, tokenResolver);
        when(tokenResolver.resolveProvider()).thenReturn(TryOnTokenResolver.PROVIDER_HUGGINGFACE);
    }

    @Test
    void processesUploadedImageInMemoryAndReturnsGeneratedImageWithoutUserFileUrl() {
        MockMultipartFile front = new MockMultipartFile(
                "front", "person.jpg", "image/jpeg", new byte[]{1, 2, 3});
        String generatedImage = "data:image/png;base64,bW9jay1pbWFnZQ==";
        when(huggingFaceClientService.runVirtualTryOn(
                anyString(), anyString(), anyString(), anyString())).thenReturn(generatedImage);

        TryOnResponse result = service.processTryOn(
                front, "product-1", "M", null, "https://example.com/garment.png", "Shirt", null);

        verify(huggingFaceClientService).runVirtualTryOn(
                "data:image/jpeg;base64,AQID",
                "https://example.com/garment.png",
                "upper_body",
                "Shirt");
        assertEquals(generatedImage, result.getAngles().get("front").getUrl());
        assertNull(result.getAngles().get("front").getUserUrl());
    }

    @Test
    void providerFailureReturnsAnErrorInsteadOfKeepingAnUploadedImage() {
        MockMultipartFile front = new MockMultipartFile(
                "front", "person.jpg", "image/jpeg", new byte[]{1, 2, 3});
        when(huggingFaceClientService.runVirtualTryOn(
                anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new IllegalStateException("provider unavailable"));

        assertThrows(TryOnProviderException.class, () -> service.processTryOn(
                front, "product-1", "M", null, "https://example.com/garment.png", "Shirt", null));
    }
}
