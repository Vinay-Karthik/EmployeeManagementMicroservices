CREATE TABLE admins (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(50) NOT NULL,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(20) NOT NULL DEFAULT 'ROLE_ADMIN',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_admins PRIMARY KEY (id),
    CONSTRAINT uk_admins_username UNIQUE (username),
    CONSTRAINT uk_admins_email UNIQUE (email)
);

ALTER TABLE refresh_tokens
    MODIFY COLUMN employee_id BIGINT NULL;

ALTER TABLE refresh_tokens
    ADD COLUMN admin_id BIGINT NULL;

ALTER TABLE refresh_tokens
    ADD CONSTRAINT fk_refresh_tokens_admin FOREIGN KEY (admin_id) REFERENCES admins (id);

ALTER TABLE leave_requests
    ADD COLUMN approver_admin_id BIGINT NULL;

ALTER TABLE leave_requests
    ADD CONSTRAINT fk_leave_requests_approver_admin FOREIGN KEY (approver_admin_id) REFERENCES admins (id);

-- Migrate any existing ROLE_ADMIN rows out of employees into admins
INSERT INTO admins (username, name, email, password_hash, role, enabled, created_at)
SELECT username, name, email, password_hash, role, enabled, created_at
FROM employees
WHERE role = 'ROLE_ADMIN';

UPDATE refresh_tokens
SET admin_id = (
        SELECT a.id
        FROM admins a
        INNER JOIN employees e ON e.username = a.username
        WHERE e.id = refresh_tokens.employee_id
    ),
    employee_id = NULL
WHERE employee_id IN (SELECT id FROM employees WHERE role = 'ROLE_ADMIN');

UPDATE leave_requests
SET approver_admin_id = (
        SELECT a.id
        FROM admins a
        INNER JOIN employees e ON e.username = a.username
        WHERE e.id = leave_requests.approver_id
    ),
    approver_id = NULL
WHERE approver_id IN (SELECT id FROM employees WHERE role = 'ROLE_ADMIN');

UPDATE departments
SET manager_id = NULL
WHERE manager_id IN (SELECT id FROM employees WHERE role = 'ROLE_ADMIN');

UPDATE employees
SET manager_id = NULL
WHERE manager_id IN (
    SELECT id FROM (SELECT id FROM employees WHERE role = 'ROLE_ADMIN') AS admin_emp_ids
);

DELETE FROM payroll_adjustments
WHERE payslip_id IN (
    SELECT id FROM payslips WHERE employee_id IN (SELECT id FROM employees WHERE role = 'ROLE_ADMIN')
);

DELETE FROM payslips
WHERE employee_id IN (SELECT id FROM employees WHERE role = 'ROLE_ADMIN');

DELETE FROM salary_structures
WHERE employee_id IN (SELECT id FROM employees WHERE role = 'ROLE_ADMIN');

DELETE FROM leave_balances
WHERE employee_id IN (SELECT id FROM employees WHERE role = 'ROLE_ADMIN');

DELETE FROM leave_requests
WHERE employee_id IN (SELECT id FROM employees WHERE role = 'ROLE_ADMIN');

DELETE FROM attendances
WHERE employee_id IN (SELECT id FROM employees WHERE role = 'ROLE_ADMIN');

DELETE FROM employees
WHERE role = 'ROLE_ADMIN';
