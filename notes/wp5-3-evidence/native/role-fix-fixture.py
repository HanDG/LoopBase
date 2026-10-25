"""Explicit HTTP fixture for the final local-only revoked-MEMBER native walk."""
import json,sys,uuid,urllib.request
from pathlib import Path

def call(path,body,token=None):
    headers={'Content-Type':'application/json'}
    if token: headers['Authorization']='Bearer '+token
    with urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:18953'+path,data=json.dumps(body).encode(),headers=headers)) as response:
        return json.load(response)

platform=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner53'})['token']
owner=call('/api/session/select-tenant',{'tenantId':'1'},platform)['token']
action=sys.argv[1]
assert action in ('prepare','restore')
if action=='prepare':
    call('/api/clinic/patients/1/point-adjustments',{'operationId':str(uuid.uuid4()),'direction':'ADD','points':'1','reason':'独立验收撤权修复原生核对'},owner)
call('/api/clinic/patients/1/member-access',{'operationId':str(uuid.uuid4()),'action':'REVOKE' if action=='prepare' else 'RESTORE','reason':'独立验收撤权修复核对'},owner)
print('PASS explicit HTTP fixture:',action,'; no tokens logged; +1 Point only in prepare, no implicit notification retry.')
