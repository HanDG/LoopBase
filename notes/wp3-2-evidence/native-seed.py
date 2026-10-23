"""One-time isolated fake fixtures. Tokens stay in memory; no Point is seeded."""
import json, subprocess, urllib.request, uuid
from pathlib import Path
sql="""BEGIN;
DO $$ BEGIN IF current_database()<>'loopbase_wp32_20261023' OR EXISTS(SELECT 1 FROM identity) THEN RAISE EXCEPTION 'not empty isolated fixture DB'; END IF; END $$;
INSERT INTO tenant(name,business_type,status) VALUES ('WP3.2甲诊所','CLINIC','ACTIVE'),('WP3.2乙诊所','CLINIC','ACTIVE');
INSERT INTO identity(phone,status) VALUES ('13800008000','ACTIVE'),('13800008003','ACTIVE');
INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (1,'MINIAPP','sim-owner32','ACTIVE'),(2,'MINIAPP','sim-dentist32','ACTIVE');
INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,1,'FRONTDESK','ACTIVE');
COMMIT;"""
subprocess.run(['docker','exec','-i','loopbase-pg','psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d','loopbase_wp32_20261023'],input=sql.encode(),check=True,stdout=subprocess.DEVNULL)
base='http://127.0.0.1:18932'
def call(path,body,token=None):
    headers={'Content-Type':'application/json'}
    if token:headers['Authorization']='Bearer '+token
    with urllib.request.urlopen(urllib.request.Request(base+path,data=json.dumps(body).encode(),headers=headers)) as response:return json.load(response)
platform=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner32'})['token']
owner=call('/api/session/select-tenant',{'tenantId':1},platform)['token']
patients=[]
for name,phone,ref in [('张三','13800008001',None),('李四','13800008002',1),('王五','13800008004',2)]:
    form={'operationId':str(uuid.uuid4()),'name':name,'phone':phone,'note':'内部记录哨兵，不能出现在客户Point页面'}
    if ref:form.update(referrerId=ref,historical=True)
    patients.append(call('/api/clinic/patients',form,owner)['id'])
assert patients==[1,2,3]
Path(__file__).with_name('native-fixture.json').write_text(json.dumps({'database':'loopbase_wp32_20261023','port':18932,'patients':patients,'pointSeeded':False},indent=2))
print('PASS isolated fixture: three profiles through owner API, chain A->B->C, zero Point; no token logged.')
