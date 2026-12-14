package org.example.employee.dto;

import jakarta.validation.constraints.*;
import org.example.employee.entity.EmploymentType;

import java.time.LocalDate;

public record CreateEmployeeRequest(
        @Size(max = 30, message = "Employee code must be at most 30 characters")
        String employeeCode,

        @NotBlank(message = "Username is required")
        @Size(min = 3, max = 50, message = "Username must be between 3 and 50 characters")
        @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "Username may only contain letters, numbers, dots, underscores, and hyphens (no spaces)")
        String username,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        String password,

        @NotBlank(message = "Employee name is required")
        @Size(max = 100, message = "Employee name must be at most 100 characters")
        String name,

        @NotBlank(message = "Email is required")
        @Email(message = "Email should be valid")
        @Size(max = 150, message = "Email must be at most 150 characters")
        String email,

        @Size(max = 30, message = "Phone must be at most 30 characters")
        String phone,

        @Size(max = 100, message = "Job title must be at most 100 characters")
        String jobTitle,

        @NotNull(message = "Hire date is required")
        LocalDate hireDate,

        EmploymentType employmentType,

        @Positive(message = "Department ID must be positive")
        Long departmentId
) {
}
