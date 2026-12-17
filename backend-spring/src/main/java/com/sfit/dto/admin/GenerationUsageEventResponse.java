package com.sfit.dto.admin;

import java.time.Instant;

public record GenerationUsageEventResponse(
        String id,
        String username,
        Instant occurredAt,
        String outcome,
        int attemptNumber,
        int generationLimit) {
}
