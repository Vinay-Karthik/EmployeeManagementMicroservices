CREATE TABLE payslips_new (
    id BIGINT NOT NULL AUTO_INCREMENT,
    employee_id BIGINT NOT NULL,
    pay_year INT NOT NULL,
    pay_month INT NOT NULL,
    working_days_in_month INT NOT NULL,
    active_working_days INT NOT NULL,
    present_days DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    absent_days DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    unpaid_leave_days DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    overtime_hours DECIMAL(6,2) NOT NULL DEFAULT 0.00,
    base_salary DECIMAL(12,2) NOT NULL,
    prorated_base_salary DECIMAL(12,2) NOT NULL,
    hra DECIMAL(12,2) NOT NULL,
    allowances DECIMAL(12,2) NOT NULL,
    overtime_pay DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    gross_pay DECIMAL(12,2) NOT NULL,
    unpaid_deduction DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    standard_deductions DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    tax_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    total_deductions DECIMAL(12,2) NOT NULL,
    net_pay DECIMAL(12,2) NOT NULL,
    generated_by VARCHAR(50) NOT NULL,
    generated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_payslips_v7 PRIMARY KEY (id),
    CONSTRAINT uk_payslips_employee_year_month UNIQUE (employee_id, pay_year, pay_month),
    CONSTRAINT fk_payslips_v7_employee FOREIGN KEY (employee_id) REFERENCES employees (id)
);

INSERT INTO payslips_new (
    id,
    employee_id,
    pay_year,
    pay_month,
    working_days_in_month,
    active_working_days,
    present_days,
    absent_days,
    unpaid_leave_days,
    overtime_hours,
    base_salary,
    prorated_base_salary,
    hra,
    allowances,
    overtime_pay,
    gross_pay,
    unpaid_deduction,
    standard_deductions,
    tax_amount,
    total_deductions,
    net_pay,
    generated_by,
    generated_at
)
SELECT
    p.id,
    p.employee_id,
    r.pay_year,
    r.pay_month,
    p.working_days_in_month,
    p.active_working_days,
    p.present_days,
    p.absent_days,
    p.unpaid_leave_days,
    p.overtime_hours,
    p.base_salary,
    p.prorated_base_salary,
    p.hra,
    p.allowances,
    p.overtime_pay,
    p.gross_pay,
    p.unpaid_deduction,
    p.standard_deductions,
    p.tax_amount,
    p.total_deductions,
    p.net_pay,
    r.generated_by,
    r.generated_at
FROM payslips p
INNER JOIN payroll_runs r ON r.id = p.payroll_run_id;

DROP TABLE payroll_adjustments;

DROP TABLE payslips;

DROP TABLE payroll_runs;

ALTER TABLE payslips_new RENAME TO payslips;
