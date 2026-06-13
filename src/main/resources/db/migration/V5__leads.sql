-- =====================================================================
-- V5  Leads: global deduped pool + per-organization working copies
-- =====================================================================
-- Raw discovered businesses are a shared, deduped GLOBAL pool (so re-extracting
-- a city reuses existing rows). The moment an org interacts with a lead it gets
-- its own org_leads row - its private working copy with pipeline state.

CREATE TABLE leads (
    id          UUID PRIMARY KEY,
    source      VARCHAR(20) NOT NULL DEFAULT 'OSM',
    source_ref  VARCHAR(80),
    name        VARCHAR(300) NOT NULL,
    category    VARCHAR(60),
    country     VARCHAR(80),
    state       VARCHAR(120),
    city        VARCHAR(120),
    address     TEXT,
    lat         DOUBLE PRECISION,
    lng         DOUBLE PRECISION,
    phone       VARCHAR(40),
    email       VARCHAR(320),
    website     TEXT,
    socials     JSONB NOT NULL DEFAULT '{}',   -- {facebook, instagram, linkedin}
    detection   JSONB NOT NULL DEFAULT '{}',   -- {hasWebsite, ...}
    dedupe_hash VARCHAR(64) NOT NULL,          -- sha-256 of normalized name+city+country
    enriched_at TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_leads_dedupe       ON leads (dedupe_hash);
CREATE INDEX        idx_leads_city_category ON leads (city, category);

CREATE TABLE org_leads (
    id              UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    lead_id         UUID NOT NULL REFERENCES leads (id) ON DELETE CASCADE,
    stage           VARCHAR(20) NOT NULL DEFAULT 'NEW'
                    CHECK (stage IN ('NEW', 'CONTACTED', 'QUALIFIED', 'PROPOSAL_SENT', 'WON', 'LOST')),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (organization_id, lead_id)
);
CREATE INDEX idx_org_leads_org ON org_leads (organization_id, stage);
