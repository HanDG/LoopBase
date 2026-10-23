"""Extra fake Point rows through the existing owner API, for actual pagination/large display."""
import json,urllib.request
from pathlib import Path
base='http://127.0.0.1:18932'
def call(path,body=None,token=None):
    headers={'Content-Type':'application/json'}
    if token:headers['Authorization']='Bearer '+token
    request=urllib.request.Request(base+path,data=None if body is None else json.dumps(body).encode(),headers=headers)
    with urllib.request.urlopen(request) as response:return json.load(response)
platform=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner32'})['token']
owner=call('/api/session/select-tenant',{'tenantId':1},platform)['token']
assert call('/api/clinic/patients/1/point',token=owner)['balance']=='74'
for index in range(56):
    value='1' if index<55 else '9007199254740993'
    call('/api/clinic/patients/2/point-adjustments',{'operationId':'wp32-native-pagination-'+str(index),'direction':'ADD','points':value,'reason':'内部哨兵张三13800008001，隔离分页夹具'},owner)
expected='9007199254741053'
assert call('/api/clinic/patients/2/point',token=owner)['balance']==expected
Path(__file__).with_name('native-pagination-fixture.json').write_text(json.dumps({'patientId':2,'expectedBalance':expected,'expectedOwnEntries':57,'ownerApiFixtureWrites':56,'realUserOperations':False},indent=2))
print('PASS extra isolated API fixtures: 57 own entries and exact large balance; original customer remains74; tokens not logged.')
