package org.example.auth.dto;

import org.example.auth.entity.Role;

public record AdminSummary(
        Long id,
        String username,
        String name,
        String email,
        Role role
) {
}
