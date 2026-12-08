package org.example.employeemanagement.service;

import lombok.RequiredArgsConstructor;
import org.example.employeemanagement.dto.GenerateEmployeePayrollRequest;
import org.example.employeemanagement.dto.PayslipDto;
import org.example.employeemanagement.dto.SalaryStructureDto;
import org.example.employeemanagement.dto.UpsertSalaryStructureRequest;
import org.example.employeemanagement.entity.*;
import org.example.employeemanagement.event.PayslipGeneratedEvent;
import org.example.employeemanagement.exception.ResourceNotFoundException;
import org.example.employeemanagement.gateway.AttendanceGateway;
import org.example.employeemanagement.gateway.AttendanceRecordSummary;
import org.example.employeemanagement.gateway.EmployeeGateway;
import org.example.employeemanagement.gateway.EmployeeSummary;
import org.example.employeemanagement.gateway.HolidayGateway;
import org.example.employeemanagement.gateway.LeaveGateway;
import org.example.employeemanagement.gateway.LeaveRequestSummary;
import org.example.employeemanagement.mapper.PayrollMapper;
import org.example.employeemanagement.repository.PayslipRepository;
import org.example.employeemanagement.repository.SalaryStructureRepository;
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
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class PayrollService {

    private final SalaryStructureRepository salaryStructureRepository;
    private final PayslipRepository payslipRepository;
    private final EmployeeGateway employeeGateway;
    private final HolidayGateway holidayGateway;
    private final AttendanceGateway attendanceGateway;
    private final LeaveGateway leaveGateway;
    private final ApplicationEventPublisher eventPublisher;
    private final PayrollCalculator payrollCalculator;
    private final PayrollMapper payrollMapper;

    public SalaryStructureDto upsertSalaryStructure(Long employeeId, UpsertSalaryStructureRequest request) {
        EmployeeSummary employee = employeeGateway.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));

        SalaryStructure structure = salaryStructureRepository.findByEmployeeId(employeeId)
                .orElseGet(() -> SalaryStructure.builder().employeeId(employee.id()).build());

        structure.setBaseSalary(money(request.getBaseSalary()));
        structure.setHra(moneyOrZero(request.getHra()));
        structure.setAllowances(moneyOrZero(request.getAllowances()));
        structure.setStandardDeductions(moneyOrZero(request.getStandardDeductions()));
        structure.setTaxRatePercent(moneyOrZero(request.getTaxRatePercent()));
        structure.setOvertimeHourlyRate(moneyOrZero(request.getOvertimeHourlyRate()));
        structure.setEffectiveFrom(request.getEffectiveFrom());

        return payrollMapper.toSalaryStructureDto(salaryStructureRepository.save(structure), employee);
    }

    @Transactional(readOnly = true)
    public SalaryStructureDto getSalaryStructure(Long employeeId, EmployeeUserDetails currentUser) {
        if (currentUser.getRole() != Role.ROLE_ADMIN && !employeeId.equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to view another employee's salary structure");
        }
        SalaryStructure structure = salaryStructureRepository.findByEmployeeId(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("SalaryStructure", "employeeId", employeeId));
        EmployeeSummary employee = employeeGateway.findById(employeeId).orElse(null);
        return payrollMapper.toSalaryStructureDto(structure, employee);
    }

    public PayslipDto generateEmployeePayroll(
            Long employeeId,
            GenerateEmployeePayrollRequest request,
            EmployeeUserDetails currentUser) {
        EmployeeSummary emp = employeeGateway.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));

        SalaryStructure salary = salaryStructureRepository.findByEmployeeId(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("SalaryStructure", "employeeId", employeeId));

        int year = request.getYear();
        int month = request.getMonth();
        YearMonth ym = YearMonth.of(year, month);
        LocalDate monthStart = ym.atDay(1);
        LocalDate monthEnd = ym.atEndOfMonth();

        Set<LocalDate> holidays = holidayGateway.findHolidayDatesBetween(monthStart, monthEnd);

        List<LocalDate> workingDatesInMonth = payrollCalculator.getWorkingDates(monthStart, monthEnd, holidays);
        if (workingDatesInMonth.isEmpty()) {
            throw new IllegalStateException("No working days found for " + year + "-" + month);
        }

        final LocalDate activeStart;
        if (emp.hireDate().isAfter(monthStart)) {
            activeStart = emp.hireDate();
        } else {
            activeStart = monthStart;
        }

        final LocalDate activeEnd;
        if (emp.terminationDate() != null && emp.terminationDate().isBefore(monthEnd)) {
            activeEnd = emp.terminationDate();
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

        List<AttendanceRecordSummary> empAttendances = attendanceGateway
                .findByEmployeeIdAndDateBetween(emp.id(), activeStart, activeEnd);

        BigDecimal presentDays = BigDecimal.ZERO;
        BigDecimal absentDays = BigDecimal.ZERO;
        long overtimeMinutes = 0;

        for (AttendanceRecordSummary a : empAttendances) {
            switch (a.status()) {
                case PRESENT, LATE -> presentDays = presentDays.add(BigDecimal.ONE);
                case HALF_DAY -> presentDays = presentDays.add(PayrollCalculator.halfDayValue());
                case ABSENT -> absentDays = absentDays.add(BigDecimal.ONE);
                case ON_LEAVE, HOLIDAY, WEEKEND -> {
                }
            }
            if (a.overtimeMinutes() != null) {
                overtimeMinutes += a.overtimeMinutes();
            }
        }

        Set<LeaveType> unpaidLeaveTypes = leaveGateway.findUnpaidLeaveTypes();

        List<LeaveRequestSummary> unpaidLeaves = leaveGateway
                .findApprovedLeavesOverlapping(monthStart, monthEnd)
                .stream()
                .filter(lr -> lr.employeeId().equals(emp.id()))
                .filter(lr -> unpaidLeaveTypes.contains(lr.leaveType()))
                .toList();

        BigDecimal unpaidLeaveDays = calculateUnpaidLeaveDays(
                unpaidLeaves,
                activeWorkingDates,
                activeStart,
                activeEnd);

        Payslip payslip = payslipRepository.findByEmployeeIdAndPayYearAndPayMonth(emp.id(), year, month)
                .orElseGet(() -> Payslip.builder()
                        .employeeId(emp.id())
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
                .employeeId(emp.id())
                .employeeName(emp.name())
                .employeeEmail(emp.email())
                .year(year)
                .month(month)
                .grossPay(saved.getGrossPay())
                .totalDeductions(saved.getTotalDeductions())
                .netPay(saved.getNetPay())
                .build());

        return payrollMapper.toPayslipDto(saved, emp);
    }

    @Transactional(readOnly = true)
    public Page<PayslipDto> getPayslipsByEmployeeId(Long employeeId, Integer year, Integer month,
                                                    Pageable pageable, EmployeeUserDetails currentUser) {
        if (currentUser.getRole() != Role.ROLE_ADMIN && !employeeId.equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to view another employee's payslips");
        }
        EmployeeSummary emp = employeeGateway.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));
        return payslipRepository.findByEmployeeIdFiltered(employeeId, year, month, pageable)
                .map(p -> payrollMapper.toPayslipDto(p, emp));
    }

    @Transactional(readOnly = true)
    public Page<PayslipDto> getAllPayslips(Integer year, Integer month, Pageable pageable) {
        Page<Payslip> page = payslipRepository.findAllFiltered(year, month, pageable);
        Set<Long> employeeIds = page.getContent().stream()
                .map(Payslip::getEmployeeId)
                .collect(Collectors.toSet());
        Map<Long, EmployeeSummary> employeesById = employeeGateway.findByIds(employeeIds);
        return page.map(p -> payrollMapper.toPayslipDto(p, employeesById.get(p.getEmployeeId())));
    }

    private BigDecimal calculateUnpaidLeaveDays(List<LeaveRequestSummary> unpaidLeaves,
            List<LocalDate> activeWorkingDates, LocalDate activeStart, LocalDate activeEnd) {
        BigDecimal total = BigDecimal.ZERO;
        Set<LocalDate> activeWorkingSet = new HashSet<>(activeWorkingDates);

        for (LeaveRequestSummary leave : unpaidLeaves) {
            if (leave.halfDay()) {
                if (!leave.startDate().isBefore(activeStart)
                        && !leave.startDate().isAfter(activeEnd)
                        && activeWorkingSet.contains(leave.startDate())) {
                    total = total.add(PayrollCalculator.halfDayValue());
                }
            } else {
                LocalDate overlapStart = activeStart;
                if (leave.startDate().isAfter(activeStart)) {
                    overlapStart = leave.startDate();
                }
                LocalDate overlapEnd = activeEnd;
                if (leave.endDate().isBefore(activeEnd)) {
                    overlapEnd = leave.endDate();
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
