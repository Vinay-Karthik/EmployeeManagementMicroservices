package org.example.leave.service;

import lombok.extern.slf4j.Slf4j;
import org.example.leave.client.AttendanceHolidayClient;
import org.example.leave.client.EmployeeServiceClient;
import org.example.leave.dto.*;
import org.example.leave.entity.*;
import org.example.leave.event.LeaveDecisionEvent;
import org.example.leave.exception.ResourceNotFoundException;
import org.example.leave.mapper.LeaveMapper;
import org.example.leave.repository.LeaveBalanceRepository;
import org.example.leave.repository.LeavePolicyRepository;
import org.example.leave.repository.LeaveRequestRepository;
import org.example.leave.security.UserPrincipal;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;

@Service
@Transactional
@Slf4j
public class LeaveService {

    private final LeavePolicyRepository leavePolicyRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final EmployeeServiceClient employeeServiceClient;
    private final AttendanceHolidayClient attendanceHolidayClient;
    private final ObjectProvider<KafkaTemplate<String, Object>> kafkaTemplateProvider;
    private final LeaveMapper leaveMapper;
    private final Executor asyncClientExecutor;

    @Value("${leave.kafka.enabled:true}")
    private boolean kafkaEnabled;

    @Value("${topics.leave-decision:leave.decision}")
    private String leaveDecisionTopic;

    public LeaveService(
            LeavePolicyRepository leavePolicyRepository,
            LeaveBalanceRepository leaveBalanceRepository,
            LeaveRequestRepository leaveRequestRepository,
            EmployeeServiceClient employeeServiceClient,
            AttendanceHolidayClient attendanceHolidayClient,
            ObjectProvider<KafkaTemplate<String, Object>> kafkaTemplateProvider,
            LeaveMapper leaveMapper,
            @Qualifier("asyncClientExecutor") Executor asyncClientExecutor) {
        this.leavePolicyRepository = leavePolicyRepository;
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.employeeServiceClient = employeeServiceClient;
        this.attendanceHolidayClient = attendanceHolidayClient;
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.leaveMapper = leaveMapper;
        this.asyncClientExecutor = asyncClientExecutor;
    }

