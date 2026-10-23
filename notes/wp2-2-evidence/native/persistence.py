import json, urllib.request, uuid
def api(path,body=None,token=None):
    headers={'Content-Type':'application/json'}
    if token: headers['Authorization']='Bearer '+token
    req=urllib.request.Request('http://127.0.0.1:18922'+path,data=None if body is None else json.dumps(body).encode(),headers=headers,method='GET' if body is None else 'POST')
    with urllib.request.urlopen(req,timeout=10) as r:return json.load(r)
p=api('/api/auth/miniapp/session',{'code':'dev:openid:sim-customer-frontdesk'})
assert p['kind']=='PLATFORM' and len(p['merchants'])==1 and p['merchants'][0]['roleType']=='FRONTDESK'
clinics=api('/api/member/clinics',token=p['token'])
assert clinics=={'clinics':[{'scene':'clinic-a','tenantName':'WP2.2验收诊所'}]}
m=api('/api/member/enter-clinic',{'operationId':str(uuid.uuid4()),'scene':'clinic-a'},p['token'])
own=api('/api/member/me',token=m['token'])
assert own['name']=='牙医本人' and own['phoneTail']=='2202' and own['verificationSource']=='FAKE'
assert set(own)=={'patientId','name','phoneTail','tenantName','roleType','verificationSource'}
print('PASS new login: merchant FRONTDESK and separate clinic metadata, existing proof reused, six-field own identity matches saved customer; no tokens archived.')
