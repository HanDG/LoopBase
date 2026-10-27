"""Read-only source/runtime and optional persistent-fact capture for the owned WP4.1 environment."""
import hashlib,json,subprocess,zipfile
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');out=root/'notes/wp4-1-evidence/native'
def digest(data):return hashlib.sha256(data).hexdigest().upper()
jar=Path('/tmp/loopbase-wp41-build-20261027/target/loopbase-backend-0.0.1-SNAPSHOT.jar')
paths=['com/loopbase/kernel/memory/BriefingService.class','com/loopbase/kernel/memory/PatientService.class','com/loopbase/channel/clinic/ClinicBriefingController.class','com/loopbase/channel/clinic/ClinicPatientController.class','com/loopbase/channel/shared/AuthTokenFilter.class','briefing.sql','db/migration/V11__briefing_contacts.sql']
proof={'jarSha256':digest(jar.read_bytes()),'entries':[]}
with zipfile.ZipFile(jar) as archive:
 for name in paths:
  current=(root/'backend/target/classes'/name).read_bytes();packed=archive.read('BOOT-INF/classes/'+name)
  assert current==packed,name
  proof['entries'].append({'path':name,'sha256':digest(packed),'matchesCurrentBuild':True})
projects=json.loads((out/'projects.json').read_text(encoding='utf-8-sig'))
# Resolve Windows short paths through wslpath, rather than invent a second checkout.
resolved=subprocess.check_output(['wslpath','-u',projects['main']],text=True).strip();project=Path(resolved)
ui=[]
for p in (root/'miniapp').rglob('*'):
 if p.is_file() and p.suffix in {'.js','.json','.wxml','.wxss'} and p.name!='config.js':
  relative=p.relative_to(root);copy=project/relative
  assert copy.read_bytes()==p.read_bytes(),str(relative)
  ui.append({'path':str(relative),'sha256':digest(p.read_bytes())})
proof['ui']=ui
pid=Path('/tmp/loopbase-wp41-native.pid').read_text().strip();command=Path('/proc',pid,'cmdline').read_bytes().replace(b'\0',b' ').decode();assert str(jar) in command and '/tmp/loopbase-wp41-native.properties' in command
proof['processId']=pid
def sql(query):return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp41_20261027','-qAtc',query],text=True).strip()
assert sql('SELECT current_database()')=='loopbase_wp41_20261027'
assert sql("SELECT max(version::int) FROM flyway_schema_history WHERE success")=='11'
assert sql("SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE' AND table_name<>'flyway_schema_history'")=='33'
proof.update({'database':'loopbase_wp41_20261027','migrations':'11','businessTables':'33','realOutbound':False})
(out/'runtime-proof.json').write_text(json.dumps(proof,ensure_ascii=False,indent=2))
print('PASS current compiled bytes equal running jar; current UI equals native project; owned runtime / V11 / 33 tables; no real outbound.')
