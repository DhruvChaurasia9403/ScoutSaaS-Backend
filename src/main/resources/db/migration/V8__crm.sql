-- =====================================================================
-- V8  CRM: notes + activity timeline on a lead
-- =====================================================================
-- (Pipeline stage already lives on org_leads.stage; the CRM module owns the
-- legal-transition rules and records every change here.)

CREATE TABLE crm_notes (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    org_lead_id     UUID NOT NULL REFERENCES org_leads (id) ON DELETE CASCADE,
    author_user_id  UUID,
    body            TEXT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_crm_notes_org_lead ON crm_notes (org_lead_id, created_at DESC);

CREATE TABLE crm_activities (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    org_lead_id     UUID NOT NULL REFERENCES org_leads (id) ON DELETE CASCADE,
    type            VARCHAR(30) NOT NULL CHECK (type IN ('STAGE_CHANGED', 'NOTE_ADDED')),
    actor_user_id   UUID,
    summary         TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_crm_activities_org_lead ON crm_activities (org_lead_id, created_at DESC);
