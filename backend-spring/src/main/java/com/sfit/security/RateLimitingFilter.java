package com.sfit.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sfit.exception.ErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private final boolean enabled;
    private final int generalRpm;
    private final int authRpm;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public RateLimitingFilter(
            @Value("${sfit.rate-limit.enabled:true}") boolean enabled,
            @Value("${sfit.rate-limit.requests-per-minute:300}") int generalRpm,
            @Value("${sfit.rate-limit.auth-requests-per-minute:30}") int authRpm,
            ObjectMapper objectMapper) {
        this.enabled = enabled;
        this.generalRpm = generalRpm;
        this.authRpm = authRpm;
        this.objectMapper = objectMapper;
    }

    private static class WindowCounter {
        volatile long windowStartMs;
        final AtomicInteger count = new AtomicInteger(0);

        WindowCounter(long windowStartMs) {
            this.windowStartMs = windowStartMs;
        }
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        if (!enabled || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        if (path == null || !path.startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean isAuthRoute = path.startsWith("/api/auth/send-otp") || path.startsWith("/api/auth/verify-otp");
        int limit = isAuthRoute ? authRpm : generalRpm;
        String clientIp = request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
        String bucketKey = (isAuthRoute ? "auth:" : "api:") + clientIp;

        long now = System.currentTimeMillis();
        long windowMs = 60_000L;

        if (counters.size() > 10_000) {
            counters.entrySet().removeIf(entry -> now - entry.getValue().windowStartMs > windowMs);
        }

        WindowCounter counter = counters.compute(bucketKey, (k, existing) -> {
            if (existing == null || now - existing.windowStartMs >= windowMs) {
                return new WindowCounter(now);
            }
            return existing;
        });

        int current = counter.count.incrementAndGet();
        if (current > limit) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", "60");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(
                    response.getWriter(),
                    new ErrorResponse("Rate limit exceeded. Please wait a minute before trying again.")
            );
            return;
        }

        filterChain.doFilter(request, response);
    }
}
