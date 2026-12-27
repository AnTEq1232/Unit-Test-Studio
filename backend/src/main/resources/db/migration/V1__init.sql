CREATE TABLE test_runs (
    id                  UUID        PRIMARY KEY,
    browser_id_hash     CHAR(64)    NOT NULL,
    source_name         VARCHAR     NOT NULL,
    source_url          VARCHAR     NULL,
    framework           VARCHAR     NOT NULL CHECK (framework IN ('JAVA_JUNIT5', 'TS_VITEST')),
    source_code         TEXT        NOT NULL,
    generated_test_code TEXT        NOT NULL,
    model_used          VARCHAR     NOT NULL,
    tokens_used         INT         NULL,
    created_at          TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_test_runs_browser_created ON test_runs (browser_id_hash, created_at DESC);

CREATE TABLE edge_cases (
    id          UUID    PRIMARY KEY,
    test_run_id UUID    NOT NULL REFERENCES test_runs (id) ON DELETE CASCADE,
    title       VARCHAR NOT NULL,
    category    VARCHAR NOT NULL CHECK (category IN ('NULL_CHECK', 'BOUNDARY', 'EXCEPTION', 'HAPPY_PATH')),
    description TEXT    NOT NULL
);

CREATE INDEX idx_edge_cases_test_run ON edge_cases (test_run_id);

CREATE TABLE daily_usage (
    usage_date    DATE PRIMARY KEY,
    request_count INT  NOT NULL CHECK (request_count >= 0)
);
