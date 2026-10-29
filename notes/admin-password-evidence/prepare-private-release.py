"""Stage only a private LoopBase candidate; the existing public application stays running."""
import ast,hashlib,json,shutil,subprocess,sys,zipfile
from pathlib import Path

root=Path('/mnt/d/Project/LoopBase')
sys.path.insert(0,str(root/'deploy'))
from ssh_transport import ssh

jar=root/'backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar'
digest=hashlib.sha256(jar.read_bytes()).hexdigest()
tag='admin-login-'+digest[:12]
folder=Path('/tmp/loopbase-'+tag)
if folder.exists():assert hashlib.sha256((folder/'app.jar').read_bytes()).hexdigest()==digest
else:folder.mkdir(mode=0o700)
with zipfile.ZipFile(jar) as package:
    for file in ['login.html','admin-login.js','admin-login.css','api.js']:
        assert package.read('BOOT-INF/classes/static/'+file)==(root/'backend/src/main/resources/static'/file).read_bytes()
    assert package.read('BOOT-INF/classes/com/loopbase/kernel/identity/service/AdminPasswordService.class')==(root/'backend/target/classes/com/loopbase/kernel/identity/service/AdminPasswordService.class').read_bytes()
    assert not any(name.endswith('.env') or '/com/loopbase/evidence/' in name for name in package.namelist())
shutil.copyfile(jar,folder/'app.jar')
shutil.copyfile(root/'deploy/Dockerfile',folder/'Dockerfile')
(folder/'.dockerignore').write_text('*\n!app.jar\n!Dockerfile\n')
with (folder/'image-build.log').open('w') as log:
    subprocess.run(['docker','build','-t','loopbase-backend:'+tag,str(folder)],stdout=log,stderr=subprocess.STDOUT,check=True)
archive=folder/'app-image.tar.gz'
with archive.open('wb') as out:
    export=subprocess.Popen(['docker','save','loopbase-backend:'+tag],stdout=subprocess.PIPE)
    subprocess.run(['gzip','-c'],stdin=export.stdout,stdout=out,check=True)
    export.stdout.close()
    assert export.wait()==0
image=subprocess.check_output(['docker','image','inspect','loopbase-backend:'+tag,'--format','{{.Id}}'],text=True).strip()
if sys.argv[1:]==['--build-only']:
    print(json.dumps({'tag':tag,'jarSha256':digest,'imageId':image,'stagingDirectory':str(folder),
                      'archiveSha256':hashlib.sha256(archive.read_bytes()).hexdigest(),'deployed':False}))
    raise SystemExit(0)
assert len(sys.argv)==1

def remote(script,data=None,timeout=60):
    result=ssh(script,data,timeout)
    if result.returncode:
        # Do not dump remote exception text or environment values into public evidence.
        raise RuntimeError('Private candidate step failed, exit '+str(result.returncode))
    return result.stdout.decode()

