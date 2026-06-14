-- =====================================================================
-- V18  Approximate user location (for the admin activity globe)
-- =====================================================================
-- Coarse, city-level location derived from the request IP at sign-in. We store
-- ONLY the approximate place (city/country + rounded coordinates) and when it was
-- resolved — never the raw IP. Population is opt-in (veloraa.geoip.enabled) and a
-- privacy/consent decision (DPDP/GDPR); these columns stay null until enabled.

ALTER TABLE users ADD COLUMN geo_city       VARCHAR(120);
ALTER TABLE users ADD COLUMN geo_country    VARCHAR(80);
ALTER TABLE users ADD COLUMN geo_lat        DOUBLE PRECISION;
ALTER TABLE users ADD COLUMN geo_lng        DOUBLE PRECISION;
ALTER TABLE users ADD COLUMN geo_located_at TIMESTAMPTZ;
