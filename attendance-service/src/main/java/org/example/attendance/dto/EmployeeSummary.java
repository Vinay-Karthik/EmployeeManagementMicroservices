package org.example.attendance.dto;

import org.example.attendance.entity.EmploymentStatus;
import org.example.attendance.entity.Role;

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
    public boolean isActiveForWork() {
        return enabled && employmentStatus != EmploymentStatus.TERMINATED;
    }
}
