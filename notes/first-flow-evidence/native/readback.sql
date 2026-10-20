\set ON_ERROR_STOP on
DO $$ BEGIN
    IF current_database() <> 'loopbase_first_flow_20261020' THEN
        RAISE EXCEPTION 'Only the isolated first-flow UI database is allowed';
    END IF;
END $$;
SELECT jsonb_pretty(jsonb_build_object(
    'database', current_database(),
    'patientCount', (SELECT count(*) FROM clinic_patient),
    'patients', (SELECT jsonb_agg(to_jsonb(p) ORDER BY p.id) FROM clinic_patient p WHERE p.id IN (4,5)),
    'history', (SELECT jsonb_agg(to_jsonb(h) ORDER BY h.id) FROM patient_history h WHERE h.patient_id IN (4,5)),
    'staffRegistrationOperations', (SELECT count(*) FROM patient_operation WHERE payload #>> '{form,phone}' = '13900009202'),
    'leftoverDelayFunctions', (SELECT count(*) FROM pg_proc WHERE proname = 'native_repeat_save_delay'),
    'leftoverDelayTriggers', (SELECT count(*) FROM pg_trigger WHERE tgname = 'native_repeat_save_delay')
));
