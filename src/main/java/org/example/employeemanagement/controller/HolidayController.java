package org.example.employeemanagement.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.dto.HolidayDto;
import org.example.employeemanagement.service.HolidayService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/holidays")
@RequiredArgsConstructor
public class HolidayController {

    private final HolidayService holidayService;

    @GetMapping
    public ResponseEntity<Page<HolidayDto>> getAll(
            @RequestParam(required = false) @Min(2000) @Max(2100) Integer year,
            @PageableDefault(page = 0, size = 50, sort = "holidayDate") Pageable pageable) {
        return ResponseEntity.status(HttpStatus.OK)
                .body(holidayService.getAll(year, pageable));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<HolidayDto> create(@Valid @RequestBody HolidayDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(holidayService.create(dto));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable @Positive Long id) {
        holidayService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
