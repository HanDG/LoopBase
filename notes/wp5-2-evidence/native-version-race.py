"""Controlled second owner device saves an actual correction while UI form is open."""
import json, urllib.request, uuid

def call(path,body=None,token=None):
    headers={'Content-Type':'application/json'}
    if token:headers['Authorization']='Bearer '+token
    with urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:18952'+path,data=None if body is None else json.dumps(body).encode(),headers=headers)) as r:return json.load(r)

p=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner52'})['token']
o=call('/api/session/select-tenant',{'tenantId':1},p)['token']
d=call('/api/clinic/redemptions/3',token=o)
assert d['actualPoints']=='30' and d['request']['id']=='4' and d['request']['state']=='ENDED'
call('/api/clinic/redemptions/3/corrections',{'operationId':str(uuid.uuid4()),'actualPoints':'35','expectedVersion':d['version'],'expectedRequestVersion':d['request']['version'],'reason':'受控第二设备核对为35，供原生旧版本冲突实操'},o)
print('PASS controlled second-device API correction30->35; original UI version is now stale, no token recorded.')
