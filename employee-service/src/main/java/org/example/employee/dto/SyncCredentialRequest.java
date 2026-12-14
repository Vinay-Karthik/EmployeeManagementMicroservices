package org.example.employee.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SyncCredentialRequest {
    private Long subjectId;
    private String username;
    private String email;
    private String rawPassword;
    private Boolean enabled;
}