snapshot="""python3 - <<'PY'
import json,subprocess
rows=json.loads(subprocess.check_output(['docker','inspect']+subprocess.check_output(['docker','ps','-q'],universal_newlines=True).split(),universal_newlines=True))
print(json.dumps([{'name':r['Name'].lstrip('/'),'id':r['Id'],'startedAt':r['State']['StartedAt'],'status':r['State']['Status']} for r in rows],sort_keys=True))
PY
"""
before=json.loads(remote(snapshot))
assert {'loopbase-backend-1','loopbase-postgres-1'}<={row['name'] for row in before}
archive_hash=hashlib.sha256(archive.read_bytes()).hexdigest()
remote("set -eu\ntest -f /opt/loopbase/loopbase-backup.py\nif test -d /opt/loopbase/releases/"+tag+"; then\n test ! -e /opt/loopbase/releases/"+tag+"/setup-runtime.env\n echo '"+archive_hash+"  /opt/loopbase/releases/"+tag+"/app-image.tar.gz' | sha256sum -c - >/dev/null\nfi\ninstall -d -m 700 /opt/loopbase/releases/"+tag+"\n")
backup=json.loads(remote('python3 /opt/loopbase/loopbase-backup.py backup --container loopbase-postgres-1 --database loopbase --directory /var/backups/loopbase'))
remote('umask 077; cat > /opt/loopbase/releases/'+tag+'/app-image.tar.gz',archive.read_bytes(),timeout=300)
setup=r"""python3 - <<'PY'
import hashlib,ipaddress,json,os,re,subprocess,time
from pathlib import Path
from urllib.request import urlopen
tag=__RELEASE_TAG__
folder=Path('/opt/loopbase/releases')/tag
archive=folder/'app-image.tar.gz'
assert hashlib.sha256(archive.read_bytes()).hexdigest()==__ARCHIVE_HASH__
old=json.loads(subprocess.check_output(['docker','inspect','loopbase-backend-1'],universal_newlines=True))[0]
assert old['Config']['Labels']['com.docker.compose.project']=='loopbase'
env=dict(item.split('=',1) for item in old['Config']['Env'])
assert env['SPRING_PROFILES_ACTIVE']=='deployment' and env['LOOPBASE_WECHAT_MODE']=='real'
assert env['LOOPBASE_AI_MODE']=='disabled' and env['LOOPBASE_NOTIFICATIONS_MODE']=='disabled' and env['LOOPBASE_NOTIFICATIONS_SCHEDULED']=='false'
assert env.get('LOOPBASE_ADMIN_BOOTSTRAP_PHONE')
assert env['SPRING_DATASOURCE_URL']=='jdbc:postgresql://postgres:5432/loopbase' and env['SPRING_DATASOURCE_USERNAME']=='loopbase'
pg=json.loads(subprocess.check_output(['docker','inspect','loopbase-postgres-1'],universal_newlines=True))[0]
assert pg['Id']==__POSTGRES_ID__
assert pg['Config']['Labels']['com.docker.compose.project']=='loopbase'
assert set(pg['NetworkSettings']['Networks'])=={'loopbase_default'}
assert 'postgres' in pg['NetworkSettings']['Networks']['loopbase_default']['Aliases']
assert not pg['HostConfig'].get('PortBindings')
network=json.loads(subprocess.check_output(['docker','network','inspect','loopbase_default'],universal_newlines=True))[0]
assert network['Driver']=='bridge' and not network['EnableIPv6']
assert network.get('Options',{}).get('com.docker.network.bridge.gateway_mode_ipv4','nat')=='nat'
forward=subprocess.check_output(['iptables','-S','FORWARD'],universal_newlines=True).splitlines()
assert forward[0]=='-P FORWARD DROP'
bridge=r'(br-[0-9a-f]{12}|docker0)'
allowed=[r'-A FORWARD -j DOCKER-USER',r'-A FORWARD -j DOCKER-ISOLATION-STAGE-1',
         r'-A FORWARD -o '+bridge+r' -m conntrack --ctstate RELATED,ESTABLISHED -j ACCEPT',
         r'-A FORWARD -o '+bridge+r' -j DOCKER',
         r'-A FORWARD -i '+bridge+r' ! -o '+r'\1'+r' -j ACCEPT',
         r'-A FORWARD -i '+bridge+r' -o '+r'\1'+r' -j ACCEPT']
assert all(any(re.fullmatch(pattern,rule) for pattern in allowed) for rule in forward[1:])
assert subprocess.check_output(['iptables','-S','DOCKER-USER'],universal_newlines=True).splitlines()==['-N DOCKER-USER','-A DOCKER-USER -j RETURN']
available=int(next(line.split()[1] for line in Path('/proc/meminfo').read_text().splitlines() if line.startswith('MemAvailable:')))
assert available>2*1024*1024
assert subprocess.call(['docker','inspect','loopbase-admin-setup'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)!=0
runtime=folder/'setup-runtime.env'
fd=os.open(str(runtime),os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
with os.fdopen(fd,'w') as file:file.write(''.join(key+'='+value+'\n' for key,value in env.items()))
with archive.open('rb') as file:subprocess.check_call(['docker','load'],stdin=file,stdout=subprocess.DEVNULL)
actual=subprocess.check_output(['docker','image','inspect','loopbase-backend:'+tag,'--format','{{.Id}}'],universal_newlines=True).strip()
assert actual==__IMAGE_ID__
subprocess.check_call(['docker','run','-d','--name','loopbase-admin-setup','--label','com.docker.compose.project=loopbase','--network','loopbase_default','--env-file',str(runtime),'--read-only','--tmpfs','/tmp:mode=1777,size=64m','--security-opt','no-new-privileges:true','--cap-drop','ALL','--memory','768m','--cpus','0.75','loopbase-backend:'+tag],stdout=subprocess.DEVNULL)
candidate=json.loads(subprocess.check_output(['docker','inspect','loopbase-admin-setup'],universal_newlines=True))[0]
assert not candidate['HostConfig'].get('PortBindings')
assert set(candidate['NetworkSettings']['Networks'])=={'loopbase_default'}
address=candidate['NetworkSettings']['Networks']['loopbase_default']['IPAddress']
assert address and address.startswith('172.')
published_rules=subprocess.check_output(['iptables','-S','DOCKER'],universal_newlines=True).splitlines()
for rule in published_rules:
    if rule=='-N DOCKER':continue
    assert rule.endswith(' -j ACCEPT') and ' -d ' in rule
    target=ipaddress.ip_network(rule.split(' -d ',1)[1].split()[0])
    assert target.prefixlen==32 and ipaddress.ip_address(address) not in target
assert not any(' -d '+address+'/32 ' in rule and ' -j ACCEPT' in rule for rule in published_rules)
for attempt in range(60):
    try:
        with urlopen('http://'+address+':8090/login.html',timeout=2) as response:assert response.status==200
        break
    except Exception:
        if attempt==59:raise
        time.sleep(1)
query="SELECT (SELECT max(version::int) FROM flyway_schema_history WHERE success), (SELECT count(*) FROM platform_admin_grant WHERE status='ACTIVE'), (SELECT count(*) FROM platform_admin_password)"
state=subprocess.check_output(['docker','exec','loopbase-postgres-1','psql','-U','loopbase','-d','loopbase','-Atc',query],universal_newlines=True).strip()
assert state=='13|1|0'
print(json.dumps({'tag':tag,'imageId':actual,'candidateId':candidate['Id'],'containerAddress':address,'publishedPorts':False,'forwardPolicyDrop':True,'noCandidateAcceptRule':True,'schema':13,'activeAdminGrants':1,'credentialRows':0,'publicApplicationReplaced':False,'outboundDisabled':True}))
PY
""".replace('__RELEASE_TAG__',repr(tag)).replace('__ARCHIVE_HASH__',repr(archive_hash)).replace('__IMAGE_ID__',repr(image)).replace('__POSTGRES_ID__',repr(backup['containerId']))
ast.parse(setup.split("python3 - <<'PY'\n",1)[1].rsplit('\nPY',1)[0])
candidate=json.loads(remote(setup,timeout=180))
after=json.loads(remote(snapshot))
assert {row['name']:row for row in before}=={row['name']:row for row in after if row['name']!='loopbase-admin-setup'}
evidence={'before':before,'after':after,'backup':backup,'candidate':candidate,'jarSha256':digest,'archiveSha256':hashlib.sha256(archive.read_bytes()).hexdigest(),'stagingDirectory':str(folder),'firstPasswordChange':'USER ACTION REQUIRED','publicCutover':False}
(root/'notes/admin-password-evidence/private-candidate.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2))
print('Private candidate ready; existing containers unchanged; user first-password change required before public cutover.')
