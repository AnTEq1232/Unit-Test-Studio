-- Links every explanation to one generated test. Runs saved before this change have neither value.
ALTER TABLE edge_cases
    ADD COLUMN test_name VARCHAR NULL,
    ADD COLUMN fails_if  TEXT    NULL;
