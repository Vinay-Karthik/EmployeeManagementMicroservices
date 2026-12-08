package org.example.attendance.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.example.attendance.dto.*;
import org.example.attendance.security.UserPrincipal;
import org.example.attendance.service.AttendanceService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;

    @PostMapping("/check-in")
    public ResponseEntity<AttendanceDto> checkIn(
            @Valid @RequestBody CheckInRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(attendanceService.checkIn(request, currentUser));
    }

    @PostMapping("/check-out")
    public ResponseEntity<AttendanceDto> checkOut(
            @Valid @RequestBody CheckOutRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(attendanceService.checkOut(request, currentUser));
    }

    @PostMapping("/manual")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AttendanceDto> createManual(
            @Valid @RequestBody ManualAttendanceRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(attendanceService.createManual(request, currentUser));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AttendanceDto> update(
            @PathVariable @Positive Long id,
            @Valid @RequestBody UpdateAttendanceRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(attendanceService.update(id, request, currentUser));
    }

    @GetMapping
    public ResponseEntity<Page<AttendanceDto>> getAll(
            @PageableDefault(page = 0, size = 10, sort = "date") Pageable pageable,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(attendanceService.getAll(pageable, currentUser));
    }

    @GetMapping("/employee/{employeeId}")
    public ResponseEntity<Page<AttendanceDto>> getByEmployee(
            @PathVariable @Positive Long employeeId,
            @PageableDefault(page = 0, size = 10, sort = "date") Pageable pageable,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(attendanceService.getByEmployee(employeeId, pageable, currentUser));
    }

    @GetMapping("/employee/{employeeId}/summary")
    public ResponseEntity<AttendanceSummaryDto> getSummary(
            @PathVariable @Positive Long employeeId,
            @RequestParam(required = false) @Min(2000) @Max(2100) Integer year,
            @RequestParam(required = false) @Min(1) @Max(12) Integer month,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(attendanceService.getSummary(employeeId, year, month, currentUser));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AttendanceDto> getById(
            @PathVariable @Positive Long id,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(attendanceService.getById(id, currentUser));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable @Positive Long id) {
        attendanceService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
