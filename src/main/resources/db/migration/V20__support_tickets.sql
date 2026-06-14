-- =====================================================================
-- V20  Support tickets (user-reported issues)
-- =====================================================================
-- A user can report something broken; the operator is emailed and the ticket
-- shows up in the admin console.

CREATE TABLE support_tickets (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    user_email      VARCHAR(320) NOT NULL,
    organization_id UUID REFERENCES organizations (id) ON DELETE SET NULL,
    subject         VARCHAR(200) NOT NULL,
    description     TEXT NOT NULL,
    page_url        TEXT,
    status          VARCHAR(16) NOT NULL DEFAULT 'OPEN'
                    CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_tickets_status ON support_tickets (status, created_at DESC);
CREATE INDEX idx_tickets_user   ON support_tickets (user_id);
