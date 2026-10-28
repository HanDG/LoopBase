"""Current package/owned-process proof; source-copy equality is not simulator rendering evidence."""
import hashlib,json,subprocess,zipfile
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');out=root/'notes/wp4-2-evidence/native';owned=Path('/tmp/loopbase-wp42-native-20261028')
def sha(data):return hashlib.sha256(data).hexdigest()
jar=owned/'application.jar';built=root/'backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar'
assert jar.read_bytes()==built.read_bytes()
proof={'jarSha256':sha(jar.read_bytes()),'classes':[],'uiCopyDifferences':[],'uiRuntimeVerified':False}
with zipfile.ZipFile(jar) as archive:
 assert not any('/com/loopbase/evidence/' in n for n in archive.namelist())
 for file in sorted((root/'backend/target/classes').rglob('*.class')):
  relative=str(file.relative_to(root/'backend/target/classes'));packed=archive.read('BOOT-INF/classes/'+relative);assert packed==file.read_bytes(),relative
  proof['classes'].append({'path':relative,'sha256':sha(packed)})
 assert archive.read('BOOT-INF/classes/db/migration/V12__ai_interpretations.sql')==(root/'backend/src/main/resources/db/migration/V12__ai_interpretations.sql').read_bytes()
for file in sorted((owned/'fixture/com/loopbase/evidence').glob('*.class')):
 assert file.name=='SyntheticOrganizer.class' or file.name.startswith('Wp42Native'),file.name
 assert file.read_bytes()==(root/'backend/target/test-classes/com/loopbase/evidence'/file.name).read_bytes()
project=json.loads((out/'projects.json').read_text(encoding='utf-8-sig'))['main']
project=Path(subprocess.check_output(['wslpath','-u',project],text=True).strip())
for file in (root/'miniapp').rglob('*'):
 if file.is_file() and file.suffix in {'.js','.json','.wxml','.wxss'} and file.name!='config.js':
  relative=file.relative_to(root)
  if (project/relative).read_bytes()!=file.read_bytes():proof['uiCopyDifferences'].append(str(relative))
pid=(owned/'server.pid').read_text().strip();command=Path('/proc',pid,'cmdline').read_bytes().replace(b'\0',b' ').decode()
assert str(jar) in command and ' -jar ' in command
assert 'com.loopbase.evidence.' not in command and '/fixture' not in command
def sql(query):return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp42_20261028','-qAtc',query],text=True).strip()
assert sql('SELECT current_database()')=='loopbase_wp42_20261028'
assert sql('SELECT max(version::int) FROM flyway_schema_history WHERE success')=='12'
assert sql("SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE' AND table_name<>'flyway_schema_history'")=='34'
assert not proof['uiCopyDifferences']
assert sql("SELECT count(*) FROM pg_trigger WHERE tgname='wp42_native_final_fail'")=='0'
proof.update({'processId':pid,'uiCopyMatchesCurrentSource':True,'realProviderCalls':0,'database':'loopbase_wp42_20261028','migrations':12,'applicationTables':34,'status':'CURRENT_PACKAGE_AND_COPY_VERIFIED; UI_OBSERVATIONS_IN_SESSION_AND_FLOW','runtimeOrganizer':'production adapter; DATABASE privacy refusal','uiRuntimeVerified':False})
(out/'runtime-proof.json').write_text(json.dumps(proof,indent=2))
print('PASS current package / production classes / copied UI / production-only process. Runtime UI behavior is independently recorded in session.jsonl and flow.md; byte equality alone is not UI proof.')
