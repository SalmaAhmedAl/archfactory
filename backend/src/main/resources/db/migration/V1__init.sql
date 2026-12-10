-- ArchFactory baseline schema.
-- The vector extension is enabled for a future local similarity search over ADRs.
-- Embeddings are not generated in this MVP (see adr_embedding).

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE adr_review (
    id              UUID PRIMARY KEY,
    title           VARCHAR(500) NOT NULL,
    adr_markdown    TEXT NOT NULL,
    checklist_id    VARCHAR(100) NOT NULL,
    overall_score   DOUBLE PRECISION NOT NULL,
    result_json     TEXT NOT NULL,
    status          VARCHAR(32) NOT NULL,
    model_name      VARCHAR(255) NOT NULL,
    created_by      VARCHAR(255) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT adr_review_status_chk CHECK (status IN ('RUNNING', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'FAILED'))
);

CREATE TABLE adr_embedding (
    id              BIGSERIAL PRIMARY KEY,
    review_id       UUID NOT NULL REFERENCES adr_review (id),
    content_sha256  VARCHAR(64) NOT NULL,
    -- 768 is a placeholder dimension for a future local embedding model.
    -- TODO(real-integration): fill this column from a local Ollama embedding model. It stays null in the MVP.
    embedding       vector(768),
    created_at      TIMESTAMPTZ NOT NULL
);

CREATE INDEX adr_embedding_review_idx ON adr_embedding (review_id);
CREATE INDEX adr_embedding_hash_idx ON adr_embedding (content_sha256);

CREATE TABLE ui_spec (
    id              UUID PRIMARY KEY,
    lineage_id      UUID NOT NULL,
    version         INTEGER NOT NULL,
    prompt          TEXT NOT NULL,
    spec_json       TEXT NOT NULL,
    status          VARCHAR(32) NOT NULL,
    model_name      VARCHAR(255) NOT NULL,
    created_by      VARCHAR(255) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT ui_spec_status_chk CHECK (status IN ('RUNNING', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'FAILED')),
    CONSTRAINT ui_spec_version_uq UNIQUE (lineage_id, version)
);

CREATE INDEX ui_spec_lineage_idx ON ui_spec (lineage_id, version);

CREATE TABLE factory_run (
    id                  UUID PRIMARY KEY,
    work_item_id        VARCHAR(40) NOT NULL,
    work_item_title     VARCHAR(500) NOT NULL,
    status              VARCHAR(32) NOT NULL,
    plan_markdown       TEXT,
    code_stub           TEXT,
    adr_draft           TEXT,
    mr_url              VARCHAR(1000),
    mr_label            VARCHAR(500),
    branch_name         VARCHAR(255),
    steps_json          TEXT,
    model_name          VARCHAR(255) NOT NULL,
    created_by          VARCHAR(255) NOT NULL,
    error_message       TEXT,
    linked_review_id    UUID REFERENCES adr_review (id),
    created_at          TIMESTAMPTZ NOT NULL,
    updated_at          TIMESTAMPTZ NOT NULL,
    CONSTRAINT factory_run_status_chk CHECK (status IN ('RUNNING', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'FAILED'))
);

CREATE INDEX factory_run_created_idx ON factory_run (created_at DESC);

CREATE TABLE approval_decision (
    id              UUID PRIMARY KEY,
    target_type     VARCHAR(40) NOT NULL,
    target_id       UUID NOT NULL,
    decision        VARCHAR(20) NOT NULL,
    reviewer_name   VARCHAR(200) NOT NULL,
    comment         TEXT,
    created_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT approval_decision_chk CHECK (decision IN ('APPROVE', 'REJECT'))
);

CREATE INDEX approval_decision_target_idx ON approval_decision (target_type, target_id, created_at DESC);

-- Append-only audit. Raw prompts are never stored; callers persist SHA-256 hashes only.
CREATE TABLE audit_event (
    id              BIGSERIAL PRIMARY KEY,
    "timestamp"     TIMESTAMPTZ NOT NULL,
    actor           VARCHAR(255) NOT NULL,
    action_type     VARCHAR(100) NOT NULL,
    module          VARCHAR(100) NOT NULL,
    target_id       VARCHAR(255),
    model_name      VARCHAR(255),
    input_sha256    VARCHAR(64),
    output_sha256   VARCHAR(64),
    status          VARCHAR(50) NOT NULL,
    CONSTRAINT audit_event_status_chk CHECK (status IN ('SUCCESS', 'FAILED'))
);

CREATE INDEX audit_event_time_idx ON audit_event ("timestamp" DESC);

CREATE OR REPLACE FUNCTION archfactory_reject_audit_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'audit_event is append-only; UPDATE and DELETE are rejected';
END;
$$;

CREATE TRIGGER audit_event_no_update
    BEFORE UPDATE ON audit_event
    FOR EACH ROW
    EXECUTE FUNCTION archfactory_reject_audit_mutation();

CREATE TRIGGER audit_event_no_delete
    BEFORE DELETE ON audit_event
    FOR EACH ROW
    EXECUTE FUNCTION archfactory_reject_audit_mutation();

CREATE TRIGGER audit_event_no_truncate
    BEFORE TRUNCATE ON audit_event
    FOR EACH STATEMENT
    EXECUTE FUNCTION archfactory_reject_audit_mutation();

-- The demo database role is a superuser, which ignores GRANT restrictions.
-- The trigger above is what actually rejects UPDATE and DELETE, including for the table owner.
REVOKE UPDATE, DELETE ON audit_event FROM PUBLIC;
