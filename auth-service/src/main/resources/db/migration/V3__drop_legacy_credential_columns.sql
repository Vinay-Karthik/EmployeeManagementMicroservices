ALTER TABLE admins DROP COLUMN password_hash;
ALTER TABLE admins DROP COLUMN token_version;

ALTER TABLE user_credentials DROP COLUMN password_hash;
ALTER TABLE user_credentials DROP COLUMN token_version;
