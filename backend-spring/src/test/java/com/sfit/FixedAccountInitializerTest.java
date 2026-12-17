package com.sfit;

import com.sfit.model.AppAccount;
import com.sfit.repository.AppAccountRepository;
import com.sfit.service.FixedAccountInitializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "sfit.users.admin.password=seeded-test-admin-password",
        "spring.datasource.url=jdbc:h2:mem:fixed_account_initializer_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;MODE=MySQL"
})
@Transactional
class FixedAccountInitializerTest {

    @Autowired
    private FixedAccountInitializer accountInitializer;

    @Autowired
    private AppAccountRepository accountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void provisionsOnlyShyamAsTheDefaultAccountWithBcryptPassword() {
        accountInitializer.initializeAccounts();

        AppAccount admin = accountRepository.findByUsernameIgnoreCase("shyam").orElseThrow();
        assertEquals("ADMIN", admin.getRole());
        assertTrue(passwordEncoder.matches("seeded-test-admin-password", admin.getPasswordHash()));
        for (int i = 1; i <= 5; i++) {
            assertTrue(accountRepository.findByUsernameIgnoreCase("user" + i).isEmpty());
        }
    }

    @Test
    void disablesLegacyPredefinedAccountsWithoutDeletingTheirData() {
        AppAccount legacyUser = new AppAccount(
                "sfit_user1", "user1", passwordEncoder.encode("legacy-password"), "User 1");
        accountRepository.save(legacyUser);

        accountInitializer.initializeAccounts();

        AppAccount disabledUser = accountRepository.findByUsernameIgnoreCase("user1").orElseThrow();
        assertFalse(disabledUser.isEnabled());
        assertEquals(1, disabledUser.getTokenVersion());
        assertTrue(passwordEncoder.matches("legacy-password", disabledUser.getPasswordHash()));
    }

    @Test
    void preservesAdminManagedPasswordChangesOnRestart() {
        AppAccount admin = accountRepository.findByUsernameIgnoreCase("shyam").orElseThrow();
        admin.setPasswordHash(passwordEncoder.encode("admin-reset-password"));
        admin.setTokenVersion(admin.getTokenVersion() + 1);
        accountRepository.save(admin);

        accountInitializer.initializeAccounts();

        AppAccount updatedAdmin = accountRepository.findByUsernameIgnoreCase("shyam").orElseThrow();
        assertTrue(passwordEncoder.matches("admin-reset-password", updatedAdmin.getPasswordHash()));
    }

    @Test
    void refusesProductionStartupWithoutAdminPassword() {
        FixedAccountInitializer productionInitializer = new FixedAccountInitializer(
                null,
                null,
                "",
                true);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class, productionInitializer::initializeAccounts);
        assertTrue(exception.getMessage().contains("SFIT_DASHBOARD_ADMIN_PASSWORD"));
    }
}
