package com.sfit.security;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class JwtTokenService {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenService.class);
    private static final String HMAC_ALG = "HmacSHA256";
    private static final Base64.Encoder B64_URL_ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_URL_DEC = Base64.getUrlDecoder();

    private final byte[] secretKeyBytes;
    private final long expirationMs;
    private final ObjectMapper objectMapper;

    public JwtTokenService(
            @Value("${sfit.security.jwt-secret:}") String configuredSecret,
            @Value("${sfit.security.jwt-expiration-ms:86400000}") long expirationMs,
            ObjectMapper objectMapper) {
        this.expirationMs = expirationMs;
        this.objectMapper = objectMapper;
        this.secretKeyBytes = resolveSigningKey(configuredSecret);
    }

    private byte[] resolveSigningKey(String configuredSecret) {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            log.warn("[SFit Security] JWT_SECRET not configured; generating ephemeral runtime key for this instance.");
            byte[] randomKey = new byte[32];
            new SecureRandom().nextBytes(randomKey);
            return randomKey;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest(configuredSecret.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to derive JWT signing key", e);
        }
    }

    public String generateToken(String userId, String phoneNumber, String role) {
        return generateToken(userId, phoneNumber, role, 0);
    }

    public String generateToken(String userId, String phoneNumber, String role, int tokenVersion) {
        long nowSec = Instant.now().getEpochSecond();
        long expSec = nowSec + Math.max(1L, expirationMs / 1000L);

        Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", userId);
        payload.put("phone", phoneNumber);
        payload.put("role", role != null && !role.isBlank() ? role : "USER");
        payload.put("tokenVersion", tokenVersion);
        payload.put("iat", nowSec);
        payload.put("exp", expSec);

        try {
            String headerB64 = B64_URL_ENC.encodeToString(objectMapper.writeValueAsBytes(header));
            String payloadB64 = B64_URL_ENC.encodeToString(objectMapper.writeValueAsBytes(payload));
            String signingInput = headerB64 + "." + payloadB64;
            String signatureB64 = B64_URL_ENC.encodeToString(sign(signingInput));
            return signingInput + "." + signatureB64;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize JWT token", e);
        }
    }

    public Optional<AuthenticatedUser> parseAndVerify(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }

        try {
            String signingInput = parts[0] + "." + parts[1];
            byte[] expectedSig = sign(signingInput);
            byte[] actualSig = B64_URL_DEC.decode(parts[2]);

            if (!MessageDigest.isEqual(expectedSig, actualSig)) {
                return Optional.empty();
            }

            byte[] payloadBytes = B64_URL_DEC.decode(parts[1]);
            Map<String, Object> claims = objectMapper.readValue(payloadBytes, new TypeReference<>() {});

            Object expObj = claims.get("exp");
            long expSec = expObj instanceof Number ? ((Number) expObj).longValue() : 0L;
            if (Instant.now().getEpochSecond() > expSec) {
                return Optional.empty();
            }

            String userId = claims.get("sub") != null ? claims.get("sub").toString() : null;
            String phone = claims.get("phone") != null ? claims.get("phone").toString() : null;
            String role = claims.get("role") != null ? claims.get("role").toString() : "USER";
            Object tokenVersionObj = claims.get("tokenVersion");
            int tokenVersion = tokenVersionObj instanceof Number ? ((Number) tokenVersionObj).intValue() : 0;

            if (userId == null || userId.isBlank()) {
                return Optional.empty();
            }

            return Optional.of(new AuthenticatedUser(userId, phone, role, tokenVersion));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private byte[] sign(String data) throws Exception {
        Mac mac = Mac.getInstance(HMAC_ALG);
        mac.init(new SecretKeySpec(secretKeyBytes, HMAC_ALG));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }
}
