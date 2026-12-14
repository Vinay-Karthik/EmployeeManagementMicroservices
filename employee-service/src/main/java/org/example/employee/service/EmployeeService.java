package org.example.employee.service;

import org.example.employee.client.AuthServiceClient;
import org.example.employee.client.EmployeeLifecycleCheckClient;
import org.example.employee.dto.*;
import org.example.employee.entity.*;
import org.example.employee.event.EmployeeCreatedEvent;
import org.example.employee.event.EmployeeCredentialSyncEvent;
import org.example.employee.event.EmployeeDeletedEvent;
import org.example.employee.exception.DuplicateResourceException;
import org.example.employee.exception.ResourceNotFoundException;
import org.example.employee.mapper.EmployeeMapper;
import org.example.employee.repository.DepartmentRepository;
import org.example.employee.repository.EmployeeRepository;
import org.example.employee.security.EmployeePrincipal;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

@Service
@Transactional
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final AuthServiceClient authServiceClient;
    private final EmployeeLifecycleCheckClient lifecycleCheckClient;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final EmployeeMapper employeeMapper;
    private final Executor asyncClientExecutor;

    public EmployeeService(
            EmployeeRepository employeeRepository,
            DepartmentRepository departmentRepository,
            AuthServiceClient authServiceClient,
            EmployeeLifecycleCheckClient lifecycleCheckClient,
            PasswordEncoder passwordEncoder,
            ApplicationEventPublisher eventPublisher,
            EmployeeMapper employeeMapper,
            @Qualifier("asyncClientExecutor") Executor asyncClientExecutor) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.authServiceClient = authServiceClient;
        this.lifecycleCheckClient = lifecycleCheckClient;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
        this.employeeMapper = employeeMapper;
        this.asyncClientExecutor = asyncClientExecutor;
    }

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
        String username = request.getUsername().trim();
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        String employeeCode = normalizeCode(request.getEmployeeCode());

        if (employeeRepository.existsByUsername(username) || authServiceClient.existsByUsername(username)) {
            throw new DuplicateResourceException("Username is already taken");
        }
        if (employeeRepository.existsByEmailIgnoreCase(email) || authServiceClient.existsByEmail(email)) {
            throw new DuplicateResourceException("Employee email already exists: " + email);
        }
        if (employeeCode != null && employeeRepository.existsByEmployeeCodeIgnoreCase(employeeCode)) {
            throw new DuplicateResourceException("Employee code already exists: " + employeeCode);
        }

        Department dept = null;
        if (request.getDepartmentId() != null) {
            dept = departmentRepository.findById(request.getDepartmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Department", "id", request.getDepartmentId()));
        }

        EmploymentType employmentType = request.getEmploymentType() != null
                ? request.getEmploymentType()
                : EmploymentType.FULL_TIME;

        Employee e = Employee.builder()
                .employeeCode(employeeCode)
                .username(username)
                .name(request.getName().trim())
                .email(email)
                .phone(trimToNull(request.getPhone()))
                .jobTitle(trimToNull(request.getJobTitle()))
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.ROLE_EMPLOYEE)
                .employmentType(employmentType)
                .employmentStatus(EmploymentStatus.ACTIVE)
                .enabled(true)
                .hireDate(request.getHireDate())
                .department(dept)
                .build();

        Employee savedEmployee = employeeRepository.save(e);
        if (savedEmployee.getEmployeeCode() == null) {
            savedEmployee.setEmployeeCode(String.format("EMP-%05d", savedEmployee.getId()));
            savedEmployee = employeeRepository.save(savedEmployee);
        }

        authServiceClient.syncCredential(
                savedEmployee.getId(),
                savedEmployee.getUsername(),
                savedEmployee.getEmail(),
                savedEmployee.getPassword(),
                savedEmployee.isEnabled(),
                savedEmployee.getTokenVersion()
        );

        eventPublisher.publishEvent(new EmployeeCreatedEvent(
                savedEmployee.getId(),
                savedEmployee.getUsername(),
                savedEmployee.getName(),
                savedEmployee.getEmail()
        ));

        return employeeMapper.toDto(savedEmployee);
    }

    @CacheEvict(cacheNames = "departments", allEntries = true)
    @Transactional
    public EmployeeDto assignDepartment(AssignDepartmentRequest request) {
        Employee employee = employeeRepository.findByIdWithDetails(request.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", request.getEmployeeId()));

        Department department = departmentRepository.findById(request.getDepartmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Department", "id", request.getDepartmentId()));

        employee.setDepartment(department);
        return employeeMapper.toDto(employeeRepository.save(employee));
    }

    @CacheEvict(cacheNames = "departments", allEntries = true)
    @Transactional
    public EmployeeDto update(Long id, UpdateEmployeeRequest request) {
        Employee e = employeeRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", id));

        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        boolean emailChanged = !email.equalsIgnoreCase(e.getEmail());
        if (employeeRepository.existsByEmailIgnoreCaseAndIdNot(email, id)
                || (emailChanged && authServiceClient.existsByEmail(email))) {
            throw new DuplicateResourceException("Employee email already exists: " + email);
        }

        String employeeCode = normalizeCode(request.getEmployeeCode());
        if (employeeCode != null && employeeRepository.existsByEmployeeCodeIgnoreCaseAndIdNot(employeeCode, id)) {
            throw new DuplicateResourceException("Employee code already exists: " + employeeCode);
        }

        Department dept = null;
        if (request.getDepartmentId() != null) {
            dept = departmentRepository.findById(request.getDepartmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Department", "id", request.getDepartmentId()));
        }

        if (employeeCode != null) {
            e.setEmployeeCode(employeeCode);
        }
        e.setDepartment(dept);
        e.setName(request.getName().trim());
        e.setEmail(email);
        e.setPhone(trimToNull(request.getPhone()));
        e.setJobTitle(trimToNull(request.getJobTitle()));
        e.setHireDate(request.getHireDate());
        if (request.getEmploymentType() != null) {
            e.setEmploymentType(request.getEmploymentType());
        }

        Employee saved = employeeRepository.save(e);
        if (emailChanged) {
            publishCredentialSyncEvent(saved, null);
        }
        return employeeMapper.toDto(saved);
    }

    @CacheEvict(cacheNames = "departments", allEntries = true)
    @Transactional
    public EmployeeDto updateStatus(Long id, UpdateEmployeeStatusRequest request) {
        Employee e = employeeRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", id));

        EmploymentStatus newStatus = request.getEmploymentStatus();
        e.setEmploymentStatus(newStatus);

        if (newStatus == EmploymentStatus.TERMINATED) {
            e.setEnabled(false);
            e.setTokenVersion(e.getTokenVersion() + 1);
            LocalDate terminationDate = request.getTerminationDate() != null
                    ? request.getTerminationDate()
                    : LocalDate.now();
            e.setTerminationDate(terminationDate);
        } else {
            boolean enabled = request.getEnabled() != null ? request.getEnabled() : true;
            e.setEnabled(enabled);
            if (!enabled) {
                e.setTokenVersion(e.getTokenVersion() + 1);
            }
            if (newStatus == EmploymentStatus.ACTIVE) {
                e.setTerminationDate(null);
            }
        }

        Employee saved = employeeRepository.save(e);
        publishCredentialSyncEvent(saved, null);
        return employeeMapper.toDto(saved);
    }

    @Transactional
    public EmployeeDto updateMyProfile(UpdateProfileRequest request, EmployeePrincipal currentUser) {
        if (currentUser.isAdmin()) {
            throw new AccessDeniedException("Admins must manage their own profile via /admins/me");
        }
        Employee e = employeeRepository.findByIdWithDetails(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", currentUser.getId()));

        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        boolean emailChanged = !email.equalsIgnoreCase(e.getEmail());
        if (employeeRepository.existsByEmailIgnoreCaseAndIdNot(email, e.getId())
                || (emailChanged && authServiceClient.existsByEmail(email))) {
            throw new DuplicateResourceException("Employee email already exists: " + email);
        }

        e.setName(request.getName().trim());
        e.setEmail(email);
        e.setPhone(trimToNull(request.getPhone()));
        Employee saved = employeeRepository.save(e);

        if (emailChanged) {
            publishCredentialSyncEvent(saved, null);
        }
        return employeeMapper.toDto(saved);
    }

    @Transactional
    public void changeMyPassword(ChangePasswordRequest request, EmployeePrincipal currentUser) {
        if (currentUser.isAdmin()) {
            throw new AccessDeniedException("Admins should change their password via /auth/change-password");
        }
        Employee e = employeeRepository.findByIdWithDetails(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", currentUser.getId()));

        if (!passwordEncoder.matches(request.getCurrentPassword(), e.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        String encodedNewPassword = passwordEncoder.encode(request.getNewPassword());
        e.setPassword(encodedNewPassword);
        e.setTokenVersion(e.getTokenVersion() + 1);
        Employee saved = employeeRepository.save(e);

        publishCredentialSyncEvent(saved, encodedNewPassword);
    }

    @CacheEvict(cacheNames = "departments", allEntries = true)
    @Transactional
    public void delete(Long id) {
        if (!employeeRepository.existsById(id)) {
            throw new ResourceNotFoundException("Employee", "id", id);
        }
        CompletableFuture<Boolean> hasAttendanceFuture = CompletableFuture.supplyAsync(
                () -> lifecycleCheckClient.hasAttendanceRecords(id), asyncClientExecutor);
        CompletableFuture<Boolean> hasLeaveFuture = CompletableFuture.supplyAsync(
                () -> lifecycleCheckClient.hasLeaveRequests(id), asyncClientExecutor);
        CompletableFuture<Boolean> hasPayslipsFuture = CompletableFuture.supplyAsync(
                () -> lifecycleCheckClient.hasPayslips(id), asyncClientExecutor);

        joinFuture(CompletableFuture.allOf(hasAttendanceFuture, hasLeaveFuture, hasPayslipsFuture));

        if (Boolean.TRUE.equals(joinFuture(hasAttendanceFuture))) {
            throw new IllegalStateException("Cannot delete employee with attendance records");
        }
        if (Boolean.TRUE.equals(joinFuture(hasLeaveFuture))) {
            throw new IllegalStateException("Cannot delete employee with leave requests");
        }
        if (Boolean.TRUE.equals(joinFuture(hasPayslipsFuture))) {
            throw new IllegalStateException("Cannot delete employee with payroll payslips");
        }

        employeeRepository.deleteById(id);
        eventPublisher.publishEvent(new EmployeeDeletedEvent(id, Instant.now()));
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

    private void publishCredentialSyncEvent(Employee employee, String passwordHash) {
        eventPublisher.publishEvent(EmployeeCredentialSyncEvent.builder()
                .subjectId(employee.getId())
                .username(employee.getUsername())
                .email(employee.getEmail())
                .passwordHash(passwordHash)
                .enabled(employee.isEnabled())
                .tokenVersion(employee.getTokenVersion())
                .updatedAt(Instant.now())
                .build());
    }

    private <T> T joinFuture(CompletableFuture<T> future) {
        try {
            return future.join();
        } catch (CompletionException ex) {
            if (ex.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw ex;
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
