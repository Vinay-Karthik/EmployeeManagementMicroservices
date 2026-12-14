package org.example.payroll.client;

import org.example.payroll.dto.LeaveRequestSummary;
import org.example.payroll.entity.LeaveType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Component
public class LeaveServiceClient {

    private final ObjectProvider<LeaveServiceFeignClient> feignClientProvider;

    public LeaveServiceClient(ObjectProvider<LeaveServiceFeignClient> feignClientProvider) {
        this.feignClientProvider = feignClientProvider;
    }

    public Set<LeaveType> findUnpaidLeaveTypes() {
        Set<LeaveType> types = feignClientProvider.getObject().findUnpaidLeaveTypes();
        return types != null ? types : Set.of();
    }

    public List<LeaveRequestSummary> findApprovedLeavesOverlapping(LocalDate startDate, LocalDate endDate) {
        List<LeaveRequestSummary> leaves = feignClientProvider.getObject()
                .findApprovedLeavesOverlapping(startDate.toString(), endDate.toString());
        return leaves != null ? leaves : List.of();
    }
}
