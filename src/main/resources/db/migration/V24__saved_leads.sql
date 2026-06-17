-- =====================================================================
-- V24  Saved-leads bucket (wishlist)
-- =====================================================================
-- A per-org "wishlist": users star/save leads worth pursuing so good leads
-- aren't lost between searches. Saved state lives on the org's working copy
-- (org_leads) and is independent of the pipeline stage.

ALTER TABLE org_leads
    ADD COLUMN saved    BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN saved_at TIMESTAMPTZ;

-- Backs the "Saved bucket" query: an org's saved rows, newest-saved first.
-- Partial index keeps it tiny (only the starred rows are indexed).
CREATE INDEX idx_org_leads_saved ON org_leads (organization_id, saved_at DESC) WHERE saved;
