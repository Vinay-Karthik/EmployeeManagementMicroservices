package org.example.leave.dto;

import org.example.leave.entity.Role;

public record AdminSummary(
        Long id,
        String username,
        String name,
        String email,
        Role role
) {
}
