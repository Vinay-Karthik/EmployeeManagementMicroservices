package org.example.auth.service;

import lombok.RequiredArgsConstructor;
import org.example.auth.dto.SyncCredentialRequest;
import org.example.auth.entity.Role;
import org.example.auth.entity.UserCredential;
import org.example.auth.exception.DuplicateResourceException;
import org.example.auth.repository.AdminRepository;
import org.example.auth.repository.UserCredentialRepository;
import org.example.auth.security.TokenStatePublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Transactional
@RequiredArgsConstructor
public class CredentialSyncService {

    private final AdminRepository adminRepository;
    private final UserCredentialRepository userCredentialRepository;
    private final TokenStatePublisher tokenStatePublisher;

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

        UserCredential saved = userCredentialRepository.save(credential);
        tokenStatePublisher.publish(saved.getRole(), saved.getSubjectId(), saved.isEnabled(), saved.getTokenVersion());
    }

    public void deleteBySubjectId(Long subjectId) {
        userCredentialRepository.findBySubjectId(subjectId).ifPresent(cred -> {
            tokenStatePublisher.publish(cred.getRole(), cred.getSubjectId(), false, cred.getTokenVersion() + 1);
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
