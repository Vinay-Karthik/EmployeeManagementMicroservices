package org.example.auth.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.auth.dto.CredentialExistsResponse;
import org.example.auth.dto.SyncCredentialRequest;
import org.example.auth.service.CredentialSyncService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/credentials")
@RequiredArgsConstructor
public class InternalCredentialController {

    private final CredentialSyncService credentialSyncService;

    @PutMapping
    public ResponseEntity<Void> upsert(@Valid @RequestBody SyncCredentialRequest request) {
        credentialSyncService.upsert(request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{subjectId}")
    public ResponseEntity<Void> delete(@PathVariable Long subjectId) {
        credentialSyncService.deleteBySubjectId(subjectId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/exists/username")
    public ResponseEntity<CredentialExistsResponse> existsByUsername(@RequestParam String username) {
        return ResponseEntity.ok(new CredentialExistsResponse(credentialSyncService.existsByUsername(username)));
    }

    @GetMapping("/exists/email")
    public ResponseEntity<CredentialExistsResponse> existsByEmail(@RequestParam String email) {
        return ResponseEntity.ok(new CredentialExistsResponse(credentialSyncService.existsByEmail(email)));
    }
}
