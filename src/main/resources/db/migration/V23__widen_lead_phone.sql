-- =====================================================================
-- V23  Widen leads.phone
-- =====================================================================
-- OSM phone / contact:phone tags frequently contain several numbers, so the
-- original VARCHAR(40) overflowed on real data ("value too long for type
-- character varying(40)"). Widen it; ingestion also clips defensively.

ALTER TABLE leads ALTER COLUMN phone TYPE VARCHAR(120);
