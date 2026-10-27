"""Only isolated fake staff and API basic profiles; business facts come from actual UI."""
import json,subprocess,urllib.request,uuid
from pathlib import Path
sql="""BEGIN;
DO $$ BEGIN IF current_database()<>'loopbase_wp41_20261027' OR EXISTS(SELECT 1 FROM identity) THEN RAISE EXCEPTION 'not empty owned DB'; END IF; END $$;
INSERT INTO tenant(name,business_type,status) VALUES ('WP4.1甲诊所','CLINIC','ACTIVE'),('WP4.1乙诊所','CLINIC','ACTIVE');
INSERT INTO identity(phone,status) VALUES ('13800004100','ACTIVE'),('13800004109','ACTIVE');
INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (1,'MINIAPP','sim-owner41','ACTIVE'),(2,'MINIAPP','sim-dentist41','ACTIVE');
INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,1,'FRONTDESK','ACTIVE');
COMMIT;"""
subprocess.run(['docker','exec','-i','loopbase-pg','psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d','loopbase_wp41_20261027'],input=sql.encode(),check=True,stdout=subprocess.DEVNULL)
def call(path,body,token=None):
 h={'Content-Type':'application/json'}
 if token:h['Authorization']='Bearer '+token
 with urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:18941'+path,data=json.dumps(body).encode(),headers=h)) as r:return json.load(r)
p=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner41'})['token']
t=call('/api/session/select-tenant',{'tenantId':'1'},p)['token']
patients=[call('/api/clinic/patients',{'operationId':str(uuid.uuid4()),'name':name,'phone':phone},t)['id'] for name,phone in [('张三','13800004101'),('李四','13800004102'),('王五','13800004103')]]
assert patients==['1','2','3']
Path(__file__).with_name('fixture.json').write_text(json.dumps({'database':'loopbase_wp41_20261027','port':18941,'patients':patients,'businessFactsSeeded':False},indent=2))
print('PASS isolated fake staff + API basic profiles; no referrals/contact/Point/requests/appointments seeded; no tokens logged.')
