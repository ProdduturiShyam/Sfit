package com.sfit.controller;

import com.sfit.dto.admin.AccessRequestResponse;
import com.sfit.dto.auth.AccessRequestCreateRequest;
import com.sfit.security.AuthenticatedUser;
import com.sfit.service.AccessRequestService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccessRequestController {

    private final AccessRequestService accessRequestService;

    public AccessRequestController(AccessRequestService accessRequestService) {
        this.accessRequestService = accessRequestService;
    }

    @PostMapping("/api/auth/access-requests")
    public ResponseEntity<AccessRequestResponse> createRequest(
            @Valid @RequestBody AccessRequestCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(accessRequestService.createRequest(request));
    }

    @GetMapping("/api/admin/access-requests")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AccessRequestResponse>> listPending(
            @AuthenticationPrincipal AuthenticatedUser admin) {
        return ResponseEntity.ok(accessRequestService.listPending(admin));
    }

    @PostMapping("/api/admin/access-requests/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AccessRequestResponse> approve(
            @PathVariable String id,
            @AuthenticationPrincipal AuthenticatedUser admin) {
        return ResponseEntity.ok(accessRequestService.approve(id, admin));
    }

    @PostMapping("/api/admin/access-requests/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AccessRequestResponse> reject(
            @PathVariable String id,
            @AuthenticationPrincipal AuthenticatedUser admin) {
        return ResponseEntity.ok(accessRequestService.reject(id, admin));
    }
}
