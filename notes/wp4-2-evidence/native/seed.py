"""Only staff identities are seeded; clinical business and AI actions must use actual UI."""
import subprocess
sql="""BEGIN;
DO $$ BEGIN IF current_database()<>'loopbase_wp42_20261028' OR EXISTS(SELECT 1 FROM identity) THEN RAISE EXCEPTION 'not empty owned DB'; END IF; END $$;
INSERT INTO tenant(name,business_type,status) VALUES ('WP4.2人工虚构诊所','CLINIC','ACTIVE');
INSERT INTO identity(phone,status) VALUES ('13800004200','ACTIVE'),('13800004209','ACTIVE');
INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (1,'MINIAPP','sim-owner42','ACTIVE'),(2,'MINIAPP','sim-dentist42','ACTIVE');
INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,1,'FRONTDESK','ACTIVE');
COMMIT;"""
subprocess.run(['docker','exec','-i','loopbase-pg','psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d','loopbase_wp42_20261028'],input=sql.encode(),check=True,stdout=subprocess.DEVNULL)
print('PASS isolated artificial staff seeded; no patient/note/AI/Point/appointment facts seeded.')
