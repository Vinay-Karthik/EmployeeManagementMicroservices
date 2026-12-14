ALTER TABLE admins ADD COLUMN keycloak_id VARCHAR(36) NULL;
ALTER TABLE admins MODIFY COLUMN password_hash VARCHAR(100) NULL;
ALTER TABLE admins ADD CONSTRAINT uk_admins_keycloak_id UNIQUE (keycloak_id);

ALTER TABLE user_credentials ADD COLUMN keycloak_id VARCHAR(36) NULL;
ALTER TABLE user_credentials MODIFY COLUMN password_hash VARCHAR(100) NULL;
ALTER TABLE user_credentials ADD CONSTRAINT uk_user_credentials_keycloak_id UNIQUE (keycloak_id);
