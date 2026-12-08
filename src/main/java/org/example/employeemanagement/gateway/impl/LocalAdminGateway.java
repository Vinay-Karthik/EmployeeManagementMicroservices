package org.example.employeemanagement.gateway.impl;

import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.entity.Admin;
import org.example.employeemanagement.gateway.AdminGateway;
import org.example.employeemanagement.gateway.AdminSummary;
import org.example.employeemanagement.repository.AdminRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LocalAdminGateway implements AdminGateway {

    private final AdminRepository adminRepository;

    @Override
    public Optional<AdminSummary> findById(Long adminId) {
        if (adminId == null) {
            return Optional.empty();
        }
        return adminRepository.findById(adminId).map(this::toSummary);
    }

    @Override
    public Map<Long, AdminSummary> findByIds(Collection<Long> adminIds) {
        if (adminIds == null || adminIds.isEmpty()) {
            return Map.of();
        }
        return adminRepository.findAllById(adminIds).stream()
                .map(this::toSummary)
                .collect(Collectors.toMap(AdminSummary::id, Function.identity()));
    }

    @Override
    public boolean existsByUsername(String username) {
        return adminRepository.existsByUsername(username);
    }

    @Override
    public boolean existsByEmailIgnoreCase(String email) {
        return adminRepository.existsByEmailIgnoreCase(email);
    }

    private AdminSummary toSummary(Admin admin) {
        return new AdminSummary(
                admin.getId(),
                admin.getUsername(),
                admin.getName(),
                admin.getEmail(),
                admin.getRole()
        );
    }
}
