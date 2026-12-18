package com.sfit.service;

import com.sfit.dto.admin.AccessRequestResponse;
import com.sfit.dto.auth.AccessRequestCreateRequest;
import com.sfit.exception.ResourceNotFoundException;
import com.sfit.model.AccessRequest;
import com.sfit.model.AppAccount;
import com.sfit.repository.AccessRequestRepository;
import com.sfit.repository.AppAccountRepository;
import com.sfit.security.AuthenticatedUser;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccessRequestService {

    private static final String PENDING = "PENDING";
    private static final String ADMIN_USERNAME = "shyam";

    private final AccessRequestRepository requestRepository;
    private final AppAccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;

    public AccessRequestService(
            AccessRequestRepository requestRepository,
            AppAccountRepository accountRepository,
            PasswordEncoder passwordEncoder) {
        this.requestRepository = requestRepository;
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AccessRequestResponse createRequest(AccessRequestCreateRequest request) {
        String username = request.getUsername().trim().toLowerCase(Locale.ROOT);
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (ADMIN_USERNAME.equals(username)) {
            throw new IllegalArgumentException("That username is reserved.");
        }
        if (accountRepository.findByUsernameIgnoreCase(username).isPresent()
                || accountRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new IllegalArgumentException("That username or email is already in use.");
        }
        if (requestRepository.existsByUsernameIgnoreCaseAndStatus(username, PENDING)
                || requestRepository.existsByEmailIgnoreCaseAndStatus(email, PENDING)) {
            throw new IllegalArgumentException("An access request for that username or email is already pending.");
        }

        AccessRequest accessRequest = new AccessRequest(
                UUID.randomUUID().toString(),
                username,
                email,
                passwordEncoder.encode(request.getPassword()),
                Instant.now());
        return toResponse(requestRepository.save(accessRequest));
    }

    @Transactional(readOnly = true)
    public List<AccessRequestResponse> listPending(AuthenticatedUser admin) {
        requireShyam(admin);
        return requestRepository.findByStatusOrderBySubmittedAtAsc(PENDING).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AccessRequestResponse approve(String requestId, AuthenticatedUser admin) {
        requireShyam(admin);
        AccessRequest accessRequest = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Access request not found."));
        requirePending(accessRequest);
        if (accountRepository.findByUsernameIgnoreCase(accessRequest.getUsername()).isPresent()
                || accountRepository.findByEmailIgnoreCase(accessRequest.getEmail()).isPresent()) {
            throw new IllegalArgumentException("The username or email is already assigned to an account.");
        }

        AppAccount account = new AppAccount(
                "sfit_user_" + UUID.randomUUID().toString().replace("-", ""),
                accessRequest.getUsername(),
                accessRequest.getPasswordHash(),
                accessRequest.getUsername());
        account.setEmail(accessRequest.getEmail());
        accountRepository.save(account);

        accessRequest.setAccountId(account.getId());
        accessRequest.setStatus("APPROVED");
        accessRequest.setDecidedAt(Instant.now());
        accessRequest.setDecidedBy(ADMIN_USERNAME);
        return toResponse(requestRepository.save(accessRequest));
    }

    @Transactional
    public AccessRequestResponse reject(String requestId, AuthenticatedUser admin) {
        requireShyam(admin);
        AccessRequest accessRequest = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Access request not found."));
        requirePending(accessRequest);
        accessRequest.setStatus("REJECTED");
        accessRequest.setDecidedAt(Instant.now());
        accessRequest.setDecidedBy(ADMIN_USERNAME);
        return toResponse(requestRepository.save(accessRequest));
    }

    private void requireShyam(AuthenticatedUser admin) {
        if (admin == null
                || !FixedAccountInitializer.ADMIN_ACCOUNT_ID.equals(admin.userId())
                || !"ADMIN".equalsIgnoreCase(admin.role())) {
            throw new AccessDeniedException("Only Shyam can manage access requests.");
        }
    }

    private void requirePending(AccessRequest request) {
        if (!PENDING.equals(request.getStatus())) {
            throw new IllegalArgumentException("This access request has already been reviewed.");
        }
    }

    private AccessRequestResponse toResponse(AccessRequest request) {
        return new AccessRequestResponse(
                request.getId(),
                request.getUsername(),
                request.getEmail(),
                request.getStatus(),
                request.getSubmittedAt());
    }
}
