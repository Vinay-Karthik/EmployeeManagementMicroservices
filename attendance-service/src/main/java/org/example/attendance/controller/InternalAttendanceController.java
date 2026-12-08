package org.example.attendance.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.attendance.dto.AttendanceRecordSummary;
import org.example.attendance.dto.SyncApprovedLeaveRequest;
import org.example.attendance.service.AttendanceService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/internal/attendance")
@RequiredArgsConstructor
public class InternalAttendanceController {

    private final AttendanceService attendanceService;

    @GetMapping("/exists/employee/{employeeId}")
    public ResponseEntity<Map<String, Boolean>> existsByEmployeeId(@PathVariable Long employeeId) {
        return ResponseEntity.ok(Map.of("exists", attendanceService.existsByEmployeeId(employeeId)));
    }

    @GetMapping("/records")
    public ResponseEntity<List<AttendanceRecordSummary>> getRecords(
            @RequestParam Long employeeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(attendanceService.findRecordSummaries(employeeId, from, to));
    }

    @PostMapping("/sync-leave")
    public ResponseEntity<Void> syncApprovedLeave(@Valid @RequestBody SyncApprovedLeaveRequest request) {
        attendanceService.syncApprovedLeave(request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/sync-leave")
    public ResponseEntity<Void> removeSyncedLeave(
            @RequestParam Long employeeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        attendanceService.removeSyncedLeaveAttendance(employeeId, startDate, endDate);
        return ResponseEntity.noContent().build();
    }
}
