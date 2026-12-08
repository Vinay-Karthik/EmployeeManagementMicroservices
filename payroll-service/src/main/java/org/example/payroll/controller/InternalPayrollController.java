package org.example.payroll.controller;

import lombok.RequiredArgsConstructor;
import org.example.payroll.service.PayrollService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/internal/payroll")
@RequiredArgsConstructor
public class InternalPayrollController {

    private final PayrollService payrollService;

    @GetMapping("/payslips/exists/employee/{employeeId}")
    public ResponseEntity<Map<String, Boolean>> hasPayslipsForEmployee(@PathVariable Long employeeId) {
        return ResponseEntity.ok(Map.of("exists", payrollService.hasPayslipsForEmployee(employeeId)));
    }

    @DeleteMapping("/salary-structures/employee/{employeeId}")
    public ResponseEntity<Void> deleteSalaryStructureForEmployee(@PathVariable Long employeeId) {
        payrollService.deleteSalaryStructureByEmployeeId(employeeId);
        return ResponseEntity.noContent().build();
    }
}
