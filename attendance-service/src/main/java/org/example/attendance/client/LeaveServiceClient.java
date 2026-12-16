package org.example.attendance.client;

/*
// Replaced by direct LeaveServiceFeignClient usage in AttendanceService.
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Set;

@Component
@Slf4j
public class LeaveServiceClient {

    private final ObjectProvider<LeaveServiceFeignClient> feignClientProvider;
    private final boolean enabled;

    public LeaveServiceClient(
            ObjectProvider<LeaveServiceFeignClient> feignClientProvider,
            @Value("${clients.leave-service.enabled:true}") boolean enabled) {
        this.feignClientProvider = feignClientProvider;
        this.enabled = enabled;
    }

    public Set<Long> findApprovedLeaveEmployeeIdsOnDate(LocalDate date) {
        if (!enabled) {
            return Set.of();
        }
        try {
            Set<Long> ids = feignClientProvider.getObject().findApprovedLeaveEmployeeIdsOnDate(date.toString());
            return ids != null ? ids : Set.of();
        } catch (Exception ex) {
            log.warn("Failed to query approved leave employee IDs for {}: {}", date, ex.getMessage());
            return Set.of();
        }
    }
}
*/
