package org.example.employeemanagement.gateway.impl;

import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.entity.Department;
import org.example.employeemanagement.entity.Employee;
import org.example.employeemanagement.entity.EmploymentStatus;
import org.example.employeemanagement.gateway.EmployeeGateway;
import org.example.employeemanagement.gateway.EmployeeSummary;
import org.example.employeemanagement.repository.EmployeeRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LocalEmployeeGateway implements EmployeeGateway {

    private final EmployeeRepository employeeRepository;

    @Override
    public Optional<EmployeeSummary> findById(Long employeeId) {
        if (employeeId == null) {
            return Optional.empty();
        }
        return employeeRepository.findByIdWithDetails(employeeId).map(this::toSummary);
    }

    @Override
    public Map<Long, EmployeeSummary> findByIds(Collection<Long> employeeIds) {
        if (employeeIds == null || employeeIds.isEmpty()) {
            return Map.of();
        }
        return employeeRepository.findAllWithDepartmentByIdIn(employeeIds).stream()
                .map(this::toSummary)
                .collect(Collectors.toMap(EmployeeSummary::id, Function.identity()));
    }

    @Override
    public boolean existsById(Long employeeId) {
        return employeeId != null && employeeRepository.existsById(employeeId);
    }

    @Override
    public boolean existsByUsername(String username) {
        return employeeRepository.existsByUsername(username);
    }

    @Override
    public boolean existsByEmailIgnoreCase(String email) {
        return employeeRepository.existsByEmailIgnoreCase(email);
    }

    @Override
    public List<EmployeeSummary> findActiveEmployeesOnDate(LocalDate date) {
        return employeeRepository.findActiveEmployeesOnDate(EmploymentStatus.ACTIVE, date).stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    public List<EmployeeSummary> findAllEmployees() {
        return employeeRepository.findAllWithDepartment().stream()
                .map(this::toSummary)
                .toList();
    }

    private EmployeeSummary toSummary(Employee e) {
        Department dept = e.getDepartment();
        return new EmployeeSummary(
                e.getId(),
                e.getEmployeeCode(),
                e.getUsername(),
                e.getName(),
                e.getEmail(),
                e.isEnabled(),
                e.getEmploymentStatus(),
                e.getHireDate(),
                e.getTerminationDate(),
                dept != null ? dept.getId() : null,
                dept != null ? dept.getName() : null,
                dept != null ? dept.getCode() : null,
                e.getRole()
        );
    }
}
