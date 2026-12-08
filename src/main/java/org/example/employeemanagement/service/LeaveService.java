package org.example.employeemanagement.service;

import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.dto.*;
import org.example.employeemanagement.entity.*;
import org.example.employeemanagement.event.LeaveDecisionEvent;
import org.example.employeemanagement.exception.ResourceNotFoundException;
import org.example.employeemanagement.gateway.AdminGateway;
import org.example.employeemanagement.gateway.AdminSummary;
import org.example.employeemanagement.gateway.AttendanceGateway;
import org.example.employeemanagement.gateway.EmployeeGateway;
import org.example.employeemanagement.gateway.EmployeeSummary;
import org.example.employeemanagement.gateway.HolidayGateway;
import org.example.employeemanagement.mapper.LeaveMapper;
import org.example.employeemanagement.repository.LeaveBalanceRepository;
import org.example.employeemanagement.repository.LeavePolicyRepository;
import org.example.employeemanagement.repository.LeaveRequestRepository;
import org.example.employeemanagement.security.EmployeeUserDetails;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class LeaveService {

    private final LeavePolicyRepository leavePolicyRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final EmployeeGateway employeeGateway;
    private final AdminGateway adminGateway;
    private final HolidayGateway holidayGateway;
    private final AttendanceGateway attendanceGateway;
    private final ApplicationEventPublisher eventPublisher;
    private final LeaveMapper leaveMapper;

    @Transactional(readOnly = true)
    @Cacheable("leavePolicies")
    public List<LeavePolicyDto> getAllPolicies() {
        return leavePolicyRepository.findAll().stream()
                .map(leaveMapper::toPolicyDto)
                .toList();
    }

    @CacheEvict(cacheNames = "leavePolicies", allEntries = true)
    public LeavePolicyDto updatePolicy(LeaveType leaveType, UpdateLeavePolicyRequest request) {
        LeavePolicy policy = leavePolicyRepository.findByLeaveType(leaveType)
                .orElseThrow(() -> new ResourceNotFoundException("LeavePolicy", "leaveType", leaveType));

        policy.setAnnualAllowance(request.getAnnualAllowance().setScale(2, RoundingMode.HALF_UP));
        policy.setPaid(request.getPaid());
        policy.setCarryForwardMax(request.getCarryForwardMax().setScale(2, RoundingMode.HALF_UP));
        policy.setRequiresApproval(request.getRequiresApproval());

        return leaveMapper.toPolicyDto(leavePolicyRepository.save(policy));
    }

    public LeaveBalanceSummaryDto getBalancesByEmployee(
            Long employeeId,
            Integer year,
            EmployeeUserDetails currentUser) {
        if (currentUser.getRole() != Role.ROLE_ADMIN && !employeeId.equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to view another employee's leave balances");
        }

        int targetYear = LocalDate.now().getYear();
        if (year != null) {
            targetYear = year;
        }
        EmployeeSummary employee = employeeGateway.findById(employeeId)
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

        return LeaveBalanceSummaryDto.builder()
                .employeeId(employee.id())
                .employeeCode(employee.employeeCode())
                .employeeName(employee.name())
                .leaveYear(targetYear)
                .balances(balances)
                .build();
    }

    public int initializeBalancesForYear(Integer year) {
        int targetYear = LocalDate.now().getYear();
        if (year != null) {
            targetYear = year;
        }
        List<LeavePolicy> policies = leavePolicyRepository.findAll();
        List<EmployeeSummary> employees = employeeGateway.findAllEmployees();
        int created = 0;

        for (EmployeeSummary employee : employees) {
            if (!employee.isActiveForWork()) {
                continue;
            }
            for (LeavePolicy policy : policies) {
                if (leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndLeaveYear(
                        employee.id(), policy.getLeaveType(), targetYear).isEmpty()) {
                    createBalanceWithCarryForward(employee.id(), policy, targetYear);
                    created++;
                }
            }
        }
        return created;
    }

    public LeaveRequestDto apply(ApplyLeaveRequest request, EmployeeUserDetails currentUser) {
        Long requestedEmployeeId = request.getEmployeeId();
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

        EmployeeSummary employee = employeeGateway.findById(targetEmployeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", targetEmployeeId));

        if (!employee.isActiveForWork()) {
            throw new IllegalStateException("Terminated or disabled employees cannot apply for leave");
        }

        LocalDate startDate = request.getStartDate();
        LocalDate endDate = request.getEndDate();
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("End date must not be before start date");
        }
        if (request.isHalfDay() && !startDate.equals(endDate)) {
            throw new IllegalArgumentException("Half-day leave must start and end on the same date");
        }
        if (startDate.getYear() != endDate.getYear()) {
            throw new IllegalArgumentException("Leave requests cannot span across calendar years");
        }

        List<LocalDate> workingDates = getWorkingDates(startDate, endDate);
        if (workingDates.isEmpty()) {
            throw new IllegalArgumentException("Leave request contains no working days (only weekends or holidays)");
        }

        BigDecimal totalDays;
        if (request.isHalfDay()) {
            totalDays = BigDecimal.valueOf(0.50).setScale(2, RoundingMode.HALF_UP);
        } else {
            totalDays = BigDecimal.valueOf(workingDates.size()).setScale(2, RoundingMode.HALF_UP);
        }

        if (leaveRequestRepository.existsOverlappingRequest(
                employee.id(), startDate, endDate, List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED))) {
            throw new IllegalStateException("Leave request overlaps with an existing pending or approved leave");
        }

        LeavePolicy policy = leavePolicyRepository.findByLeaveType(request.getLeaveType())
                .orElseThrow(() -> new ResourceNotFoundException("LeavePolicy", "leaveType", request.getLeaveType()));

        int leaveYear = startDate.getYear();
        LeaveBalance balance = getOrCreateBalance(employee.id(), request.getLeaveType(), leaveYear, policy);

        if (request.getLeaveType() != LeaveType.UNPAID && balance.getRemainingDays().compareTo(totalDays) < 0) {
            throw new IllegalStateException("Insufficient " + request.getLeaveType()
                    + " leave balance: available=" + balance.getRemainingDays() + ", requested=" + totalDays);
        }

        LeaveStatus initialStatus = LeaveStatus.APPROVED;
        if (policy.isRequiresApproval()) {
            initialStatus = LeaveStatus.PENDING;
        }
        if (initialStatus == LeaveStatus.PENDING) {
            balance.setPendingDays(balance.getPendingDays().add(totalDays));
        } else {
            balance.setUsedDays(balance.getUsedDays().add(totalDays));
        }
        leaveBalanceRepository.save(balance);

        Instant decidedAt = null;
        if (initialStatus == LeaveStatus.APPROVED) {
            decidedAt = Instant.now();
        }

        LeaveRequest leaveRequest = LeaveRequest.builder()
                .employeeId(employee.id())
                .leaveType(request.getLeaveType())
                .startDate(startDate)
                .endDate(endDate)
                .halfDay(request.isHalfDay())
                .totalDays(totalDays)
                .reason(trimToNull(request.getReason()))
                .status(initialStatus)
                .decidedAt(decidedAt)
                .build();

        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        if (initialStatus == LeaveStatus.APPROVED) {
            attendanceGateway.syncApprovedLeave(saved.getEmployeeId(), saved.getLeaveType(), saved.isHalfDay(), workingDates);
            publishDecisionEvent(saved, employee, "System");
        }
        return leaveMapper.toRequestDto(saved, employee, null, null);
    }

    public LeaveRequestDto approve(Long id, LeaveDecisionRequest request, EmployeeUserDetails currentUser) {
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

        AdminSummary approverAdmin = adminGateway.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Admin", "id", currentUser.getId()));
        leaveRequest.setApproverId(null);
        leaveRequest.setApproverAdminId(approverAdmin.id());

        String decisionNotes = null;
        if (request != null) {
            decisionNotes = trimToNull(request.getDecisionNotes());
        }

        leaveRequest.setStatus(LeaveStatus.APPROVED);
        leaveRequest.setDecisionNotes(decisionNotes);
        leaveRequest.setDecidedAt(Instant.now());

        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        attendanceGateway.syncApprovedLeave(
                saved.getEmployeeId(),
                saved.getLeaveType(),
                saved.isHalfDay(),
                getWorkingDates(saved.getStartDate(), saved.getEndDate()));

        EmployeeSummary emp = employeeGateway.findById(saved.getEmployeeId()).orElse(null);
        publishDecisionEvent(saved, emp, approverAdmin.name());
        return leaveMapper.toRequestDto(saved, emp, null, approverAdmin);
    }

    public LeaveRequestDto reject(Long id, LeaveDecisionRequest request, EmployeeUserDetails currentUser) {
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

        AdminSummary approverAdmin = adminGateway.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Admin", "id", currentUser.getId()));
        leaveRequest.setApproverId(null);
        leaveRequest.setApproverAdminId(approverAdmin.id());

        String decisionNotes = null;
        if (request != null) {
            decisionNotes = trimToNull(request.getDecisionNotes());
        }

        leaveRequest.setStatus(LeaveStatus.REJECTED);
        leaveRequest.setDecisionNotes(decisionNotes);
        leaveRequest.setDecidedAt(Instant.now());

        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        EmployeeSummary emp = employeeGateway.findById(saved.getEmployeeId()).orElse(null);
        publishDecisionEvent(saved, emp, approverAdmin.name());
        return leaveMapper.toRequestDto(saved, emp, null, approverAdmin);
    }

    public LeaveRequestDto cancel(Long id, EmployeeUserDetails currentUser) {
        LeaveRequest leaveRequest = leaveRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("LeaveRequest", "id", id));

        boolean isOwner = !currentUser.isAdmin() && leaveRequest.getEmployeeId().equals(currentUser.getId());
        if (!isOwner && !currentUser.isAdmin()) {
            throw new AccessDeniedException("You do not have permission to cancel this leave request");
        }

        LeaveStatus currentStatus = leaveRequest.getStatus();
        if (currentStatus != LeaveStatus.PENDING && currentStatus != LeaveStatus.APPROVED) {
            throw new IllegalStateException("Only pending or approved leave requests can be cancelled");
        }
        if (currentStatus == LeaveStatus.APPROVED && leaveRequest.getStartDate().isBefore(LocalDate.now())) {
            throw new IllegalStateException("Cannot cancel an approved leave that has already started");
        }

        LeaveBalance balance = leaveBalanceRepository.findByEmployeeIdAndLeaveTypeAndLeaveYear(
                        leaveRequest.getEmployeeId(),
                        leaveRequest.getLeaveType(),
                        leaveRequest.getStartDate().getYear())
                .orElseThrow(() -> new ResourceNotFoundException("LeaveBalance", "employeeId", leaveRequest.getEmployeeId()));

        if (currentStatus == LeaveStatus.PENDING) {
            balance.setPendingDays(balance.getPendingDays().subtract(leaveRequest.getTotalDays()).max(BigDecimal.ZERO));
        } else {
            balance.setUsedDays(balance.getUsedDays().subtract(leaveRequest.getTotalDays()).max(BigDecimal.ZERO));
            attendanceGateway.removeSyncedLeaveAttendance(
                    leaveRequest.getEmployeeId(),
                    leaveRequest.getStartDate(),
                    leaveRequest.getEndDate());
        }
        leaveBalanceRepository.save(balance);

        leaveRequest.setStatus(LeaveStatus.CANCELLED);
        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        return mapSingleWithDetails(saved);
    }

    @Transactional(readOnly = true)
    public Page<LeaveRequestDto> getMyRequests(Pageable pageable, EmployeeUserDetails currentUser) {
        return mapPageWithDetails(leaveRequestRepository.findByEmployeeId(currentUser.getId(), pageable));
    }

    @Transactional(readOnly = true)
    public Page<LeaveRequestDto> getAll(Pageable pageable, EmployeeUserDetails currentUser) {
        if (currentUser.getRole() == Role.ROLE_ADMIN) {
            return mapPageWithDetails(leaveRequestRepository.findAll(pageable));
        }
        return mapPageWithDetails(leaveRequestRepository.findByEmployeeId(currentUser.getId(), pageable));
    }

    private LeaveRequestDto mapSingleWithDetails(LeaveRequest req) {
        EmployeeSummary emp = employeeGateway.findById(req.getEmployeeId()).orElse(null);
        EmployeeSummary approverEmp = req.getApproverId() != null
                ? employeeGateway.findById(req.getApproverId()).orElse(null)
                : null;
        AdminSummary approverAdmin = req.getApproverAdminId() != null
                ? adminGateway.findById(req.getApproverAdminId()).orElse(null)
                : null;
        return leaveMapper.toRequestDto(req, emp, approverEmp, approverAdmin);
    }

    private Page<LeaveRequestDto> mapPageWithDetails(Page<LeaveRequest> page) {
        List<LeaveRequest> content = page.getContent();
        if (content.isEmpty()) {
            return page.map(r -> leaveMapper.toRequestDto(r, null, null, null));
        }

        Set<Long> employeeIds = new HashSet<>();
        Set<Long> adminIds = new HashSet<>();
        for (LeaveRequest r : content) {
            employeeIds.add(r.getEmployeeId());
            if (r.getApproverId() != null) {
                employeeIds.add(r.getApproverId());
            }
            if (r.getApproverAdminId() != null) {
                adminIds.add(r.getApproverAdminId());
            }
        }

        Map<Long, EmployeeSummary> employeesById = employeeGateway.findByIds(employeeIds);
        Map<Long, AdminSummary> adminsById = adminGateway.findByIds(adminIds);

        return page.map(r -> leaveMapper.toRequestDto(
                r,
                employeesById.get(r.getEmployeeId()),
                r.getApproverId() != null ? employeesById.get(r.getApproverId()) : null,
                r.getApproverAdminId() != null ? adminsById.get(r.getApproverAdminId()) : null));
    }

    private void publishDecisionEvent(LeaveRequest leaveRequest, EmployeeSummary emp, String approverName) {
        eventPublisher.publishEvent(LeaveDecisionEvent.builder()
                .leaveRequestId(leaveRequest.getId())
                .employeeId(leaveRequest.getEmployeeId())
                .employeeName(emp != null ? emp.name() : null)
                .employeeEmail(emp != null ? emp.email() : null)
                .leaveType(leaveRequest.getLeaveType())
                .startDate(leaveRequest.getStartDate())
                .endDate(leaveRequest.getEndDate())
                .totalDays(leaveRequest.getTotalDays())
                .status(leaveRequest.getStatus())
                .approverName(approverName)
                .decisionNotes(leaveRequest.getDecisionNotes())
                .build());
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
        Set<LocalDate> holidays = holidayGateway.findHolidayDatesBetween(startDate, endDate);

        List<LocalDate> workingDates = new ArrayList<>();
        for (LocalDate d = startDate; !d.isAfter(endDate); d = d.plusDays(1)) {
            DayOfWeek dow = d.getDayOfWeek();
            if (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY && !holidays.contains(d)) {
                workingDates.add(d);
            }
        }
        return workingDates;
    }

    private void checkCanApproveOrReject(EmployeeUserDetails currentUser) {
        if (!currentUser.isAdmin()) {
            throw new AccessDeniedException("Only admins can approve or reject leave requests");
        }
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
