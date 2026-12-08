package org.example.payroll.client;

import org.example.payroll.dto.LeaveRequestSummary;
import org.example.payroll.entity.LeaveType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Component
public class LeaveServiceClient {

    private final RestClient restClient;

    public LeaveServiceClient(
            RestClient.Builder restClientBuilder,
            @Value("${clients.leave-service.base-url:http://leave-service}") String baseUrl) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
    }

    public Set<LeaveType> findUnpaidLeaveTypes() {
        Set<LeaveType> types = restClient.get()
                .uri("/internal/leaves/unpaid-types")
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return types != null ? types : Set.of();
    }

    public List<LeaveRequestSummary> findApprovedLeavesOverlapping(LocalDate startDate, LocalDate endDate) {
        List<LeaveRequestSummary> leaves = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/internal/leaves/approved-overlapping")
                        .queryParam("startDate", startDate.toString())
                        .queryParam("endDate", endDate.toString())
                        .build())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return leaves != null ? leaves : List.of();
    }
}
