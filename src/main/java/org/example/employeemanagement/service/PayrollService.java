package org.example.employeemanagement.service;

import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.dto.GenerateEmployeePayrollRequest;
import org.example.employeemanagement.dto.PayslipDto;
import org.example.employeemanagement.dto.SalaryStructureDto;
import org.example.employeemanagement.dto.UpsertSalaryStructureRequest;
import org.example.employeemanagement.entity.*;
import org.example.employeemanagement.event.PayslipGeneratedEvent;
import org.example.employeemanagement.exception.ResourceNotFoundException;
import org.example.employeemanagement.mapper.PayrollMapper;
import org.example.employeemanagement.repository.*;
import org.example.employeemanagement.security.EmployeeUserDetails;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class PayrollService {

    private final SalaryStructureRepository salaryStructureRepository;
    private final PayslipRepository payslipRepository;
    private final EmployeeRepository employeeRepository;
    private final HolidayRepository holidayRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final LeavePolicyRepository leavePolicyRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final PayrollCalculator payrollCalculator;
    private final PayrollMapper payrollMapper;

    public SalaryStructureDto upsertSalaryStructure(Long employeeId, UpsertSalaryStructureRequest request) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));

        SalaryStructure structure = salaryStructureRepository.findByEmployeeId(employeeId)
                .orElseGet(() -> SalaryStructure.builder().employee(employee).build());

        structure.setBaseSalary(money(request.getBaseSalary()));
        structure.setHra(moneyOrZero(request.getHra()));
        structure.setAllowances(moneyOrZero(request.getAllowances()));
        structure.setStandardDeductions(moneyOrZero(request.getStandardDeductions()));
        structure.setTaxRatePercent(moneyOrZero(request.getTaxRatePercent()));
        structure.setOvertimeHourlyRate(moneyOrZero(request.getOvertimeHourlyRate()));
        structure.setEffectiveFrom(request.getEffectiveFrom());

        return payrollMapper.toSalaryStructureDto(salaryStructureRepository.save(structure));
    }

    @Transactional(readOnly = true)
    public SalaryStructureDto getSalaryStructure(Long employeeId, EmployeeUserDetails currentUser) {
        if (currentUser.getRole() != Role.ROLE_ADMIN && !employeeId.equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to view another employee's salary structure");
        }
        SalaryStructure structure = salaryStructureRepository.findByEmployeeIdWithDetails(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("SalaryStructure", "employeeId", employeeId));
        return payrollMapper.toSalaryStructureDto(structure);
    }

    public PayslipDto generateEmployeePayroll(
            Long employeeId,
            GenerateEmployeePayrollRequest request,
            EmployeeUserDetails currentUser) {
        if (!employeeRepository.existsById(employeeId)) {
            throw new ResourceNotFoundException("Employee", "id", employeeId);
        }

        SalaryStructure salary = salaryStructureRepository.findByEmployeeIdWithDetails(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("SalaryStructure", "employeeId", employeeId));
        Employee emp = salary.getEmployee();

        int year = request.getYear();
        int month = request.getMonth();
        YearMonth ym = YearMonth.of(year, month);
        LocalDate monthStart = ym.atDay(1);
        LocalDate monthEnd = ym.atEndOfMonth();

        Set<LocalDate> holidays = holidayRepository.findByHolidayDateBetween(monthStart, monthEnd).stream()
                .map(Holiday::getHolidayDate)
                .collect(Collectors.toSet());

        List<LocalDate> workingDatesInMonth = payrollCalculator.getWorkingDates(monthStart, monthEnd, holidays);
        if (workingDatesInMonth.isEmpty()) {
            throw new IllegalStateException("No working days found for " + year + "-" + month);
        }

        final LocalDate activeStart;
        if (emp.getHireDate().isAfter(monthStart)) {
            activeStart = emp.getHireDate();
        } else {
            activeStart = monthStart;
        }

        final LocalDate activeEnd;
        if (emp.getTerminationDate() != null && emp.getTerminationDate().isBefore(monthEnd)) {
            activeEnd = emp.getTerminationDate();
        } else {
            activeEnd = monthEnd;
        }

        if (activeEnd.isBefore(activeStart)) {
            throw new IllegalStateException("Employee has no active days in " + year + "-" + month);
        }

        List<LocalDate> activeWorkingDates = workingDatesInMonth.stream()
                .filter(d -> !d.isBefore(activeStart) && !d.isAfter(activeEnd))
                .toList();
        if (activeWorkingDates.isEmpty()) {
            throw new IllegalStateException("Employee has no active working days in " + year + "-" + month);
        }

        List<Attendance> empAttendances = attendanceRepository
                .findByEmployeeIdAndDateBetween(emp.getId(), activeStart, activeEnd);

        BigDecimal presentDays = BigDecimal.ZERO;
        BigDecimal absentDays = BigDecimal.ZERO;
        long overtimeMinutes = 0;

        for (Attendance a : empAttendances) {
            switch (a.getStatus()) {
                case PRESENT, LATE -> presentDays = presentDays.add(BigDecimal.ONE);
                case HALF_DAY -> presentDays = presentDays.add(PayrollCalculator.halfDayValue());
                case ABSENT -> absentDays = absentDays.add(BigDecimal.ONE);
                case ON_LEAVE, HOLIDAY, WEEKEND -> {
                }
            }
            if (a.getOvertimeMinutes() != null) {
                overtimeMinutes += a.getOvertimeMinutes();
            }
        }

        Set<LeaveType> unpaidLeaveTypes = leavePolicyRepository.findAll().stream()
                .filter(p -> !p.isPaid())
                .map(LeavePolicy::getLeaveType)
                .collect(Collectors.toSet());

        List<LeaveRequest> unpaidLeaves = leaveRequestRepository
                .findByStatusOverlappingRange(LeaveStatus.APPROVED, monthStart, monthEnd)
                .stream()
                .filter(lr -> lr.getEmployee().getId().equals(emp.getId()))
                .filter(lr -> unpaidLeaveTypes.contains(lr.getLeaveType()))
                .toList();

        BigDecimal unpaidLeaveDays = calculateUnpaidLeaveDays(
                unpaidLeaves,
                activeWorkingDates,
                activeStart,
                activeEnd);

        Payslip payslip = payslipRepository.findByEmployeeIdAndPayYearAndPayMonth(emp.getId(), year, month)
                .orElseGet(() -> Payslip.builder()
                        .employee(emp)
                        .payYear(year)
                        .payMonth(month)
                        .build());

        payrollCalculator.populatePayslip(
                payslip,
                salary,
                workingDatesInMonth.size(),
                activeWorkingDates.size(),
                presentDays,
                absentDays,
                unpaidLeaveDays,
                overtimeMinutes,
                currentUser.getUsername());

        Payslip saved = payslipRepository.save(payslip);

        eventPublisher.publishEvent(PayslipGeneratedEvent.builder()
                .payslipId(saved.getId())
                .employeeId(emp.getId())
                .employeeName(emp.getName())
                .employeeEmail(emp.getEmail())
                .year(year)
                .month(month)
                .grossPay(saved.getGrossPay())
                .totalDeductions(saved.getTotalDeductions())
                .netPay(saved.getNetPay())
                .build());

        return payrollMapper.toPayslipDto(saved);
    }

    @Transactional(readOnly = true)
    public Page<PayslipDto> getPayslipsByEmployeeId(Long employeeId, Integer year, Integer month,
                Pageable pageable, EmployeeUserDetails currentUser) {
        if (currentUser.getRole() != Role.ROLE_ADMIN && !employeeId.equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to view another employee's payslips");
        }
        if (!employeeRepository.existsById(employeeId)) {
            throw new ResourceNotFoundException("Employee", "id", employeeId);
        }
        return payslipRepository.findByEmployeeIdWithDetails(employeeId, year, month, pageable)
                .map(payrollMapper::toPayslipDto);
    }

    @Transactional(readOnly = true)
    public Page<PayslipDto> getAllPayslips(Integer year, Integer month, Pageable pageable) {
        return payslipRepository.findAllWithDetails(year, month, pageable)
                .map(payrollMapper::toPayslipDto);
    }

    private BigDecimal calculateUnpaidLeaveDays(List<LeaveRequest> unpaidLeaves,
            List<LocalDate> activeWorkingDates, LocalDate activeStart, LocalDate activeEnd) {
        BigDecimal total = BigDecimal.ZERO;
        Set<LocalDate> activeWorkingSet = new HashSet<>(activeWorkingDates);

        for (LeaveRequest leave : unpaidLeaves) {
            if (leave.isHalfDay()) {
                if (!leave.getStartDate().isBefore(activeStart)
                        && !leave.getStartDate().isAfter(activeEnd)
                        && activeWorkingSet.contains(leave.getStartDate())) {
                    total = total.add(PayrollCalculator.halfDayValue());
                }
            } else {
                LocalDate overlapStart = activeStart;
                if (leave.getStartDate().isAfter(activeStart)) {
                    overlapStart = leave.getStartDate();
                }
                LocalDate overlapEnd = activeEnd;
                if (leave.getEndDate().isBefore(activeEnd)) {
                    overlapEnd = leave.getEndDate();
                }
                for (LocalDate d : activeWorkingDates) {
                    if (!d.isBefore(overlapStart) && !d.isAfter(overlapEnd)) {
                        total = total.add(BigDecimal.ONE);
                    }
                }
            }
        }
        return total;
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal moneyOrZero(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return money(value);
    }
}
