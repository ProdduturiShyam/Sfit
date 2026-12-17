package com.sfit.security;

import com.sfit.model.AppAccount;
import com.sfit.repository.AppAccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenService jwtTokenService;
    private final AppAccountRepository accountRepository;

    public JwtAuthenticationFilter(JwtTokenService jwtTokenService, AppAccountRepository accountRepository) {
        this.jwtTokenService = jwtTokenService;
        this.accountRepository = accountRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            Optional<AuthenticatedUser> userOpt = jwtTokenService.parseAndVerify(token);
            if (userOpt.isPresent()) {
                AuthenticatedUser user = userOpt.get();
                String normalizedRole = user.role().toUpperCase(Locale.ROOT);
                if (isManagedAccountId(user.userId()) && !isCurrentAccount(user, normalizedRole)) {
                    SecurityContextHolder.clearContext();
                    filterChain.doFilter(request, response);
                    return;
                }
                SimpleGrantedAuthority authority = new SimpleGrantedAuthority("ROLE_" + normalizedRole);
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(user, null, List.of(authority));
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } else {
                SecurityContextHolder.clearContext();
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isManagedAccountId(String userId) {
        return userId != null && (userId.startsWith("sfit_user") || "sfit_admin_user".equals(userId));
    }

    private boolean isCurrentAccount(AuthenticatedUser user, String role) {
        return accountRepository.findById(user.userId())
                .filter(AppAccount::isEnabled)
                .filter(account -> !account.isDeleted())
                .filter(account -> account.getTokenVersion() == user.tokenVersion())
                .filter(account -> account.getRole().equalsIgnoreCase(role))
                .isPresent();
    }
}
