-- =====================================================================
-- V35  Workspace-assigned member display name (Agency/Scale admin)
-- =====================================================================
-- An Agency/Scale owner can label each seat (e.g. the staff member's real name / title)
-- as shown in their team admin console. Null = fall back to the user's own profile name.

ALTER TABLE organization_members ADD COLUMN display_name VARCHAR(120);
