-- =====================================================================
-- V31  In-app notification feed (the notification center)
-- =====================================================================
-- One row per (recipient, event). Plan/role gating happens at creation, so reads stay
-- data-driven. organization_id is NULL for account-level items. No FK to users/orgs so a
-- deleted org/user never blocks pruning history (the feed is housekept by retention sweep).

CREATE TABLE alerts (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL,
    organization_id UUID,
    category        VARCHAR(20) NOT NULL CHECK (category IN ('ACCOUNT', 'OUTREACH', 'TEAM', 'BILLING', 'PLATFORM')),
    severity        VARCHAR(10) NOT NULL CHECK (severity IN ('INFO', 'SUCCESS', 'WARNING', 'ERROR')),
    type            VARCHAR(60) NOT NULL,
    title           VARCHAR(200) NOT NULL,
    body            VARCHAR(1000),
    link_path       VARCHAR(300),
    read_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- The feed query: a user's notifications newest-first (optionally by category).
CREATE INDEX idx_alerts_user_recent ON alerts (user_id, created_at DESC);
-- The bell badge: count unread per user (partial index keeps it tiny).
CREATE INDEX idx_alerts_user_unread ON alerts (user_id) WHERE read_at IS NULL;
