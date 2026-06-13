-- =====================================================================
-- V10  Abuse hardening: AI usage tracking (daily caps) + email suppression
-- =====================================================================

-- One row per billable AI operation, for per-org daily caps + cost visibility.
CREATE TABLE ai_usage (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    operation       VARCHAR(30) NOT NULL,   -- ANALYZE, OUTREACH, ...
    model           VARCHAR(60),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_ai_usage_org_time ON ai_usage (organization_id, created_at DESC);

-- Do-not-email list (unsubscribes, bounces, manual). Checked before every send.
CREATE TABLE email_suppressions (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    email           VARCHAR(320) NOT NULL,
    reason          VARCHAR(40),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (organization_id, email)
);
