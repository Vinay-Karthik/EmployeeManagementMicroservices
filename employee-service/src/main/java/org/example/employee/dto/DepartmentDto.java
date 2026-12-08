package org.example.employee.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DepartmentDto {

    private Long department_id;

    @NotBlank(message = "Department name is required")
    @Size(max = 100, message = "Department name must be at most 100 characters")
    private String name;

    @NotBlank(message = "Department code is required")
    @Size(max = 10, message = "Department code must be at most 10 characters")
    private String code;

    @Size(max = 255, message = "Description must be at most 255 characters")
    private String description;

    @Size(max = 30, message = "Cost center must be at most 30 characters")
    private String costCenter;

    private Boolean active;

    private Long employeeCount;
}
