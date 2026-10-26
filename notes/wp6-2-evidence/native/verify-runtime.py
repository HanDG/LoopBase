"""Read-only final native evidence: class/resource equality and business invariants."""
import hashlib,json,subprocess,zipfile
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase'); here=Path(__file__).parent
build=Path('/tmp/loopbase-wp62-build-20261026');jar=build/'target/loopbase-backend-0.0.1-SNAPSHOT.jar'
sha=lambda b:hashlib.sha256(b).hexdigest()
manifest=[]
with zipfile.ZipFile(jar) as z:
 for n in sorted(z.namelist()):
  if n.startswith('BOOT-INF/classes/') and (n.endswith('.class') or '/db/migration/' in n and n.endswith('.sql')):
   rel=n.removeprefix('BOOT-INF/classes/'); data=z.read(n)
   assert data==(root/'backend/target/classes'/rel).read_bytes(),rel
   manifest.append({'path':rel,'sha256':sha(data)})
projects=json.loads((here/'projects.json').read_text(encoding='utf-8-sig'))
source=json.loads((here/'source-manifest.json').read_text(encoding='utf-8-sig'))
copies=[]
for project in sorted({projects['main'],projects['initial']}):
 # Windows short home path resolves to the same actual WSL mount.
 win=project.replace('\\','/').replace('C:/Users/HANDIA~1','C:/Users/HanDianGuang')
 copy=Path('/mnt/c'+win[2:])
 for item in source:
  data=(root/item['path']).read_bytes()
  assert sha(data).upper()==item['sha256'],item['path']
  assert (copy/item['path']).read_bytes()==data,(project,item['path'])
 copies.append({'project':project,'matchingFiles':len(source)})
def query(sql):return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp62_20261026','-Atc',sql],text=True).strip()
assert query("SELECT count(*) FROM business_notice WHERE state IN ('PENDING','SENDING')")=='0'
assert query('SELECT coalesce(sum(balance),0) FROM point_account')=='0'
assert query("SELECT count(*) FROM clinic_appointment WHERE id=7 AND status='BOOKED'")=='1'
assert query("SELECT count(*) FROM business_notice n JOIN notice_attempt a ON a.notice_id=n.id WHERE n.id=13 AND a.state='UNKNOWN'")=='2'
assert query("SELECT needs_contact::text FROM business_notice WHERE id=13")=='false'
assert query('SELECT count(*) FROM appointment_reminder')=='7'
assert query('SELECT count(*) FROM visit_plan_operation')=='8'
result={'jarSha256':sha(jar.read_bytes()),'matchingClassAndMigrationEntries':len(manifest),'entries':manifest,'sourceCopies':copies,'allSourceCopiesMatch':True,'businessInvariants':'PASS','clockScope':'external isolated fake launcher replaces only reminder scan/claim now; DB auth and save time unchanged','launcherSha256':sha((here/'ClockLauncher.java').read_bytes()),'productionJarContainsLauncher':False}
with zipfile.ZipFile(jar) as z: assert not any('ClockLauncher' in n for n in z.namelist())
(here/'runtime-verification.json').write_text(json.dumps(result,indent=2))
print('PASS',len(manifest),'current production class/migration entries match running jar;',len(source),'files in each of two owned native copies; final business invariants; launcher outside jar')
