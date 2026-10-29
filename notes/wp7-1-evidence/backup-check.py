"""Actual isolated PG dump/restore and quarantine checks; source fixture server must be stopped."""
import hashlib,json,subprocess,time,urllib.request,urllib.error,uuid
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');out=root/'notes/wp7-1-evidence';owned=Path('/tmp/loopbase-wp71-native-20261029')
source='loopbase_wp71_20261029';target='loopbase_wp71_restore_business3'
pid=int((owned/'server.pid').read_text())
assert not Path('/proc',str(pid)).exists() or Path('/proc',str(pid),'stat').read_text().split()[2]=='Z'
def sql(db,q):return subprocess.check_output(['docker','exec','loopbase-pg','psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d',db,'-qAtc',q],text=True).strip()
def snapshot(db):
 tables=sql(db,"SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY tablename").splitlines()
 result={}
 for table in tables:
  data=json.loads(sql(db,"SELECT coalesce(jsonb_agg(to_jsonb(r)),'[]'::jsonb) FROM (SELECT * FROM "+table+" ORDER BY 1,2)r"))
  result[table]={'rows':len(data),'sha256':hashlib.sha256(json.dumps(data,sort_keys=True).encode()).hexdigest()}
 result['sequences']=sql(db,"SELECT sequencename||':'||coalesce(last_value::text,'NULL') FROM pg_sequences WHERE schemaname='public' ORDER BY sequencename")
 return result
def cli(args,success=True):
 r=subprocess.run(['python3',str(root/'scripts/loopbase-backup.py'),*args],capture_output=True,text=True)
 assert (r.returncode==0)==success,(args,r.stdout,r.stderr)
 return r
assert sql(source,"SELECT count(*) FROM clinic_patient WHERE name NOT LIKE '人工虚构%'")=='0'
before=snapshot(source)
backup=json.loads(cli(['backup','--database',source,'--directory','/tmp/loopbase-wp71-backup-20261029']).stdout)
file=Path(backup['backup']);cli(['restore','--database',target,'--backup',str(file)])
after=snapshot(target);assert before==after
assert len([t for t in before if t not in {'flyway_schema_history','sequences'}])==34
cli(['restore','--database',target,'--backup',str(file)],False)
cli(['restore','--database',source,'--backup',str(file)],False)
cli(['backup','--database',source,'--directory','/tmp'],False)
cli(['backup','--container','shopcove-mysql','--database',source,'--directory','/tmp/loopbase-wp71-refused'],False)
bad=file.with_name('corrupt.dump');bad.write_bytes(file.read_bytes()[:32]);bad.with_suffix('.json').write_text(file.with_suffix('.json').read_text())
cli(['restore','--database','loopbase_wp71_restore_bad','--backup',str(bad)],False)
assert not sql('postgres',"SELECT datname FROM pg_database WHERE datname='loopbase_wp71_restore_bad'")
assert snapshot(source)==before and snapshot(target)==after
report={'tables':before,'all34TablesAndFlywayAndSequencesEqual':True,'negativeChecks':5,'sourceUnchanged':True,'outboundEnabled':False}
args=['java','-jar',str(owned/'application.jar'),'--spring.profiles.active=local','--server.address=127.0.0.1','--server.port=18973',
 '--spring.config.import=optional:file:/tmp/loopbase-wp71-empty.properties','--spring.datasource.url=jdbc:postgresql://localhost:55432/'+target,
 '--spring.datasource.username=loopbase','--spring.datasource.password=loopbase','--spring.datasource.hikari.maximum-pool-size=3',
 '--loopbase.wechat.mode=fake','--loopbase.notifications.mode=disabled','--loopbase.notifications.scheduled=false','--loopbase.ai.mode=disabled']
log=(owned/'restore-runtime.log').open('w');process=subprocess.Popen(args,stdout=log,stderr=log,start_new_session=True)
def call(path,body=None,token=None):
 h={'Content-Type':'application/json'}
 if token:h['Authorization']='Bearer '+token
 req=urllib.request.Request('http://127.0.0.1:18973'+path,data=json.dumps(body).encode() if body is not None else None,headers=h)
 with urllib.request.urlopen(req,timeout=10) as r:return json.load(r)
try:
 for _ in range(45):
  try:call('/api/me')
  except urllib.error.HTTPError as error:
   if error.code==401:break
  except OSError:pass
  time.sleep(1)
 else:raise AssertionError('Quarantined runtime unavailable')
 token=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner71'})['token']
 sql(target,"BEGIN; UPDATE session SET revoked=true,revoked_at=clock_timestamp(); UPDATE notice_attempt SET state='UNKNOWN',result_code='RESTORE_RECONCILE',finished_at=clock_timestamp() WHERE state='SENDING'; UPDATE business_notice SET state='UNKNOWN',needs_contact=true,version=version+1 WHERE state IN ('PENDING','SENDING'); COMMIT;")
 try:call('/api/me',token=token);raise AssertionError('Restored sessions remained active')
 except urllib.error.HTTPError as error:assert error.code==401
 login=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner71'})['token']
 current=call('/api/session/select-tenant',{'tenantId':'1'},login)['token']
 patient=call('/api/clinic/patients',{'operationId':str(uuid.uuid4()),'name':'人工虚构恢复后客户','phone':'13800007188'},current)
 assert patient['id']=='2',patient['id']
 assert sql(source,'SELECT count(*) FROM clinic_patient')=='1'
 assert sql(target,"SELECT count(*) FROM notice_attempt WHERE state='SENDING'")=='0'
 report.update({'restoredSessionsRevoked':True,'freshLoginWorks':True,'newPatientId':'2','sourceStillOneCustomer':True,'quarantinedWorker':True})
finally:
 process.terminate()
 try:process.wait(15)
 except subprocess.TimeoutExpired:process.kill();process.wait()
 log.close()
(out/'backup-restore-final-report.json').write_text(json.dumps(report,indent=2))
print('PASS 34 business tables + Flyway/sequences, five refusal cases, restored-session invalidation, fresh login/new id; original database unchanged, outbound disabled')
