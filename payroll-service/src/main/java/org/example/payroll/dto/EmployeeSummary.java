package org.example.payroll.dto;

import org.example.payroll.entity.EmploymentStatus;
import org.example.payroll.entity.Role;

import java.time.LocalDate;

public record EmployeeSummary(
        Long id,
        String employeeCode,
        String username,
        String name,
        String email,
        boolean enabled,
        EmploymentStatus employmentStatus,
        LocalDate hireDate,
        LocalDate terminationDate,
        Long departmentId,
        String departmentName,
        String departmentCode,
        Role role
) {
}
