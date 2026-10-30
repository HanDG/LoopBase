"""Read-only baseline for the existing authorized LoopBase deployment."""
import hashlib,json,sys,urllib.error,urllib.request
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');sys.path.insert(0,str(root/'deploy'))
from ssh_transport import ssh

payload=r'''python3 - <<'PY'
import hashlib,json,subprocess
from pathlib import Path
rows=json.loads(subprocess.check_output(['docker','inspect']+subprocess.check_output(['docker','ps','-q'],universal_newlines=True).split(),universal_newlines=True))
containers=[{'name':c['Name'].lstrip('/'),'id':c['Id'],'startedAt':c['State']['StartedAt'],'status':c['State']['Status'],'imageId':c['Image']} for c in rows]
backend=next(c for c in rows if c['Name']=='/loopbase-backend-1')
pg=next(c for c in rows if c['Name']=='/loopbase-postgres-1')
assert backend['Config']['Labels']['com.docker.compose.project']=='loopbase'
assert pg['Config']['Labels']['com.docker.compose.project']=='loopbase' and not pg['HostConfig'].get('PortBindings')
assert backend['HostConfig']['PortBindings']=={'8090/tcp':[{'HostIp':'172.17.0.1','HostPort':'18090'}]}
state=subprocess.check_output(['docker','exec',pg['Id'],'psql','-U','loopbase','-d','loopbase','-Atc',"SELECT count(*) FROM platform_admin_password p JOIN identity i ON i.id=p.identity_id WHERE p.username='admin' AND NOT p.must_change AND i.status='ACTIVE' AND EXISTS(SELECT 1 FROM platform_admin_grant g WHERE g.grantee_identity_id=p.identity_id AND g.status='ACTIVE')"],universal_newlines=True).strip()
assert state=='1'
print(json.dumps({'containers':containers,'passwordState':{'mustChange':False,'activeBoundAdministrator':True},
    'proxyConfigSha256':hashlib.sha256(Path('/clouddream/nginx-proxy-manage/data/nginx/proxy_host/2.conf').read_bytes()).hexdigest(),
    'composeSha256':hashlib.sha256(Path('/opt/loopbase/compose.yml').read_bytes()).hexdigest()}))
PY
'''
result=ssh(payload);assert result.returncode==0,'Read-only preflight failed'
record=json.loads(result.stdout)
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*args):return None
opener=urllib.request.build_opener(NoRedirect())
record['routes']={}
for path in ['/','/shopcove','/suiteshift','/visionflow','/loopbase/login.html']:
    try:
        with opener.open('https://techspacex.tech'+path,timeout=20) as response:status,body=response.status,response.read()
    except urllib.error.HTTPError as response:status,body=response.code,response.read()
    record['routes'][path]={'status':status,'sha256':hashlib.sha256(body).hexdigest()}
record['composeMatchesRepository']=record['composeSha256']==hashlib.sha256((root/'deploy/compose.yml').read_bytes()).hexdigest()
assert record['composeMatchesRepository']
(root/'notes/admin-console-evidence/cloud-before.json').write_text(json.dumps(record,indent=2)+'\n')
print('Read-only baseline saved; existing LoopBase binding, password state and other routes verified.')
