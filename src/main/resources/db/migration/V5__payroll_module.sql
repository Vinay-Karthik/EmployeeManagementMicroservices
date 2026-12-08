CREATE TABLE salary_structures (
    id BIGINT NOT NULL AUTO_INCREMENT,
    employee_id BIGINT NOT NULL,
    base_salary DECIMAL(12,2) NOT NULL,
    hra DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    allowances DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    standard_deductions DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    tax_rate_percent DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    overtime_hourly_rate DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    effective_from DATE NOT NULL,
    CONSTRAINT pk_salary_structures PRIMARY KEY (id),
    CONSTRAINT uk_salary_structures_employee UNIQUE (employee_id),
    CONSTRAINT fk_salary_structures_employee FOREIGN KEY (employee_id) REFERENCES employees (id)
);

CREATE TABLE payroll_runs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    pay_year INT NOT NULL,
    pay_month INT NOT NULL,
    status VARCHAR(20) NOT NULL,
    total_gross DECIMAL(14,2) NOT NULL DEFAULT 0.00,
    total_deductions DECIMAL(14,2) NOT NULL DEFAULT 0.00,
    total_net DECIMAL(14,2) NOT NULL DEFAULT 0.00,
    employee_count INT NOT NULL DEFAULT 0,
    generated_by VARCHAR(50) NOT NULL,
    generated_at TIMESTAMP(6) NOT NULL,
    finalized_at TIMESTAMP(6) NULL,
    paid_at TIMESTAMP(6) NULL,
    CONSTRAINT pk_payroll_runs PRIMARY KEY (id),
    CONSTRAINT uk_payroll_runs_year_month UNIQUE (pay_year, pay_month)
);

CREATE TABLE payslips (
    id BIGINT NOT NULL AUTO_INCREMENT,
    payroll_run_id BIGINT NOT NULL,
    employee_id BIGINT NOT NULL,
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
    bonus_total DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    gross_pay DECIMAL(12,2) NOT NULL,
    unpaid_deduction DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    standard_deductions DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    tax_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    other_deductions DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    total_deductions DECIMAL(12,2) NOT NULL,
    net_pay DECIMAL(12,2) NOT NULL,
    CONSTRAINT pk_payslips PRIMARY KEY (id),
    CONSTRAINT uk_payslips_run_employee UNIQUE (payroll_run_id, employee_id),
    CONSTRAINT fk_payslips_run FOREIGN KEY (payroll_run_id) REFERENCES payroll_runs (id),
    CONSTRAINT fk_payslips_employee FOREIGN KEY (employee_id) REFERENCES employees (id)
);

CREATE TABLE payroll_adjustments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    payslip_id BIGINT NOT NULL,
    type VARCHAR(20) NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    reason VARCHAR(255) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_payroll_adjustments PRIMARY KEY (id),
    CONSTRAINT fk_payroll_adjustments_payslip FOREIGN KEY (payslip_id) REFERENCES payslips (id)
);
