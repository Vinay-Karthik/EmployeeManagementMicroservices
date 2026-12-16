package org.example.attendance.client;

/*
// Replaced by direct EmployeeServiceFeignClient usage in AttendanceService.
import feign.FeignException;
import org.example.attendance.dto.EmployeeSummary;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class EmployeeServiceClient {

    private final ObjectProvider<EmployeeServiceFeignClient> feignClientProvider;

    public EmployeeServiceClient(ObjectProvider<EmployeeServiceFeignClient> feignClientProvider) {
        this.feignClientProvider = feignClientProvider;
    }

    public Optional<EmployeeSummary> findById(Long id) {
        try {
            return Optional.ofNullable(feignClientProvider.getObject().findById(id));
        } catch (FeignException.NotFound ex) {
            return Optional.empty();
        }
    }

    public Map<Long, EmployeeSummary> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<EmployeeSummary> list = feignClientProvider.getObject().findByIds(List.copyOf(ids));
        if (list == null) {
            return Map.of();
        }
        return list.stream().collect(Collectors.toMap(EmployeeSummary::id, Function.identity(), (a, b) -> a));
    }

    public List<EmployeeSummary> findActiveEmployeesOnDate(LocalDate date) {
        List<EmployeeSummary> list = feignClientProvider.getObject().findActiveEmployeesOnDate(date.toString());
        return list != null ? list : List.of();
    }
}
*/
