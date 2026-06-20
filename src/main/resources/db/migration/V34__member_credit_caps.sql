-- =====================================================================
-- V34  Per-member credit caps (Agency/Scale team control)
-- =====================================================================
-- A workspace owner can cap how many credits a member spends in a rolling 30-day window.
-- Absence of a row = unlimited. Enforced at hold() time for member-attributed AI spends.

CREATE TABLE member_credit_caps (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL,
    user_id         UUID NOT NULL,
    monthly_cap     INT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (organization_id, user_id)
);

-- Holds now record WHO spent (powers per-member usage + cap checks); index that access path.
CREATE INDEX idx_ledger_actor_window ON credit_ledger (wallet_id, actor_user_id, created_at)
    WHERE actor_user_id IS NOT NULL;
