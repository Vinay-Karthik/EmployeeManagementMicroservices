package org.example.employeemanagement.service;

import org.example.employeemanagement.entity.Payslip;
import org.example.employeemanagement.entity.SalaryStructure;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Component
public class PayrollCalculator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal SIXTY = new BigDecimal("60");
    private static final BigDecimal HALF = new BigDecimal("0.50");

    public List<LocalDate> getWorkingDates(LocalDate startDate, LocalDate endDate, Set<LocalDate> holidays) {
        List<LocalDate> workingDates = new ArrayList<>();
        for (LocalDate d = startDate; !d.isAfter(endDate); d = d.plusDays(1)) {
            DayOfWeek dow = d.getDayOfWeek();
            if (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY && !holidays.contains(d)) {
                workingDates.add(d);
            }
        }
        return workingDates;
    }

    public Payslip calculatePayslip(
            Long employeeId,
            SalaryStructure salary,
            int year,
            int month,
            int workingDaysInMonth,
            int activeWorkingDays,
            BigDecimal presentDays,
            BigDecimal absentDays,
            BigDecimal unpaidLeaveDays,
            long overtimeMinutes,
            String generatedBy) {

        Payslip payslip = Payslip.builder()
                .employeeId(employeeId)
                .payYear(year)
                .payMonth(month)
                .build();

        populatePayslip(
                payslip,
                salary,
                workingDaysInMonth,
                activeWorkingDays,
                presentDays,
                absentDays,
                unpaidLeaveDays,
                overtimeMinutes,
                generatedBy);

        return payslip;
    }

    public void populatePayslip(
            Payslip payslip,
            SalaryStructure salary,
            int workingDaysInMonth,
            int activeWorkingDays,
            BigDecimal presentDays,
            BigDecimal absentDays,
            BigDecimal unpaidLeaveDays,
            long overtimeMinutes,
            String generatedBy) {

        BigDecimal ratio = BigDecimal.valueOf(activeWorkingDays)
                .divide(BigDecimal.valueOf(workingDaysInMonth), 6, RoundingMode.HALF_UP);

        BigDecimal proratedBase = salary.getBaseSalary().multiply(ratio).setScale(2, RoundingMode.HALF_UP);
        BigDecimal proratedHra = salary.getHra().multiply(ratio).setScale(2, RoundingMode.HALF_UP);
        BigDecimal proratedAllowances = salary.getAllowances().multiply(ratio).setScale(2, RoundingMode.HALF_UP);
        BigDecimal proratedStdDeductions = salary.getStandardDeductions().multiply(ratio).setScale(2, RoundingMode.HALF_UP);

        BigDecimal overtimeHours = BigDecimal.valueOf(overtimeMinutes)
                .divide(SIXTY, 2, RoundingMode.HALF_UP);
        BigDecimal overtimePay = overtimeHours.multiply(salary.getOvertimeHourlyRate())
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal fullFixedComp = salary.getBaseSalary().add(salary.getHra()).add(salary.getAllowances());
        BigDecimal proratedFixedComp = proratedBase.add(proratedHra).add(proratedAllowances);
        BigDecimal dailyRate = fullFixedComp.divide(BigDecimal.valueOf(workingDaysInMonth), 6, RoundingMode.HALF_UP);
        BigDecimal totalUnpaidDays = absentDays.add(unpaidLeaveDays);
        BigDecimal unpaidDeduction = dailyRate.multiply(totalUnpaidDays)
                .setScale(2, RoundingMode.HALF_UP)
                .min(proratedFixedComp);

        BigDecimal grossPay = proratedBase
                .add(proratedHra)
                .add(proratedAllowances)
                .add(overtimePay)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal taxablePay = grossPay.subtract(unpaidDeduction).max(BigDecimal.ZERO);
        BigDecimal taxAmount = taxablePay.multiply(salary.getTaxRatePercent())
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);

        BigDecimal totalDeductions = unpaidDeduction
                .add(proratedStdDeductions)
                .add(taxAmount)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal netPay = grossPay.subtract(totalDeductions)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        payslip.setWorkingDaysInMonth(workingDaysInMonth);
        payslip.setActiveWorkingDays(activeWorkingDays);
        payslip.setPresentDays(presentDays.setScale(2, RoundingMode.HALF_UP));
        payslip.setAbsentDays(absentDays.setScale(2, RoundingMode.HALF_UP));
        payslip.setUnpaidLeaveDays(unpaidLeaveDays.setScale(2, RoundingMode.HALF_UP));
        payslip.setOvertimeHours(overtimeHours);
        payslip.setBaseSalary(salary.getBaseSalary().setScale(2, RoundingMode.HALF_UP));
        payslip.setProratedBaseSalary(proratedBase);
        payslip.setHra(proratedHra);
        payslip.setAllowances(proratedAllowances);
        payslip.setOvertimePay(overtimePay);
        payslip.setGrossPay(grossPay);
        payslip.setUnpaidDeduction(unpaidDeduction);
        payslip.setStandardDeductions(proratedStdDeductions);
        payslip.setTaxAmount(taxAmount);
        payslip.setTotalDeductions(totalDeductions);
        payslip.setNetPay(netPay);
        payslip.setGeneratedBy(generatedBy);
        payslip.setGeneratedAt(Instant.now());
    }

    public static BigDecimal halfDayValue() {
        return HALF;
    }
}
