package org.example.employee.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CredentialExistsResponse {
    private boolean exists;
}
