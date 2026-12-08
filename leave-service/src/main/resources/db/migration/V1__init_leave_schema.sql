CREATE TABLE leave_policies (
    id BIGINT NOT NULL AUTO_INCREMENT,
    leave_type VARCHAR(30) NOT NULL,
    annual_allowance DECIMAL(5,2) NOT NULL,
    paid BOOLEAN NOT NULL DEFAULT TRUE,
    carry_forward_max DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    requires_approval BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_by VARCHAR(50) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(50) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT pk_leave_policies PRIMARY KEY (id),
    CONSTRAINT uk_leave_policies_type UNIQUE (leave_type)
);

CREATE TABLE leave_balances (
    id BIGINT NOT NULL AUTO_INCREMENT,
    employee_id BIGINT NOT NULL,
    leave_type VARCHAR(30) NOT NULL,
    leave_year INT NOT NULL,
    allocated_days DECIMAL(5,2) NOT NULL,
    used_days DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    pending_days DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_by VARCHAR(50) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(50) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT pk_leave_balances PRIMARY KEY (id),
    CONSTRAINT uk_leave_balances_emp_type_year UNIQUE (employee_id, leave_type, leave_year)
);

CREATE TABLE leave_requests (
    id BIGINT NOT NULL AUTO_INCREMENT,
    employee_id BIGINT NOT NULL,
    leave_type VARCHAR(30) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    half_day BOOLEAN NOT NULL DEFAULT FALSE,
    total_days DECIMAL(5,2) NOT NULL,
    reason VARCHAR(500) NULL,
    status VARCHAR(20) NOT NULL,
    approver_id BIGINT NULL,
    approver_admin_id BIGINT NULL,
    decision_notes VARCHAR(500) NULL,
    decided_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_by VARCHAR(50) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(50) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT pk_leave_requests PRIMARY KEY (id)
);

INSERT INTO leave_policies (leave_type, annual_allowance, paid, carry_forward_max, requires_approval) VALUES
('ANNUAL', 20.00, TRUE, 5.00, TRUE),
('SICK', 10.00, TRUE, 0.00, TRUE),
('CASUAL', 5.00, TRUE, 0.00, TRUE),
('UNPAID', 365.00, FALSE, 0.00, TRUE),
('MATERNITY_PATERNITY', 90.00, TRUE, 0.00, TRUE);
