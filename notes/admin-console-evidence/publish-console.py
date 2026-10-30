"""Replace only the authorized LoopBase backend with the reviewed admin console."""
import ast,hashlib,json,sys,tarfile
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');sys.path.insert(0,str(root/'deploy'))
from ssh_transport import ssh
build=json.loads((root/'notes/admin-console-evidence/build.json').read_text())
before=json.loads((root/'notes/admin-console-evidence/cloud-before.json').read_text())
assert before['passwordState']['mustChange'] is False and build['allCompiledClassesVerified']
archive=Path(build['stagingDirectory'])/'app-image.tar.gz'
assert hashlib.sha256(archive.read_bytes()).hexdigest()==build['archiveSha256']
with tarfile.open(archive,'r:gz') as package:
    images=json.load(package.extractfile('manifest.json'))
    assert len(images)==1 and images[0]['RepoTags']==['loopbase-backend:'+build['tag']]
expected={row['name']:row for row in before['containers']}
spec={'tag':build['tag'],'archiveSha':build['archiveSha256'],'imageId':build['imageId'],
      'oldBackendId':expected['loopbase-backend-1']['id'],'postgresId':expected['loopbase-postgres-1']['id'],
      'composeSha':hashlib.sha256((root/'deploy/compose.yml').read_bytes()).hexdigest(),
      'dashboardSha':hashlib.sha256((root/'backend/src/main/resources/static/dashboard.html').read_bytes()).hexdigest()}
