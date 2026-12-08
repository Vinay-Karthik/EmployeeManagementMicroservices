CREATE TABLE leave_policies (
    id BIGINT NOT NULL AUTO_INCREMENT,
    leave_type VARCHAR(30) NOT NULL,
    annual_allowance DECIMAL(5,2) NOT NULL,
    paid BOOLEAN NOT NULL DEFAULT TRUE,
    carry_forward_max DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    requires_approval BOOLEAN NOT NULL DEFAULT TRUE,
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
    CONSTRAINT pk_leave_balances PRIMARY KEY (id),
    CONSTRAINT uk_leave_balances_emp_type_year UNIQUE (employee_id, leave_type, leave_year),
    CONSTRAINT fk_leave_balances_employee FOREIGN KEY (employee_id) REFERENCES employees (id)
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
    decision_notes VARCHAR(500) NULL,
    decided_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_leave_requests PRIMARY KEY (id),
    CONSTRAINT fk_leave_requests_employee FOREIGN KEY (employee_id) REFERENCES employees (id),
    CONSTRAINT fk_leave_requests_approver FOREIGN KEY (approver_id) REFERENCES employees (id)
);

INSERT INTO leave_policies (leave_type, annual_allowance, paid, carry_forward_max, requires_approval) VALUES
('ANNUAL', 20.00, TRUE, 5.00, TRUE),
('SICK', 10.00, TRUE, 0.00, TRUE),
('CASUAL', 5.00, TRUE, 0.00, TRUE),
('UNPAID', 365.00, FALSE, 0.00, TRUE),
('MATERNITY_PATERNITY', 90.00, TRUE, 0.00, TRUE);
