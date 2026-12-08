package org.example.leave.controller;

import lombok.RequiredArgsConstructor;
import org.example.leave.dto.LeaveRequestSummary;
import org.example.leave.entity.LeaveType;
import org.example.leave.service.LeaveService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/internal/leaves")
@RequiredArgsConstructor
public class InternalLeaveController {

    private final LeaveService leaveService;

    @GetMapping("/exists/employee/{employeeId}")
    public ResponseEntity<Map<String, Boolean>> existsForEmployee(@PathVariable Long employeeId) {
        return ResponseEntity.ok(Map.of("exists", leaveService.hasLeaveRequestsForEmployee(employeeId)));
    }

    @DeleteMapping("/balances/employee/{employeeId}")
    public ResponseEntity<Void> deleteBalancesForEmployee(@PathVariable Long employeeId) {
        leaveService.deleteBalancesByEmployeeId(employeeId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/approved-employee-ids")
    public ResponseEntity<Set<Long>> getApprovedLeaveEmployeeIdsOnDate(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(leaveService.findApprovedLeaveEmployeeIdsOnDate(date));
    }

    @GetMapping("/unpaid-types")
    public ResponseEntity<Set<LeaveType>> getUnpaidLeaveTypes() {
        return ResponseEntity.ok(leaveService.findUnpaidLeaveTypes());
    }

    @GetMapping("/approved-overlapping")
    public ResponseEntity<List<LeaveRequestSummary>> getApprovedOverlapping(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(leaveService.findApprovedLeavesOverlapping(startDate, endDate));
    }
}
