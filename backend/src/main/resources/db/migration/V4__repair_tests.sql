-- The only attempt to repair tests that were written incorrectly. Empty when there was none.
ALTER TABLE test_runs
    ADD COLUMN repair_status VARCHAR NULL CHECK (repair_status IN ('STARTED', 'REPAIRED', 'FAILED'));
