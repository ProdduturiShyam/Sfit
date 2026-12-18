package com.sfit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "access_requests", indexes = {
        @Index(name = "idx_access_requests_status_submitted", columnList = "status, submitted_at")
})
public class AccessRequest {

    @Id
    @Column(nullable = false, length = 36)
    private String id;

    @Column(nullable = false, length = 32)
    private String username;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(name = "account_id", length = 64)
    private String accountId;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(nullable = false)
    private Instant submittedAt;

    private Instant decidedAt;

    @Column(length = 32)
    private String decidedBy;

    protected AccessRequest() {
    }

    public AccessRequest(
            String id,
            String username,
            String email,
            String passwordHash,
            Instant submittedAt) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.submittedAt = submittedAt;
        this.status = "PENDING";
    }

    public String getId() { return id; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getAccountId() { return accountId; }
    public String getPasswordHash() { return passwordHash; }
    public String getStatus() { return status; }
    public Instant getSubmittedAt() { return submittedAt; }
    public Instant getDecidedAt() { return decidedAt; }
    public String getDecidedBy() { return decidedBy; }
    public void setStatus(String status) { this.status = status; }
    public void setDecidedAt(Instant decidedAt) { this.decidedAt = decidedAt; }
    public void setDecidedBy(String decidedBy) { this.decidedBy = decidedBy; }
    public void setAccountId(String accountId) { this.accountId = accountId; }
}
