ALTER TABLE attendances ADD COLUMN work_minutes INT NULL;
ALTER TABLE attendances ADD COLUMN overtime_minutes INT NULL;
ALTER TABLE attendances ADD COLUMN notes VARCHAR(255) NULL;
ALTER TABLE attendances ADD COLUMN marked_by VARCHAR(50) NULL;

CREATE TABLE holidays (
    id BIGINT NOT NULL AUTO_INCREMENT,
    holiday_date DATE NOT NULL,
    name VARCHAR(100) NOT NULL,
    paid BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT pk_holidays PRIMARY KEY (id),
    CONSTRAINT uk_holidays_date UNIQUE (holiday_date)
);
