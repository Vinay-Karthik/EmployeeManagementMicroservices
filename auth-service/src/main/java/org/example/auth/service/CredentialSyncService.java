package org.example.auth.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.auth.dto.SyncCredentialRequest;
import org.example.auth.entity.Role;
import org.example.auth.entity.UserCredential;
import org.example.auth.event.EmployeeCredentialSyncEvent;
import org.example.auth.exception.DuplicateResourceException;
import org.example.auth.repository.AdminRepository;
import org.example.auth.repository.UserCredentialRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class CredentialSyncService {

    private final AdminRepository adminRepository;
    private final UserCredentialRepository userCredentialRepository;

    public void upsert(SyncCredentialRequest request) {
        String username = request.getUsername().trim();
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);

        if (adminRepository.existsByUsername(username)) {
            throw new DuplicateResourceException("Username is already taken: " + username);
        }
        if (adminRepository.existsByEmailIgnoreCase(email)
                || userCredentialRepository.existsByEmailIgnoreCaseAndSubjectIdNot(email, request.getSubjectId())) {
            throw new DuplicateResourceException("Email is already registered: " + email);
        }

        UserCredential credential = userCredentialRepository.findBySubjectId(request.getSubjectId())
                .orElseGet(() -> UserCredential.builder()
                        .subjectId(request.getSubjectId())
                        .role(Role.ROLE_EMPLOYEE)
                        .build());

        credential.setUsername(username);
        credential.setEmail(email);
        if (request.getPasswordHash() != null && !request.getPasswordHash().isBlank()) {
            credential.setPassword(request.getPasswordHash());
        }
        if (request.getEnabled() != null) {
            credential.setEnabled(request.getEnabled());
        }
        if (request.getTokenVersion() != null) {
            credential.setTokenVersion(request.getTokenVersion());
        }

        userCredentialRepository.save(credential);
    }

    public void upsertFromEvent(EmployeeCredentialSyncEvent event) {
        Optional<UserCredential> existingOpt = userCredentialRepository.findBySubjectId(event.getSubjectId());
        if (existingOpt.isPresent()
                && event.getTokenVersion() != null
                && event.getTokenVersion() < existingOpt.get().getTokenVersion()) {
            log.info("Ignoring stale credential sync event for subjectId {} (event tokenVersion={}, current={})",
                    event.getSubjectId(), event.getTokenVersion(), existingOpt.get().getTokenVersion());
            return;
        }
        if (existingOpt.isEmpty() && (event.getPasswordHash() == null || event.getPasswordHash().isBlank())) {
            log.warn("Ignoring credential sync event for unknown/deleted subjectId {} without passwordHash",
                    event.getSubjectId());
            return;
        }
        upsert(SyncCredentialRequest.builder()
                .subjectId(event.getSubjectId())
                .username(event.getUsername())
                .email(event.getEmail())
                .passwordHash(event.getPasswordHash())
                .enabled(event.getEnabled())
                .tokenVersion(event.getTokenVersion())
                .build());
    }

    public void deleteBySubjectId(Long subjectId) {
        userCredentialRepository.findBySubjectId(subjectId)
                .ifPresent(cred -> userCredentialRepository.deleteBySubjectId(subjectId));
    }

    @Transactional(readOnly = true)
    public boolean existsByUsername(String username) {
        String trimmed = username.trim();
        return adminRepository.existsByUsername(trimmed) || userCredentialRepository.existsByUsername(trimmed);
    }

    @Transactional(readOnly = true)
    public boolean existsByEmail(String email) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        return adminRepository.existsByEmailIgnoreCase(normalized)
                || userCredentialRepository.existsByEmailIgnoreCase(normalized);
    }
}
