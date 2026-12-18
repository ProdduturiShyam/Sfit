package com.sfit;

import com.sfit.model.AppAccount;
import com.sfit.model.AccessRequest;
import com.sfit.model.GenerationUsageEvent;
import com.sfit.model.Order;
import com.sfit.model.OrderItem;
import com.sfit.repository.AppAccountRepository;
import com.sfit.repository.AccessRequestRepository;
import com.sfit.repository.GenerationUsageEventRepository;
import com.sfit.repository.OrderRepository;
import com.sfit.service.AdminUserService;
import com.sfit.service.GenerationQuotaService;
import com.sfit.service.UserUploadStorage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

@DataJpaTest
class AdminUserDeletionTest {

    @Autowired
    private AppAccountRepository accountRepository;

    @Autowired
    private AccessRequestRepository accessRequestRepository;

    @Autowired
    private GenerationUsageEventRepository usageEventRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @TempDir
    Path uploadRoot;

    @Test
    void deletingUserRemovesAccountOrdersUsageHistoryAndOnlyTheirUploads() throws Exception {
        String userId = "sfit_user_deletion_test";
        String orderId = "SF-IND-DELETE-1";
        AppAccount account = new AppAccount(userId, "delete-me", "password-hash", "Delete Me");
        account.setEmail("delete-me@example.com");
        accountRepository.saveAndFlush(account);
        AccessRequest userAccessRequest = new AccessRequest(
                "access-request-delete-test",
                account.getUsername(),
                account.getEmail(),
                "password-hash",
                Instant.now());
        userAccessRequest.setAccountId(userId);
        accessRequestRepository.saveAndFlush(userAccessRequest);
        accessRequestRepository.saveAndFlush(new AccessRequest(
                "access-request-keep-test",
                "keep-me",
                "keep-me@example.com",
                "password-hash",
                Instant.now()));
        usageEventRepository.saveAndFlush(new GenerationUsageEvent(
                "usage-event-delete-test",
                userId,
                account.getUsername(),
                Instant.now(),
                "ACCEPTED",
                1,
                3));
        orderRepository.saveAndFlush(Order.builder()
                .orderId(orderId)
                .userId(userId)
                .status("CONFIRMED")
                .timestamp(Instant.now().toString())
                .grandTotal(100.0)
                .items(List.of(OrderItem.builder()
                        .name("Test shirt")
                        .price(100.0)
                        .quantity(1)
                        .build()))
                .build());

        UserUploadStorage uploadStorage = new UserUploadStorage(uploadRoot.toString());
        Path userDirectory = uploadRoot.resolve(Base64.getUrlEncoder().withoutPadding()
                .encodeToString(userId.getBytes(StandardCharsets.UTF_8)));
        Files.createDirectories(userDirectory);
        Path userPhoto = Files.writeString(userDirectory.resolve("front.jpg"), "user photo");
        Path otherUserDirectory = uploadRoot.resolve(Base64.getUrlEncoder().withoutPadding()
                .encodeToString("sfit_user_keep_test".getBytes(StandardCharsets.UTF_8)));
        Files.createDirectories(otherUserDirectory);
        Path otherUserPhoto = Files.writeString(otherUserDirectory.resolve("front.jpg"), "other user's photo");

        AdminUserService service = new AdminUserService(
                accountRepository,
                accessRequestRepository,
                usageEventRepository,
                orderRepository,
                uploadStorage,
                mock(PasswordEncoder.class),
                mock(GenerationQuotaService.class));

        service.deleteUser(userId);

        assertFalse(accountRepository.existsById(userId));
        assertFalse(accessRequestRepository.existsById("access-request-delete-test"));
        assertTrue(accessRequestRepository.existsById("access-request-keep-test"));
        assertTrue(usageEventRepository.findTop100ByAccountIdOrderByOccurredAtDesc(userId).isEmpty());
        assertTrue(orderRepository.findByUserIdOrderByTimestampDesc(userId).isEmpty());
        assertEquals(0, jdbcTemplate.queryForObject(
                "select count(*) from order_items where order_id = ?", Integer.class, orderId));
        assertFalse(Files.exists(userPhoto));
        assertFalse(Files.exists(userDirectory));
        assertTrue(Files.exists(otherUserPhoto));
    }
}
