"""Isolated fake staff and real API profiles only; no appointment or Point fixture inserts."""
import json,subprocess,urllib.request,uuid
from pathlib import Path
sql="""BEGIN;
DO $$ BEGIN IF current_database()<>'loopbase_wp61_20261025' OR EXISTS(SELECT 1 FROM identity) THEN RAISE EXCEPTION 'not empty WP61 DB'; END IF; END $$;
INSERT INTO tenant(name,business_type,status) VALUES ('WP6.1甲诊所','CLINIC','ACTIVE'),('WP6.1乙诊所','CLINIC','ACTIVE');
INSERT INTO identity(phone,status) VALUES ('13800006100','ACTIVE'),('13800006109','ACTIVE');
INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (1,'MINIAPP','sim-owner61','ACTIVE'),(2,'MINIAPP','sim-dentist61','ACTIVE');
INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,1,'FRONTDESK','ACTIVE');
COMMIT;"""
subprocess.run(['docker','exec','-i','loopbase-pg','psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d','loopbase_wp61_20261025'],input=sql.encode(),check=True,stdout=subprocess.DEVNULL)
def call(path,body,token=None):
 headers={'Content-Type':'application/json'}
 if token:headers['Authorization']='Bearer '+token
 with urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:18961'+path,data=json.dumps(body).encode(),headers=headers)) as r:return json.load(r)
platform=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner61'})['token']
owner=call('/api/session/select-tenant',{'tenantId':'1'},platform)['token']
patients=[call('/api/clinic/patients',{'operationId':str(uuid.uuid4()),'name':name,'phone':phone},owner)['id'] for name,phone in [('张三','13800006101'),('李四','13800006102')]]
assert patients==['1','2']
Path(__file__).with_name('fixture.json').write_text(json.dumps({'database':'loopbase_wp61_20261025','port':18961,'patients':patients,'businessRecordsSeeded':False},indent=2))
print('PASS fake staff plus real API profiles; no opening, appointment, notice, Point or application inserted; no tokens logged.')
