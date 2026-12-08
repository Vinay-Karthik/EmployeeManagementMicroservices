package org.example.attendance.controller;

import lombok.RequiredArgsConstructor;
import org.example.attendance.service.HolidayService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/internal/holidays")
@RequiredArgsConstructor
public class InternalHolidayController {

    private final HolidayService holidayService;

    @GetMapping("/dates")
    public ResponseEntity<Set<LocalDate>> getDatesBetween(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(holidayService.getHolidayDatesBetween(from, to));
    }

    @GetMapping("/exists")
    public ResponseEntity<Map<String, Boolean>> existsOnDate(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(Map.of("exists", holidayService.existsByHolidayDate(date)));
    }
}
