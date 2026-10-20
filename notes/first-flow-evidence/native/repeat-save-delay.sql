\set ON_ERROR_STOP on
DO $$ BEGIN
    IF current_database() <> 'loopbase_first_flow_20261020' THEN
        RAISE EXCEPTION 'Only the isolated first-flow UI database is allowed';
    END IF;
END $$;
CREATE FUNCTION native_repeat_save_delay() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.registered_phone = '13900009202' THEN
        PERFORM pg_sleep(8);
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER native_repeat_save_delay BEFORE INSERT ON clinic_patient
FOR EACH ROW EXECUTE FUNCTION native_repeat_save_delay();
