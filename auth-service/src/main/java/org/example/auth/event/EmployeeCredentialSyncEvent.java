package org.example.auth.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class EmployeeCredentialSyncEvent {

    private Long subjectId;
    private String username;
    private String email;
    private String passwordHash;
    private Boolean enabled;
    private Integer tokenVersion;
    private Instant updatedAt;
}
