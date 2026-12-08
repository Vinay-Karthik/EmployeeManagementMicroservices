ALTER TABLE departments DROP FOREIGN KEY fk_departments_manager;
ALTER TABLE departments DROP COLUMN manager_id;

ALTER TABLE employees DROP FOREIGN KEY fk_employees_manager;
ALTER TABLE employees DROP COLUMN manager_id;
