package org.example.payroll.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.example.payroll.dto.GenerateEmployeePayrollRequest;
import org.example.payroll.dto.MonthlyPayrollResponse;
import org.example.payroll.dto.PayslipDto;
import org.example.payroll.security.UserPrincipal;
import org.example.payroll.service.PayrollService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/payroll")
@RequiredArgsConstructor
@Validated
public class PayrollController {

    private final PayrollService payrollService;

    @PostMapping("/employees/{employeeId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PayslipDto> generateEmployeePayroll(
            @PathVariable @Positive Long employeeId,
            @Valid @RequestBody GenerateEmployeePayrollRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(payrollService.generateEmployeePayroll(employeeId, request, currentUser));
    }

    @PostMapping("/generate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<MonthlyPayrollResponse> generateMonthlyPayroll(
            @Valid @RequestBody GenerateEmployeePayrollRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(payrollService.generateMonthlyPayroll(request, currentUser));
    }

    @GetMapping("/employees/{employeeId}")
    public ResponseEntity<Page<PayslipDto>> getPayslipsByEmployeeId(
            @PathVariable @Positive Long employeeId,
            @RequestParam(required = false) @Min(2000) @Max(2100) Integer year,
            @RequestParam(required = false) @Min(1) @Max(12) Integer month,
            @PageableDefault(page = 0, size = 10, sort = "id") Pageable pageable,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(payrollService.getPayslipsByEmployeeId(employeeId, year, month, pageable, currentUser));
    }

    @GetMapping("/payslips")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<PayslipDto>> getAllPayslips(
            @RequestParam(required = false) @Min(2000) @Max(2100) Integer year,
            @RequestParam(required = false) @Min(1) @Max(12) Integer month,
            @PageableDefault(page = 0, size = 20, sort = "id") Pageable pageable) {
        return ResponseEntity.ok(payrollService.getAllPayslips(year, month, pageable));
    }
}
