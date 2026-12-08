package org.example.employeemanagement.gateway;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface EmployeeGateway {

    Optional<EmployeeSummary> findById(Long employeeId);

    Map<Long, EmployeeSummary> findByIds(Collection<Long> employeeIds);

    boolean existsById(Long employeeId);

    boolean existsByUsername(String username);

    boolean existsByEmailIgnoreCase(String email);

    List<EmployeeSummary> findActiveEmployeesOnDate(LocalDate date);

    List<EmployeeSummary> findAllEmployees();
}
