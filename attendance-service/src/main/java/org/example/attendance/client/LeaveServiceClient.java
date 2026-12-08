package org.example.attendance.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.Set;

@Component
@Slf4j
public class LeaveServiceClient {

    private final RestClient restClient;
    private final boolean enabled;

    public LeaveServiceClient(
            RestClient.Builder restClientBuilder,
            @Value("${clients.leave-service.base-url:http://leave-service}") String baseUrl,
            @Value("${clients.leave-service.enabled:true}") boolean enabled) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.enabled = enabled;
    }

    public Set<Long> findApprovedLeaveEmployeeIdsOnDate(LocalDate date) {
        if (!enabled) {
            return Set.of();
        }
        try {
            Set<Long> ids = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/internal/leaves/approved-employee-ids")
                            .queryParam("date", date.toString())
                            .build())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return ids != null ? ids : Set.of();
        } catch (Exception ex) {
            log.warn("Failed to query approved leave employee IDs for {}: {}", date, ex.getMessage());
            return Set.of();
        }
    }
}
