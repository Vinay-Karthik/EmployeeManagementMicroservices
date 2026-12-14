package org.example.payroll.client;

import org.example.payroll.config.InternalFeignAuthConfig;
import org.example.payroll.dto.LeaveRequestSummary;
import org.example.payroll.entity.LeaveType;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Set;

@FeignClient(
        name = "leave-service",
        url = "${clients.leave-service.direct-url:}",
        configuration = InternalFeignAuthConfig.class
)
public interface LeaveServiceFeignClient {

    @GetMapping("/internal/leaves/unpaid-types")
    Set<LeaveType> findUnpaidLeaveTypes();

    @GetMapping("/internal/leaves/approved-overlapping")
    List<LeaveRequestSummary> findApprovedLeavesOverlapping(
            @RequestParam("startDate") String startDate,
            @RequestParam("endDate") String endDate
    );
}
