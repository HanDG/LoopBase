"""WSL-only owned artificial runtime. Never reads loopbase-local.env or touches cloud."""
import json,shutil,subprocess,time,urllib.error,urllib.request,socket
import hashlib,xml.etree.ElementTree as ET
from pathlib import Path
root=Path(__file__).resolve().parents[2]
owned=Path('/tmp/loopbase-entry-local-20261031-v2')
database='loopbase_entry_20261031_v2'
def sql(database,text):
 return subprocess.check_output(['docker','exec','-i','loopbase-pg','psql','-U','loopbase','-d',database,'-v','ON_ERROR_STOP=1','-qAt'],input=text,text=True)
assert not owned.exists(),'Owned runtime already exists; do not overwrite'
assert not sql('postgres',"SELECT datname FROM pg_database WHERE datname='"+database+"';").strip(),'Database already exists; do not reset'
labels=json.loads(subprocess.check_output(['docker','inspect','loopbase-pg','--format','{{json .Config.Labels}}'],text=True))
assert labels['com.docker.compose.project.working_dir']==str(root/'backend')
with socket.socket() as probe: probe.bind(('127.0.0.1',18981))
owned.mkdir(mode=0o700)
report=ET.parse(root/'backend/target/surefire-reports/TEST-com.loopbase.architecture.ArchitectureWallTest.xml')
classpath=next(p.attrib['value'] for p in report.findall('.//property') if p.attrib['name']=='java.class.path')
libraries=[p for p in classpath.split(':') if p.endswith('.jar') and Path(p).is_file()]
assert len(libraries)>20 and 'target/classes' in classpath
shutil.copytree(root/'backend/target/classes',owned/'classes')
assert not (owned/'classes/com/loopbase/evidence').exists(),'Never load test launchers/configurations'
runtime_classpath=str(owned/'classes')+':'+':'.join(libraries)
sql('postgres','CREATE DATABASE '+database+' OWNER loopbase;')
properties='''server.address=0.0.0.0
server.port=18981
spring.profiles.active=local
spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/loopbase_entry_20261031_v2
spring.datasource.username=loopbase
spring.datasource.password=loopbase
spring.datasource.hikari.maximum-pool-size=4
spring.config.import=optional:file:/tmp/loopbase-entry-absent.properties
loopbase.wechat.mode=fake
loopbase.member.phone-authorization-enabled=false
loopbase.notifications.mode=disabled
loopbase.notifications.scheduled=false
loopbase.ai.mode=disabled
loopbase.admin.bootstrap-phone=
loopbase.member.fake-enabled=true
loopbase.member.application-id=entry-local-only
loopbase.member.scenes.clinic-a=1
loopbase.member.scenes.clinic-b=2
loopbase.member.fake-fixtures[0]=entry-a|entry-a-login|entry-a-phone|entry-member-a|13800008101|entry-local-only
loopbase.member.fake-fixtures[1]=entry-b|entry-b-login|entry-b-phone|entry-member-b|13800008102|entry-local-only
'''
(owned/'application.properties').write_text(properties)
log=(owned/'server.log').open('w')
process=subprocess.Popen(['java','-cp',runtime_classpath,'com.loopbase.platform.LoopBaseApplication','--spring.config.location=file:'+str(owned/'application.properties')],cwd=owned,stdout=log,stderr=subprocess.STDOUT,start_new_session=True)
(owned/'server.pid').write_text(str(process.pid))
ready=False
for _ in range(60):
 if process.poll() is not None: raise RuntimeError('Owned JVM exited; inspect local server.log')
 try: urllib.request.urlopen('http://127.0.0.1:18981/api/me',timeout=2)
 except urllib.error.HTTPError as error:
  if error.code==401: ready=True;break
 except (OSError,TimeoutError): pass
 time.sleep(1)
assert ready,'Owned runtime did not become ready'
sql(database,"""BEGIN;
INSERT INTO tenant(id,name,business_type,status) VALUES(1,'入口演示甲诊所','CLINIC','ACTIVE'),(2,'入口演示乙诊所','CLINIC','ACTIVE');
INSERT INTO identity(id,phone,status) VALUES(1,'13800008100','ACTIVE'),(2,'13800008109','ACTIVE'),(3,'13800008101','ACTIVE');
INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES(1,'MINIAPP','entry-owner','ACTIVE'),(2,'MINIAPP','entry-dentist','ACTIVE');
INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES(1,1,'OWNER','ACTIVE'),(1,2,'OWNER','ACTIVE'),(2,1,'FRONTDESK','ACTIVE');
INSERT INTO clinic_patient(id,tenant_id,identity_id,name,created_by,created_role,registered_phone) VALUES(1,1,3,'人工客户甲',1,'OWNER','13800008101');
SELECT setval(pg_get_serial_sequence('identity','id'),3,true);
SELECT setval(pg_get_serial_sequence('tenant','id'),2,true);
SELECT setval(pg_get_serial_sequence('clinic_patient','id'),1,true);
COMMIT;""")
record={'database':database,'pid':process.pid,'port':18981,'directory':str(owned),'artificialOnly':True,
 'wechatMode':'fake','phoneRealEnabled':False,'notifications':'disabled','ai':'disabled','privateEnvLoaded':False,'cloudChanged':False,
 'runtime':'copy of current Maven main classes and resolved dependencies, no test classes, not a release jar',
 'compiledFiles':[{'path':str(p.relative_to(owned/'classes')),'sha256':hashlib.sha256(p.read_bytes()).hexdigest()} for p in sorted((owned/'classes').rglob('*')) if p.is_file()]}
project_file=root/'notes/wp7-1-real-entry-evidence/native-project.json'
project_record=json.loads(project_file.read_text())
target=Path(project_record['project']).resolve()
assert target.parent==Path('/mnt/c/Users/HanDianGuang/AppData/Local/Temp') and target.name.startswith('loopbase-entry-local-')
files=[]
for file in sorted((root/'miniapp').rglob('*')):
 if not file.is_file() or file.name=='project.private.config.json': continue
 relative=file.relative_to(root/'miniapp')
 files.append({'path':str(relative),'sha256':hashlib.sha256(file.read_bytes()).hexdigest()})
 if str(relative) not in ('config.js','project.config.json'):
  shutil.copyfile(file,target/'miniapp'/relative)
project_record['sourceFiles']=files
project_file.write_text(json.dumps(project_record,ensure_ascii=False,indent=2))
(root/'notes/wp7-1-real-entry-evidence/native-runtime.json').write_text(json.dumps(record,indent=2))
print('PASS new isolated runtime/database; synthetic business only, real providers disabled; pid',process.pid)
