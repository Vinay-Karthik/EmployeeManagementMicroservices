package org.example.payroll.service;

import lombok.extern.slf4j.Slf4j;
import org.example.payroll.client.AttendanceServiceClient;
import org.example.payroll.client.EmployeeServiceClient;
import org.example.payroll.client.LeaveServiceClient;
import org.example.payroll.dto.*;
import org.example.payroll.entity.LeaveType;
import org.example.payroll.entity.Payslip;
import org.example.payroll.entity.SalaryStructure;
import org.example.payroll.event.PayslipGeneratedEvent;
import org.example.payroll.exception.ResourceNotFoundException;
import org.example.payroll.mapper.PayrollMapper;
import org.example.payroll.repository.PayslipRepository;
import org.example.payroll.repository.SalaryStructureRepository;
import org.example.payroll.security.UserPrincipal;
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
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

@Service
@Transactional
@Slf4j
public class PayrollService {

    private final SalaryStructureRepository salaryStructureRepository;
    private final PayslipRepository payslipRepository;
    private final EmployeeServiceClient employeeServiceClient;
    private final AttendanceServiceClient attendanceServiceClient;
    private final LeaveServiceClient leaveServiceClient;
    private final ObjectProvider<KafkaTemplate<String, Object>> kafkaTemplateProvider;
    private final PayrollCalculator payrollCalculator;
    private final PayrollMapper payrollMapper;
    private final Executor asyncClientExecutor;

    @Value("${payroll.kafka.enabled:true}")
    private boolean kafkaEnabled;

    @Value("${topics.payslip-generated:payslip.generated}")
    private String payslipGeneratedTopic;

    public PayrollService(
            SalaryStructureRepository salaryStructureRepository,
            PayslipRepository payslipRepository,
            EmployeeServiceClient employeeServiceClient,
            AttendanceServiceClient attendanceServiceClient,
            LeaveServiceClient leaveServiceClient,
            ObjectProvider<KafkaTemplate<String, Object>> kafkaTemplateProvider,
            PayrollCalculator payrollCalculator,
            PayrollMapper payrollMapper,
            @Qualifier("asyncClientExecutor") Executor asyncClientExecutor) {
        this.salaryStructureRepository = salaryStructureRepository;
        this.payslipRepository = payslipRepository;
        this.employeeServiceClient = employeeServiceClient;
        this.attendanceServiceClient = attendanceServiceClient;
        this.leaveServiceClient = leaveServiceClient;
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.payrollCalculator = payrollCalculator;
        this.payrollMapper = payrollMapper;
        this.asyncClientExecutor = asyncClientExecutor;
    }

