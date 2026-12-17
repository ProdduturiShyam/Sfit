package com.sfit.service;

import com.sfit.model.AppAccount;
import com.sfit.repository.AppAccountRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class FixedAccountInitializer {

    public static final String ADMIN_ACCOUNT_ID = "sfit_admin_user";
    private static final Logger log = LoggerFactory.getLogger(FixedAccountInitializer.class);
    private static final List<String> LEGACY_DEFAULT_ACCOUNTS = List.of(
            "sfit_user1", "sfit_user2", "sfit_user3", "sfit_user4", "sfit_user5");

    private final AppAccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;
    private final boolean requireAdminAccount;

    public FixedAccountInitializer(
            AppAccountRepository accountRepository,
            PasswordEncoder passwordEncoder,
            @Value("${sfit.users.admin.password:}") String adminPassword,
            @Value("${sfit.auth.require-initial-accounts:false}") boolean requireAdminAccount) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminPassword = adminPassword;
        this.requireAdminAccount = requireAdminAccount;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initializeAccounts() {
        if (adminPassword == null || adminPassword.isBlank()) {
            if (requireAdminAccount) {
                throw new IllegalStateException(
                        "Set SFIT_DASHBOARD_ADMIN_PASSWORD to provision the Shyam administrator account.");
            }
            log.warn("SFIT_DASHBOARD_ADMIN_PASSWORD is not configured; SFit account login is unavailable.");
            return;
        }

        disableLegacyDefaults();
        AppAccount admin = accountRepository.findByUsernameIgnoreCase("shyam").orElse(null);
        if (admin == null) {
            admin = new AppAccount(
                    ADMIN_ACCOUNT_ID,
                    "shyam",
                    passwordEncoder.encode(adminPassword),
                    "Shyam",
                    "ADMIN");
        } else if (admin.getTokenVersion() == 0
                && !passwordEncoder.matches(adminPassword, admin.getPasswordHash())) {
            admin.setPasswordHash(passwordEncoder.encode(adminPassword));
            admin.setTokenVersion(1);
        }
        admin.setRole("ADMIN");
        admin.setEnabled(true);
        admin.setDeleted(false);
        accountRepository.save(admin);
    }

    private void disableLegacyDefaults() {
        for (int i = 1; i <= LEGACY_DEFAULT_ACCOUNTS.size(); i++) {
            String username = "user" + i;
            AppAccount account = accountRepository.findByUsernameIgnoreCase(username).orElse(null);
            if (account == null || !LEGACY_DEFAULT_ACCOUNTS.get(i - 1).equals(account.getId())) {
                continue;
            }
            if (!account.isDeleted()) {
                account.setEnabled(false);
                account.setDeleted(true);
                account.setTokenVersion(account.getTokenVersion() + 1);
                accountRepository.save(account);
            }
        }
    }
}
