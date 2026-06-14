-- =====================================================================
-- V17  Email + password authentication (alongside Google OAuth)
-- =====================================================================
-- Accounts are now UNIFIED per email: a user may authenticate with Google,
-- a password, or both. google_sub therefore becomes nullable (password-only
-- users have none), and we add a password hash + an email-verified flag.
-- Login with a password requires a verified email.

ALTER TABLE users ALTER COLUMN google_sub DROP NOT NULL;
ALTER TABLE users ADD COLUMN password_hash  VARCHAR(100);          -- BCrypt (~60 chars), null = no password set
ALTER TABLE users ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT false;

-- Existing Google users have a provider-verified email already.
UPDATE users SET email_verified = true WHERE google_sub IS NOT NULL;

-- Single-use, short-lived, hashed tokens for email verification and password
-- reset. Only the SHA-256 hash of the raw token is stored (the raw token is only
-- ever in the emailed link), mirroring refresh_tokens.
CREATE TABLE user_auth_tokens (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    purpose     VARCHAR(20) NOT NULL CHECK (purpose IN ('EMAIL_VERIFY', 'PASSWORD_RESET')),
    token_hash  VARCHAR(64) UNIQUE NOT NULL,          -- sha-256 hex of the raw token
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_uat_user_purpose ON user_auth_tokens (user_id, purpose);
