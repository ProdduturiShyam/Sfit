package com.sfit.dto.admin;

import java.time.Instant;

public record AccessRequestResponse(
        String id,
        String username,
        String email,
        String status,
        Instant submittedAt) {
}