    public SalaryStructureDto upsertSalaryStructure(Long employeeId, UpsertSalaryStructureRequest request) {
        EmployeeSummary employee = employeeServiceClient.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));

        SalaryStructure structure = salaryStructureRepository.findByEmployeeId(employeeId)
                .orElseGet(() -> SalaryStructure.builder().employeeId(employee.id()).build());

        structure.setBaseSalary(money(request.baseSalary()));
        structure.setHra(moneyOrZero(request.hra()));
        structure.setAllowances(moneyOrZero(request.allowances()));
        structure.setStandardDeductions(moneyOrZero(request.standardDeductions()));
        structure.setTaxRatePercent(moneyOrZero(request.taxRatePercent()));
        structure.setOvertimeHourlyRate(moneyOrZero(request.overtimeHourlyRate()));
        structure.setEffectiveFrom(request.effectiveFrom());

        return payrollMapper.toSalaryStructureDto(salaryStructureRepository.save(structure), employee);
    }

    @Transactional(readOnly = true)
    public SalaryStructureDto getSalaryStructure(Long employeeId, UserPrincipal currentUser) {
        if (!currentUser.isAdmin() && !employeeId.equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to view another employee's salary structure");
        }
        SalaryStructure structure = salaryStructureRepository.findByEmployeeId(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("SalaryStructure", "employeeId", employeeId));
        EmployeeSummary employee = employeeServiceClient.findById(employeeId).orElse(null);
        return payrollMapper.toSalaryStructureDto(structure, employee);
    }

    public PayslipDto generateEmployeePayroll(
            Long employeeId,
            GenerateEmployeePayrollRequest request,
            UserPrincipal currentUser) {
        EmployeeSummary emp = employeeServiceClient.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));

        SalaryStructure salary = salaryStructureRepository.findByEmployeeId(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("SalaryStructure", "employeeId", employeeId));

        int year = request.year();
        int month = request.month();
        YearMonth ym = YearMonth.of(year, month);
        LocalDate monthStart = ym.atDay(1);
        LocalDate monthEnd = ym.atEndOfMonth();

        final LocalDate activeStart = emp.hireDate().isAfter(monthStart) ? emp.hireDate() : monthStart;
        final LocalDate activeEnd = (emp.terminationDate() != null && emp.terminationDate().isBefore(monthEnd))
                ? emp.terminationDate() : monthEnd;

        if (activeEnd.isBefore(activeStart)) {
            throw new IllegalStateException("Employee has no active days in " + year + "-" + month);
        }

        CompletableFuture<Set<LocalDate>> holidaysFuture = CompletableFuture.supplyAsync(
                () -> attendanceServiceClient.findHolidayDatesBetween(monthStart, monthEnd), asyncClientExecutor);
        CompletableFuture<List<AttendanceRecordSummary>> attendanceFuture = CompletableFuture.supplyAsync(
                () -> attendanceServiceClient.findByEmployeeIdAndDateBetween(emp.id(), activeStart, activeEnd),
                asyncClientExecutor);
        CompletableFuture<Set<LeaveType>> unpaidTypesFuture = CompletableFuture.supplyAsync(
                leaveServiceClient::findUnpaidLeaveTypes, asyncClientExecutor);
        CompletableFuture<List<LeaveRequestSummary>> approvedLeavesFuture = CompletableFuture.supplyAsync(
                () -> leaveServiceClient.findApprovedLeavesOverlapping(monthStart, monthEnd), asyncClientExecutor);

        Set<LocalDate> holidays = joinFuture(holidaysFuture);

        List<LocalDate> workingDatesInMonth = payrollCalculator.getWorkingDates(monthStart, monthEnd, holidays);
        if (workingDatesInMonth.isEmpty()) {
            throw new IllegalStateException("No working days found for " + year + "-" + month);
        }

        List<LocalDate> activeWorkingDates = workingDatesInMonth.stream()
                .filter(d -> !d.isBefore(activeStart) && !d.isAfter(activeEnd))
                .toList();
        if (activeWorkingDates.isEmpty()) {
            throw new IllegalStateException("Employee has no active working days in " + year + "-" + month);
        }

        List<AttendanceRecordSummary> empAttendances = joinFuture(attendanceFuture);
        Set<LeaveType> unpaidLeaveTypes = joinFuture(unpaidTypesFuture);
        List<LeaveRequestSummary> approvedLeaves = joinFuture(approvedLeavesFuture);

        return buildAndSavePayslip(
                emp,
                salary,
                year,
                month,
                activeStart,
                activeEnd,
                workingDatesInMonth.size(),
                activeWorkingDates,
                empAttendances,
                unpaidLeaveTypes,
                approvedLeaves,
                currentUser.getUsername());
    }

    private PayslipDto buildAndSavePayslip(
            EmployeeSummary emp,
            SalaryStructure salary,
            int year,
            int month,
            LocalDate activeStart,
            LocalDate activeEnd,
            int workingDaysInMonth,
            List<LocalDate> activeWorkingDates,
            List<AttendanceRecordSummary> empAttendances,
            Set<LeaveType> unpaidLeaveTypes,
            List<LeaveRequestSummary> approvedLeaves,
            String generatedBy) {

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

        List<LeaveRequestSummary> unpaidLeaves = approvedLeaves.stream()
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
                workingDaysInMonth,
                activeWorkingDates.size(),
                presentDays,
                absentDays,
                unpaidLeaveDays,
                overtimeMinutes,
                generatedBy);

        Payslip saved = payslipRepository.save(payslip);

        publishPayslipGeneratedEvent(PayslipGeneratedEvent.builder()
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

    private void publishPayslipGeneratedEvent(PayslipGeneratedEvent payload) {
        if (!kafkaEnabled) {
            log.debug("Kafka publishing disabled; skipping event for payslip {}", payload.getPayslipId());
            return;
        }
        String key = String.valueOf(payload.getPayslipId());
        Runnable sendTask = () -> {
            KafkaTemplate<String, Object> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
            if (kafkaTemplate == null) {
                log.warn("KafkaTemplate not available; skipping event for payslip {}", payload.getPayslipId());
                return;
            }
            kafkaTemplate.send(payslipGeneratedTopic, key, payload)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish PayslipGeneratedEvent for payslip {}: {}",
                                    payload.getPayslipId(), ex.getMessage());
                        } else {
                            log.info("Published PayslipGeneratedEvent for payslip {} ({}-{}) to topic {}",
                                    payload.getPayslipId(), payload.getYear(), payload.getMonth(), payslipGeneratedTopic);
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

    @Transactional(readOnly = true)
    public Page<PayslipDto> getPayslipsByEmployeeId(Long employeeId, Integer year, Integer month,
                                                    Pageable pageable, UserPrincipal currentUser) {
        if (!currentUser.isAdmin() && !employeeId.equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to view another employee's payslips");
        }
        EmployeeSummary emp = employeeServiceClient.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", employeeId));
        return payslipRepository.findByEmployeeIdFiltered(employeeId, year, month, pageable)
                .map(p -> payrollMapper.toPayslipDto(p, emp));
    }

    @Transactional(readOnly = true)
    public boolean hasPayslipsForEmployee(Long employeeId) {
        return payslipRepository.existsByEmployeeId(employeeId);
    }

    public void deleteSalaryStructureByEmployeeId(Long employeeId) {
        salaryStructureRepository.deleteByEmployeeId(employeeId);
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
                LocalDate overlapStart = leave.startDate().isAfter(activeStart) ? leave.startDate() : activeStart;
                LocalDate overlapEnd = leave.endDate().isBefore(activeEnd) ? leave.endDate() : activeEnd;
                for (LocalDate d : activeWorkingDates) {
                    if (!d.isBefore(overlapStart) && !d.isAfter(overlapEnd)) {
                        total = total.add(BigDecimal.ONE);
                    }
                }
            }
        }
        return total;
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
