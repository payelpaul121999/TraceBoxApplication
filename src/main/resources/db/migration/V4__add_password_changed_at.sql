-- Tokens issued before this instant are rejected (set whenever a password is changed).
ALTER TABLE users ADD COLUMN password_changed_at TIMESTAMPTZ;
