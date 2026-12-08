package org.example.auth.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.auth.dto.AdminDto;
import org.example.auth.dto.UpdateAdminProfileRequest;
import org.example.auth.security.AuthUserDetails;
import org.example.auth.service.AdminService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admins")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    @GetMapping
    public ResponseEntity<Page<AdminDto>> getAll(
            @PageableDefault(page = 0, size = 10, sort = "username") Pageable pageable) {
        return ResponseEntity.ok(adminService.getAll(pageable));
    }

    @GetMapping("/me")
    public ResponseEntity<AdminDto> getMyProfile(@AuthenticationPrincipal AuthUserDetails currentUser) {
        return ResponseEntity.ok(adminService.getMyProfile(currentUser));
    }

    @PutMapping("/me")
    public ResponseEntity<AdminDto> updateMyProfile(
            @Valid @RequestBody UpdateAdminProfileRequest request,
            @AuthenticationPrincipal AuthUserDetails currentUser) {
        return ResponseEntity.ok(adminService.updateMyProfile(request, currentUser));
    }
}
