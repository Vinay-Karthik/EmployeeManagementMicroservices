package org.example.employee.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeCredentialSyncEvent {

    private Long subjectId;
    private String username;
    private String email;
    private String rawPassword;
    private Boolean enabled;
    private Instant updatedAt;
}
