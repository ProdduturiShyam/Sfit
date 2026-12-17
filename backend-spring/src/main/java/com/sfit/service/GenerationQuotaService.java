package com.sfit.service;

import com.sfit.dto.auth.GenerationQuotaResponse;
import com.sfit.exception.ResourceNotFoundException;
import com.sfit.model.AppAccount;
import com.sfit.model.GenerationUsageEvent;
import com.sfit.repository.AppAccountRepository;
import com.sfit.repository.GenerationUsageEventRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GenerationQuotaService {

    public static final int GENERATION_LIMIT = 3;
    public static final int COOLDOWN_MINUTES = 5;

    private final AppAccountRepository accountRepository;
    private final GenerationUsageEventRepository usageEventRepository;

    public GenerationQuotaService(
            AppAccountRepository accountRepository,
            GenerationUsageEventRepository usageEventRepository) {
        this.accountRepository = accountRepository;
        this.usageEventRepository = usageEventRepository;
    }

    @Transactional
    public GenerationQuotaResponse consumeAttempt(String accountId) {
        AppAccount account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated account not found."));
        if (!account.isEnabled() || account.isDeleted() || !"USER".equalsIgnoreCase(account.getRole())) {
            throw new ResourceNotFoundException("Authenticated account not found.");
        }
        Instant now = Instant.now();
        int limit = account.getGenerationLimit();

        if (account.getCooldownUntil() != null) {
            if (now.isBefore(account.getCooldownUntil())) {
                recordAttempt(account, now, "COOLDOWN_BLOCKED", account.getGenerationCount(), limit);
                return toResponse(account, now);
            }
            account.setGenerationCount(0);
            account.setCooldownUntil(null);
        }

        if (account.getGenerationCount() >= limit) {
            Instant cooldownUntil = now.plus(Duration.ofMinutes(account.getCooldownMinutes()));
            account.setCooldownUntil(cooldownUntil);
            accountRepository.save(account);
            recordAttempt(account, now, "COOLDOWN_BLOCKED", account.getGenerationCount(), limit);
            return toResponse(account, now);
        }

        int updatedCount = account.getGenerationCount() + 1;
        account.setGenerationCount(updatedCount);
        if (updatedCount == limit) {
            account.setCooldownUntil(now.plus(Duration.ofMinutes(account.getCooldownMinutes())));
        }
        accountRepository.save(account);
        recordAttempt(account, now, "ACCEPTED", updatedCount, limit);
        return toResponse(account, now);
    }

    @Transactional(readOnly = true)
    public GenerationQuotaResponse getStatus(String accountId) {
        AppAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated account not found."));
        if (!"USER".equalsIgnoreCase(account.getRole())) {
            throw new ResourceNotFoundException("Authenticated account not found.");
        }
        Instant now = Instant.now();
        if (account.getCooldownUntil() != null && now.isBefore(account.getCooldownUntil())) {
            return toResponse(account, now);
        }
        if (account.getCooldownUntil() != null || account.getGenerationCount() >= account.getGenerationLimit()) {
            return new GenerationQuotaResponse(account.getGenerationLimit(), account.getGenerationLimit(), null, 0);
        }
        return toResponse(account, now);
    }

    private GenerationQuotaResponse toResponse(AppAccount account, Instant now) {
        Instant cooldownUntil = account.getCooldownUntil();
        if (cooldownUntil != null && now.isBefore(cooldownUntil)) {
            return new GenerationQuotaResponse(
                    account.getGenerationLimit(),
                    0,
                    cooldownUntil,
                    secondsUntil(cooldownUntil, now));
        }
        return new GenerationQuotaResponse(
                account.getGenerationLimit(),
                Math.max(0, account.getGenerationLimit() - account.getGenerationCount()),
                null,
                0);
    }

    private void recordAttempt(
            AppAccount account,
            Instant occurredAt,
            String outcome,
            int attemptNumber,
            int limit) {
        usageEventRepository.save(new GenerationUsageEvent(
                UUID.randomUUID().toString(),
                account.getId(),
                account.getUsername(),
                occurredAt,
                outcome,
                attemptNumber,
                limit));
    }

    private long secondsUntil(Instant target, Instant now) {
        return Math.max(1, (Duration.between(now, target).toMillis() + 999) / 1000);
    }
}
