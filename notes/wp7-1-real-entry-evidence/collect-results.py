"""WSL: export report counters and artifact hashes, never environment variables or tokens."""
import hashlib,json,re,zipfile,shutil,xml.etree.ElementTree as ET
from pathlib import Path
root=Path(__file__).resolve().parents[2]
out=root/'notes/wp7-1-real-entry-evidence'
reports=[]
for file in sorted((root/'backend/target/surefire-reports').glob('TEST-*.xml')):
 suite=ET.parse(file).getroot()
 reports.append({'name':suite.attrib['name'],**{key:int(suite.attrib.get(key,0)) for key in ('tests','failures','errors','skipped')},'sha256':hashlib.sha256(file.read_bytes()).hexdigest()})
totals={key:sum(r[key] for r in reports) for key in ('tests','failures','errors','skipped')}
assert totals=={'tests':947,'failures':0,'errors':0,'skipped':0},totals
assert len(reports)==41
its=[r for r in reports if r['name'].endswith('IT')]
assert len(its)==29 and all(r['tests']>0 and r['skipped']==0 for r in its)
log=out/'backend-full.log'
text=log.read_text()
if 'Total time:' in text and len(text.splitlines())>100:
 digest=hashlib.sha256(log.read_bytes()).hexdigest()
 archive=Path.home()/'loopbase-test-evidence'/('wp71-real-entry-'+digest[:12]+'.log')
 archive.parent.mkdir(exist_ok=True)
 shutil.copyfile(log,archive);archive.chmod(0o600)
 log.write_text('\n'.join(line.rstrip() for line in re.sub(r'\x1b\[[0-9;]*m','',text).splitlines()[-40:])+'\n')
else:
 previous=json.loads((out/'backend-reports.json').read_text())
 digest=previous['rawLogSha256'];archive=Path(previous['rawLogLocalPath'])
assert hashlib.sha256(archive.read_bytes()).hexdigest()==digest
result={'totals':totals,'reportCount':len(reports),'postgresITCount':len(its),'reports':reports,'rawLogSha256':digest,'rawLogLocalPath':str(archive)}
(out/'backend-reports.json').write_text(json.dumps(result,indent=2)+'\n')
jar=root/'backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar'
with zipfile.ZipFile(jar) as package:
 assert not any('/com/loopbase/evidence/' in p or p.endswith('.env') for p in package.namelist())
 runtime=json.loads((out/'native-runtime.json').read_text())
 for item in runtime['compiledFiles']:
  assert hashlib.sha256(package.read('BOOT-INF/classes/'+item['path'])).hexdigest()==item['sha256'],item['path']
(out/'package-manifest.json').write_text(json.dumps({'jarSha256':hashlib.sha256(jar.read_bytes()).hexdigest(),
 'runtimeClassesMatchPackagedArtifact':True,'compiledFileCount':len(runtime['compiledFiles']),'testLaunchersPackaged':False,'deployed':False},indent=2)+'\n')
print('PASS backend 947 / 41 reports / 29 PG IT; raw log archived; local runtime classes exactly match the packaged artifact.')
