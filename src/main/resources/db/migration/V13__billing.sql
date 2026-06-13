-- =====================================================================
-- V13  Billing: purchasable credit packs + payment orders (Razorpay)
-- =====================================================================
-- Prepaid credit packs. Credits are granted (as a PURCHASE lot) only once a
-- payment is confirmed — by the synchronous client verify and/or the webhook,
-- both idempotent via payments.provider_order_id + credited_at.

CREATE TABLE credit_packs (
    id           UUID PRIMARY KEY,
    code         VARCHAR(40) UNIQUE NOT NULL,
    label        VARCHAR(120) NOT NULL,
    credits      INT NOT NULL CHECK (credits > 0),
    amount_minor BIGINT NOT NULL CHECK (amount_minor > 0),   -- smallest unit (paise for INR)
    currency     VARCHAR(3) NOT NULL DEFAULT 'INR',
    active       BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order   INT NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE payments (
    id                  UUID PRIMARY KEY,
    organization_id     UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    user_id             UUID,                       -- who initiated the purchase
    pack_code           VARCHAR(40) NOT NULL,
    credits             INT NOT NULL,               -- snapshot at order time
    amount_minor        BIGINT NOT NULL,
    currency            VARCHAR(3) NOT NULL,
    provider            VARCHAR(20) NOT NULL DEFAULT 'RAZORPAY',
    provider_order_id   VARCHAR(80) UNIQUE NOT NULL, -- idempotency anchor (one grant per order)
    provider_payment_id VARCHAR(80),
    status              VARCHAR(12) NOT NULL DEFAULT 'CREATED'
                        CHECK (status IN ('CREATED', 'PAID', 'FAILED')),
    credited_at         TIMESTAMPTZ,                 -- set once credits are granted
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_payments_org ON payments (organization_id, created_at DESC);

-- Launch catalogue (India-first; amounts in paise). Editable later via this table.
INSERT INTO credit_packs (id, code, label, credits, amount_minor, currency, sort_order) VALUES
    (gen_random_uuid(), 'STARTER_200', 'Starter',  200,  99900, 'INR', 1),
    (gen_random_uuid(), 'GROWTH_600',  'Growth',   600, 249900, 'INR', 2);
