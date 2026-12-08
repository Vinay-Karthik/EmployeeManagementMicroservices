package org.example.leave.client;

import org.example.leave.dto.SyncApprovedLeaveRequest;
import org.example.leave.entity.LeaveType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Component
public class AttendanceHolidayClient {

    private final RestClient restClient;

    public AttendanceHolidayClient(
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

    public void syncApprovedLeave(Long employeeId, LeaveType leaveType, boolean halfDay, List<LocalDate> workingDates) {
        SyncApprovedLeaveRequest payload = SyncApprovedLeaveRequest.builder()
                .employeeId(employeeId)
                .leaveType(leaveType.name())
                .halfDay(halfDay)
                .workingDates(workingDates)
                .build();
        restClient.post()
                .uri("/internal/attendance/sync-leave")
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity();
    }

    public void removeSyncedLeaveAttendance(Long employeeId, LocalDate startDate, LocalDate endDate) {
        restClient.delete()
                .uri(uriBuilder -> uriBuilder
                        .path("/internal/attendance/sync-leave")
                        .queryParam("employeeId", employeeId)
                        .queryParam("startDate", startDate.toString())
                        .queryParam("endDate", endDate.toString())
                        .build())
                .retrieve()
                .toBodilessEntity();
    }
}
