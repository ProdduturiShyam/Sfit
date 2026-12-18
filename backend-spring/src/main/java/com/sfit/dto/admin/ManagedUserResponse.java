package com.sfit.dto.admin;

import java.time.Instant;

public record ManagedUserResponse(
        String id,
        String username,
        String role,
        String displayName,
        String email,
        boolean enabled,
        boolean deleted,
        int generationLimit,
        int cooldownMinutes,
        int generationsUsed,
        int generationsRemaining,
        Instant cooldownUntil,
        long retryAfterSeconds) {
}
