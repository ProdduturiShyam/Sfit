package com.sfit.service;

import com.sfit.dto.auth.LoginRequest;
import com.sfit.exception.InvalidLoginException;
import org.springframework.stereotype.Service;

@Service
public class AdminAuthService {

    private final FixedUserAuthService userAuthService;

    public AdminAuthService(FixedUserAuthService userAuthService) {
        this.userAuthService = userAuthService;
    }

    public String authenticate(String providedUsername, String providedPassword) {
        try {
            LoginRequest request = new LoginRequest();
            request.setUsername(providedUsername);
            request.setPassword(providedPassword);
            var response = userAuthService.login(request);
            if (!"ADMIN".equalsIgnoreCase(response.getUser().getRole())) {
                throw new AdminAuthenticationException();
            }
            return response.getToken();
        } catch (InvalidLoginException e) {
            throw new AdminAuthenticationException();
        }
    }

    public boolean isConfigured() {
        return userAuthService.isAdminAccountConfigured();
    }

    public static class AdminAuthenticationException extends RuntimeException {
        public AdminAuthenticationException() {
            super("Invalid administrator username or password.");
        }
    }
}
