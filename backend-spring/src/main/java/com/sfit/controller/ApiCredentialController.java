package com.sfit.controller;

import com.sfit.service.ApiCredentialService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/api-keys")
@PreAuthorize("hasAnyRole('ADMIN', 'CO_ADMIN')")
public class ApiCredentialController {
    private final ApiCredentialService credentialService;

    public ApiCredentialController(ApiCredentialService credentialService) {
        this.credentialService = credentialService;
    }

    @GetMapping
    public Map<String, Object> status() {
        return credentialService.status();
    }

    @PutMapping
    public ResponseEntity<?> update(@RequestBody CredentialUpdate request) {
        if (!credentialService.isEncryptionConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "error", "Set SFIT_API_KEY_ENCRYPTION_SECRET to at least 32 characters on the backend."));
        }
        return ResponseEntity.ok(credentialService.update(request.huggingFaceToken()));
    }

    @PostMapping("/tokens")
    public ResponseEntity<?> addToken(@RequestBody TokenUpdate request) {
        if (!credentialService.isEncryptionConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "error", "Set SFIT_API_KEY_ENCRYPTION_SECRET to at least 32 characters on the backend."));
        }
        return ResponseEntity.ok(credentialService.addToken(request.huggingFaceToken(), request.name()));
    }

    @PutMapping("/tokens/{index}")
    public ResponseEntity<?> editToken(@PathVariable int index, @RequestBody TokenUpdate request) {
        if (!credentialService.isEncryptionConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "error", "Set SFIT_API_KEY_ENCRYPTION_SECRET to at least 32 characters on the backend."));
        }
        return ResponseEntity.ok(credentialService.editToken(
                index,
                request.name(),
                request.huggingFaceToken()));
    }

    @DeleteMapping("/tokens/{index}")
    public ResponseEntity<?> removeToken(@PathVariable int index) {
        if (!credentialService.isEncryptionConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "error", "Set SFIT_API_KEY_ENCRYPTION_SECRET to at least 32 characters on the backend."));
        }
        return ResponseEntity.ok(credentialService.removeToken(index));
    }

    public record CredentialUpdate(String huggingFaceToken) {}
    public record TokenUpdate(String huggingFaceToken, String name) {}
}
