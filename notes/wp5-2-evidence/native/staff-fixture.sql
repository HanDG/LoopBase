-- Isolated native initial-role fixture, never a production permission change.
DO $$ BEGIN IF current_database()<>'loopbase_wp52_20261024' THEN RAISE EXCEPTION 'wrong fixture database'; END IF; END $$;
INSERT INTO role(identity_id,tenant_id,role_type,status)
SELECT identity_id,1,'FRONTDESK','ACTIVE' FROM clinic_patient p WHERE id=1 AND tenant_id=1
AND NOT EXISTS(SELECT 1 FROM role r WHERE r.identity_id=p.identity_id AND r.tenant_id=1 AND r.role_type='FRONTDESK' AND r.status='ACTIVE');
