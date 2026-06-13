-- =====================================================================
-- V9  Gmail send: outreach send status + per-connection daily send counter
-- =====================================================================

ALTER TABLE outreach_messages
    ADD COLUMN status VARCHAR(12) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'SENT', 'FAILED')),
    ADD COLUMN sent_at TIMESTAMPTZ,
    ADD COLUMN sent_to VARCHAR(320),
    ADD COLUMN provider_message_id VARCHAR(120);

-- Simple per-Gmail-account daily send throttle (abuse / deliverability guard).
ALTER TABLE oauth_connections
    ADD COLUMN daily_sent_count INT NOT NULL DEFAULT 0,
    ADD COLUMN daily_sent_date DATE;
