BEGIN;
DO $$ BEGIN
 IF current_database()<>'loopbase_wp32_20261023' OR (SELECT count(*) FROM clinic_patient)<>3 THEN RAISE EXCEPTION 'wrong fixture'; END IF;
END $$;
INSERT INTO role(identity_id,tenant_id,role_type,status)
SELECT identity_id,tenant_id,'FRONTDESK','ACTIVE' FROM clinic_patient WHERE id=1;
COMMIT;
