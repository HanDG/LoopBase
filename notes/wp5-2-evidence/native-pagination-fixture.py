"""AUTHOR fixture: real APIs create B's large Point and 56 records, not 56 UI forms."""
import json, urllib.request, uuid
from pathlib import Path

def call(path,body=None,token=None):
    headers={'Content-Type':'application/json'}
    if token:headers['Authorization']='Bearer '+token
    req=urllib.request.Request('http://127.0.0.1:18952'+path,data=None if body is None else json.dumps(body).encode(),headers=headers)
    with urllib.request.urlopen(req) as response:return json.load(response)

op=lambda:str(uuid.uuid4())
platform=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner52'})['token']
owner=call('/api/session/select-tenant',{'tenantId':1},platform)['token']
proof=call('/api/member/authorize',{'operationId':op(),'scene':'clinic-a','loginCode':'wp52-login-3','phoneAuthorizationCode':'wp52-phone-3'})['token']
member=call('/api/member/enter-clinic',{'operationId':op(),'scene':'clinic-a','name':''},proof)['token']
summary=call('/api/member/exchange-summary',token=member)
assert summary['balance']=='0' and summary['scope']['patientId']=='2'
call('/api/clinic/patients/2/point-adjustments',{'operationId':op(),'direction':'ADD','points':'18014398509482086','reason':'内部甲张三13800009001消费哨兵，仅API分页夹具'},owner)
large=call('/api/clinic/patients/2/redemptions',{'operationId':op(),'points':'9007199254740993','method':'CASH','confirmedActual':True,'requestId':None,'expectedRequestVersion':None,'expectedActiveRequestId':None,'unlinkedConfirmed':True},owner)
request=call('/api/member/exchange-requests',{'operationId':op(),'points':'60','preferredMethod':'OFFSET'},member)
for _ in range(55):
    current=call('/api/clinic/exchange-requests/'+request['id'],token=owner)
    call('/api/clinic/patients/2/redemptions',{'operationId':op(),'points':'1','method':'OFFSET','confirmedActual':True,'requestId':request['id'],'expectedRequestVersion':current['version'],'expectedActiveRequestId':request['id'],'unlinkedConfirmed':False},owner)
summary=call('/api/member/exchange-summary',token=member)
assert summary['balance']=='9007199254741038' and summary['activeRequest']['pending']=='5'
metadata={'database':'loopbase_wp52_20261024','patientId':'2','largeRecordId':large['id'],'requestId':request['id'],'balance':summary['balance'],'records':56,'fixtureTransport':'real API, not native forms'}
Path(__file__).parent.joinpath('native/pagination-fixture.json').write_text(json.dumps(metadata,indent=2))
print('PASS API-only B fixture: exact large Point, 56 redemptions, request has55 redeemed/5 pending. No token recorded.')
