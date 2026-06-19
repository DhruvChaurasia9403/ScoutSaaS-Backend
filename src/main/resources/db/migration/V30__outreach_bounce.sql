-- =====================================================================
-- V30  Bounce handling + visible reply content
-- =====================================================================
-- The reply-sync now distinguishes a real human reply from a delivery-failure
-- notice (mailer-daemon). A bounce is recorded as BOUNCED (never REPLIED), and we
-- keep the inbound text so the inbox can actually SHOW what came back.

ALTER TABLE outreach_messages
    ADD COLUMN reply_from    VARCHAR(320),
    ADD COLUMN reply_snippet TEXT;

ALTER TABLE outreach_messages DROP CONSTRAINT IF EXISTS outreach_messages_status_check;
ALTER TABLE outreach_messages
    ADD CONSTRAINT outreach_messages_status_check
        CHECK (status IN ('DRAFT', 'SENT', 'FAILED', 'REPLIED', 'BOUNCED'));

-- A detected bounce lands on the lead's timeline too (but never advances the pipeline).
ALTER TABLE crm_activities DROP CONSTRAINT IF EXISTS crm_activities_type_check;
ALTER TABLE crm_activities
    ADD CONSTRAINT crm_activities_type_check
        CHECK (type IN ('STAGE_CHANGED', 'NOTE_ADDED', 'REPLY_RECEIVED', 'BOUNCED'));
