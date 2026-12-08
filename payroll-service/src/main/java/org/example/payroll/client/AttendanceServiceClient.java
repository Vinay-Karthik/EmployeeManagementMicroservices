package org.example.payroll.client;

import org.example.payroll.dto.AttendanceRecordSummary;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Component
public class AttendanceServiceClient {

    private final RestClient restClient;

    public AttendanceServiceClient(
            RestClient.Builder restClientBuilder,
            @Value("${clients.attendance-service.base-url:http://attendance-service}") String baseUrl) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
    }

    public Set<LocalDate> findHolidayDatesBetween(LocalDate from, LocalDate to) {
        Set<LocalDate> dates = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/internal/holidays/dates")
                        .queryParam("from", from.toString())
                        .queryParam("to", to.toString())
                        .build())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return dates != null ? dates : Set.of();
    }

    public List<AttendanceRecordSummary> findByEmployeeIdAndDateBetween(Long employeeId, LocalDate from, LocalDate to) {
        List<AttendanceRecordSummary> records = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/internal/attendance/records")
                        .queryParam("employeeId", employeeId)
                        .queryParam("from", from.toString())
                        .queryParam("to", to.toString())
                        .build())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return records != null ? records : List.of();
    }
}
