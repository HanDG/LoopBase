"""A second fake staff actor changes the real API record while the native form remains open."""
import json,urllib.request,uuid
def call(path,body=None,token=None,method=None):
 h={'Content-Type':'application/json'}
 if token:h['Authorization']='Bearer '+token
 r=urllib.request.Request('http://127.0.0.1:18941'+path,data=None if body is None else json.dumps(body).encode(),headers=h,method=method)
 with urllib.request.urlopen(r) as response:return json.load(response)
p=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-dentist41'})['token'];token=call('/api/session/select-tenant',{'tenantId':'1'},p)['token']
before=call('/api/clinic/patients/1',token=token)
after=call('/api/clinic/patients/1/contact',{'operationId':str(uuid.uuid4()),'expectedContactVersion':before['contactVersion'],'contactDate':'2026-10-28','note':'另一位牙医的新安排'},token,'PUT')
assert int(after['contactVersion'])==int(before['contactVersion'])+1
print('PASS second fake dentist updated current contact via protected HTTP; native old form untouched; no tokens logged.')
