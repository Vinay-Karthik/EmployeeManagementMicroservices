package org.example.leave.client;

import org.example.leave.dto.AdminSummary;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class AuthAdminClient {

    private final RestClient restClient;

    public AuthAdminClient(
            RestClient.Builder restClientBuilder,
            @Value("${clients.auth-service.base-url:http://auth-service}") String baseUrl) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
    }

    public Optional<AdminSummary> findById(Long id) {
        try {
            AdminSummary summary = restClient.get()
                    .uri("/internal/admins/{id}", id)
                    .retrieve()
                    .body(AdminSummary.class);
            return Optional.ofNullable(summary);
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }

    public Map<Long, AdminSummary> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<AdminSummary> list = restClient.post()
                .uri("/internal/admins/batch")
                .contentType(MediaType.APPLICATION_JSON)
                .body(List.copyOf(ids))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        if (list == null) {
            return Map.of();
        }
        return list.stream().collect(Collectors.toMap(AdminSummary::id, Function.identity(), (a, b) -> a));
    }
}
