"""Owned isolated DB fixture only; tokens remain in memory and never enter the evidence."""
import json, urllib.request, uuid
from pathlib import Path
BASE='http://127.0.0.1:18922'
def api(path,body=None,token=None,method='POST'):
    headers={'Content-Type':'application/json'}
    if token: headers['Authorization']='Bearer '+token
    req=urllib.request.Request(BASE+path,data=None if body is None else json.dumps(body).encode(),headers=headers,method=method)
    with urllib.request.urlopen(req,timeout=10) as r: return json.load(r)
api('/api/admin/bootstrap')
admin=api('/api/auth/miniapp/bind',{'code':'dev:openid:sim-admin','phone':'13900002200'})['token']
one=api('/api/admin/tenants',{'name':'WP2.2验收诊所','businessType':'CLINIC','ownerPhone':'13900002201'},admin)['tenantId']
two=api('/api/admin/tenants',{'name':'WP2.2另一诊所','businessType':'CLINIC','ownerPhone':'13900002299'},admin)['tenantId']
assert (one,two)==(1,2)
boss=api('/api/auth/miniapp/bind',{'code':'dev:openid:sim-boss','phone':'13900002201'})['token']
owner=api('/api/session/select-tenant',{'tenantId':one},boss)['token']
api('/api/tenant/staff/invite',{'phone':'13900002202'},owner)
api('/api/auth/miniapp/bind',{'code':'dev:openid:sim-customer-frontdesk','phone':'13900002202'})
zhang=api('/api/clinic/patients',{'operationId':str(uuid.uuid4()),'name':'张三','phone':'13800002201','note':'只供诊所内部的验收备注'},owner)
api(f"/api/clinic/patients/{zhang['id']}/point-adjustments",{'operationId':str(uuid.uuid4()),'direction':'ADD','points':'12','reason':'访问管理前的保留基线'},owner)
result={'fixture':'owned isolated local fake DB only','clinics':[one,two], 'prebuilt':{'patientId':zhang['id'],'name':'张三','phoneTail':'2201'},
        'pointRetentionBaseline':'12','staffAlsoCustomer':{'phoneTail':'2202','fakeIdentity':'sim-customer-frontdesk'}}
Path(__file__).with_name('seed-summary.json').write_text(json.dumps(result,ensure_ascii=False,indent=2))
print('PASS: two clinics, owner/staff credentials, one prebuilt customer and 12 Point retention baseline; no tokens archived.')
