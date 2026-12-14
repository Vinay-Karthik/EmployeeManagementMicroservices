package org.example.employee.dto;

import org.example.employee.entity.EmploymentStatus;
import org.example.employee.entity.EmploymentType;

import java.time.LocalDate;

public record EmployeeDto(
        Long employee_Id,
        String employeeCode,
        String username,
        String name,
        String email,
        String phone,
        String jobTitle,
        LocalDate hireDate,
        LocalDate terminationDate,
        String role,
        EmploymentType employmentType,
        EmploymentStatus employmentStatus,
        boolean enabled,
        Long departmentId,
        String departmentName,
        String departmentCode
) {
}
