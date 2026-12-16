package com.sfit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "provider_credentials")
public class ProviderCredential {
    @Id
    private Long id = 1L;

    @Column(length = 16384)
    private String encryptedHuggingFaceToken;

    @Column(length = 16384)
    private String encryptedReplicateToken;

    public Long getId() { return id; }
    public String getEncryptedHuggingFaceToken() { return encryptedHuggingFaceToken; }
    public void setEncryptedHuggingFaceToken(String token) { this.encryptedHuggingFaceToken = token; }
    public String getEncryptedReplicateToken() { return encryptedReplicateToken; }
    public void setEncryptedReplicateToken(String token) { this.encryptedReplicateToken = token; }
}
