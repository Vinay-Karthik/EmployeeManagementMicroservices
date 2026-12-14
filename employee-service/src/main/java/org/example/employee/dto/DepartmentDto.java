package org.example.employee.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DepartmentDto(
        Long department_id,

        @NotBlank(message = "Department name is required")
        @Size(max = 100, message = "Department name must be at most 100 characters")
        String name,

        @NotBlank(message = "Department code is required")
        @Size(max = 10, message = "Department code must be at most 10 characters")
        String code,

        @Size(max = 255, message = "Description must be at most 255 characters")
        String description,

        @Size(max = 30, message = "Cost center must be at most 30 characters")
        String costCenter,

        Boolean active,

        Long employeeCount
) {
}
