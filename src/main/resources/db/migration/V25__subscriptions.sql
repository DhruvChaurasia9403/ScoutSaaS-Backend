-- =====================================================================
-- V25  Subscriptions (credit-backed plans)
-- =====================================================================
-- Each org has exactly one subscription. The plan grants a monthly credit
-- allowance (via the credit ledger, expiring at period end) and unlocks
-- feature gates. Stripe billing is wired later; plan assignment is admin/manual
-- until then. One row per org (UNIQUE).

CREATE TABLE subscriptions (
    id                   UUID PRIMARY KEY,
    organization_id      UUID NOT NULL UNIQUE REFERENCES organizations(id) ON DELETE CASCADE,
    plan_code            VARCHAR(32)  NOT NULL DEFAULT 'FREE',
    current_period_start TIMESTAMPTZ  NOT NULL DEFAULT now(),
    current_period_end   TIMESTAMPTZ  NOT NULL,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Drives the monthly-renewal sweep (find subscriptions whose period has ended).
CREATE INDEX idx_subscriptions_period_end ON subscriptions (current_period_end);
