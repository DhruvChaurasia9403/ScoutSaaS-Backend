-- =====================================================================
-- V33  Product reviews / feedback
-- =====================================================================
-- Private improvement feedback today (admin-only). `published` is the forward hook:
-- once hosted, published reviews can be surfaced as public testimonials, no schema change.

CREATE TABLE feedback (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL,
    organization_id UUID,
    rating          INT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment         VARCHAR(2000),
    published       BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_feedback_recent ON feedback (created_at DESC);
