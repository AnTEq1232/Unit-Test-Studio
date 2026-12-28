-- Files of the same project that the tested code uses. They are not tested themselves.
CREATE TABLE other_files (
    id          UUID    PRIMARY KEY,
    test_run_id UUID    NOT NULL REFERENCES test_runs (id) ON DELETE CASCADE,
    name        VARCHAR NOT NULL,
    code        TEXT    NOT NULL,
    UNIQUE (test_run_id, name)
);
