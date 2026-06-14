-- =====================================================================
-- V19  Account lifecycle: terms acceptance, login lockout, soft-delete
-- =====================================================================

-- When the user accepted the Terms & Privacy Policy (recorded at sign-up).
ALTER TABLE users ADD COLUMN terms_accepted_at TIMESTAMPTZ;

-- Per-account brute-force lockout (independent of the IP rate limiter).
ALTER TABLE users ADD COLUMN failed_login_count INT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN locked_until       TIMESTAMPTZ;

-- Allow a DELETED status for soft-deleted (anonymized) accounts.
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_status_check;
ALTER TABLE users ADD CONSTRAINT users_status_check CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DELETED'));
