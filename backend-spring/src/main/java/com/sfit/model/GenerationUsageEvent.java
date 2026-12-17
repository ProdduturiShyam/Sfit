package com.sfit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "generation_usage_events", indexes = {
        @Index(name = "idx_generation_usage_account_time", columnList = "account_id, occurred_at")
})
public class GenerationUsageEvent {

    @Id
    @Column(nullable = false, length = 36)
    private String id;

    @Column(name = "account_id", nullable = false, length = 64)
    private String accountId;

    @Column(nullable = false, length = 32)
    private String username;

    @Column(nullable = false)
    private Instant occurredAt;

    @Column(nullable = false, length = 24)
    private String outcome;

    @Column(nullable = false)
    private int attemptNumber;

    @Column(nullable = false)
    private int generationLimit;

    protected GenerationUsageEvent() {
    }

    public GenerationUsageEvent(
            String id,
            String accountId,
            String username,
            Instant occurredAt,
            String outcome,
            int attemptNumber,
            int generationLimit) {
        this.id = id;
        this.accountId = accountId;
        this.username = username;
        this.occurredAt = occurredAt;
        this.outcome = outcome;
        this.attemptNumber = attemptNumber;
        this.generationLimit = generationLimit;
    }

    public String getId() { return id; }
    public String getAccountId() { return accountId; }
    public String getUsername() { return username; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getOutcome() { return outcome; }
    public int getAttemptNumber() { return attemptNumber; }
    public int getGenerationLimit() { return generationLimit; }
}
