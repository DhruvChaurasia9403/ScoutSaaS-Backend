-- =====================================================================
-- V6  AI lead analyses (versioned, append-only)
-- =====================================================================
-- One row per analysis run. Deterministic site signals + Gemini-scored output.
-- The latest row per org_lead is the current analysis.

CREATE TABLE lead_analyses (
    id                UUID PRIMARY KEY,
    organization_id   UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    org_lead_id       UUID NOT NULL REFERENCES org_leads (id) ON DELETE CASCADE,
    lead_id           UUID NOT NULL REFERENCES leads (id) ON DELETE CASCADE,
    health_score      INT NOT NULL,
    website_score     INT NOT NULL,
    seo_score         INT NOT NULL,
    mobile_score      INT NOT NULL,
    social_score      INT NOT NULL,
    opportunity_score INT NOT NULL,
    summary           TEXT,
    gaps              JSONB NOT NULL DEFAULT '[]',  -- [{severity, text}]
    recommendations   JSONB NOT NULL DEFAULT '[]',  -- [{solution, rationale, complexity}]
    signals           JSONB NOT NULL DEFAULT '{}',  -- deterministic measured facts
    model             VARCHAR(60),
    schema_version    VARCHAR(20) NOT NULL DEFAULT 'v1',
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_analyses_org_lead ON lead_analyses (org_lead_id, created_at DESC);
