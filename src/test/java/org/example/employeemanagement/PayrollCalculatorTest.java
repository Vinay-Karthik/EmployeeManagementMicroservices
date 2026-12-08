package org.example.employeemanagement;

import org.example.employeemanagement.entity.*;
import org.example.employeemanagement.service.PayrollCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PayrollCalculatorTest {

    private final PayrollCalculator calculator = new PayrollCalculator();

    @Test
    void workingDatesExcludeWeekendsAndHolidays() {
        var dates = calculator.getWorkingDates(
                LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 11, 30),
                Set.of(LocalDate.of(2026, 11, 26)));

        assertEquals(20, dates.size());
    }

    @Test
    void fullMonthWithOvertimeAbsenceUnpaidLeaveAndFlatTaxCalculatesAccurately() {
        Employee emp = Employee.builder().id(10L).name("Alice").build();
        SalaryStructure salary = SalaryStructure.builder()
                .employee(emp)
                .baseSalary(new BigDecimal("5000.00"))
                .hra(new BigDecimal("1000.00"))
                .allowances(new BigDecimal("500.00"))
                .standardDeductions(new BigDecimal("200.00"))
                .taxRatePercent(new BigDecimal("10.00"))
                .overtimeHourlyRate(new BigDecimal("50.00"))
                .effectiveFrom(LocalDate.of(2025, 1, 1))
                .build();

        Payslip p = calculator.calculatePayslip(
                emp,
                salary,
                2026,
                11,
                20,
                20,
                new BigDecimal("18.00"),
                new BigDecimal("1.00"),
                new BigDecimal("1.00"),
                120,
                "admin");

        assertEquals(new BigDecimal("5000.00"), p.getProratedBaseSalary());
        assertEquals(new BigDecimal("2.00"), p.getOvertimeHours());
        assertEquals(new BigDecimal("100.00"), p.getOvertimePay());
        assertEquals(new BigDecimal("6600.00"), p.getGrossPay());
        // Daily rate = 6500 / 20 = 325.00 * 2 unpaid days = 650.00
        assertEquals(new BigDecimal("650.00"), p.getUnpaidDeduction());
        // Taxable = 6600 - 650 = 5950 -> 10% = 595.00
        assertEquals(new BigDecimal("595.00"), p.getTaxAmount());
        // Total deductions = 650 + 200 + 595 = 1445.00
        assertEquals(new BigDecimal("1445.00"), p.getTotalDeductions());
        // Net = 6600 - 1445 = 5155.00
        assertEquals(new BigDecimal("5155.00"), p.getNetPay());
    }

    @Test
    void midMonthHireProratesFixedComponentsAndStandardDeductionsByWorkingDayRatio() {
        Employee emp = Employee.builder().id(11L).name("Bob").build();
        SalaryStructure salary = SalaryStructure.builder()
                .employee(emp)
                .baseSalary(new BigDecimal("4000.00"))
                .hra(new BigDecimal("1000.00"))
                .allowances(new BigDecimal("1000.00"))
                .standardDeductions(new BigDecimal("200.00"))
                .taxRatePercent(new BigDecimal("10.00"))
                .overtimeHourlyRate(new BigDecimal("0.00"))
                .effectiveFrom(LocalDate.of(2026, 11, 16))
                .build();

        // 10 / 20 active working days = 0.50 ratio
        Payslip p = calculator.calculatePayslip(
                emp, salary, 2026, 11, 20, 10,
                new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO, 0, "admin");

        assertEquals(new BigDecimal("2000.00"), p.getProratedBaseSalary());
        assertEquals(new BigDecimal("500.00"), p.getHra());
        assertEquals(new BigDecimal("500.00"), p.getAllowances());
        assertEquals(new BigDecimal("100.00"), p.getStandardDeductions());
        assertEquals(new BigDecimal("3000.00"), p.getGrossPay());
        assertEquals(new BigDecimal("300.00"), p.getTaxAmount());
        assertEquals(new BigDecimal("400.00"), p.getTotalDeductions());
        assertEquals(new BigDecimal("2600.00"), p.getNetPay());
    }

    @Test
    void netPayFloorsAtZeroWhenDeductionsExceedGross() {
        Employee emp = Employee.builder().id(12L).name("Carol").build();
        SalaryStructure salary = SalaryStructure.builder()
                .employee(emp)
                .baseSalary(new BigDecimal("1000.00"))
                .hra(BigDecimal.ZERO)
                .allowances(BigDecimal.ZERO)
                .standardDeductions(new BigDecimal("1500.00"))
                .taxRatePercent(BigDecimal.ZERO)
                .overtimeHourlyRate(BigDecimal.ZERO)
                .effectiveFrom(LocalDate.of(2025, 1, 1))
                .build();

        Payslip p = calculator.calculatePayslip(
                emp, salary, 2026, 11, 20, 20,
                new BigDecimal("20.00"), BigDecimal.ZERO, BigDecimal.ZERO, 0, "admin");

        assertEquals(new BigDecimal("1000.00"), p.getGrossPay());
        assertEquals(new BigDecimal("0.00"), p.getNetPay());
    }
}
