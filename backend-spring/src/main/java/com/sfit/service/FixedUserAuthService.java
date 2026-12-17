package com.sfit.service;

import com.sfit.dto.auth.AuthResponse;
import com.sfit.dto.auth.GenerationQuotaResponse;
import com.sfit.dto.auth.LoginRequest;
import com.sfit.dto.auth.UserDto;
import com.sfit.exception.InvalidLoginException;
import com.sfit.exception.ResourceNotFoundException;
import com.sfit.model.AppAccount;
import com.sfit.repository.AppAccountRepository;
import com.sfit.security.AuthenticatedUser;
import com.sfit.security.JwtTokenService;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class FixedUserAuthService {

    private final AppAccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final GenerationQuotaService quotaService;
    private final String dummyPasswordHash;

    public FixedUserAuthService(
            AppAccountRepository accountRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            GenerationQuotaService quotaService) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.quotaService = quotaService;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public AuthResponse login(LoginRequest request) {
        String login = request.getUsername().trim().toLowerCase(Locale.ROOT);
        AppAccount account = accountRepository.findByUsernameIgnoreCase(login)
                .or(() -> accountRepository.findByEmailIgnoreCase(login))
                .orElse(null);
        String passwordHash = account != null ? account.getPasswordHash() : dummyPasswordHash;
        boolean passwordMatches = passwordEncoder.matches(request.getPassword(), passwordHash);
        if (account == null || !account.isEnabled() || account.isDeleted() || !passwordMatches) {
            throw new InvalidLoginException();
        }

        String token = jwtTokenService.generateToken(
                account.getId(), account.getUsername(), account.getRole(), account.getTokenVersion());
        return AuthResponse.builder()
                .success(true)
                .message("Login successful.")
                .token(token)
                .user(toDto(account))
                .quota("USER".equals(account.getRole()) ? quotaService.getStatus(account.getId()) : null)
                .build();
    }

    public boolean isAdminAccountConfigured() {
        return accountRepository.findByUsernameIgnoreCase("shyam")
                .filter(AppAccount::isEnabled)
                .filter(account -> !account.isDeleted())
                .filter(account -> "ADMIN".equalsIgnoreCase(account.getRole()))
                .isPresent();
    }

    public UserDto getCurrentUser(AuthenticatedUser authenticatedUser) {
        AppAccount account = accountRepository.findById(authenticatedUser.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated account not found."));
        if (!account.isEnabled()
                || account.isDeleted()
                || account.getTokenVersion() != authenticatedUser.tokenVersion()) {
            throw new ResourceNotFoundException("Authenticated account not found.");
        }
        return toDto(account);
    }

    private UserDto toDto(AppAccount account) {
        return UserDto.builder()
                .id(account.getId())
                .username(account.getUsername())
                .name(account.getDisplayName())
                .role(account.getRole())
                .build();
    }
}
