-- =====================================================================
-- V14  Contact guard: protect prospected business owners from over-contact
-- =====================================================================
-- The leads pool is shared across orgs, so the same business can be emailed by
-- many users. Two protections:
--   1) global_suppressions — a platform-wide do-not-contact list (one opt-out
--      stops ALL ScoutSaaS users). Email is stored salted-hashed, not plaintext.
--   2) lead_contacts — a cross-org contact ledger on the shared lead, used to
--      enforce a cooldown + a distinct-sender cap so no owner gets flooded.

CREATE TABLE global_suppressions (
    id         UUID PRIMARY KEY,
    email_hash VARCHAR(64) UNIQUE NOT NULL,   -- SHA-256 hex of (salt:normalized-email)
    reason     VARCHAR(40) NOT NULL,          -- OPT_OUT | BOUNCE | COMPLAINT | MANUAL
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE lead_contacts (
    id                UUID PRIMARY KEY,
    lead_id           UUID NOT NULL REFERENCES leads (id) ON DELETE CASCADE,
    organization_id   UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    last_contacted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    send_count        INT NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),   -- first contact by this org
    UNIQUE (lead_id, organization_id)
);
CREATE INDEX idx_lead_contacts_lead ON lead_contacts (lead_id, last_contacted_at DESC);
