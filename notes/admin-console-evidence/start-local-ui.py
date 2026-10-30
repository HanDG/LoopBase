"""Disposable synthetic console fixture, isolated from loopbase_test and real admin credentials."""
import hashlib,json,os,shutil,subprocess,time,sys
from pathlib import Path
from urllib.request import Request,urlopen

root=Path('/mnt/d/Project/LoopBase')
db='loopbase_admin_console_20261030'
folder=Path('/tmp/loopbase-admin-console-ui-20261030')
assert not folder.exists(),'Fixture already exists; inspect it before reuse'
folder.mkdir(mode=0o700)
def sql(statement):
    return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d',db,'-v','ON_ERROR_STOP=1','-qAtc',statement],text=True).strip()
reuse=sys.argv[1:]==['--reuse']
if reuse:
    assert sql("SELECT count(*) FROM identity WHERE phone='13800009991' AND status='ACTIVE'")=='1'
    assert sql("SELECT count(*) FROM platform_admin_password WHERE username='admin' AND NOT must_change")=='1'
else:subprocess.run(['docker','exec','loopbase-pg','createdb','-U','loopbase',db],check=True)
jar=root/'backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar'
shutil.copyfile(jar,folder/'app.jar')
args=['java','-Djava.net.preferIPv4Stack=true','-Xmx384m','-jar',str(folder/'app.jar'),
    '--spring.profiles.active=local','--spring.config.import=',
    '--server.address=127.0.0.1','--server.port=18932',
    '--spring.datasource.url=jdbc:postgresql://localhost:55432/'+db,
    '--spring.datasource.username=loopbase','--spring.datasource.password=loopbase',
    '--loopbase.wechat.mode=fake','--loopbase.admin.miniapp-enabled=false',
    '--loopbase.admin.bootstrap-phone=13800009991','--loopbase.ai.mode=disabled',
    '--loopbase.notifications.mode=disabled','--loopbase.notifications.scheduled=false',
    '--spring.web.resources.static-locations=file:/mnt/d/Project/LoopBase/backend/src/main/resources/static/']
with (folder/'server.log').open('wb') as log:
    process=subprocess.Popen(args,cwd=folder,stdin=subprocess.DEVNULL,stdout=log,stderr=subprocess.STDOUT,start_new_session=True)
for _ in range(90):
    if process.poll() is not None:raise RuntimeError('Synthetic server stopped; inspect private server log')
    try:
        with urlopen('http://127.0.0.1:18932/login.html',timeout=1) as response:assert response.status==200
        break
    except Exception:time.sleep(1)
else:raise RuntimeError('Synthetic server not ready')
if not reuse:
    sql("INSERT INTO identity(phone,status) VALUES('13800009991','ACTIVE'); INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES(1,'SYSTEM_BOOTSTRAP','ACTIVE');")
    data=json.dumps({'username':'admin','currentPassword':'123456','newPassword':'Synthetic-Console-Password-71'}).encode()
    with urlopen(Request('http://127.0.0.1:18932/api/auth/admin/initial-password',data,{'Content-Type':'application/json'})) as response:assert response.status==200
record={'pid':process.pid,'database':db,'url':'http://127.0.0.1:18932/login.html','jarSha256':hashlib.sha256(jar.read_bytes()).hexdigest(),'syntheticOnly':True,'staticSource':'workspace'}
(folder/'fixture.json').write_text(json.dumps(record,indent=2)+'\n')
print(json.dumps(record))
