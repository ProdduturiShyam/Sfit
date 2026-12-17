package com.sfit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sfit.dto.tryon.ReplicateInput;
import com.sfit.dto.tryon.ReplicatePredictionRequest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReplicatePredictionRequestTest {

    @Test
    void serializesPinnedVersionAlongsideModelInput() throws Exception {
        ReplicatePredictionRequest request = new ReplicatePredictionRequest(
                "cuuupid/idm-vton:version-id",
                ReplicateInput.builder()
                        .humanImg("person-image")
                        .garmImg("garment-image")
                        .category("upper_body")
                        .garmentDes("shirt")
                        .build()
        );

        ObjectMapper objectMapper = new ObjectMapper();
        var json = objectMapper.readTree(objectMapper.writeValueAsString(request));

        assertEquals("cuuupid/idm-vton:version-id",
                json.get("version").asText());
        assertEquals("person-image",
                json.get("input").get("human_img").asText());
    }
}
