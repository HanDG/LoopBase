DO $$ BEGIN
  IF current_database()<>'loopbase_wp51_20261022' THEN RAISE EXCEPTION 'Wrong isolated database'; END IF;
END $$;
DROP TRIGGER IF EXISTS wp51_native_delay ON point_operation;
DROP FUNCTION IF EXISTS wp51_native_delay_reward();
