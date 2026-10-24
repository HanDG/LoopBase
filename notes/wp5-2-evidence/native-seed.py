"""One-time fake identities and customer profiles; no Point/application/redemption seed."""
import json, subprocess, urllib.request, uuid
from pathlib import Path
sql="""BEGIN;
DO $$ BEGIN IF current_database()<>'loopbase_wp52_20261024' OR EXISTS(SELECT 1 FROM identity) THEN RAISE EXCEPTION 'not empty isolated fixture DB'; END IF; END $$;
INSERT INTO tenant(name,business_type,status) VALUES ('WP5.2甲诊所','CLINIC','ACTIVE'),('WP5.2乙诊所','CLINIC','ACTIVE');
INSERT INTO identity(phone,status) VALUES ('13800009000','ACTIVE'),('13800009003','ACTIVE');
INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (1,'MINIAPP','sim-owner52','ACTIVE'),(2,'MINIAPP','sim-dentist52','ACTIVE');
INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,1,'FRONTDESK','ACTIVE');
COMMIT;"""
subprocess.run(['docker','exec','-i','loopbase-pg','psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d','loopbase_wp52_20261024'],input=sql.encode(),check=True,stdout=subprocess.DEVNULL)
def call(path,body,token=None):
    headers={'Content-Type':'application/json'}
    if token:headers['Authorization']='Bearer '+token
    with urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:18952'+path,data=json.dumps(body).encode(),headers=headers)) as response:return json.load(response)
platform=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner52'})['token']
owner=call('/api/session/select-tenant',{'tenantId':1},platform)['token']
profiles=[]
for name,phone in [('张三','13800009001'),('李四','13800009002')]:
    profiles.append(call('/api/clinic/patients',{'operationId':str(uuid.uuid4()),'name':name,'phone':phone,'note':'内部哨兵，客户Point页面不可见'},owner)['id'])
assert profiles==['1','2']
Path(__file__).with_name('native-fixture.json').write_text(json.dumps({'database':'loopbase_wp52_20261024','port':18952,'patients':profiles,'pointSeeded':False},indent=2))
print('PASS two profiles through existing owner API; no application, Point or redemption seeded; no token logged.')
