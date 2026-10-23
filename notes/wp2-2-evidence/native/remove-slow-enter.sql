DO $$ BEGIN IF current_database()<>'loopbase_wp22_20261023_0938' THEN RAISE EXCEPTION 'wrong database'; END IF; END $$;
DROP TRIGGER IF EXISTS wp22_native_slow_enter ON member_operation;
DROP FUNCTION IF EXISTS wp22_native_slow_enter();
