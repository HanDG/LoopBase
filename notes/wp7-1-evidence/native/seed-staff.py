"""Seed only artificial clinic/staff authentication prerequisites, no customer/business facts."""
import subprocess
sql="""BEGIN;
DO $$ BEGIN IF current_database()<>'loopbase_wp71_20261029' OR EXISTS(SELECT 1 FROM identity) THEN RAISE EXCEPTION 'owned empty fixture required';END IF;END $$;
INSERT INTO tenant(name,business_type,status) VALUES ('WP7.1人工虚构诊所','CLINIC','ACTIVE');
INSERT INTO identity(phone,status) VALUES ('13800007100','ACTIVE'),('13800007109','ACTIVE');
INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (1,'MINIAPP','sim-owner71','ACTIVE'),(2,'MINIAPP','sim-dentist71','ACTIVE');
INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,1,'FRONTDESK','ACTIVE');
COMMIT;
"""
subprocess.run(['docker','exec','-i','loopbase-pg','psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d','loopbase_wp71_20261029'],input=sql,text=True,check=True,stdout=subprocess.DEVNULL)
print('PASS artificial clinic/staff only; customer/Point/appointments remain empty')
