-- =====================================================================
-- V3  Credit system (the financial core)
-- =====================================================================
-- Model: lots (grants with expiry) + append-only ledger + two-phase holds.
-- Balance is DERIVED from non-expired lots; cached_balance is a fast-read cache
-- reconciled nightly. Spends serialize per wallet via SELECT ... FOR UPDATE.

CREATE TABLE credit_wallets (
    id              UUID PRIMARY KEY,
    organization_id UUID UNIQUE NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    cached_balance  INT  NOT NULL DEFAULT 0 CHECK (cached_balance >= 0),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Every grant creates a lot. Credits are consumed FIFO by soonest expiry.
CREATE TABLE credit_lots (
    id         UUID PRIMARY KEY,
    wallet_id  UUID NOT NULL REFERENCES credit_wallets (id) ON DELETE CASCADE,
    amount     INT  NOT NULL CHECK (amount > 0),
    remaining  INT  NOT NULL CHECK (remaining >= 0),
    source     VARCHAR(20) NOT NULL
               CHECK (source IN ('SIGNUP_BONUS', 'PURCHASE', 'SUBSCRIPTION', 'ADMIN')),
    source_ref UUID,                              -- payment id, subscription id, etc.
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_remaining_le_amount CHECK (remaining <= amount)
);
-- Supports the FIFO consume query: open lots for a wallet, soonest expiry first.
CREATE INDEX idx_lots_consume ON credit_lots (wallet_id, expires_at) WHERE remaining > 0;

-- Append-only journal of every credit movement. Never UPDATE/DELETE grant rows;
-- a hold's lifecycle is tracked via hold_status on the HOLD row.
CREATE TABLE credit_ledger (
    id              UUID PRIMARY KEY,
    wallet_id       UUID NOT NULL REFERENCES credit_wallets (id) ON DELETE CASCADE,
    type            VARCHAR(15) NOT NULL
                    CHECK (type IN ('GRANT', 'HOLD', 'CAPTURE', 'RELEASE', 'EXPIRE', 'ADMIN_ADJUST')),
    amount          INT NOT NULL,                 -- signed
    lot_allocations JSONB NOT NULL DEFAULT '[]',  -- [{lotId, amount}] for exact release
    reference_type  VARCHAR(30),
    reference_id    UUID,
    idempotency_key VARCHAR(100),
    actor_user_id   UUID,
    reason          TEXT,
    hold_status     VARCHAR(10) CHECK (hold_status IN ('OPEN', 'CAPTURED', 'RELEASED')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_ledger_idem      ON credit_ledger (idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX        idx_ledger_wallet   ON credit_ledger (wallet_id, created_at DESC);
CREATE INDEX        idx_ledger_open_holds ON credit_ledger (created_at)
                    WHERE type = 'HOLD' AND hold_status = 'OPEN';
