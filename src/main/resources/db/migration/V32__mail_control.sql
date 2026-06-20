-- =====================================================================
-- V32  Operator kill-switch for outbound platform email
-- =====================================================================
-- A single-row switch. When paused, the platform mailer is a no-op (in-app
-- notifications keep recording). Does not affect users' own Gmail outreach.

CREATE TABLE mail_control (
    id         UUID PRIMARY KEY,
    paused     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
