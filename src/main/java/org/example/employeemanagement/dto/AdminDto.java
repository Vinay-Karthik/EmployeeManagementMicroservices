package org.example.employeemanagement.dto;

import lombok.*;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminDto {

    private Long id;
    private String username;
    private String name;
    private String email;
    private String role;
    private boolean enabled;
    private Instant createdAt;
}
