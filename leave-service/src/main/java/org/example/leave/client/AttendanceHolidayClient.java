package org.example.leave.client;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Set;

@Component
public class AttendanceHolidayClient {

    private final ObjectProvider<AttendanceHolidayFeignClient> feignClientProvider;

    public AttendanceHolidayClient(ObjectProvider<AttendanceHolidayFeignClient> feignClientProvider) {
        this.feignClientProvider = feignClientProvider;
    }

    public Set<LocalDate> findHolidayDatesBetween(LocalDate from, LocalDate to) {
        Set<LocalDate> dates = feignClientProvider.getObject().findHolidayDatesBetween(from.toString(), to.toString());
        return dates != null ? dates : Set.of();
    }
}