payload=r'''python3 - <<'PY'
import hashlib,json,os,re,stat,subprocess,tempfile,time
from pathlib import Path
from urllib.request import build_opener,ProxyHandler
spec=__CUTOVER_SPEC__
base=Path('/opt/loopbase');folder=base/'releases'/spec['tag']
def inspect(name):return json.loads(subprocess.check_output(['docker','inspect',name],universal_newlines=True))[0]
def sql(query):return subprocess.check_output(['docker','exec',spec['postgresId'],'psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d','loopbase','-Atc',query],universal_newlines=True).strip()
old=inspect('loopbase-backend-1');pg=inspect('loopbase-postgres-1')
assert old['Id']==spec['oldBackendId'] and pg['Id']==spec['postgresId']
assert old['Config']['Labels']['com.docker.compose.project']=='loopbase' and pg['Config']['Labels']['com.docker.compose.project']=='loopbase'
assert set(pg['NetworkSettings']['Networks'])=={'loopbase_default'} and not pg['HostConfig'].get('PortBindings')
env=dict(item.split('=',1) for item in old['Config']['Env'])
assert env['SPRING_DATASOURCE_URL']=='jdbc:postgresql://postgres:5432/loopbase' and env['SPRING_DATASOURCE_USERNAME']=='loopbase'
assert env['SPRING_PROFILES_ACTIVE']=='deployment' and env['LOOPBASE_WECHAT_MODE']=='real'
assert env['LOOPBASE_AI_MODE']=='disabled' and env['LOOPBASE_NOTIFICATIONS_MODE']=='disabled' and env['LOOPBASE_NOTIFICATIONS_SCHEDULED']=='false'
assert env.get('LOOPBASE_ADMIN_MINIAPP_ENABLED','false')=='false'
assert hashlib.sha256((base/'compose.yml').read_bytes()).hexdigest()==spec['composeSha']
assert old['HostConfig']['PortBindings']=={'8090/tcp':[{'HostIp':'172.17.0.1','HostPort':'18090'}]}
assert sql("SELECT count(*) FROM platform_admin_password p JOIN identity i ON i.id=p.identity_id WHERE p.username='admin' AND NOT p.must_change AND i.status='ACTIVE' AND EXISTS(SELECT 1 FROM platform_admin_grant g WHERE g.grantee_identity_id=p.identity_id AND g.status='ACTIVE')")=='1'
# Compare only inside this remote process; neither password hashes nor their fingerprints leave the host.
password_fingerprint=sql("SELECT md5(password_hash) FROM platform_admin_password WHERE username='admin'")
archive=folder/'app-image.tar.gz'
assert hashlib.sha256(archive.read_bytes()).hexdigest()==spec['archiveSha']
with archive.open('rb') as file:subprocess.check_call(['docker','load'],stdin=file,stdout=subprocess.DEVNULL)
assert subprocess.check_output(['docker','image','inspect','loopbase-backend:'+spec['tag'],'--format','{{.Id}}'],universal_newlines=True).strip()==spec['imageId']
runtime=base/'loopbase.env'
assert not runtime.is_symlink() and stat.S_IMODE(runtime.stat().st_mode)==0o600
text=runtime.read_text();matches=re.findall(r'^LOOPBASE_RELEASE=([^\r\n]+)$',text,re.M)
assert len(matches)==1 and re.fullmatch(r'[a-z0-9-]+',matches[0])
previous=matches[0]
assert ('loopbase-backend:'+previous)==old['Config']['Image']
assert re.findall(r'^LOOPBASE_BIND_IP=([^\r\n]+)$',text,re.M)==['172.17.0.1']
assert not (folder/'previous-release.txt').exists()
fd=os.open(str(folder/'previous-release.txt'),os.O_CREAT|os.O_EXCL|os.O_WRONLY,0o600)
with os.fdopen(fd,'w') as file:file.write(previous+'\n')
updated=re.sub(r'^LOOPBASE_RELEASE=[^\r\n]+$',lambda match:'LOOPBASE_RELEASE='+spec['tag'],text,count=1,flags=re.M)
fd,temp=tempfile.mkstemp(prefix='.admin-release-',dir=str(base))
with os.fdopen(fd,'w') as file:file.write(updated);file.flush();os.fsync(file.fileno())
os.replace(temp,str(runtime))
command=['docker','compose','--env-file',str(runtime),'-f',str(base/'compose.yml')]
fd=os.open(str(folder/'deploy.log'),os.O_CREAT|os.O_EXCL|os.O_WRONLY,0o600)
try:
    with os.fdopen(fd,'w') as log:
        subprocess.check_call(command+['config','--quiet'],stdout=log,stderr=log)
        subprocess.check_call(command+['up','-d','--no-deps','--pull','never','backend'],stdout=log,stderr=log)
    opener=build_opener(ProxyHandler({}))
    for attempt in range(60):
        try:
            with opener.open('http://172.17.0.1:18090/dashboard.html',timeout=2) as response:
                assert response.status==200 and hashlib.sha256(response.read()).hexdigest()==spec['dashboardSha']
            break
        except Exception:
            if attempt==59:raise
            time.sleep(1)
except Exception:
    fd,recovery=tempfile.mkstemp(prefix='.admin-rollback-',dir=str(base))
    with os.fdopen(fd,'w') as file:file.write(text);file.flush();os.fsync(file.fileno())
    os.replace(recovery,str(runtime))
    with (folder/'rollback.log').open('w') as log:
        os.chmod(str(folder/'rollback.log'),0o600)
        subprocess.check_call(command+['up','-d','--no-deps','--pull','never','backend'],stdout=log,stderr=log)
    raise
current=inspect('loopbase-backend-1')
assert current['Image']==spec['imageId'] and current['Id']!=old['Id']
assert current['HostConfig']['PortBindings']==old['HostConfig']['PortBindings']
assert current['HostConfig']['ReadonlyRootfs'] and current['Config']['User']=='10001:10001'
assert sql("SELECT md5(password_hash) FROM platform_admin_password WHERE username='admin'")==password_fingerprint
assert sql("SELECT must_change::text FROM platform_admin_password WHERE username='admin'")=='false'
assert inspect('loopbase-postgres-1')['Id']==pg['Id']
print(json.dumps({'tag':spec['tag'],'previousRelease':previous,'backendId':current['Id'],'imageId':current['Image'],
    'postgresId':pg['Id'],'privateBind':'172.17.0.1:18090','passwordPreserved':True,'mustChange':False,
    'onlyBackendRecreated':True,'proxyModified':False,'outboundStillDisabled':True}))
PY
'''.replace('__CUTOVER_SPEC__',repr(spec))
ast.parse(payload.split("python3 - <<'PY'\n",1)[1].rsplit('\nPY',1)[0])
def remote(script,data=None,timeout=60):
    result=ssh(script,data,timeout)
    if result.returncode:raise RuntimeError('LoopBase release step failed, exit '+str(result.returncode)+'; inspect protected remote deploy log')
    return result.stdout.decode()
remote('set -eu\ntest ! -e /opt/loopbase/releases/'+build['tag']+'\ninstall -d -m 700 /opt/loopbase/releases/'+build['tag'])
backup=json.loads(remote('python3 /opt/loopbase/loopbase-backup.py backup --container loopbase-postgres-1 --database loopbase --directory /var/backups/loopbase'))
assert backup['containerId']==spec['postgresId']
remote('umask 077; cat > /opt/loopbase/releases/'+build['tag']+'/app-image.tar.gz',archive.read_bytes(),timeout=300)
result=json.loads(remote(payload,timeout=180))
record={'backup':backup,'release':result,'sourceCommit':build['sourceCommit'],'jarSha256':build['jarSha256'],
        'archiveSha256':build['archiveSha256'],'existingPasswordPreserved':True,'publicChecksPending':True}
(root/'notes/admin-console-evidence/cloud-release.json').write_text(json.dumps(record,indent=2))
print('Reviewed LoopBase console published; existing password preserved; public verification still required.')
