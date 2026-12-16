package com.sfit.controller;

import com.sfit.config.TryOnTokenResolver;
import com.sfit.dto.HealthResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Locale;

@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final TryOnTokenResolver tokenResolver;
    private final String datasourceUrl;

    public HealthController(
            TryOnTokenResolver tokenResolver,
            @Value("${spring.datasource.url:}") String datasourceUrl) {
        this.tokenResolver = tokenResolver;
        this.datasourceUrl = datasourceUrl != null ? datasourceUrl : "";
    }

    @GetMapping
    public ResponseEntity<HealthResponse> getHealth() {
        String hfToken = tokenResolver.getHuggingFaceToken();
        boolean hfConfigured = tokenResolver.isHuggingFaceConfigured();
        String repToken = tokenResolver.getReplicateToken();
        boolean repConfigured = tokenResolver.isReplicateConfigured();

        HealthResponse response = HealthResponse.builder()
                .status("online")
                .app("SFit – AI Virtual Try-On for Clothes")
                .databaseEngine(detectDatabaseEngine(datasourceUrl))
                .activeTryOnProvider(tokenResolver.resolveProvider())
                .huggingFaceApiTokenStatus(hfConfigured ? "Valid Format Loaded" : "Missing / Placeholder")
                .huggingFaceTokenMasked(tokenResolver.maskToken(hfToken))
                .replicateApiTokenStatus(repConfigured ? "Valid Format Loaded" : "Missing / Placeholder")
                .replicateTokenMasked(tokenResolver.maskToken(repToken))
                .timestamp(Instant.now().toString())
                .build();

        return ResponseEntity.ok(response);
    }

    private static String detectDatabaseEngine(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.startsWith("jdbc:postgresql:")) {
            return lower.contains("neon.tech") ? "PostgreSQL (Neon)" : "PostgreSQL";
        }
        if (lower.startsWith("jdbc:mysql:")) {
            return "MySQL";
        }
        return "H2 (In-Memory)";
    }
}
