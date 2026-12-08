package org.example.employeemanagement.gateway;

import org.example.employeemanagement.entity.Role;

public record AdminSummary(
        Long id,
        String username,
        String name,
        String email,
        Role role
) {
}
