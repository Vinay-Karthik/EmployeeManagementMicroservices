package org.example.payroll.client;

import org.example.payroll.dto.AttendanceRecordSummary;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Component
public class AttendanceServiceClient {

    private final ObjectProvider<AttendanceServiceFeignClient> feignClientProvider;

    public AttendanceServiceClient(ObjectProvider<AttendanceServiceFeignClient> feignClientProvider) {
        this.feignClientProvider = feignClientProvider;
    }

    public Set<LocalDate> findHolidayDatesBetween(LocalDate from, LocalDate to) {
        Set<LocalDate> dates = feignClientProvider.getObject().findHolidayDatesBetween(from.toString(), to.toString());
        return dates != null ? dates : Set.of();
    }

    public List<AttendanceRecordSummary> findByEmployeeIdAndDateBetween(Long employeeId, LocalDate from, LocalDate to) {
        List<AttendanceRecordSummary> records = feignClientProvider.getObject()
                .findByEmployeeIdAndDateBetween(employeeId, from.toString(), to.toString());
        return records != null ? records : List.of();
    }
}
