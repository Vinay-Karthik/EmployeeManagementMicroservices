package org.example.auth.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.auth.dto.CredentialSyncResponse;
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
    private final KeycloakClientService keycloakClientService;

    public CredentialSyncResponse upsert(SyncCredentialRequest request) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);

        if (adminRepository.existsByUsername(username)
                || userCredentialRepository.existsByUsernameIgnoreCaseAndSubjectIdNot(username, request.subjectId())) {
            throw new DuplicateResourceException("Username is already taken: " + username);
        }
        if (adminRepository.existsByEmailIgnoreCase(email)
                || userCredentialRepository.existsByEmailIgnoreCaseAndSubjectIdNot(email, request.subjectId())) {
            throw new DuplicateResourceException("Email is already registered: " + email);
        }

        UserCredential credential = userCredentialRepository.findBySubjectId(request.subjectId())
                .orElseGet(() -> UserCredential.builder()
                        .subjectId(request.subjectId())
                        .role(Role.ROLE_EMPLOYEE)
                        .build());

        credential.setUsername(username);
        credential.setEmail(email);
        if (request.enabled() != null) {
            credential.setEnabled(request.enabled());
        }

        if (keycloakClientService.isEnabled()) {
            String keycloakId = keycloakClientService.ensureUser(
                    credential.getSubjectId(),
                    credential.getUsername(),
                    credential.getEmail(),
                    request.rawPassword(),
                    credential.isEnabled(),
                    credential.getRole());
            credential.setKeycloakId(keycloakId);
        }

        UserCredential saved = userCredentialRepository.save(credential);
        return new CredentialSyncResponse(saved.getSubjectId(), saved.getKeycloakId());
    }

    public void upsertFromEvent(EmployeeCredentialSyncEvent event) {
        Optional<UserCredential> existingOpt = userCredentialRepository.findBySubjectId(event.getSubjectId());
        if (existingOpt.isEmpty()
                && (event.getRawPassword() == null || event.getRawPassword().isBlank())) {
            log.warn("Ignoring credential sync event for unknown/deleted subjectId {} without password",
                    event.getSubjectId());
            return;
        }
        upsert(new SyncCredentialRequest(
                event.getSubjectId(),
                event.getUsername(),
                event.getEmail(),
                event.getRawPassword(),
                event.getEnabled()));
    }

    public void deleteBySubjectId(Long subjectId) {
        userCredentialRepository.findBySubjectId(subjectId)
                .ifPresent(cred -> {
                    if (keycloakClientService.isEnabled()) {
                        keycloakClientService.deleteUser(cred.getKeycloakId(), cred.getUsername());
                    }
                    userCredentialRepository.deleteBySubjectId(subjectId);
                });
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
