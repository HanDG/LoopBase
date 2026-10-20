\set ON_ERROR_STOP on
DO $$ BEGIN
    IF current_database() <> 'loopbase_first_flow_20261020' THEN
        RAISE EXCEPTION 'Only the isolated first-flow UI database is allowed';
    END IF;
END $$;
DROP TRIGGER IF EXISTS native_repeat_save_delay ON clinic_patient;
DROP FUNCTION IF EXISTS native_repeat_save_delay();
