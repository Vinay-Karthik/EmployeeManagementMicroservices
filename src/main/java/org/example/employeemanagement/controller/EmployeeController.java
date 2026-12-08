package org.example.employeemanagement.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import org.example.employeemanagement.dto.*;
import org.example.employeemanagement.security.EmployeeUserDetails;
import org.example.employeemanagement.service.EmployeeService;
import org.example.employeemanagement.service.PayrollService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/employees")
@AllArgsConstructor
public class EmployeeController {

   private final EmployeeService employeeService;
   private final PayrollService payrollService;

   @PostMapping
   @PreAuthorize("hasRole('ADMIN')")
   public ResponseEntity<EmployeeDto> create(@Valid @RequestBody CreateEmployeeRequest request) {
      return ResponseEntity.status(HttpStatus.CREATED)
              .body(employeeService.create(request));
   }

   @GetMapping
   public ResponseEntity<Page<EmployeeDto>> getAll(
           @PageableDefault(page = 0, size = 20, sort = "name") Pageable pageable,
           @AuthenticationPrincipal EmployeeUserDetails currentUser) {
      return ResponseEntity.ok(employeeService.getAll(pageable, currentUser));
   }

   @GetMapping("/{id}")
   public ResponseEntity<EmployeeDto> getById(
           @PathVariable @Positive Long id,
           @AuthenticationPrincipal EmployeeUserDetails currentUser) {
      return ResponseEntity.ok(employeeService.getById(id, currentUser));
   }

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
           @AuthenticationPrincipal EmployeeUserDetails currentUser) {
      return ResponseEntity.ok(payrollService.getSalaryStructure(id, currentUser));
   }

   @PutMapping("/assign-department")
   @PreAuthorize("hasRole('ADMIN')")
   public ResponseEntity<EmployeeDto> assignDepartment(
           @Valid @RequestBody AssignDepartmentRequest request) {
      return ResponseEntity.ok(employeeService.assignDepartment(request));
   }

   @PutMapping("/{id}")
   @PreAuthorize("hasRole('ADMIN')")
   public ResponseEntity<EmployeeDto> update(
           @PathVariable @Positive Long id,
           @Valid @RequestBody UpdateEmployeeRequest request) {
      return ResponseEntity.ok(employeeService.update(id, request));
   }

   @PatchMapping("/{id}/status")
   @PreAuthorize("hasRole('ADMIN')")
   public ResponseEntity<EmployeeDto> updateStatus(
           @PathVariable @Positive Long id,
           @Valid @RequestBody UpdateEmployeeStatusRequest request) {
      return ResponseEntity.ok(employeeService.updateStatus(id, request));
   }

   @PutMapping("/me")
   @PreAuthorize("hasRole('EMPLOYEE')")
   public ResponseEntity<EmployeeDto> updateMyProfile(
           @Valid @RequestBody UpdateProfileRequest request,
           @AuthenticationPrincipal EmployeeUserDetails currentUser) {
      return ResponseEntity.ok(employeeService.updateMyProfile(request, currentUser));
   }

   @PostMapping("/me/change-password")
   @PreAuthorize("hasRole('EMPLOYEE')")
   public ResponseEntity<Map<String, String>> changeMyPassword(
           @Valid @RequestBody ChangePasswordRequest request,
           @AuthenticationPrincipal EmployeeUserDetails currentUser) {
      employeeService.changeMyPassword(request, currentUser);
      return ResponseEntity.ok(Map.of("message", "Password updated successfully"));
   }

   @DeleteMapping("/{id}")
   @PreAuthorize("hasRole('ADMIN')")
   public ResponseEntity<Void> delete(@PathVariable @Positive Long id) {
      employeeService.delete(id);
      return ResponseEntity.noContent().build();
   }
}
