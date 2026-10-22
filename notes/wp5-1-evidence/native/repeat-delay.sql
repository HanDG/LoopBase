-- Only the synthetic D04 source in this task's dedicated database.
DO $$ BEGIN
  IF current_database()<>'loopbase_wp51_20261022' OR NOT EXISTS (SELECT 1 FROM clinic_patient WHERE id=7 AND name='赵九')
    THEN RAISE EXCEPTION 'Wrong isolated native fixture'; END IF;
END $$;
CREATE FUNCTION wp51_native_delay_reward() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN PERFORM pg_sleep(8); RETURN NEW; END $$;
CREATE TRIGGER wp51_native_delay BEFORE INSERT ON point_operation FOR EACH ROW
WHEN (NEW.kind='REWARD' AND NEW.consumer_patient_id=7) EXECUTE FUNCTION wp51_native_delay_reward();
