package org.example.attendance.client;

import org.example.attendance.config.InternalFeignAuthConfig;
import org.example.attendance.dto.EmployeeSummary;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@FeignClient(
        name = "employee-service",
        url = "${clients.employee-service.direct-url:}",
        configuration = InternalFeignAuthConfig.class
)
public interface EmployeeServiceFeignClient {

    @GetMapping("/internal/employees/{id}")
    EmployeeSummary findById(@PathVariable("id") Long id);

    @PostMapping("/internal/employees/batch")
    List<EmployeeSummary> findByIds(@RequestBody List<Long> ids);

    @GetMapping("/internal/employees/active")
    List<EmployeeSummary> findActiveEmployeesOnDate(@RequestParam("date") String date);
}
