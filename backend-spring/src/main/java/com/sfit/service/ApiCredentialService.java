package com.sfit.service;

import com.sfit.config.TryOnTokenResolver;
import com.sfit.model.ProviderCredential;
import com.sfit.repository.ProviderCredentialRepository;
import jakarta.annotation.PostConstruct;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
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
    private final String encryptionSecret;
    private final SecureRandom secureRandom = new SecureRandom();

    public ApiCredentialService(
            ProviderCredentialRepository repository,
            TryOnTokenResolver tokenResolver,
            @Value("${sfit.security.credential-encryption-secret:}") String encryptionSecret) {
        this.repository = repository;
        this.tokenResolver = tokenResolver;
        this.encryptionSecret = encryptionSecret;
    }

    @PostConstruct
    public void loadSavedCredentials() {
        repository.findById(1L).ifPresent(saved -> {
            requireEncryptionSecret();
            tokenResolver.setAdminTokens(
                    saved.getEncryptedHuggingFaceToken() == null ? null : decrypt(saved.getEncryptedHuggingFaceToken()),
                    saved.getEncryptedReplicateToken() == null ? null : decrypt(saved.getEncryptedReplicateToken()));
        });
    }

    public boolean isEncryptionConfigured() {
        return encryptionSecret != null && encryptionSecret.length() >= 32;
    }

    public Map<String, Object> status() {
        String hf = tokenResolver.getHuggingFaceToken();
        String replicate = tokenResolver.getReplicateToken();
        return Map.of(
                "huggingFaceConfigured", !hf.isBlank(),
                "huggingFaceMasked", tokenResolver.maskToken(hf),
                "replicateConfigured", !replicate.isBlank(),
                "replicateMasked", tokenResolver.maskToken(replicate),
                "encryptionConfigured", isEncryptionConfigured());
    }

    @Transactional
    public Map<String, Object> update(String huggingFaceToken, String replicateToken) {
        requireEncryptionSecret();
        ProviderCredential saved = repository.findById(1L).orElseGet(ProviderCredential::new);

        if (huggingFaceToken != null) {
            saved.setEncryptedHuggingFaceToken(huggingFaceToken.isBlank() ? null : encrypt(huggingFaceToken.trim()));
        }
        if (replicateToken != null) {
            saved.setEncryptedReplicateToken(replicateToken.isBlank() ? null : encrypt(replicateToken.trim()));
        }

        String hf = saved.getEncryptedHuggingFaceToken() == null ? null : decrypt(saved.getEncryptedHuggingFaceToken());
        String replicate = saved.getEncryptedReplicateToken() == null ? null : decrypt(saved.getEncryptedReplicateToken());
        if (hf == null && replicate == null) {
            repository.deleteById(1L);
        } else {
            repository.save(saved);
        }
        tokenResolver.setAdminTokens(hf, replicate);
        return status();
    }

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
