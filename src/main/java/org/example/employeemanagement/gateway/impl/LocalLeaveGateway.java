package org.example.employeemanagement.gateway.impl;

import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.entity.LeavePolicy;
import org.example.employeemanagement.entity.LeaveStatus;
import org.example.employeemanagement.entity.LeaveType;
import org.example.employeemanagement.gateway.LeaveGateway;
import org.example.employeemanagement.gateway.LeaveRequestSummary;
import org.example.employeemanagement.repository.LeaveBalanceRepository;
import org.example.employeemanagement.repository.LeavePolicyRepository;
import org.example.employeemanagement.repository.LeaveRequestRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Transactional
public class LocalLeaveGateway implements LeaveGateway {

    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeavePolicyRepository leavePolicyRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean hasLeaveRequestsForEmployee(Long employeeId) {
        return leaveRequestRepository.existsByEmployeeId(employeeId)
                || leaveRequestRepository.existsByApproverId(employeeId);
    }

    @Override
    public void deleteBalancesByEmployeeId(Long employeeId) {
        leaveBalanceRepository.deleteByEmployeeId(employeeId);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> findApprovedLeaveEmployeeIdsOnDate(LocalDate date) {
        return leaveRequestRepository.findEmployeeIdsWithStatusOnDate(LeaveStatus.APPROVED, date);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<LeaveType> findUnpaidLeaveTypes() {
        return leavePolicyRepository.findAll().stream()
                .filter(p -> !p.isPaid())
                .map(LeavePolicy::getLeaveType)
                .collect(Collectors.toSet());
    }

    @Override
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
}
