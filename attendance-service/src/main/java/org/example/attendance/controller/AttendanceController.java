package org.example.attendance.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.example.attendance.dto.AttendanceDto;
import org.example.attendance.dto.CheckInRequest;
import org.example.attendance.dto.CheckOutRequest;
import org.example.attendance.security.UserPrincipal;
import org.example.attendance.service.AttendanceService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

    @GetMapping("/{id}")
    public ResponseEntity<AttendanceDto> getById(
            @PathVariable @Positive Long id,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(attendanceService.getById(id, currentUser));
    }
}
