-- =====================================================================
-- V1  Authentication & identity
-- =====================================================================
-- IDs are UUIDv7 assigned by the application (see UuidV7 / BaseEntity), so no
-- database-side default is declared - this keeps the schema portable across the
-- embedded local Postgres and managed Postgres (Neon).

CREATE TABLE users (
    id            UUID PRIMARY KEY,
    google_sub    VARCHAR(64)  UNIQUE NOT NULL,
    email         VARCHAR(320) UNIQUE NOT NULL,
    name          VARCHAR(200) NOT NULL,
    avatar_url    TEXT,
    platform_role VARCHAR(10)  NOT NULL DEFAULT 'USER'
                  CHECK (platform_role IN ('USER', 'ADMIN')),
    status        VARCHAR(12)  NOT NULL DEFAULT 'ACTIVE'
                  CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    last_login_at TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Refresh tokens with rotation + family-based reuse detection.
CREATE TABLE refresh_tokens (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    family_id   UUID NOT NULL,
    token_hash  VARCHAR(64) UNIQUE NOT NULL,         -- sha-256 hex of the raw token
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ,
    replaced_by UUID,
    ip          INET,
    user_agent  TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_rt_family ON refresh_tokens (family_id);
CREATE INDEX idx_rt_user   ON refresh_tokens (user_id) WHERE revoked_at IS NULL;

-- Per-user OAuth connections (currently Gmail send/sync). Tokens are stored
-- AES-256-GCM encrypted as bytea; the application owns the keys.
CREATE TABLE oauth_connections (
    id                UUID PRIMARY KEY,
    user_id           UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    provider          VARCHAR(20) NOT NULL CHECK (provider IN ('GMAIL')),
    provider_email    VARCHAR(320) NOT NULL,
    access_token_enc  BYTEA NOT NULL,
    refresh_token_enc BYTEA NOT NULL,
    token_expires_at  TIMESTAMPTZ,
    history_id        BIGINT,                      -- Gmail incremental-sync cursor
    status            VARCHAR(12) NOT NULL DEFAULT 'ACTIVE',
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, provider)
);

-- Personal access tokens for the MCP server. The organization_id FK is added in
-- V2 once the organizations table exists.
CREATE TABLE personal_access_tokens (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    organization_id UUID NOT NULL,
    name            VARCHAR(100) NOT NULL,
    token_hash      VARCHAR(64) UNIQUE NOT NULL,
    scopes          TEXT[] NOT NULL,
    last_used_at    TIMESTAMPTZ,
    expires_at      TIMESTAMPTZ,
    revoked_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_pat_user ON personal_access_tokens (user_id) WHERE revoked_at IS NULL;
