package org.example.attendance.client;

import org.example.attendance.dto.EmployeeSummary;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class EmployeeServiceClient {

    private final RestClient restClient;

    public EmployeeServiceClient(
            RestClient.Builder restClientBuilder,
            @Value("${clients.employee-service.base-url:http://employee-service}") String baseUrl) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
    }

    public Optional<EmployeeSummary> findById(Long id) {
        try {
            EmployeeSummary summary = restClient.get()
                    .uri("/internal/employees/{id}", id)
                    .retrieve()
                    .body(EmployeeSummary.class);
            return Optional.ofNullable(summary);
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }

    public Map<Long, EmployeeSummary> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<EmployeeSummary> list = restClient.post()
                .uri("/internal/employees/batch")
                .contentType(MediaType.APPLICATION_JSON)
                .body(List.copyOf(ids))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        if (list == null) {
            return Map.of();
        }
        return list.stream().collect(Collectors.toMap(EmployeeSummary::id, Function.identity(), (a, b) -> a));
    }

    public List<EmployeeSummary> findActiveEmployeesOnDate(LocalDate date) {
        List<EmployeeSummary> list = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/internal/employees/active")
                        .queryParam("date", date.toString())
                        .build())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return list != null ? list : List.of();
    }
}
