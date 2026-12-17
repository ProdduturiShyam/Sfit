package com.sfit.security;

public record AuthenticatedUser(String userId, String phoneNumber, String role, int tokenVersion) {
    public AuthenticatedUser(String userId, String phoneNumber, String role) {
        this(userId, phoneNumber, role, 0);
    }
}
