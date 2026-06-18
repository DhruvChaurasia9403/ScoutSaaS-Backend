-- Team invitations: a pending invite to join an organization (seat-limited by the org's plan).
-- The raw token lives only in the emailed accept link; we store its SHA-256 hash.
CREATE TABLE org_invites (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    email           VARCHAR(320) NOT NULL,
    org_role        VARCHAR(16)  NOT NULL DEFAULT 'MEMBER',
    token_hash      VARCHAR(128) NOT NULL UNIQUE,
    invited_by      UUID,
    expires_at      TIMESTAMPTZ  NOT NULL,
    accepted_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_org_invites_org ON org_invites (organization_id);

-- At most one PENDING invite per (org, email); accepted invites are kept for history.
CREATE UNIQUE INDEX uq_org_invites_pending ON org_invites (organization_id, lower(email))
    WHERE accepted_at IS NULL;
