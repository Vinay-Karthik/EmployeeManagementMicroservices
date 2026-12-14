package org.example.payroll.client;

import org.example.payroll.config.InternalFeignAuthConfig;
import org.example.payroll.dto.EmployeeSummary;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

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

    @GetMapping("/internal/employees/all-summaries")
    List<EmployeeSummary> findAllEmployees();
}
