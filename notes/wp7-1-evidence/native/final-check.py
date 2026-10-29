"""Read-only final native facts, reminder recovery and exact source/package audit."""
import hashlib,json,subprocess,zipfile
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');out=Path(__file__).parent
before=json.loads((out/'checkpoint-before-final-restart.json').read_text())
after=json.loads((out/'checkpoint-after-final-restart.json').read_text())
assert before['factsDigest']==after['factsDigest'] and before['providerCalls']==after['providerCalls']
assert len(after['providerCalls'])==14 and next(n for n in after['notices'] if n['id']=='4')['state']=='UNKNOWN'
facts=after['facts'];assert facts['point_account'][0]['balance']==90
assert [(x['status'],x['requested_points'],x['redeemed_points']) for x in facts['point_exchange_request']]==[('ENDED',60,10),('OPEN',30,0)]
assert len(facts['visit_plan'])==2
assert [p['version'] for p in facts['visit_plan']]==[1,2]
assert [s['actual_completed_date'] for s in facts['visit_plan_step']]==[None,'2026-10-28']
assert [(a['id'],a['status'],a['version']) for a in facts['clinic_appointment']]==[(1,'BOOKED',2),(2,'CANCELLED',2),(3,'CANCELLED',2),(4,'CANCELLED',2)]
def sql(query):return json.loads(subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp71_20261029','-qAtc',query],text=True))
reminders=sql("SELECT jsonb_agg(jsonb_build_object('id',id,'appointmentId',appointment_id,'state',state)) FROM appointment_reminder")
assert reminders==[{'id':1,'appointmentId':4,'state':'SUPERSEDED'}]
assert sql('SELECT count(*) FROM business_notice WHERE reminder_id IS NOT NULL')==0
project=json.loads((out/'projects.json').read_text(encoding='utf-8-sig'))['main']
copied=Path(project.replace('C:\\Users\\HANDIA~1','/mnt/c/Users/HanDianGuang').replace('\\','/'))/'miniapp'
files={}
for file in (root/'miniapp').rglob('*'):
 if file.is_file() and file.suffix in {'.js','.json','.wxml','.wxss'} and file.name!='config.js':
  relative=file.relative_to(root/'miniapp');assert file.read_bytes()==(copied/relative).read_bytes(),str(relative)
  files[str(relative)]=hashlib.sha256(file.read_bytes()).hexdigest()
jar=Path('/tmp/loopbase-wp71-native-20261029/application.jar')
assert jar.read_bytes()==(root/'backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar').read_bytes()
with zipfile.ZipFile(jar) as archive:
 classes=[n for n in archive.namelist() if n.startswith('BOOT-INF/classes/') and n.endswith('.class')]
 for name in classes:assert archive.read(name)==(root/'backend/target/classes'/name[len('BOOT-INF/classes/'):]).read_bytes(),name
 assert not any('/com/loopbase/evidence/' in n for n in archive.namelist())
report={'jarSha256':hashlib.sha256(jar.read_bytes()).hexdigest(),'productionClassesMatch':len(classes),'nativeSourceFiles':files,'factsUnchangedByRestart':True,'providerCallsBeforeAndAfter':14,'stoppedReminderNotRevived':True,'uiViewport':json.loads((out/'viewport.json').read_text(encoding='utf-8-sig'))['result']['result'],'tested320':False,'realDeviceTested':False,'realWechatAuthorizationTested':False,'realOaSendTested':False,'cloudDeployed':False,'fixtureServerStoppedForReview':True}
(out/'final-audit.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
print('PASS native source/package exact match, A/B/C persisted facts, independent plans, cancelled reminder not revived, unchanged14 witness calls; fixture stopped, no cloud or true-WeChat claim.')
