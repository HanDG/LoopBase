"""Prepare 52 legitimate independent saves through HTTP for native pagination, not 52 manual form clicks."""
import json,subprocess,urllib.request,uuid
from pathlib import Path
def sql(query):
    return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp53_20261025','-Atc',query],text=True).strip()
assert sql('SELECT current_database()')=='loopbase_wp53_20261025'
assert sql("SELECT count(*) FROM point_operation WHERE operation_id LIKE 'wp53-page-%'")=='0','fixture already applied'
def call(path,body=None,token=None):
    h={'Content-Type':'application/json'}
    if token:h['Authorization']='Bearer '+token
    data=None if body is None else json.dumps(body).encode()
    with urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:18953'+path,data=data,headers=h)) as r:return json.load(r)
token=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner53'})['token']
owner=call('/api/session/select-tenant',{'tenantId':'1'},token)['token']
before=int(call('/api/clinic/patients/2/point',token=owner)['balance'])
for i in range(52):
    amount='9007199254740993' if i==51 else '1'
    call('/api/clinic/patients/2/point-adjustments',{'operationId':f'wp53-page-{i}','direction':'ADD','points':amount,'reason':'隔离分页夹具；内部哨兵13911112222'},owner)
after=call('/api/clinic/patients/2/point',token=owner)['balance']
assert after==str(before+51+9007199254740993)
Path(__file__).with_name('native-pagination.json').write_text(json.dumps({'independentApiSaves':52,'patientId':'2','before':str(before),'after':after,'notManualFormClicks':True},indent=2))
print('PASS 52 actual API operations prepare pagination; exact large final balance',after,'no token logged.')
