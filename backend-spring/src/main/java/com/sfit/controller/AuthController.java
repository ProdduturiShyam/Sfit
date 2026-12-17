package com.sfit.controller;

import com.sfit.dto.auth.AuthResponse;
import com.sfit.dto.auth.GenerationQuotaResponse;
import com.sfit.dto.auth.LoginRequest;
import com.sfit.dto.auth.UserDto;
import com.sfit.security.AuthenticatedUser;
import com.sfit.service.FixedUserAuthService;
import com.sfit.service.GenerationQuotaService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.HashMap;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final FixedUserAuthService authService;
    private final GenerationQuotaService quotaService;

    public AuthController(FixedUserAuthService authService, GenerationQuotaService quotaService) {
        this.authService = authService;
        this.quotaService = quotaService;
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(@AuthenticationPrincipal AuthenticatedUser authUser) {
        UserDto user = authService.getCurrentUser(authUser);
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("user", user);
        if ("USER".equalsIgnoreCase(authUser.role())) {
            response.put("quota", quotaService.getStatus(authUser.userId()));
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/quota")
    public ResponseEntity<GenerationQuotaResponse> quota(@AuthenticationPrincipal AuthenticatedUser authUser) {
        if (!"USER".equalsIgnoreCase(authUser.role())) {
            return ResponseEntity.ok(new GenerationQuotaResponse(0, 0, null, 0));
        }
        return ResponseEntity.ok(quotaService.getStatus(authUser.userId()));
    }
}
