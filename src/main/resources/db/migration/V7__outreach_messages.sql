-- =====================================================================
-- V7  Outreach drafts (editable; sending is the inbox module's job later)
-- =====================================================================

CREATE TABLE outreach_messages (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    org_lead_id     UUID NOT NULL REFERENCES org_leads (id) ON DELETE CASCADE,
    lead_id         UUID NOT NULL REFERENCES leads (id) ON DELETE CASCADE,
    channel         VARCHAR(20) NOT NULL CHECK (channel IN ('EMAIL', 'LINKEDIN', 'WHATSAPP')),
    subject         TEXT,
    body            TEXT NOT NULL,
    model           VARCHAR(60),
    edited          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_outreach_org_lead ON outreach_messages (org_lead_id, created_at DESC);
