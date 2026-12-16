package org.example.leave.client;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Set;

@Component
@Slf4j
public class AttendanceHolidayClient {

    private final ObjectProvider<AttendanceHolidayFeignClient> feignClientProvider;

    public AttendanceHolidayClient(ObjectProvider<AttendanceHolidayFeignClient> feignClientProvider) {
        this.feignClientProvider = feignClientProvider;
    }

    public Set<LocalDate> findHolidayDatesBetween(LocalDate from, LocalDate to) {
        AttendanceHolidayFeignClient client = feignClientProvider.getIfAvailable();
        if (client == null) {
            return Set.of();
        }
        try {
            Set<LocalDate> dates = client.findHolidayDatesBetween(from.toString(), to.toString());
            return dates != null ? dates : Set.of();
        } catch (FeignException ex) {
            // attendance-service is optional in trimmed deployments; fall back to weekends-only calculation
            log.warn("Could not fetch public holidays from attendance-service ({}); falling back to no holidays",
                    ex.getMessage());
            return Set.of();
        }
    }
}
