package com.sfit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "app_accounts", indexes = {
        @Index(name = "idx_app_accounts_username", columnList = "username", unique = true)
})
public class AppAccount {

    @Id
    @Column(nullable = false, length = 64)
    private String id;

    @Column(nullable = false, length = 32)
    private String username;

    @Column(length = 254, unique = true)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false, length = 80)
    private String displayName;

    @Column(nullable = false, length = 16)
    private String role = "USER";

    @Column(nullable = false)
    private int generationCount;

    private Instant cooldownUntil;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(nullable = false)
    private int tokenVersion;

    private Integer generationLimit;

    private Integer cooldownMinutes;

    private Boolean deleted = false;

    protected AppAccount() {
    }

    public AppAccount(String id, String username, String passwordHash, String displayName) {
        this(id, username, passwordHash, displayName, "USER");
    }

    public AppAccount(String id, String username, String passwordHash, String displayName, String role) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.role = role;
    }

    public String getId() { return id; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getDisplayName() { return displayName; }
    public String getRole() { return role; }
    public int getGenerationCount() { return generationCount; }
    public Instant getCooldownUntil() { return cooldownUntil; }
    public boolean isEnabled() { return enabled; }
    public int getTokenVersion() { return tokenVersion; }
    public int getGenerationLimit() { return generationLimit == null ? 3 : generationLimit; }
    public int getCooldownMinutes() { return cooldownMinutes == null ? 5 : cooldownMinutes; }
    public boolean isDeleted() { return Boolean.TRUE.equals(deleted); }
    public void setUsername(String username) { this.username = username; }
    public void setEmail(String email) { this.email = email; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public void setRole(String role) { this.role = role; }
    public void setGenerationCount(int generationCount) { this.generationCount = generationCount; }
    public void setCooldownUntil(Instant cooldownUntil) { this.cooldownUntil = cooldownUntil; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public void setTokenVersion(int tokenVersion) { this.tokenVersion = tokenVersion; }
    public void setGenerationLimit(Integer generationLimit) { this.generationLimit = generationLimit; }
    public void setCooldownMinutes(Integer cooldownMinutes) { this.cooldownMinutes = cooldownMinutes; }
    public void setDeleted(boolean deleted) { this.deleted = deleted; }
}
