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

    @Column(columnDefinition = "TEXT")
    private String encryptedHuggingFaceToken;

    public Long getId() { return id; }
    public String getEncryptedHuggingFaceToken() { return encryptedHuggingFaceToken; }
    public void setEncryptedHuggingFaceToken(String token) { this.encryptedHuggingFaceToken = token; }
}
