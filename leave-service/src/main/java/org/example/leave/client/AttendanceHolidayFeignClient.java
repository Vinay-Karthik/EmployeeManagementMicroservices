package org.example.leave.client;

import org.example.leave.config.InternalFeignAuthConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.Set;

@FeignClient(
        name = "attendance-service",
        url = "${clients.attendance-service.direct-url:}",
        configuration = InternalFeignAuthConfig.class
)
public interface AttendanceHolidayFeignClient {

    @GetMapping("/internal/holidays/dates")
    Set<LocalDate> findHolidayDatesBetween(
            @RequestParam("from") String from,
            @RequestParam("to") String to
    );
}
