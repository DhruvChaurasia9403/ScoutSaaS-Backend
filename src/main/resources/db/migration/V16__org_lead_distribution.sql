-- =====================================================================
-- V16  Anti-spam lead distribution support
-- =====================================================================
-- Discovery now spreads the shared pool across orgs: a lead goes to at most
-- N organizations, preferring the least-claimed leads. That decision counts how
-- many orgs already hold each candidate lead (GROUP BY lead_id). The existing
-- unique index (organization_id, lead_id) can't serve a lead_id-only lookup, so
-- add a dedicated index for the claim-count and ownership queries.

CREATE INDEX IF NOT EXISTS idx_org_leads_lead ON org_leads (lead_id);
