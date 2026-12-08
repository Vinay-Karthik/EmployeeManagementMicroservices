package org.example.employeemanagement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssignDepartmentRequest {

   @NotNull(message = "Employee ID is required")
   @Positive(message = "Employee ID must be positive")
   private Long employeeId;

   @NotNull(message = "Department ID is required")
   @Positive(message = "Department ID must be positive")
   private Long departmentId;
}
