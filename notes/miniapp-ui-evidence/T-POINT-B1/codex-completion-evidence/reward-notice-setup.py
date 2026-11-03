import json, urllib.request, uuid, pathlib
BASE='http://127.0.0.1:18981'
def api(path, body=None, token=None):
    h={'Content-Type':'application/json'}
    if token: h['Authorization']='Bearer '+token
    req=urllib.request.Request(BASE+path,data=None if body is None else json.dumps(body).encode(),headers=h,method='GET' if body is None else 'POST')
    with urllib.request.urlopen(req,timeout=15) as res: return json.load(res)
platform=api('/api/auth/miniapp/session',{'code':'dev:openid:entry-owner'})['token']
owner=api('/api/session/select-tenant',{'tenantId':1},platform)['token']
context=api('/api/clinic/patients/9/reward-context',token=owner)
assert context['direct']['id']=='5' and context['indirect']['id']=='4', 'Unexpected referral context'
reward=api('/api/clinic/rewards',{'operationId':'ui-'+uuid.uuid4().hex,'consumerPatientId':'9','expectedDirectPatientId':'5','expectedIndirectPatientId':'4','directPoints':'1','indirectPoints':'5','note':'人工通知隐私验收设置Point原文，不是真实消费'},owner)
out={'method':'normal business APIs; data setup only, not GUI reward entry proof','consumerPatientId':'9','syntheticPhone':'13800008321','reward':reward,'expectedPatient4BalanceAfter':'85','previousEndedRequestBalanceWas':'80','noRealDataOrWechat':True}
pathlib.Path('/mnt/d/Project/LoopBase/notes/miniapp-ui-evidence/T-POINT-B1/codex-completion-evidence/extra-notice-setup.json').write_text(json.dumps(out,ensure_ascii=False,indent=2))
print(json.dumps(out,ensure_ascii=False))
