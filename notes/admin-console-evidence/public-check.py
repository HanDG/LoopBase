"""Check the released bytes and unchanged neighbors without using the real admin password."""
import datetime,hashlib,json,sys,urllib.error,urllib.request
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');sys.path.insert(0,str(root/'deploy'))
from ssh_transport import ssh
evidence=root/'notes/admin-console-evidence'
before=json.loads((evidence/'cloud-before.json').read_text());build=json.loads((evidence/'build.json').read_text())
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*args):return None
opener=urllib.request.build_opener(NoRedirect());checks={}
for path in ['/','/shopcove','/suiteshift','/visionflow']+['/loopbase/'+name for name in ['login.html','admin-login.js','dashboard.html','account.html','tenants.html','tenants.js','roles.html','roles.js','audit.html','audit.js','admin-shell.js','admin-console.js','admin-console.css']]+['/loopbase/api/admin/account','/loopbase/api/admin/overview']:
    try:
        with opener.open('https://techspacex.tech'+path,timeout=20) as response:status,body=response.status,response.read()
    except urllib.error.HTTPError as response:status,body=response.code,response.read()
    checks[path]={'status':status,'sha256':hashlib.sha256(body).hexdigest()}
    if path in before['routes'] and not path.startswith('/loopbase/'):assert status==before['routes'][path]['status']
    elif '/api/admin/' in path:assert status==401 and json.loads(body)['error']=='unauthorized'
    else:assert status==200 and body==(root/'backend/src/main/resources/static'/path.rsplit('/',1)[1]).read_bytes()
payload=r'''python3 - <<'PY'
import hashlib,json,subprocess
from pathlib import Path
rows=json.loads(subprocess.check_output(['docker','inspect']+subprocess.check_output(['docker','ps','-q'],universal_newlines=True).split(),universal_newlines=True))
print(json.dumps({'containers':[{'name':c['Name'].lstrip('/'),'id':c['Id'],'startedAt':c['State']['StartedAt'],'status':c['State']['Status'],'imageId':c['Image']} for c in rows],
    'proxyConfigSha256':hashlib.sha256(Path('/clouddream/nginx-proxy-manage/data/nginx/proxy_host/2.conf').read_bytes()).hexdigest()}))
PY
'''
result=ssh(payload);assert result.returncode==0
after=json.loads(result.stdout)
previous={row['name']:row for row in before['containers'] if row['name']!='loopbase-backend-1'}
current={row['name']:row for row in after['containers'] if row['name']!='loopbase-backend-1'}
assert previous==current,'A neighboring container changed; do not claim unchanged continuity'
assert after['proxyConfigSha256']==before['proxyConfigSha256']
backend=next(row for row in after['containers'] if row['name']=='loopbase-backend-1');assert backend['imageId']==build['imageId']
record={'checkedAtUtc':datetime.datetime.now(datetime.timezone.utc).isoformat(),'httpsChecks':checks,'after':after,
    'unchangedContainers':len(current),'allOtherContainersUnchanged':True,'proxyUnchanged':True,
    'currentImageVerified':True,'realAdminPasswordUsedByAgent':False,'publicVerificationPassed':True}
(evidence/'public-check.json').write_text(json.dumps(record,indent=2)+'\n')
print('PASS public assets and API401; all',len(current),'neighboring containers and existing proxy unchanged.')
