package org.example.employee.dto;

public record SyncCredentialRequest(
        Long subjectId,
        String username,
        String email,
        String rawPassword,
        Boolean enabled
) {
}
