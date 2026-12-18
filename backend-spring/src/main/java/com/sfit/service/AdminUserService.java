package com.sfit.service;

import com.sfit.dto.admin.CreateUserRequest;
import com.sfit.dto.admin.GenerationUsageEventResponse;
import com.sfit.dto.admin.ManagedUserResponse;
import com.sfit.dto.admin.UpdateUserLimitsRequest;
import com.sfit.dto.admin.UpdateUserNameRequest;
import com.sfit.dto.admin.UpdateUserPasswordRequest;
import com.sfit.dto.admin.UpdateUserProfileRequest;
import com.sfit.dto.auth.GenerationQuotaResponse;
import com.sfit.exception.ResourceNotFoundException;
import com.sfit.model.AppAccount;
import com.sfit.repository.AccessRequestRepository;
import com.sfit.repository.AppAccountRepository;
import com.sfit.repository.GenerationUsageEventRepository;
import com.sfit.repository.OrderRepository;
import com.sfit.security.AuthenticatedUser;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserService {

    private final AppAccountRepository accountRepository;
    private final AccessRequestRepository accessRequestRepository;
    private final GenerationUsageEventRepository usageEventRepository;
    private final OrderRepository orderRepository;
    private final UserUploadStorage userUploadStorage;
    private final PasswordEncoder passwordEncoder;
    private final GenerationQuotaService quotaService;

    public AdminUserService(
            AppAccountRepository accountRepository,
            AccessRequestRepository accessRequestRepository,
            GenerationUsageEventRepository usageEventRepository,
            OrderRepository orderRepository,
            UserUploadStorage userUploadStorage,
            PasswordEncoder passwordEncoder,
            GenerationQuotaService quotaService) {
        this.accountRepository = accountRepository;
        this.accessRequestRepository = accessRequestRepository;
        this.usageEventRepository = usageEventRepository;
        this.orderRepository = orderRepository;
        this.userUploadStorage = userUploadStorage;
        this.passwordEncoder = passwordEncoder;
        this.quotaService = quotaService;
    }

    @Transactional(readOnly = true)
    public List<ManagedUserResponse> listUsers() {
        return accountRepository.findAll(Sort.by("username")).stream()
                .filter(account -> isManageableRole(account.getRole()))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public ManagedUserResponse createUser(CreateUserRequest request) {
        String username = normalizeUsername(request.getUsername());
        String email = normalizeEmail(request.getEmail());
        if ("shyam".equals(username)) {
            throw new IllegalArgumentException("That username is reserved.");
        }
        if (accountRepository.findByUsernameIgnoreCase(username).isPresent()) {
            throw new IllegalArgumentException("That username is already in use.");
        }
        ensureEmailAvailable(email, null);

        AppAccount account = new AppAccount(
                "sfit_user_" + UUID.randomUUID().toString().replace("-", ""),
                username,
                passwordEncoder.encode(request.getPassword()),
                request.getDisplayName().trim());
        account.setEmail(email);
        return toResponse(accountRepository.save(account));
    }

    @Transactional
    public ManagedUserResponse updateProfile(String id, UpdateUserProfileRequest request) {
        AppAccount account = findUserForUpdate(id);
        String username = normalizeUsername(request.getUsername());
        String email = normalizeEmail(request.getEmail());
        if ("shyam".equals(username)) {
            throw new IllegalArgumentException("That username is reserved.");
        }
        accountRepository.findByUsernameIgnoreCase(username)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new IllegalArgumentException("That username is already in use.");
                });
        ensureEmailAvailable(email, id);
        boolean loginChanged = !account.getUsername().equalsIgnoreCase(username)
                || !java.util.Objects.equals(account.getEmail(), email);
        account.setUsername(username);
        account.setEmail(email);
        account.setDisplayName(request.getDisplayName().trim());
        if (loginChanged) {
            account.setTokenVersion(account.getTokenVersion() + 1);
        }
        return toResponse(accountRepository.save(account));
    }

    @Transactional
    public ManagedUserResponse updateDisplayName(String id, UpdateUserNameRequest request) {
        AppAccount account = findUserForUpdate(id);
        account.setDisplayName(request.getDisplayName().trim());
        return toResponse(accountRepository.save(account));
    }

    @Transactional
    public void updatePassword(String id, UpdateUserPasswordRequest request) {
        AppAccount account = findUserForUpdate(id);
        account.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        account.setTokenVersion(account.getTokenVersion() + 1);
        accountRepository.save(account);
    }

    @Transactional
    public ManagedUserResponse updateLimits(String id, UpdateUserLimitsRequest request) {
        AppAccount account = findUserForUpdate(id);
        account.setGenerationLimit(request.getGenerationLimit());
        account.setCooldownMinutes(request.getCooldownMinutes());
        return toResponse(accountRepository.save(account));
    }

    @Transactional
    public ManagedUserResponse setEnabled(String id, boolean enabled) {
        AppAccount account = findUserForUpdate(id);
        if (account.isEnabled() != enabled) {
            account.setEnabled(enabled);
            account.setTokenVersion(account.getTokenVersion() + 1);
        }
        return toResponse(accountRepository.save(account));
    }

    @Transactional
    public ManagedUserResponse updateRole(String id, String role, AuthenticatedUser actor) {
        requirePrimaryAdmin(actor);
        AppAccount account = accountRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        if (account.isDeleted() || !isManageableRole(account.getRole())) {
            throw new ResourceNotFoundException("User account not found.");
        }

        String normalizedRole = role.trim().toUpperCase(Locale.ROOT);
        if (!"USER".equals(normalizedRole) && !"CO_ADMIN".equals(normalizedRole)) {
            throw new IllegalArgumentException("Role must be USER or CO_ADMIN.");
        }
        if (account.getRole().equalsIgnoreCase(normalizedRole)) {
            return toResponse(account);
        }

        account.setRole(normalizedRole);
        account.setTokenVersion(account.getTokenVersion() + 1);
        return toResponse(accountRepository.save(account));
    }

    @Transactional
    public ManagedUserResponse resetQuota(String id) {
        AppAccount account = findUserForUpdate(id);
        account.setGenerationCount(0);
        account.setCooldownUntil(null);
        return toResponse(accountRepository.save(account));
    }

    @Transactional
    public void deleteUser(String id) {
        AppAccount account = findUserForUpdate(id);
        accessRequestRepository.deleteByAccountIdOrUsernameIgnoreCaseOrEmailIgnoreCase(
                id,
                account.getUsername(),
                account.getEmail());
        orderRepository.deleteAll(orderRepository.findByUserIdOrderByTimestampDesc(id));
        usageEventRepository.deleteByAccountId(id);
        accountRepository.delete(account);
        accountRepository.flush();
        userUploadStorage.deleteUserFiles(id);
    }

    @Transactional(readOnly = true)
    public List<GenerationUsageEventResponse> getUsageHistory(String id) {
        findAnyUser(id);
        return usageEventRepository.findTop100ByAccountIdOrderByOccurredAtDesc(id).stream()
                .map(event -> new GenerationUsageEventResponse(
                        event.getId(),
                        event.getUsername(),
                        event.getOccurredAt(),
                        event.getOutcome(),
                        event.getAttemptNumber(),
                        event.getGenerationLimit()))
                .toList();
    }

    private AppAccount findUserForUpdate(String id) {
        AppAccount account = accountRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        if (account.isDeleted() || !"USER".equalsIgnoreCase(account.getRole())) {
            throw new ResourceNotFoundException("User account not found.");
        }
        return account;
    }

    private void requirePrimaryAdmin(AuthenticatedUser actor) {
        if (actor == null
                || !FixedAccountInitializer.ADMIN_ACCOUNT_ID.equals(actor.userId())
                || !"ADMIN".equalsIgnoreCase(actor.role())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Only the primary administrator can manage co-admin roles.");
        }
    }

    private boolean isManageableRole(String role) {
        return "USER".equalsIgnoreCase(role) || "CO_ADMIN".equalsIgnoreCase(role);
    }

    private AppAccount findAnyUser(String id) {
        AppAccount account = accountRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        if (!"USER".equalsIgnoreCase(account.getRole())) {
            throw new ResourceNotFoundException("User account not found.");
        }
        return account;
    }

    private void ensureEmailAvailable(String email, String currentId) {
        if (email == null) {
            return;
        }
        accountRepository.findByEmailIgnoreCase(email)
                .filter(existing -> !existing.getId().equals(currentId))
                .ifPresent(existing -> {
                    throw new IllegalArgumentException("That email is already in use.");
                });
    }

    private String normalizeUsername(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private ManagedUserResponse toResponse(AppAccount account) {
        boolean regularUser = "USER".equalsIgnoreCase(account.getRole());
        GenerationQuotaResponse quota = regularUser
                ? quotaService.getStatus(account.getId())
                : new GenerationQuotaResponse(0, 0, null, 0);
        return new ManagedUserResponse(
                account.getId(),
                account.getUsername(),
                account.getRole(),
                account.getDisplayName(),
                account.getEmail(),
                account.isEnabled(),
                account.isDeleted(),
                account.getGenerationLimit(),
                account.getCooldownMinutes(),
                regularUser ? Math.max(0, quota.limit() - quota.remaining()) : 0,
                quota.remaining(),
                quota.cooldownUntil(),
                quota.retryAfterSeconds());
    }
}
