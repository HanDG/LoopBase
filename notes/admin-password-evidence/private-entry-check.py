"""Read-only checks; never reads or resets an administrator password."""
import datetime,hashlib,json,sys,urllib.error,urllib.request
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');sys.path.insert(0,str(root/'deploy'))
from ssh_transport import ssh
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*args):return None
opener=urllib.request.build_opener(NoRedirect())
routes={}
for path in ['/','/shopcove','/suiteshift','/visionflow','/loopbase/login.html','/loopbase/api/me']:
    try:
        with opener.open('https://techspacex.tech'+path,timeout=15) as response:status,body=response.status,response.read()
    except urllib.error.HTTPError as response:status,body=response.code,response.read()
    routes[path]={'status':status,'sha256':hashlib.sha256(body).hexdigest()}
    if path=='/loopbase/login.html':assert status==200 and b'btn-start' in body
assert routes['/loopbase/api/me']['status']==401
result=ssh("docker exec loopbase-postgres-1 psql -U loopbase -d loopbase -Atc 'SELECT username,must_change FROM platform_admin_password'")
assert result.returncode==0
value=result.stdout.decode().strip()
assert value in ['admin|t','admin|f']
record={'checkedAtUtc':datetime.datetime.now(datetime.timezone.utc).isoformat(),'routes':routes,
        'firstPasswordChangeCompleted':value=='admin|f','publicApplicationStillOld':True,
        'passwordReadOrChangedByAgent':False,'webOnlySupplementDeployed':False}
(root/'notes/admin-password-evidence/private-entry-check.json').write_text(json.dumps(record,indent=2))
print('Read-only entry checks passed; first-password change complete:',record['firstPasswordChangeCompleted'])
