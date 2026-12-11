-- Metrics for factory runs and ADEMark-style benchmark rows.
-- audit_event is not altered. It stays append-only.

ALTER TABLE factory_run ADD COLUMN automated BOOLEAN;
ALTER TABLE factory_run ADD COLUMN provider_id VARCHAR(100);
ALTER TABLE factory_run ADD COLUMN latency_ms BIGINT;
ALTER TABLE factory_run ADD COLUMN prompt_tokens INTEGER;
ALTER TABLE factory_run ADD COLUMN completion_tokens INTEGER;
ALTER TABLE factory_run ADD COLUMN total_tokens INTEGER;
ALTER TABLE factory_run ADD COLUMN tokens_estimated BOOLEAN;
ALTER TABLE factory_run ADD COLUMN adr_score DOUBLE PRECISION;
ALTER TABLE factory_run ADD COLUMN schema_valid BOOLEAN;
ALTER TABLE factory_run ADD COLUMN error_count INTEGER;
ALTER TABLE factory_run ADD COLUMN routing_mode VARCHAR(40);
ALTER TABLE factory_run ADD COLUMN routing_rationale TEXT;
ALTER TABLE factory_run ADD COLUMN webhook_delivery_id VARCHAR(120);

CREATE UNIQUE INDEX factory_run_delivery_uq ON factory_run (webhook_delivery_id) WHERE webhook_delivery_id IS NOT NULL;

CREATE TABLE benchmark_run (
    id                      UUID PRIMARY KEY,
    task_type               VARCHAR(40) NOT NULL,
    dry_run                 BOOLEAN NOT NULL,
    self_benchmark          BOOLEAN NOT NULL,
    status                  VARCHAR(32) NOT NULL,
    source_factory_run_id   UUID,
    input_sha256            VARCHAR(64),
    created_by              VARCHAR(255) NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL
);

CREATE INDEX benchmark_run_created_idx ON benchmark_run (created_at DESC);

CREATE TABLE benchmark_result (
    id                      UUID PRIMARY KEY,
    benchmark_run_id        UUID NOT NULL REFERENCES benchmark_run (id),
    task_type               VARCHAR(40) NOT NULL,
    subject                 VARCHAR(100) NOT NULL,
    provider_id             VARCHAR(100) NOT NULL,
    model_name              VARCHAR(255) NOT NULL,
    local_model             BOOLEAN NOT NULL,
    latency_ms              BIGINT NOT NULL,
    prompt_tokens           INTEGER NOT NULL,
    completion_tokens       INTEGER NOT NULL,
    total_tokens            INTEGER NOT NULL,
    tokens_estimated        BOOLEAN NOT NULL,
    overall_score           DOUBLE PRECISION,
    criterion_scores_json   TEXT,
    schema_valid            BOOLEAN,
    error_count             INTEGER NOT NULL,
    finished                BOOLEAN NOT NULL,
    routing_mode            VARCHAR(40),
    routing_rationale       TEXT,
    created_at              TIMESTAMPTZ NOT NULL
);

CREATE INDEX benchmark_result_task_idx ON benchmark_result (task_type, created_at DESC);
CREATE INDEX benchmark_result_subject_idx ON benchmark_result (subject, created_at);
CREATE INDEX benchmark_result_run_idx ON benchmark_result (benchmark_run_id);
