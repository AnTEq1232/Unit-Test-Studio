-- The result of running the generated tests. Empty when they have not been run.
ALTER TABLE test_runs
    ADD COLUMN execution_status VARCHAR NULL CHECK (execution_status IN ('COMPLETED', 'NEEDS_OTHER_CODE',
        'CODE_DOES_NOT_COMPILE', 'TEST_DOES_NOT_COMPILE', 'NO_TESTS', 'TIMED_OUT', 'CRASHED')),
    ADD COLUMN execution_detail TEXT NULL;

CREATE TABLE test_results (
    id          UUID    PRIMARY KEY,
    test_run_id UUID    NOT NULL REFERENCES test_runs (id) ON DELETE CASCADE,
    test_name   VARCHAR NOT NULL,
    outcome     VARCHAR NOT NULL CHECK (outcome IN ('PASSED', 'FAILED', 'BROKEN')),
    message     TEXT    NULL
);

CREATE INDEX idx_test_results_test_run ON test_results (test_run_id);
