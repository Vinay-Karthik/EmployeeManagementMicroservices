package org.example.employeemanagement.dto;

import jakarta.validation.constraints.*;
import lombok.*;
import org.example.employeemanagement.entity.EmploymentType;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateEmployeeRequest {

   @Size(max = 30, message = "Employee code must be at most 30 characters")
   private String employeeCode;

   @NotBlank(message = "Employee name is required")
   @Size(max = 100, message = "Employee name must be at most 100 characters")
   private String name;

   @NotBlank(message = "Email is required")
   @Email(message = "Email should be valid")
   @Size(max = 150, message = "Email must be at most 150 characters")
   private String email;

   @Size(max = 30, message = "Phone must be at most 30 characters")
   private String phone;

   @Size(max = 100, message = "Job title must be at most 100 characters")
   private String jobTitle;

   @NotNull(message = "Hire date is required")
   private LocalDate hireDate;

   private EmploymentType employmentType;

   @Positive(message = "Department ID must be positive")
   private Long departmentId;
}
