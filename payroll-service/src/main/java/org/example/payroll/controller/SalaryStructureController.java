package org.example.payroll.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.example.payroll.dto.SalaryStructureDto;
import org.example.payroll.dto.UpsertSalaryStructureRequest;
import org.example.payroll.security.UserPrincipal;
import org.example.payroll.service.PayrollService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/employees")
@RequiredArgsConstructor
@Validated
public class SalaryStructureController {

    private final PayrollService payrollService;

    @PutMapping("/{id}/salary-structure")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SalaryStructureDto> upsertSalaryStructure(
            @PathVariable @Positive Long id,
            @Valid @RequestBody UpsertSalaryStructureRequest request) {
        return ResponseEntity.ok(payrollService.upsertSalaryStructure(id, request));
    }

    @GetMapping("/{id}/salary-structure")
    public ResponseEntity<SalaryStructureDto> getSalaryStructure(
            @PathVariable @Positive Long id,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        return ResponseEntity.ok(payrollService.getSalaryStructure(id, currentUser));
    }
}
