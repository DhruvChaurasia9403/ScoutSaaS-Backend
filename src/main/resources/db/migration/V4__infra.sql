-- =====================================================================
-- V4  Shared infrastructure: jobs, outbox, audit, flags, product events
-- =====================================================================

-- Postgres-backed job queue. Workers claim with SELECT ... FOR UPDATE SKIP LOCKED,
-- which lets jobs be enqueued in the SAME transaction that deducts credits.
CREATE TABLE jobs (
    id              UUID PRIMARY KEY,
    type            VARCHAR(40) NOT NULL,
    payload         JSONB NOT NULL DEFAULT '{}',
    status          VARCHAR(12) NOT NULL DEFAULT 'PENDING'
                    CHECK (status IN ('PENDING', 'RUNNING', 'DONE', 'FAILED', 'DEAD')),
    attempts        INT NOT NULL DEFAULT 0,
    max_attempts    INT NOT NULL DEFAULT 5,
    next_run_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    locked_at       TIMESTAMPTZ,
    last_error      TEXT,
    result          JSONB,
    organization_id UUID,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_jobs_claim ON jobs (next_run_at) WHERE status = 'PENDING';

-- Transactional outbox for events that must not be lost (e.g. payment -> credits).
CREATE TABLE outbox (
    id           UUID PRIMARY KEY,
    event_type   VARCHAR(60) NOT NULL,
    payload      JSONB NOT NULL,
    status       VARCHAR(12) NOT NULL DEFAULT 'PENDING'
                 CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED')),
    attempts     INT NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);
CREATE INDEX idx_outbox_pending ON outbox (created_at) WHERE status = 'PENDING';

-- Append-only audit trail (who/what/when/before/after) for money, credit, and
-- admin actions.
CREATE TABLE audit_logs (
    id              UUID PRIMARY KEY,
    actor_user_id   UUID,
    organization_id UUID,
    action          VARCHAR(60) NOT NULL,
    target_type     VARCHAR(40),
    target_id       UUID,
    before_state    JSONB,
    after_state     JSONB,
    ip              INET,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_org   ON audit_logs (organization_id, created_at DESC);
CREATE INDEX idx_audit_actor ON audit_logs (actor_user_id, created_at DESC);

-- DB-driven feature flags. Evaluation precedence (resolved in code):
-- org override -> plan default -> global default.
CREATE TABLE feature_flags (
    id         UUID PRIMARY KEY,
    flag_key   VARCHAR(80) NOT NULL,
    scope      VARCHAR(12) NOT NULL DEFAULT 'GLOBAL'
               CHECK (scope IN ('GLOBAL', 'PLAN', 'ORG')),
    scope_ref  UUID,
    enabled    BOOLEAN NOT NULL DEFAULT FALSE,
    value      JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- One row per (flag, scope, scope target); GLOBAL rows have a null scope_ref, so
-- enforce their uniqueness with a separate partial index.
CREATE UNIQUE INDEX uq_flag_scoped ON feature_flags (flag_key, scope, scope_ref)
    WHERE scope_ref IS NOT NULL;
CREATE UNIQUE INDEX uq_flag_global ON feature_flags (flag_key)
    WHERE scope = 'GLOBAL';

-- Product analytics events, partitioned by month. A maintenance job (later step)
-- creates future partitions and drops ones past the 12-month retention window.
CREATE TABLE events (
    id              UUID NOT NULL,
    type            VARCHAR(60) NOT NULL,
    actor_user_id   UUID,
    organization_id UUID,
    props           JSONB NOT NULL DEFAULT '{}',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (id, created_at)
) PARTITION BY RANGE (created_at);

CREATE INDEX idx_events_org_time  ON events (organization_id, created_at DESC);
CREATE INDEX idx_events_type_time ON events (type, created_at DESC);

-- Initial monthly partitions (the maintenance job extends this rolling window).
CREATE TABLE events_2026_06 PARTITION OF events FOR VALUES FROM ('2026-06-01') TO ('2026-07-01');
CREATE TABLE events_2026_07 PARTITION OF events FOR VALUES FROM ('2026-07-01') TO ('2026-08-01');
CREATE TABLE events_2026_08 PARTITION OF events FOR VALUES FROM ('2026-08-01') TO ('2026-09-01');
CREATE TABLE events_2026_09 PARTITION OF events FOR VALUES FROM ('2026-09-01') TO ('2026-10-01');
CREATE TABLE events_2026_10 PARTITION OF events FOR VALUES FROM ('2026-10-01') TO ('2026-11-01');
CREATE TABLE events_2026_11 PARTITION OF events FOR VALUES FROM ('2026-11-01') TO ('2026-12-01');
CREATE TABLE events_2026_12 PARTITION OF events FOR VALUES FROM ('2026-12-01') TO ('2027-01-01');
