-- =====================================================================
-- V11  Follow-up sequences (Day 3/7/14 nudges)
-- =====================================================================

CREATE TABLE followup_sequences (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    org_lead_id     UUID NOT NULL REFERENCES org_leads (id) ON DELETE CASCADE,
    actor_user_id   UUID,
    status          VARCHAR(12) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (status IN ('ACTIVE', 'CANCELLED', 'DONE')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_followup_seq_org_lead ON followup_sequences (org_lead_id, created_at DESC);

CREATE TABLE followup_steps (
    id          UUID PRIMARY KEY,
    sequence_id UUID NOT NULL REFERENCES followup_sequences (id) ON DELETE CASCADE,
    step_order  INT NOT NULL,
    run_at      TIMESTAMPTZ NOT NULL,
    status      VARCHAR(12) NOT NULL DEFAULT 'PENDING'
                CHECK (status IN ('PENDING', 'SENT', 'SKIPPED', 'CANCELLED')),
    sent_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_followup_steps_due ON followup_steps (run_at) WHERE status = 'PENDING';
