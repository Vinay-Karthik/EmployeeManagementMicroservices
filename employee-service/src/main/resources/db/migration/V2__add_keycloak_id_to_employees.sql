ALTER TABLE employees ADD COLUMN keycloak_id VARCHAR(36) NULL;
ALTER TABLE employees MODIFY COLUMN password_hash VARCHAR(100) NULL;
ALTER TABLE employees ADD CONSTRAINT uk_employees_keycloak_id UNIQUE (keycloak_id);
