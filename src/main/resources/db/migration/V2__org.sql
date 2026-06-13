-- =====================================================================
-- V2  Organizations & membership (multi-tenancy spine)
-- =====================================================================
-- Every business row in the system carries an organization_id. Personal accounts
-- get an auto-created "personal organization" so there is never a user-vs-org
-- branch anywhere else in the codebase.

CREATE TABLE organizations (
    id          UUID PRIMARY KEY,
    name        VARCHAR(200) NOT NULL,
    slug        VARCHAR(80)  UNIQUE NOT NULL,
    is_personal BOOLEAN      NOT NULL DEFAULT FALSE,
    owner_id    UUID         NOT NULL REFERENCES users (id),
    branding    JSONB        NOT NULL DEFAULT '{}',   -- {logoKey, companyName, signature}
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE organization_members (
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    user_id         UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    org_role        VARCHAR(10) NOT NULL CHECK (org_role IN ('OWNER', 'ADMIN', 'MEMBER')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (organization_id, user_id)
);
CREATE INDEX idx_member_user ON organization_members (user_id);

CREATE TABLE org_invitations (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    email           VARCHAR(320) NOT NULL,
    org_role        VARCHAR(10)  NOT NULL CHECK (org_role IN ('OWNER', 'ADMIN', 'MEMBER')),
    token_hash      VARCHAR(64) UNIQUE NOT NULL,
    invited_by      UUID NOT NULL REFERENCES users (id),
    expires_at      TIMESTAMPTZ NOT NULL,
    accepted_at     TIMESTAMPTZ,
    revoked_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_invitation_org ON org_invitations (organization_id);

-- Now that organizations exists, bind PATs to an org.
ALTER TABLE personal_access_tokens
    ADD CONSTRAINT fk_pat_org
    FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE CASCADE;