    public LeaveBalanceSummaryDto getBalancesByEmployee(Long employeeId, Integer year, UserPrincipal currentUser) {
        if (!currentUser.isAdmin() && !employeeId.equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to view another employee's leave balances");
        }

        int targetYear = year != null ? year : LocalDate.now().getYear();
        EmployeeSummary employee = employeeServiceClient.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));

        List<LeavePolicy> policies = leavePolicyRepository.findAll();
        for (LeavePolicy policy : policies) {
            getOrCreateBalance(employee.id(), policy.getLeaveType(), targetYear, policy);
        }

        List<LeaveBalanceDto> balances = leaveBalanceRepository
                .findByEmployeeIdAndLeaveYearOrderByLeaveTypeAsc(employee.id(), targetYear)
                .stream()
                .map(leaveMapper::toBalanceDto)
                .toList();

        return new LeaveBalanceSummaryDto(
                employee.id(),
                employee.employeeCode(),
                employee.name(),
                targetYear,
                balances);
    }

    public LeaveRequestDto apply(ApplyLeaveRequest request, UserPrincipal currentUser) {
        Long requestedEmployeeId = request.employeeId();
        final Long targetEmployeeId;
        if (requestedEmployeeId == null) {
            if (currentUser.isAdmin()) {
                throw new IllegalArgumentException("employeeId is required when applying for leave as an admin");
            }
            targetEmployeeId = currentUser.getId();
        } else {
            if (!currentUser.isAdmin() && !requestedEmployeeId.equals(currentUser.getId())) {
                throw new AccessDeniedException("You do not have permission to apply leave for another employee");
            }
            targetEmployeeId = requestedEmployeeId;
        }

        EmployeeSummary employee = employeeServiceClient.findById(targetEmployeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", targetEmployeeId));

        if (!employee.isActiveForWork()) {
            throw new IllegalStateException("Terminated or disabled employees cannot apply for leave");
        }

        LocalDate startDate = request.startDate();
        LocalDate endDate = request.endDate();
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("End date must not be before start date");
        }
        if (request.halfDay() && !startDate.equals(endDate)) {
            throw new IllegalArgumentException("Half-day leave must start and end on the same date");
        }
        if (startDate.getYear() != endDate.getYear()) {
            throw new IllegalArgumentException("Leave requests cannot span across calendar years");
        }

        List<LocalDate> workingDates = getWorkingDates(startDate, endDate);
        if (workingDates.isEmpty()) {
            throw new IllegalArgumentException("Leave request contains no working days (only weekends or holidays)");
        }

        BigDecimal totalDays = request.halfDay()
                ? BigDecimal.valueOf(0.50).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(workingDates.size()).setScale(2, RoundingMode.HALF_UP);

        if (leaveRequestRepository.existsOverlappingRequest(
                employee.id(), startDate, endDate, List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED))) {
            throw new IllegalStateException("Leave request overlaps with an existing pending or approved leave");
        }

        LeavePolicy policy = leavePolicyRepository.findByLeaveType(request.leaveType())
                .orElseThrow(() -> new ResourceNotFoundException("LeavePolicy", "leaveType", request.leaveType()));

        int leaveYear = startDate.getYear();
        LeaveBalance balance = getOrCreateBalance(employee.id(), request.leaveType(), leaveYear, policy);

        if (request.leaveType() != LeaveType.UNPAID && balance.getRemainingDays().compareTo(totalDays) < 0) {
            throw new IllegalStateException("Insufficient " + request.leaveType()
                    + " leave balance: available=" + balance.getRemainingDays() + ", requested=" + totalDays);
        }

        LeaveStatus initialStatus = policy.isRequiresApproval() ? LeaveStatus.PENDING : LeaveStatus.APPROVED;
        if (initialStatus == LeaveStatus.PENDING) {
            balance.setPendingDays(balance.getPendingDays().add(totalDays));
        } else {
            balance.setUsedDays(balance.getUsedDays().add(totalDays));
        }
        leaveBalanceRepository.save(balance);

        Instant decidedAt = initialStatus == LeaveStatus.APPROVED ? Instant.now() : null;

        LeaveRequest leaveRequest = LeaveRequest.builder()
                .employeeId(employee.id())
                .leaveType(request.leaveType())
                .startDate(startDate)
                .endDate(endDate)
                .halfDay(request.halfDay())
                .totalDays(totalDays)
                .reason(trimToNull(request.reason()))
                .status(initialStatus)
                .decidedAt(decidedAt)
                .build();

        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        if (initialStatus == LeaveStatus.APPROVED) {
            publishDecisionEvent(saved, employee, "System", saved.isHalfDay(), workingDates);
        }
        return leaveMapper.toRequestDto(saved, employee, null);
    }

    public LeaveRequestDto approve(Long id, LeaveDecisionRequest request, UserPrincipal currentUser) {
        LeaveRequest leaveRequest = leaveRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("LeaveRequest", "id", id));

        checkCanApproveOrReject(currentUser);

        if (leaveRequest.getStatus() != LeaveStatus.PENDING) {
            throw new IllegalStateException("Only pending leave requests can be approved");
        }

        LeaveBalance balance = leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndLeaveYear(
                        leaveRequest.getEmployeeId(),
                        leaveRequest.getLeaveType(),
                        leaveRequest.getStartDate().getYear())
                .orElseThrow(() -> new ResourceNotFoundException("LeaveBalance", "employeeId", leaveRequest.getEmployeeId()));

        BigDecimal newPending = balance.getPendingDays().subtract(leaveRequest.getTotalDays()).max(BigDecimal.ZERO);
        balance.setPendingDays(newPending);
        balance.setUsedDays(balance.getUsedDays().add(leaveRequest.getTotalDays()));
        leaveBalanceRepository.save(balance);

        leaveRequest.setApproverId(null);
        leaveRequest.setApproverAdminId(currentUser.getId());
        leaveRequest.setApproverName(currentUser.getDisplayName());

        String decisionNotes = request != null ? trimToNull(request.decisionNotes()) : null;

        leaveRequest.setStatus(LeaveStatus.APPROVED);
        leaveRequest.setDecisionNotes(decisionNotes);
        leaveRequest.setDecidedAt(Instant.now());

        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        List<LocalDate> workingDates = getWorkingDates(saved.getStartDate(), saved.getEndDate());

        EmployeeSummary emp = employeeServiceClient.findById(saved.getEmployeeId()).orElse(null);
        publishDecisionEvent(saved, emp, currentUser.getDisplayName(), saved.isHalfDay(), workingDates);
        return leaveMapper.toRequestDto(saved, emp, null);
    }

    public LeaveRequestDto reject(Long id, LeaveDecisionRequest request, UserPrincipal currentUser) {
        LeaveRequest leaveRequest = leaveRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("LeaveRequest", "id", id));

        checkCanApproveOrReject(currentUser);

        if (leaveRequest.getStatus() != LeaveStatus.PENDING) {
            throw new IllegalStateException("Only pending leave requests can be rejected");
        }

        LeaveBalance balance = leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndLeaveYear(
                        leaveRequest.getEmployeeId(),
                        leaveRequest.getLeaveType(),
                        leaveRequest.getStartDate().getYear())
                .orElseThrow(() -> new ResourceNotFoundException("LeaveBalance", "employeeId", leaveRequest.getEmployeeId()));

        BigDecimal newPending = balance.getPendingDays().subtract(leaveRequest.getTotalDays()).max(BigDecimal.ZERO);
        balance.setPendingDays(newPending);
        leaveBalanceRepository.save(balance);

        leaveRequest.setApproverId(null);
        leaveRequest.setApproverAdminId(currentUser.getId());
        leaveRequest.setApproverName(currentUser.getDisplayName());

        String decisionNotes = request != null ? trimToNull(request.decisionNotes()) : null;

        leaveRequest.setStatus(LeaveStatus.REJECTED);
        leaveRequest.setDecisionNotes(decisionNotes);
        leaveRequest.setDecidedAt(Instant.now());

        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        EmployeeSummary emp = employeeServiceClient.findById(saved.getEmployeeId()).orElse(null);
        publishDecisionEvent(saved, emp, currentUser.getDisplayName(), saved.isHalfDay(), List.of());
        return leaveMapper.toRequestDto(saved, emp, null);
    }

    @Transactional(readOnly = true)
    public Page<LeaveRequestDto> getMyRequests(Pageable pageable, UserPrincipal currentUser) {
        return mapPageWithDetails(leaveRequestRepository.findByEmployeeId(currentUser.getId(), pageable));
    }

    @Transactional(readOnly = true)
    public Page<LeaveRequestDto> getAll(Pageable pageable, UserPrincipal currentUser) {
        if (currentUser.isAdmin()) {
            return mapPageWithDetails(leaveRequestRepository.findAll(pageable));
        }
        return mapPageWithDetails(leaveRequestRepository.findByEmployeeId(currentUser.getId(), pageable));
    }

    @Transactional(readOnly = true)
    public boolean hasLeaveRequestsForEmployee(Long employeeId) {
        return leaveRequestRepository.existsByEmployeeId(employeeId)
                || leaveRequestRepository.existsByApproverId(employeeId);
    }

    public void deleteBalancesByEmployeeId(Long employeeId) {
        leaveBalanceRepository.deleteByEmployeeId(employeeId);
    }

    @Transactional(readOnly = true)
    public Set<Long> findApprovedLeaveEmployeeIdsOnDate(LocalDate date) {
        return leaveRequestRepository.findEmployeeIdsWithStatusOnDate(LeaveStatus.APPROVED, date);
    }

    @Transactional(readOnly = true)
    public Set<LeaveType> findUnpaidLeaveTypes() {
        return leavePolicyRepository.findAll().stream()
                .filter(p -> !p.isPaid())
                .map(LeavePolicy::getLeaveType)
                .collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public List<LeaveRequestSummary> findApprovedLeavesOverlapping(LocalDate startDate, LocalDate endDate) {
        return leaveRequestRepository.findByStatusOverlappingRange(LeaveStatus.APPROVED, startDate, endDate).stream()
                .map(lr -> new LeaveRequestSummary(
                        lr.getId(),
                        lr.getEmployeeId(),
                        lr.getLeaveType(),
                        lr.getStartDate(),
                        lr.getEndDate(),
                        lr.isHalfDay(),
                        lr.getStatus()))
                .toList();
    }

    private Page<LeaveRequestDto> mapPageWithDetails(Page<LeaveRequest> page) {
        List<LeaveRequest> content = page.getContent();
        if (content.isEmpty()) {
            return page.map(r -> leaveMapper.toRequestDto(r, null, null));
        }

        Set<Long> employeeIds = new HashSet<>();
        for (LeaveRequest r : content) {
            employeeIds.add(r.getEmployeeId());
            if (r.getApproverId() != null) {
                employeeIds.add(r.getApproverId());
            }
        }

        Map<Long, EmployeeSummary> employeesById = employeeServiceClient.findByIds(employeeIds);

        return page.map(r -> leaveMapper.toRequestDto(
                r,
                employeesById.get(r.getEmployeeId()),
                r.getApproverId() != null ? employeesById.get(r.getApproverId()) : null));
    }

    private void publishDecisionEvent(
            LeaveRequest leaveRequest,
            EmployeeSummary emp,
            String approverName,
            boolean halfDay,
            List<LocalDate> workingDates) {
        if (!kafkaEnabled) {
            log.debug("Kafka publishing disabled; skipping event for leaveRequest {}", leaveRequest.getId());
            return;
        }
        LeaveDecisionEvent payload = LeaveDecisionEvent.builder()
                .leaveRequestId(leaveRequest.getId())
                .employeeId(leaveRequest.getEmployeeId())
                .employeeName(emp != null ? emp.name() : null)
                .employeeEmail(emp != null ? emp.email() : null)
                .leaveType(leaveRequest.getLeaveType())
                .startDate(leaveRequest.getStartDate())
                .endDate(leaveRequest.getEndDate())
                .halfDay(halfDay)
                .workingDates(workingDates)
                .totalDays(leaveRequest.getTotalDays())
                .status(leaveRequest.getStatus())
                .approverName(approverName)
                .decisionNotes(leaveRequest.getDecisionNotes())
                .build();
        String key = String.valueOf(leaveRequest.getId());
        Runnable sendTask = () -> {
            KafkaTemplate<String, Object> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
            if (kafkaTemplate == null) {
                log.warn("KafkaTemplate not available; skipping event for leaveRequest {}", leaveRequest.getId());
                return;
            }
            kafkaTemplate.send(leaveDecisionTopic, key, payload)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish LeaveDecisionEvent for request {}: {}",
                                    leaveRequest.getId(), ex.getMessage());
                        } else {
                            log.info("Published LeaveDecisionEvent for request {} ({}) to topic {}",
                                    leaveRequest.getId(), leaveRequest.getStatus(), leaveDecisionTopic);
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

    private LeaveBalance getOrCreateBalance(Long employeeId, LeaveType leaveType, int year, LeavePolicy policy) {
        return leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndLeaveYear(employeeId, leaveType, year)
                .orElseGet(() -> createBalanceWithCarryForward(employeeId, policy, year));
    }

    private LeaveBalance createBalanceWithCarryForward(Long employeeId, LeavePolicy policy, int year) {
        BigDecimal carryForward = BigDecimal.ZERO;
        if (policy.getCarryForwardMax().compareTo(BigDecimal.ZERO) > 0) {
            Optional<LeaveBalance> previous = leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndLeaveYear(
                    employeeId, policy.getLeaveType(), year - 1);
            if (previous.isPresent()) {
                BigDecimal unused = previous.get().getRemainingDays().max(BigDecimal.ZERO);
                carryForward = unused.min(policy.getCarryForwardMax());
            }
        }

        LeaveBalance created = LeaveBalance.builder()
                .employeeId(employeeId)
                .leaveType(policy.getLeaveType())
                .leaveYear(year)
                .allocatedDays(policy.getAnnualAllowance().add(carryForward).setScale(2, RoundingMode.HALF_UP))
                .usedDays(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                .pendingDays(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                .build();
        return leaveBalanceRepository.save(created);
    }

    private List<LocalDate> getWorkingDates(LocalDate startDate, LocalDate endDate) {
        Set<LocalDate> holidays = attendanceHolidayClient.findHolidayDatesBetween(startDate, endDate);

        List<LocalDate> workingDates = new ArrayList<>();
        for (LocalDate d = startDate; !d.isAfter(endDate); d = d.plusDays(1)) {
            DayOfWeek dow = d.getDayOfWeek();
            if (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY && !holidays.contains(d)) {
                workingDates.add(d);
            }
        }
        return workingDates;
    }

    private void checkCanApproveOrReject(UserPrincipal currentUser) {
        if (!currentUser.isAdmin()) {
            throw new AccessDeniedException("Only admins can approve or reject leave requests");
        }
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

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
