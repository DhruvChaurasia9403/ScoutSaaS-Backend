-- =====================================================================
-- V15  Proposals: AI-generated, client-ready project proposals off the audit
-- =====================================================================
-- The artifact a user actually sells. Grounded in the lead's analysis, editable,
-- with a user-set price, a DRAFT->SENT->ACCEPTED/DECLINED lifecycle, and a public
-- share token so the client can view it without logging in.

CREATE TABLE proposals (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    org_lead_id     UUID NOT NULL REFERENCES org_leads (id) ON DELETE CASCADE,
    lead_id         UUID NOT NULL REFERENCES leads (id) ON DELETE CASCADE,
    title           VARCHAR(200) NOT NULL,
    content         TEXT NOT NULL,            -- JSON: {summary, problems[], scope[], deliverables[], timeline}
    price_minor     BIGINT NOT NULL DEFAULT 0,
    currency        VARCHAR(3) NOT NULL DEFAULT 'INR',
    model           VARCHAR(60),
    status          VARCHAR(12) NOT NULL DEFAULT 'DRAFT'
                    CHECK (status IN ('DRAFT', 'SENT', 'ACCEPTED', 'DECLINED')),
    share_token     VARCHAR(64) UNIQUE,
    sent_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_proposals_org_lead ON proposals (org_lead_id, created_at DESC);
