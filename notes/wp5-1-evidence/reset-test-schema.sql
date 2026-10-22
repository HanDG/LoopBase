-- ONLY the disposable LoopBase test database; no development/demo database.
BEGIN;
DO $$ BEGIN
  IF current_database() <> 'loopbase_test' THEN RAISE EXCEPTION 'Wrong test database'; END IF;
  IF EXISTS (SELECT 1 FROM pg_stat_activity WHERE datname=current_database() AND pid<>pg_backend_pid())
    THEN RAISE EXCEPTION 'Another connection owns the test database'; END IF;
END $$;
DROP SCHEMA public CASCADE;
CREATE SCHEMA public;
COMMIT;
