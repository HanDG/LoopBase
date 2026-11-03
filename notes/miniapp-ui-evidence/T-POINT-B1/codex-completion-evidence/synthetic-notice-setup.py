import json, urllib.request, uuid
BASE='http://127.0.0.1:18981'
def api(path, body=None, token=None):
    h={'Content-Type':'application/json'}
    if token: h['Authorization']='Bearer '+token
    req=urllib.request.Request(BASE+path,data=None if body is None else json.dumps(body).encode(),headers=h,method='GET' if body is None else 'POST')
    with urllib.request.urlopen(req,timeout=15) as res: return json.load(res)
op=lambda:'ui-'+uuid.uuid4().hex
platform=api('/api/auth/miniapp/session',{'code':'dev:openid:entry-owner'})['token']
owner=api('/api/session/select-tenant',{'tenantId':1},platform)['token']
patient=api('/api/clinic/patients',{'operationId':op(),'name':'人工额外奖励通知来源','phone':'13800008321','referrerId':'5','referralDate':'2026-11-03','historical':False,'note':'人工通知隐私验收设置，不是真实消费'},owner)
print(json.dumps(patient,ensure_ascii=False))
