package com.sfit.service;

import com.sfit.security.JwtTokenService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AdminAuthService {
    private final String username;
    private final String password;
    private final JwtTokenService jwtTokenService;

    public AdminAuthService(
            @Value("${sfit.admin.username:Shyam}") String username,
            @Value("${sfit.admin.password:}") String password,
            JwtTokenService jwtTokenService) {
        this.username = username;
        this.password = password;
        this.jwtTokenService = jwtTokenService;
    }

    public String authenticate(String providedUsername, String providedPassword) {
        if (!isConfigured()) throw new IllegalStateException("Admin password is not configured on the server.");
        boolean usernameMatches = constantTimeMatches(username, providedUsername);
        boolean passwordMatches = constantTimeMatches(password, providedPassword);
        if (!usernameMatches || !passwordMatches) {
            throw new AdminAuthenticationException();
        }
        return jwtTokenService.generateToken("sfit-admin", null, "ADMIN");
    }

    public boolean isConfigured() {
        return password != null && !password.isBlank();
    }

    private boolean constantTimeMatches(String expected, String actual) {
        if (expected == null || actual == null) return false;
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }

    public static class AdminAuthenticationException extends RuntimeException {
        public AdminAuthenticationException() {
            super("Invalid administrator username or password.");
        }
    }
}
