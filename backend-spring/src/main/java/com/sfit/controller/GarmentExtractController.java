package com.sfit.controller;

import com.sfit.service.GarmentExtractService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/extract-url")
public class GarmentExtractController {

    private final GarmentExtractService extractService;

    public GarmentExtractController(GarmentExtractService extractService) {
        this.extractService = extractService;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> extractUrl(@RequestBody(required = false) Map<String, String> body) {
        String url = body != null ? body.get("url") : null;
        if (url == null || url.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "Product URL is required. Please paste a valid shopping link."
            ));
        }
        GarmentExtractService.ExtractionOutcome outcome = extractService.extractFromUrl(url.trim());
        return ResponseEntity.status(outcome.statusCode()).body(outcome.body());
    }
}
