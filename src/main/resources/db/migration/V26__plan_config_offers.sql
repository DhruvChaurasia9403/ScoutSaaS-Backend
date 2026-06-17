-- =====================================================================
-- V26  Editable plan pricing + scheduled offers (admin-managed)
-- =====================================================================
-- plan_config overrides a Plan enum's price/credits at runtime (admin edits);
-- a missing row means "use the enum default". offers are scheduled percentage
-- discounts shown on pricing and announced to all users when they start.

CREATE TABLE plan_config (
    plan_code        VARCHAR(32) PRIMARY KEY,
    price_usd_cents  INTEGER     NOT NULL,
    monthly_credits  INTEGER     NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE offers (
    id           UUID PRIMARY KEY,
    percent_off  INTEGER      NOT NULL,
    label        VARCHAR(120),
    starts_at    TIMESTAMPTZ  NOT NULL,
    ends_at      TIMESTAMPTZ  NOT NULL,
    notified     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Finding the currently-active offer + the not-yet-announced ones.
CREATE INDEX idx_offers_window ON offers (starts_at, ends_at);
