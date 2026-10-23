DO $$ BEGIN IF current_database()<>'loopbase_wp22_20261023_0938' THEN RAISE EXCEPTION 'wrong database'; END IF; END $$;
CREATE FUNCTION wp22_native_slow_enter() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.action='ENTER' THEN PERFORM pg_sleep(6); END IF; RETURN NEW; END $$;
CREATE TRIGGER wp22_native_slow_enter BEFORE INSERT ON member_operation FOR EACH ROW EXECUTE FUNCTION wp22_native_slow_enter();
