package com.sfit.controller;

import com.sfit.dto.admin.CreateUserRequest;
import com.sfit.dto.admin.GenerationUsageEventResponse;
import com.sfit.dto.admin.ManagedUserResponse;
import com.sfit.dto.admin.UpdateUserLimitsRequest;
import com.sfit.dto.admin.UpdateUserNameRequest;
import com.sfit.dto.admin.UpdateUserPasswordRequest;
import com.sfit.dto.admin.UpdateUserProfileRequest;
import com.sfit.security.AuthenticatedUser;
import com.sfit.service.AdminUserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public ResponseEntity<List<ManagedUserResponse>> listUsers() {
        return ResponseEntity.ok(adminUserService.listUsers());
    }

    @PostMapping
    public ResponseEntity<ManagedUserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminUserService.createUser(request));
    }

    @PatchMapping("/{id}/name")
    public ResponseEntity<ManagedUserResponse> updateDisplayName(
            @PathVariable String id,
            @Valid @RequestBody UpdateUserNameRequest request) {
        return ResponseEntity.ok(adminUserService.updateDisplayName(id, request));
    }

    @PatchMapping("/{id}/profile")
    public ResponseEntity<ManagedUserResponse> updateProfile(
            @PathVariable String id,
            @Valid @RequestBody UpdateUserProfileRequest request) {
        return ResponseEntity.ok(adminUserService.updateProfile(id, request));
    }

    @PutMapping("/{id}/password")
    public ResponseEntity<Map<String, Boolean>> updatePassword(
            @PathVariable String id,
            @Valid @RequestBody UpdateUserPasswordRequest request) {
        adminUserService.updatePassword(id, request);
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PutMapping("/{id}/limits")
    public ResponseEntity<ManagedUserResponse> updateLimits(
            @PathVariable String id,
            @Valid @RequestBody UpdateUserLimitsRequest request) {
        return ResponseEntity.ok(adminUserService.updateLimits(id, request));
    }

    @PatchMapping("/{id}/enabled")
    public ResponseEntity<ManagedUserResponse> setEnabled(
            @PathVariable String id,
            @Valid @RequestBody EnabledUpdateRequest request) {
        return ResponseEntity.ok(adminUserService.setEnabled(id, request.enabled()));
    }

    @PatchMapping("/{id}/role")
    public ResponseEntity<ManagedUserResponse> updateRole(
            @PathVariable String id,
            @Valid @RequestBody RoleUpdateRequest request,
            @AuthenticationPrincipal AuthenticatedUser admin) {
        return ResponseEntity.ok(adminUserService.updateRole(id, request.role(), admin));
    }

    @GetMapping("/{id}/usage-history")
    public ResponseEntity<List<GenerationUsageEventResponse>> usageHistory(@PathVariable String id) {
        return ResponseEntity.ok(adminUserService.getUsageHistory(id));
    }

    @PostMapping("/{id}/quota/reset")
    public ResponseEntity<ManagedUserResponse> resetQuota(@PathVariable String id) {
        return ResponseEntity.ok(adminUserService.resetQuota(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable String id) {
        adminUserService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }

    public record EnabledUpdateRequest(@NotNull Boolean enabled) {}
    public record RoleUpdateRequest(@NotBlank String role) {}
}
