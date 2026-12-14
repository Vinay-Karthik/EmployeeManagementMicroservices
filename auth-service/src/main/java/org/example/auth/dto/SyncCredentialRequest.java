package org.example.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SyncCredentialRequest(
        @NotNull(message = "subjectId is required")
        Long subjectId,

        @NotBlank(message = "username is required")
        String username,

        @NotBlank(message = "email is required")
        @Email(message = "email must be valid")
        String email,

        String rawPassword,

        Boolean enabled
) {
}
