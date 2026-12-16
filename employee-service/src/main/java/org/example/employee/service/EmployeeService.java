package org.example.employee.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.employee.dto.*;
import org.example.employee.entity.*;
import org.example.employee.event.EmployeeCreatedEvent;
import org.example.employee.event.EmployeeDeletedEvent;
import org.example.employee.exception.DuplicateResourceException;
import org.example.employee.exception.ResourceNotFoundException;
import org.example.employee.mapper.EmployeeMapper;
import org.example.employee.repository.DepartmentRepository;
import org.example.employee.repository.EmployeeRepository;
import org.example.employee.security.EmployeePrincipal;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final ObjectProvider<KafkaTemplate<String, Object>> kafkaTemplateProvider;
    private final EmployeeMapper employeeMapper;

    @Value("${employee.kafka.enabled:true}")
    private boolean kafkaEnabled;

    @Value("${topics.employee-created:employee.created}")
    private String employeeCreatedTopic;

    @Value("${topics.employee-deleted:employee.deleted}")
    private String employeeDeletedTopic;

    @Transactional(readOnly = true)
    public Page<EmployeeDto> getAll(Pageable pageable, EmployeePrincipal currentUser) {
        if (currentUser.isAdmin()) {
            return employeeRepository.findAllWithDetails(pageable).map(employeeMapper::toDto);
        }
        return employeeRepository.findByIdWithDetails(currentUser.getId(), pageable).map(employeeMapper::toDto);
    }

    @Transactional(readOnly = true)
    public EmployeeDto getById(Long id, EmployeePrincipal currentUser) {
        Employee employee = employeeRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", id));
        if (!currentUser.isAdmin() && !employee.getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to access another user's details");
        }
        return employeeMapper.toDto(employee);
    }

    @CacheEvict(cacheNames = "departments", allEntries = true)
    @Transactional
    public EmployeeDto create(CreateEmployeeRequest request) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String employeeCode = normalizeCode(request.employeeCode());

        if (employeeRepository.existsByUsername(username)) {
            throw new DuplicateResourceException("Username is already taken");
        }
        if (employeeRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("Employee email already exists: " + email);
        }
        if (employeeCode != null && employeeRepository.existsByEmployeeCodeIgnoreCase(employeeCode)) {
            throw new DuplicateResourceException("Employee code already exists: " + employeeCode);
        }

        Department dept = null;
        if (request.departmentId() != null) {
            dept = departmentRepository.findById(request.departmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Department", "id", request.departmentId()));
        }

        EmploymentType employmentType = request.employmentType() != null
                ? request.employmentType()
                : EmploymentType.FULL_TIME;

        Employee e = Employee.builder()
                .employeeCode(employeeCode)
                .username(username)
                .name(request.name().trim())
                .email(email)
                .phone(trimToNull(request.phone()))
                .jobTitle(trimToNull(request.jobTitle()))
                .role(Role.ROLE_EMPLOYEE)
                .employmentType(employmentType)
                .employmentStatus(EmploymentStatus.ACTIVE)
                .enabled(true)
                .hireDate(request.hireDate())
                .department(dept)
                .build();

        Employee savedEmployee = employeeRepository.save(e);
        if (savedEmployee.getEmployeeCode() == null) {
            savedEmployee.setEmployeeCode(String.format("EMP-%05d", savedEmployee.getId()));
            savedEmployee = employeeRepository.save(savedEmployee);
        }

        publishAfterCommit(
                employeeCreatedTopic,
                String.valueOf(savedEmployee.getId()),
                new EmployeeCreatedEvent(
                        savedEmployee.getId(),
                        savedEmployee.getUsername(),
                        savedEmployee.getName(),
                        savedEmployee.getEmail()));

        return employeeMapper.toDto(savedEmployee);
    }

    @CacheEvict(cacheNames = "departments", allEntries = true)
    @Transactional
    public EmployeeDto update(Long id, UpdateEmployeeRequest request) {
        Employee e = employeeRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", id));

        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (employeeRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new DuplicateResourceException("Employee email already exists: " + email);
        }

        String employeeCode = normalizeCode(request.employeeCode());
        if (employeeCode != null && employeeRepository.existsByEmployeeCodeIgnoreCaseAndIdNot(employeeCode, id)) {
            throw new DuplicateResourceException("Employee code already exists: " + employeeCode);
        }

        Department dept = null;
        if (request.departmentId() != null) {
            dept = departmentRepository.findById(request.departmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Department", "id", request.departmentId()));
        }

        if (employeeCode != null) {
            e.setEmployeeCode(employeeCode);
        }
        e.setDepartment(dept);
        e.setName(request.name().trim());
        e.setEmail(email);
        e.setPhone(trimToNull(request.phone()));
        e.setJobTitle(trimToNull(request.jobTitle()));
        e.setHireDate(request.hireDate());
        if (request.employmentType() != null) {
            e.setEmploymentType(request.employmentType());
        }

        Employee saved = employeeRepository.save(e);
        return employeeMapper.toDto(saved);
    }

    @CacheEvict(cacheNames = "departments", allEntries = true)
    @Transactional
    public void delete(Long id) {
        if (!employeeRepository.existsById(id)) {
            throw new ResourceNotFoundException("Employee", "id", id);
        }
        employeeRepository.deleteById(id);
        publishAfterCommit(
                employeeDeletedTopic,
                String.valueOf(id),
                new EmployeeDeletedEvent(id, Instant.now()));
    }

    @Transactional(readOnly = true)
    public EmployeeSummary getSummaryById(Long id) {
        Employee employee = employeeRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", id));
        return employeeMapper.toSummary(employee);
    }

    @Transactional(readOnly = true)
    public List<EmployeeSummary> getSummariesByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return employeeRepository.findAllWithDepartmentByIdIn(ids).stream()
                .map(employeeMapper::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EmployeeSummary> getActiveSummariesOnDate(LocalDate date) {
        return employeeRepository.findActiveEmployeesOnDate(EmploymentStatus.ACTIVE, date).stream()
                .map(employeeMapper::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EmployeeSummary> getAllSummaries() {
        return employeeRepository.findAllWithDepartment().stream()
                .map(employeeMapper::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean existsById(Long id) {
        return employeeRepository.existsById(id);
    }

    private void publishAfterCommit(String topic, String key, Object payload) {
        if (!kafkaEnabled) {
            log.debug("Kafka publishing disabled; skipping {} for key {}", topic, key);
            return;
        }
        Runnable sendTask = () -> {
            KafkaTemplate<String, Object> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
            if (kafkaTemplate == null) {
                log.warn("KafkaTemplate not available; skipping {} for key {}", topic, key);
                return;
            }
            kafkaTemplate.send(topic, key, payload)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish {} for key {}: {}", topic, key, ex.getMessage());
                        } else {
                            log.info("Published {} for key {}", topic, key);
                        }
                    });
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendTask.run();
                }
            });
        } else {
            sendTask.run();
        }
    }

    private String normalizeCode(String code) {
        String trimmed = trimToNull(code);
        if (trimmed == null) {
            return null;
        }
        return trimmed.toUpperCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed;
    }
}
