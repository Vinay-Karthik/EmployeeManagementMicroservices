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
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_by VARCHAR(50) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(50) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT pk_salary_structures PRIMARY KEY (id),
    CONSTRAINT uk_salary_structures_employee UNIQUE (employee_id)
);

CREATE TABLE payslips (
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
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_by VARCHAR(50) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(50) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT pk_payslips PRIMARY KEY (id),
    CONSTRAINT uk_payslips_employee_year_month UNIQUE (employee_id, pay_year, pay_month)
);

CREATE INDEX idx_payslips_employee ON payslips (employee_id);
CREATE INDEX idx_payslips_year_month ON payslips (pay_year, pay_month);
