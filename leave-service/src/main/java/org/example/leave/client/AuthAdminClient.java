package org.example.leave.client;

import feign.FeignException;
import org.example.leave.dto.AdminSummary;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class AuthAdminClient {

    private final ObjectProvider<AuthAdminFeignClient> feignClientProvider;

    public AuthAdminClient(ObjectProvider<AuthAdminFeignClient> feignClientProvider) {
        this.feignClientProvider = feignClientProvider;
    }

    public Optional<AdminSummary> findById(Long id) {
        try {
            return Optional.ofNullable(feignClientProvider.getObject().findById(id));
        } catch (FeignException.NotFound ex) {
            return Optional.empty();
        }
    }

    public Map<Long, AdminSummary> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<AdminSummary> list = feignClientProvider.getObject().findByIds(List.copyOf(ids));
        if (list == null) {
            return Map.of();
        }
        return list.stream().collect(Collectors.toMap(AdminSummary::id, Function.identity(), (a, b) -> a));
    }
}
