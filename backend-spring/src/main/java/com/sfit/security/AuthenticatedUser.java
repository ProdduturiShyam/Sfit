package com.sfit.security;

public record AuthenticatedUser(String userId, String phoneNumber, String role) {
}
