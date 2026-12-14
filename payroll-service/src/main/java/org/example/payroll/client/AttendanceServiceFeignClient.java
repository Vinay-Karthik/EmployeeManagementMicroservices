package org.example.payroll.client;

import org.example.payroll.config.InternalFeignAuthConfig;
import org.example.payroll.dto.AttendanceRecordSummary;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@FeignClient(
        name = "attendance-service",
        url = "${clients.attendance-service.direct-url:}",
        configuration = InternalFeignAuthConfig.class
)
public interface AttendanceServiceFeignClient {

    @GetMapping("/internal/holidays/dates")
    Set<LocalDate> findHolidayDatesBetween(
            @RequestParam("from") String from,
            @RequestParam("to") String to
    );

    @GetMapping("/internal/attendance/records")
    List<AttendanceRecordSummary> findByEmployeeIdAndDateBetween(
            @RequestParam("employeeId") Long employeeId,
            @RequestParam("from") String from,
            @RequestParam("to") String to
    );
}
