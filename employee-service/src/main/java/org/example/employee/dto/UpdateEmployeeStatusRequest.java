package org.example.employee.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.example.employee.entity.EmploymentStatus;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateEmployeeStatusRequest {

    @NotNull(message = "Employment status is required")
    private EmploymentStatus employmentStatus;

    private Boolean enabled;

    private LocalDate terminationDate;
}
