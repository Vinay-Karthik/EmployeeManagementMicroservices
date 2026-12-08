package org.example.leave.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.example.leave.dto.*;
import org.example.leave.entity.LeaveType;
import org.example.leave.security.UserPrincipal;
import org.example.leave.service.LeaveService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/leaves")
@RequiredArgsConstructor
public class LeaveController {

    private final LeaveService leaveService;

    @PostMapping
    public ResponseEntity<LeaveRequestDto> apply(
            @Valid @RequestBody ApplyLeaveRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(leaveService.apply(request, currentUser));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public ResponseEntity<Page<LeaveRequestDto>> getMyRequests(
            @PageableDefault(page = 0, size = 10, sort = "createdAt") Pageable pageable,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(leaveService.getMyRequests(pageable, currentUser));
    }

    @GetMapping("/balances/{employeeId}")
    public ResponseEntity<LeaveBalanceSummaryDto> getEmployeeBalances(
            @PathVariable @Positive Long employeeId,
            @RequestParam(required = false) @Min(2000) @Max(2100) Integer year,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(leaveService.getBalancesByEmployee(employeeId, year, currentUser));
    }

    @GetMapping
    public ResponseEntity<Page<LeaveRequestDto>> getAll(
            @PageableDefault(page = 0, size = 10, sort = "createdAt") Pageable pageable,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(leaveService.getAll(pageable, currentUser));
    }

    @PatchMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<LeaveRequestDto> approve(
            @PathVariable @Positive Long id,
            @Valid @RequestBody(required = false) LeaveDecisionRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(leaveService.approve(id, request, currentUser));
    }

    @PatchMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<LeaveRequestDto> reject(
            @PathVariable @Positive Long id,
            @Valid @RequestBody(required = false) LeaveDecisionRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(leaveService.reject(id, request, currentUser));
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<LeaveRequestDto> cancel(
            @PathVariable @Positive Long id,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(leaveService.cancel(id, currentUser));
    }

    @GetMapping("/policies")
    public ResponseEntity<List<LeavePolicyDto>> getAllPolicies() {
        return ResponseEntity.ok(leaveService.getAllPolicies());
    }

    @PutMapping("/policies/{type}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<LeavePolicyDto> updatePolicy(
            @PathVariable LeaveType type,
            @Valid @RequestBody UpdateLeavePolicyRequest request) {
        return ResponseEntity.ok(leaveService.updatePolicy(type, request));
    }

    @PostMapping("/balances/initialize")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> initializeBalances(
            @RequestParam(required = false) @Min(2000) @Max(2100) Integer year) {
        int targetYear = year != null ? year : LocalDate.now().getYear();
        int created = leaveService.initializeBalancesForYear(targetYear);
        return ResponseEntity.ok(Map.of("year", targetYear, "createdBalances", created));
    }
}
