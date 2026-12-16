package com.sfit.controller;

import com.sfit.service.AdminAuthService;
import com.sfit.service.AdminAuthService.AdminAuthenticationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/session")
public class AdminSessionController {
    private final AdminAuthService authService;

    public AdminSessionController(AdminAuthService authService) {
        this.authService = authService;
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> login(@Valid @RequestBody LoginRequest request) {
        if (!authService.isConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "Administrator password is not configured on the server."));
        }
        try {
            return ResponseEntity.ok(Map.of(
                    "token", authService.authenticate(request.username(), request.password()),
                    "username", request.username()));
        } catch (AdminAuthenticationException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", e.getMessage()));
        }
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
}
