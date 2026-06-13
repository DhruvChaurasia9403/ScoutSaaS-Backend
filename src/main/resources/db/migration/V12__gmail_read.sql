-- =====================================================================
-- V12  Gmail reply-sync: read capability + outreach thread tracking + reply state
-- =====================================================================
-- 8a connected accounts with only gmail.send; 8b adds gmail.readonly so we can
-- detect when a lead replies and auto-stop the follow-up sequence. can_read flags
-- which connections actually granted the read scope (the rest must reconnect).

ALTER TABLE oauth_connections
    ADD COLUMN can_read BOOLEAN NOT NULL DEFAULT FALSE;

-- Track the Gmail thread + sender so the background sync can re-open the thread
-- as the same account and tie any reply back to its lead.
ALTER TABLE outreach_messages
    ADD COLUMN gmail_thread_id VARCHAR(120),
    ADD COLUMN sent_by_user_id UUID,
    ADD COLUMN replied_at      TIMESTAMPTZ;

ALTER TABLE outreach_messages DROP CONSTRAINT IF EXISTS outreach_messages_status_check;
ALTER TABLE outreach_messages
    ADD CONSTRAINT outreach_messages_status_check
        CHECK (status IN ('DRAFT', 'SENT', 'FAILED', 'REPLIED'));

-- The sync only re-reads recently-sent, still-unreplied threads.
CREATE INDEX idx_outreach_reply_watch ON outreach_messages (sent_by_user_id, sent_at)
    WHERE status = 'SENT' AND gmail_thread_id IS NOT NULL;

-- A detected reply lands on the lead's CRM timeline.
ALTER TABLE crm_activities DROP CONSTRAINT IF EXISTS crm_activities_type_check;
ALTER TABLE crm_activities
    ADD CONSTRAINT crm_activities_type_check
        CHECK (type IN ('STAGE_CHANGED', 'NOTE_ADDED', 'REPLY_RECEIVED'));
