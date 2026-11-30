UPDATE users SET email = LOWER(TRIM(email));

ALTER TABLE users DROP COLUMN password_hash;
ALTER TABLE users ADD COLUMN profile_image VARCHAR(2048);
ALTER TABLE users
    ADD CONSTRAINT ck_users_email_normalized CHECK (email = LOWER(TRIM(email)));
