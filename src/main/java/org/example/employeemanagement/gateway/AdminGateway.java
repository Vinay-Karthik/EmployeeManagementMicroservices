package org.example.employeemanagement.gateway;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

public interface AdminGateway {

    Optional<AdminSummary> findById(Long adminId);

    Map<Long, AdminSummary> findByIds(Collection<Long> adminIds);

    boolean existsByUsername(String username);

    boolean existsByEmailIgnoreCase(String email);
}
