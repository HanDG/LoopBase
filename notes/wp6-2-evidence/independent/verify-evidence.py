from pathlib import Path
import json,hashlib,subprocess,zipfile,collections,xml.etree.ElementTree as ET
repo=Path('/mnt/d/Project/LoopBase'); native=repo/'notes/wp6-2-evidence/native'; out=Path(__file__).parent; workspace=out.parent
sha=lambda data:hashlib.sha256(data).hexdigest()
def git(*args):return subprocess.check_output(['git','-c','core.filemode=false','-c','core.autocrlf=true','-C',str(repo),*args],text=True).strip()
old='08521a29403e71f2de6de06f8f5491081707fae3'; current=git('rev-parse','HEAD');assert current=='abd7fe68686ddb2228d661a430e75c54b9cea879'
assert git('diff','--name-status',old,current)=='A\tREADME.md'
assert not git('diff','--name-only',old,current,'--','backend','miniapp','notes/wp6-2-evidence','docs/superpowers/plans/2026-10-26-dental-visit-plans.md')
status=git('status','--porcelain')
expected_status={'M notes/implementation-progress.md','M notes/wp6-2-evidence/README.md','?? notes/2026-10-26-direction-review-and-lightweight-route.md','?? notes/2026-10-26-wp6-2-independent-acceptance.md'}
assert {line.strip() for line in status.splitlines()}==expected_status,status
assert not git('diff','HEAD','--name-only','--','backend','miniapp','scripts','docs/superpowers/plans/2026-10-26-dental-visit-plans.md')
record=json.loads((native/'runtime-verification.json').read_text()); jar=Path('/tmp/loopbase-wp62-build-20261026/target/loopbase-backend-0.0.1-SNAPSHOT.jar'); classes=workspace/'backend/target/classes'
with zipfile.ZipFile(jar) as z:
 for item in record['entries']:
  rel=item['path']; data=z.read('BOOT-INF/classes/'+rel);assert sha(data)==item['sha256']==sha((classes/rel).read_bytes()),rel
 assert not any('ClockLauncher' in n for n in z.namelist())
assert sha(jar.read_bytes())==record['jarSha256']
source=json.loads((native/'source-manifest.json').read_text(encoding='utf-8-sig'));projects=json.loads((native/'projects.json').read_text(encoding='utf-8-sig'))
source_eol_only=[]
tracked_paths=set(subprocess.check_output(['git','-C',str(repo),'ls-tree','-r','--name-only',old],text=True).splitlines())
native_untracked_config=[]
for key in ['main','initial']:
 folder=Path('/mnt/c'+projects[key].replace('\\','/').replace('C:/Users/HANDIA~1','C:/Users/HanDianGuang')[2:])
 for item in source:
  data=(repo/item['path']).read_bytes();copy=(folder/item['path']).read_bytes()
  assert sha(copy).upper()==item['sha256'],item['path']
  assert data.replace(b'\r\n',b'\n')==copy.replace(b'\r\n',b'\n'),item['path']
  if data!=copy and item['path'] not in source_eol_only:source_eol_only.append(item['path'])
  if item['path'] in tracked_paths:
   blob=subprocess.check_output(['git','-C',str(repo),'show',old+':'+item['path']])
   assert copy.replace(b'\r\n',b'\n')==blob.replace(b'\r\n',b'\n'),item['path']
  elif item['path'] not in native_untracked_config:native_untracked_config.append(item['path'])
def query(database,sql):return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d',database,'-Atc',sql],text=True)
after=json.loads((native/'snapshot-after.json').read_text()); assert json.loads((native/'snapshot-before.json').read_text())==after; current_snapshot={}
for table,value in after.items():
 if isinstance(value,dict) and 'sha256' in value:
  rows=query('loopbase_wp62_20261026',f'SELECT to_jsonb(t)::text FROM {table} t ORDER BY to_jsonb(t)::text');current_snapshot[table]={'rows':len(rows.splitlines()),'sha256':sha(rows.encode())};assert current_snapshot[table]==value,table
current_snapshot['appointments']=query('loopbase_wp62_20261026',"SELECT id,status,version,coalesce(actual_date::text,'') FROM clinic_appointment ORDER BY id").strip();current_snapshot['migration']=query('loopbase_wp62_20261026','SELECT max(version::int) FROM flyway_schema_history').strip();assert current_snapshot==after
(out/'native-final-read-snapshot.json').write_text(json.dumps(current_snapshot,indent=2))
# No tokens or runtime configuration are read or copied here.
processes=[]
for proc in Path('/proc').glob('[0-9]*'):
 try:cmd=(proc/'cmdline').read_bytes().replace(b'\0',b' ').decode()
 except (FileNotFoundError,PermissionError,ProcessLookupError):continue
 if cmd.startswith('java ') and 'wp62evidence.ClockLauncher' in cmd:
  assert str(jar) in cmd
 if ('surefire' in cmd or 'org.codehaus.plexus.classworlds.launcher.Launcher' in cmd) and ('java' in cmd.split(' ')[0]):processes.append(int(proc.name))
assert not processes,processes
connections=query('loopbase_test',"SELECT count(*) FROM pg_stat_activity WHERE datname='loopbase_test' AND pid<>pg_backend_pid() AND backend_type='client backend'").strip();assert connections=='0',connections
source_hashes={}
for section in ['backend/src/main','miniapp']:
 for p in sorted((repo/section).rglob('*')):
  if p.is_file():
   rel=str(p.relative_to(repo));data=p.read_bytes();baseline=(workspace/rel).read_bytes();assert data.replace(b'\r\n',b'\n')==baseline.replace(b'\r\n',b'\n'),rel;source_hashes[rel]={'worktreeSha256':sha(data),'independentCopySha256':sha(baseline),'byteEqual':data==baseline,'equalAfterLfNormalization':True}
(out/'production-source-hashes.json').write_text(json.dumps(source_hashes,indent=2))
report={'reviewedBase':'e50c523d4d6db944098b6a2ed75e970f9844e511','reviewedHead':old,'currentHead':current,'headMapping':'Only added root README.md; WP6.2 product/test/evidence trees identical','worktreeStatusAfterDocumentHandback':status,'unknownUntrackedPreserved':'notes/2026-10-26-direction-review-and-lightweight-route.md','expectedParentDocumentationChanges':['notes/implementation-progress.md','notes/wp6-2-evidence/README.md','notes/2026-10-26-wp6-2-independent-acceptance.md'],'productionWorktreeUnchanged':True,'sourceFilesMatched':len(source_hashes),'nativeWorktreeCrLfOnlyPaths':source_eol_only,'nativeCopiesMatchRecordedRawSha256':True,'trackedNativeCopiesMatchFixedGitBlobAfterLfNormalization':True,'nativeUntrackedConfigHashCheckedNotArchived':native_untracked_config,'compiledClassMigrationMatches':len(record['entries']),'nativeSources':len(source),'nativeCopies':2,'nativeBusinessSnapshotTables':sum(isinstance(v,dict) for v in current_snapshot.values()),'nativeBeforeAfterLiveMatch':True,'jarSha256':sha(jar.read_bytes()),'testJavaProcesses':processes,'loopbaseTestOtherClientConnections':int(connections),'independentlyClickedDevTools':False}
(out/'final-audit.json').write_text(json.dumps(report,indent=2));print(json.dumps(report,ensure_ascii=False))
