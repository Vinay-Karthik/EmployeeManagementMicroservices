package org.example.employee.controller;

import lombok.RequiredArgsConstructor;
import org.example.employee.dto.EmployeeSummary;
import org.example.employee.service.EmployeeService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/internal/employees")
@RequiredArgsConstructor
public class InternalEmployeeController {

    private final EmployeeService employeeService;

    @GetMapping("/{id}")
    public ResponseEntity<EmployeeSummary> getById(@PathVariable Long id) {
        return ResponseEntity.ok(employeeService.getSummaryById(id));
    }

    @PostMapping("/batch")
    public ResponseEntity<List<EmployeeSummary>> getBatch(@RequestBody List<Long> ids) {
        return ResponseEntity.ok(employeeService.getSummariesByIds(ids));
    }

    @GetMapping("/active")
    public ResponseEntity<List<EmployeeSummary>> getActiveOnDate(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(employeeService.getActiveSummariesOnDate(date));
    }

    @GetMapping("/all-summaries")
    public ResponseEntity<List<EmployeeSummary>> getAllSummaries() {
        return ResponseEntity.ok(employeeService.getAllSummaries());
    }

    @GetMapping("/exists/{id}")
    public ResponseEntity<Map<String, Boolean>> exists(@PathVariable Long id) {
        return ResponseEntity.ok(Map.of("exists", employeeService.existsById(id)));
    }
}
