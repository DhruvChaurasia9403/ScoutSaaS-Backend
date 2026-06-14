-- =====================================================================
-- V22  Bulk auto-send (background outreach to a roster of leads)
-- =====================================================================
-- A job enumerates the org's contactable, not-yet-contacted leads into items.
-- A scheduled worker processes items (analyze -> generate -> send via the user's
-- Gmail), respecting the Gmail daily cap, credits, suppression and contact policy.

CREATE TABLE bulk_send_jobs (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    status          VARCHAR(12) NOT NULL DEFAULT 'RUNNING'
                    CHECK (status IN ('RUNNING', 'PAUSED', 'DONE', 'CANCELLED', 'FAILED')),
    total           INT NOT NULL DEFAULT 0,
    sent            INT NOT NULL DEFAULT 0,
    skipped         INT NOT NULL DEFAULT 0,
    failed          INT NOT NULL DEFAULT 0,
    sent_today      INT NOT NULL DEFAULT 0,
    send_day        DATE,
    notify          BOOLEAN NOT NULL DEFAULT true,
    pause_reason    VARCHAR(40),
    finished_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_bulk_jobs_active ON bulk_send_jobs (status) WHERE status IN ('RUNNING', 'PAUSED');
CREATE INDEX idx_bulk_jobs_org    ON bulk_send_jobs (organization_id, created_at DESC);

CREATE TABLE bulk_send_items (
    id           UUID PRIMARY KEY,
    job_id       UUID NOT NULL REFERENCES bulk_send_jobs (id) ON DELETE CASCADE,
    org_lead_id  UUID NOT NULL,
    status       VARCHAR(10) NOT NULL DEFAULT 'PENDING'
                 CHECK (status IN ('PENDING', 'SENDING', 'SENT', 'SKIPPED', 'FAILED')),
    detail       VARCHAR(200),
    processed_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_bulk_items_job_status ON bulk_send_items (job_id, status);
