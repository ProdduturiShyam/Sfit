package com.sfit.dto.auth;

import java.time.Instant;

public record GenerationQuotaResponse(
        int limit,
        int remaining,
        Instant cooldownUntil,
        long retryAfterSeconds) {
}
