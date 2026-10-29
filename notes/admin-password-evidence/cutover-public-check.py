"""Verify deployed bytes and service continuity without using the owner's credentials."""
import datetime,hashlib,json,sys,urllib.request,urllib.error
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');sys.path.insert(0,str(root/'deploy'))
from ssh_transport import ssh
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*args):return None
opener=urllib.request.build_opener(NoRedirect())
before=json.loads((root/'notes/admin-password-evidence/cutover-before.json').read_text())
recent_sample=json.loads((root/'notes/admin-password-evidence/cutover-routes-post-start.json').read_text())
routes_before=json.loads((root/'notes/admin-password-evidence/private-entry-check.json').read_text())
proxy_baseline=json.loads((root/'notes/wp7-1-evidence/cloud-route-applied.json').read_text())
checks={}
for path in ['/','/shopcove','/suiteshift','/visionflow','/loopbase/login.html','/loopbase/admin-login.js','/loopbase/admin-login.css','/loopbase/api.js','/loopbase/api/me']:
    try:
        with opener.open('https://techspacex.tech'+path,timeout=15) as response:code,body=response.status,response.read()
    except urllib.error.HTTPError as response:code,body=response.code,response.read()
    checks[path]={'status':code,'sha256':hashlib.sha256(body).hexdigest()}
    if path in ['/','/shopcove','/suiteshift','/visionflow']:assert code==routes_before['routes'][path]['status']
    elif path=='/loopbase/api/me':assert code==401 and json.loads(body)['error']=='unauthorized'
    else:
        assert code==200
        assert body==(root/'backend/src/main/resources/static'/path.rsplit('/',1)[1]).read_bytes()
snapshot=r'''python3 - <<'PY'
import hashlib,json,subprocess
from pathlib import Path
items=json.loads(subprocess.check_output(['docker','inspect']+subprocess.check_output(['docker','ps','-q'],universal_newlines=True).split(),universal_newlines=True))
rows=[{'name':c['Name'].lstrip('/'),'id':c['Id'],'startedAt':c['State']['StartedAt'],'status':c['State']['Status'],'imageId':c['Image']} for c in items]
print(json.dumps({'containers':rows,'proxyConfigSha256':hashlib.sha256(Path('/clouddream/nginx-proxy-manage/data/nginx/proxy_host/2.conf').read_bytes()).hexdigest()}))
PY
'''
r=ssh(snapshot);assert r.returncode==0
after=json.loads(r.stdout)
old={c['name']:c for c in before['containers'] if c['name']!='loopbase-backend-1'}
unchanged={c['name']:c for c in after['containers'] if c['name']!='loopbase-backend-1'}
assert old==unchanged
assert after['proxyConfigSha256']==recent_sample['proxyConfigSha256']==proxy_baseline['afterSha256']
build=json.loads((root/'notes/admin-password-evidence/web-only-build.json').read_text())
backend=next(c for c in after['containers'] if c['name']=='loopbase-backend-1')
assert backend['imageId']==build['imageId']
record={'checkedAtUtc':datetime.datetime.now(datetime.timezone.utc).isoformat(),'httpsChecks':checks,
        'after':after,'unchangedContainers':len(unchanged),'allOtherContainersUnchanged':True,
        'proxyConfigMatchesArchivedWP71':True,'currentImageVerified':True,'ownerPasswordUsedByAgent':False,
        'routeBaseline':'private-entry-check.json (before this cutover)',
        'proxyBaseline':'../wp7-1-evidence/cloud-route-applied.json afterSha256 (before this cutover)',
        'recentRouteSample':'cutover-routes-post-start.json; collected after backend startup',
        'ownerRealPublicLogin':'not performed by agent','publicCutoverVerified':True}
(root/'notes/admin-password-evidence/cutover-public-check.json').write_text(json.dumps(record,indent=2))
print('PASS public TLS assets/API401; unchanged existing routes and',len(unchanged),'other containers; proxy unchanged.')
