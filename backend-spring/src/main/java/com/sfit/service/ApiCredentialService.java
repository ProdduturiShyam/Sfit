package com.sfit.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sfit.config.TryOnTokenResolver;
import com.sfit.model.ProviderCredential;
import com.sfit.repository.ProviderCredentialRepository;
import jakarta.annotation.PostConstruct;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApiCredentialService {
    private static final int NONCE_LENGTH = 12;
    private final ProviderCredentialRepository repository;
    private final TryOnTokenResolver tokenResolver;
    private final ObjectMapper objectMapper;
    private final String encryptionSecret;
    private final SecureRandom secureRandom = new SecureRandom();
    private volatile List<StoredToken> savedTokens = List.of();

    public ApiCredentialService(
            ProviderCredentialRepository repository,
            TryOnTokenResolver tokenResolver,
            ObjectMapper objectMapper,
            @Value("${sfit.security.credential-encryption-secret:}") String encryptionSecret) {
        this.repository = repository;
        this.tokenResolver = tokenResolver;
        this.objectMapper = objectMapper;
        this.encryptionSecret = encryptionSecret;
    }

    @PostConstruct
    public void loadSavedCredentials() {
        repository.findById(1L).ifPresent(saved -> {
            if (saved.getEncryptedHuggingFaceToken() == null) {
                repository.deleteById(1L);
                return;
            }
            requireEncryptionSecret();
            savedTokens = decodeTokens(decrypt(saved.getEncryptedHuggingFaceToken()));
            tokenResolver.setAdminHuggingFaceTokens(savedTokens.stream().map(StoredToken::token).toList());
        });
    }

    public boolean isEncryptionConfigured() {
        return encryptionSecret != null && encryptionSecret.length() >= 32;
    }

    public Map<String, Object> status() {
        String hf = tokenResolver.getHuggingFaceToken();
        List<StoredToken> managedTokens = savedTokens;
        TryOnTokenResolver.TokenSelection active = tokenResolver.resolveCurrentToken();
        List<Map<String, Object>> tokenStatuses = new ArrayList<>();
        for (int i = 0; i < managedTokens.size(); i++) {
            StoredToken token = managedTokens.get(i);
            tokenStatuses.add(Map.of(
                    "index", i + 1,
                    "name", displayName(token.name(), i + 1),
                    "customName", token.name() != null,
                    "masked", tokenResolver.maskToken(token.token()),
                    "role", i < TryOnTokenResolver.PRIMARY_TOKEN_LIMIT ? "PRIMARY" : "BACKUP",
                    "active", active != null && active.index() == i + 1));
        }

        Map<String, Object> result = new HashMap<>();
        result.put("huggingFaceConfigured", tokenResolver.isHuggingFaceConfigured());
        result.put("huggingFaceMasked", tokenResolver.maskToken(hf));
        result.put("encryptionConfigured", isEncryptionConfigured());
        result.put("huggingFaceTokens", tokenStatuses);
        result.put("tokenCount", managedTokens.size());
        result.put("primaryTokenCount", tokenResolver.getRotationTokenCount());
        result.put("backupTokenCount", tokenResolver.getBackupTokenCount());
        result.put("activeTokenIndex", active == null ? null : active.index());
        result.put("activeTokenRole", active == null ? "NONE" : active.role().name());
        result.put("activeTokenName", active == null
                ? "No token"
                : active.index() <= managedTokens.size()
                        ? displayName(managedTokens.get(active.index() - 1).name(), active.index())
                        : "HF_TOKEN");
        result.put("activeTokenMasked", active == null ? "No token available" : tokenResolver.maskToken(active.token()));
        result.put("secondsUntilSwitch", active == null ? 0 : active.secondsRemaining());
        return result;
    }

    @Transactional
    public Map<String, Object> update(String huggingFaceToken) {
        requireEncryptionSecret();
        if (huggingFaceToken == null) {
            return status();
        }
        if (huggingFaceToken.isBlank()) {
            return persistTokens(List.of());
        }
        String normalized = huggingFaceToken.trim();
        if (!TryOnTokenResolver.isValidHfToken(normalized)) {
            throw new IllegalArgumentException("Enter a valid Hugging Face token.");
        }
        return persistTokens(List.of(new StoredToken(null, normalized)));
    }

    @Transactional
    public Map<String, Object> addToken(String huggingFaceToken, String name) {
        requireEncryptionSecret();
        if (huggingFaceToken == null || huggingFaceToken.isBlank()) {
            throw new IllegalArgumentException("A Hugging Face token is required.");
        }
        List<StoredToken> tokens = new ArrayList<>(savedTokens);
        String normalized = huggingFaceToken.trim();
        if (!TryOnTokenResolver.isValidHfToken(normalized)) {
            throw new IllegalArgumentException("Enter a valid Hugging Face token.");
        }
        if (tokens.stream().anyMatch(token -> token.token().equals(normalized))) {
            throw new IllegalArgumentException("This Hugging Face token is already saved.");
        }
        tokens.add(new StoredToken(normalizeName(name), normalized));
        return persistTokens(tokens);
    }

    @Transactional
    public Map<String, Object> removeToken(int tokenIndex) {
        requireEncryptionSecret();
        List<StoredToken> tokens = new ArrayList<>(savedTokens);
        if (tokenIndex < 1 || tokenIndex > tokens.size()) {
            throw new IllegalArgumentException("The selected Hugging Face token does not exist.");
        }
        tokens.remove(tokenIndex - 1);
        return persistTokens(tokens);
    }

    @Transactional
    public Map<String, Object> editToken(int tokenIndex, String name, String huggingFaceToken) {
        requireEncryptionSecret();
        List<StoredToken> tokens = new ArrayList<>(savedTokens);
        if (tokenIndex < 1 || tokenIndex > tokens.size()) {
            throw new IllegalArgumentException("The selected Hugging Face token does not exist.");
        }

        StoredToken current = tokens.get(tokenIndex - 1);
        String updatedName = name == null ? current.name() : normalizeName(name);
        String updatedToken = current.token();
        if (huggingFaceToken != null && !huggingFaceToken.isBlank()) {
            updatedToken = huggingFaceToken.trim();
            if (!TryOnTokenResolver.isValidHfToken(updatedToken)) {
                throw new IllegalArgumentException("Enter a valid Hugging Face token.");
            }
            String replacement = updatedToken;
            if (tokens.stream().anyMatch(token -> token != current && token.token().equals(replacement))) {
                throw new IllegalArgumentException("This Hugging Face token is already saved.");
            }
        }
        tokens.set(tokenIndex - 1, new StoredToken(updatedName, updatedToken));
        return persistTokens(tokens);
    }

    private Map<String, Object> persistTokens(List<StoredToken> tokens) {
        if (tokens.isEmpty()) {
            repository.deleteById(1L);
        } else {
            ProviderCredential saved = repository.findById(1L).orElseGet(ProviderCredential::new);
            saved.setEncryptedHuggingFaceToken(encrypt(encodeTokens(tokens)));
            repository.save(saved);
        }
        savedTokens = List.copyOf(tokens);
        tokenResolver.setAdminHuggingFaceTokens(tokens.stream().map(StoredToken::token).toList());
        return status();
    }

    private String encodeTokens(List<StoredToken> tokens) {
        try {
            List<Map<String, String>> entries = tokens.stream().map(token -> {
                Map<String, String> entry = new LinkedHashMap<>();
                if (token.name() != null) {
                    entry.put("name", token.name());
                }
                entry.put("token", token.token());
                return entry;
            }).toList();
            return objectMapper.writeValueAsString(entries);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not serialize provider credentials.", ex);
        }
    }

    private List<StoredToken> decodeTokens(String plaintext) {
        String trimmed = plaintext.trim();
        if (!trimmed.startsWith("[")) {
            return trimmed.isEmpty() || !TryOnTokenResolver.isValidHfToken(trimmed)
                    ? List.of()
                    : List.of(new StoredToken(null, trimmed));
        }
        try {
            JsonNode root = objectMapper.readTree(trimmed);
            if (!root.isArray()) {
                throw new IllegalStateException("Saved provider credential list is invalid.");
            }
            List<StoredToken> tokens = new ArrayList<>();
            for (JsonNode item : root) {
                String token;
                String name = null;
                if (item.isTextual()) {
                    token = item.asText();
                } else if (item.isObject()) {
                    token = item.path("token").asText("");
                    name = item.path("name").asText(null);
                } else {
                    throw new IllegalStateException("Saved provider credential list is invalid.");
                }
                token = token.trim();
                if (!token.isEmpty() && TryOnTokenResolver.isValidHfToken(token)) {
                    tokens.add(new StoredToken(normalizeName(name), token));
                }
            }
            return List.copyOf(tokens);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Saved provider credential list is invalid.", ex);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not read saved provider credentials.", ex);
        }
    }

    private static String normalizeName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String normalized = name.trim();
        if (normalized.length() > 80) {
            throw new IllegalArgumentException("Token names must be 80 characters or fewer.");
        }
        return normalized;
    }

    private static String displayName(String name, int tokenIndex) {
        return name == null ? "Token " + tokenIndex : name;
    }

    private record StoredToken(String name, String token) {}

    private void requireEncryptionSecret() {
        if (!isEncryptionConfigured()) {
            throw new IllegalStateException("Set SFIT_API_KEY_ENCRYPTION_SECRET to at least 32 characters before managing API keys.");
        }
    }

    private String encrypt(String value) {
        try {
            byte[] nonce = new byte[NONCE_LENGTH];
            secureRandom.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(128, nonce));
            byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array());
        } catch (Exception e) {
            throw new IllegalStateException("Could not encrypt provider credential.", e);
        }
    }

    private String decrypt(String value) {
        try {
            byte[] packed = Base64.getDecoder().decode(value);
            ByteBuffer buffer = ByteBuffer.wrap(packed);
            byte[] nonce = new byte[NONCE_LENGTH];
            buffer.get(nonce);
            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, nonce));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Could not decrypt saved provider credentials. Verify SFIT_API_KEY_ENCRYPTION_SECRET.", e);
        }
    }

    private SecretKeySpec key() throws Exception {
        byte[] key = MessageDigest.getInstance("SHA-256").digest(encryptionSecret.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(key, "AES");
    }
}
