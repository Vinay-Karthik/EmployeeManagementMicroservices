ALTER TABLE employees ADD COLUMN employee_code VARCHAR(30) NULL;
ALTER TABLE employees ADD COLUMN job_title VARCHAR(100) NULL;
ALTER TABLE employees ADD COLUMN phone VARCHAR(30) NULL;
ALTER TABLE employees ADD COLUMN employment_type VARCHAR(20) NOT NULL DEFAULT 'FULL_TIME';
ALTER TABLE employees ADD COLUMN employment_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE employees ADD COLUMN termination_date DATE NULL;
ALTER TABLE employees ADD COLUMN manager_id BIGINT NULL;
ALTER TABLE employees ADD CONSTRAINT uk_employees_employee_code UNIQUE (employee_code);
ALTER TABLE employees ADD CONSTRAINT fk_employees_manager FOREIGN KEY (manager_id) REFERENCES employees (id);

ALTER TABLE departments ADD COLUMN description VARCHAR(255) NULL;
ALTER TABLE departments ADD COLUMN cost_center VARCHAR(30) NULL;
ALTER TABLE departments ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE departments ADD COLUMN manager_id BIGINT NULL;
ALTER TABLE departments ADD CONSTRAINT fk_departments_manager FOREIGN KEY (manager_id) REFERENCES employees (id);
