package org.example.employeemanagement.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.example.employeemanagement.dto.DepartmentDto;
import org.example.employeemanagement.dto.EmployeeDto;
import org.example.employeemanagement.service.DepartmentService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/departments")
public class DepartmentController {

   private final DepartmentService departmentService;

   public DepartmentController(DepartmentService departmentService) {
      this.departmentService = departmentService;
   }

   @PostMapping
   @PreAuthorize("hasRole('ADMIN')")
   public ResponseEntity<DepartmentDto> create(@Valid @RequestBody DepartmentDto dto) {
      return ResponseEntity.status(HttpStatus.CREATED).body(departmentService.create(dto));
   }

   @GetMapping
   public ResponseEntity<Page<DepartmentDto>> getAll(
           @PageableDefault(page = 0, size = 10, sort = "name") Pageable pageable) {
      return ResponseEntity.ok(departmentService.getAll(pageable));
   }

   @GetMapping("/{id}")
   public ResponseEntity<DepartmentDto> getById(@PathVariable @Positive Long id) {
      return ResponseEntity.ok(departmentService.getById(id));
   }

   @GetMapping("/{id}/employees")
   @PreAuthorize("hasRole('ADMIN')")
   public ResponseEntity<Page<EmployeeDto>> getEmployees(
           @PathVariable @Positive Long id,
           @PageableDefault(page = 0, size = 10, sort = "name") Pageable pageable) {
      return ResponseEntity.ok(departmentService.getEmployees(id, pageable));
   }

   @PutMapping("/{id}")
   @PreAuthorize("hasRole('ADMIN')")
   public ResponseEntity<DepartmentDto> update(@PathVariable @Positive Long id,
                                               @Valid @RequestBody DepartmentDto dto) {
      return ResponseEntity.ok(departmentService.update(id, dto));
   }

   @DeleteMapping("/{id}")
   @PreAuthorize("hasRole('ADMIN')")
   public ResponseEntity<Void> delete(@PathVariable @Positive Long id) {
      departmentService.delete(id);
      return ResponseEntity.noContent().build();
   }
}
