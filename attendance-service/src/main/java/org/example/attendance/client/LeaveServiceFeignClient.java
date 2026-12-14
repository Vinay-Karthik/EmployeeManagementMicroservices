package org.example.attendance.client;

import org.example.attendance.config.InternalFeignAuthConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Set;

@FeignClient(
        name = "leave-service",
        url = "${clients.leave-service.direct-url:}",
        configuration = InternalFeignAuthConfig.class
)
public interface LeaveServiceFeignClient {

    @GetMapping("/internal/leaves/approved-employee-ids")
    Set<Long> findApprovedLeaveEmployeeIdsOnDate(@RequestParam("date") String date);
}
