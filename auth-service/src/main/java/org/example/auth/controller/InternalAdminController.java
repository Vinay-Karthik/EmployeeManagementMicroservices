package org.example.auth.controller;

import lombok.RequiredArgsConstructor;
import org.example.auth.dto.AdminSummary;
import org.example.auth.entity.Admin;
import org.example.auth.exception.ResourceNotFoundException;
import org.example.auth.repository.AdminRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/internal/admins")
@RequiredArgsConstructor
public class InternalAdminController {

    private final AdminRepository adminRepository;

    @GetMapping("/{id}")
    public ResponseEntity<AdminSummary> getById(@PathVariable Long id) {
        Admin admin = adminRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Admin", "id", id));
        return ResponseEntity.ok(toSummary(admin));
    }

    @PostMapping("/batch")
    public ResponseEntity<List<AdminSummary>> getBatch(@RequestBody List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }
        return ResponseEntity.ok(adminRepository.findAllById(ids).stream()
                .map(this::toSummary)
                .toList());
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
