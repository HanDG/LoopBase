import hashlib,json,shutil,subprocess,zipfile
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');jar=root/'backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar'
digest=hashlib.sha256(jar.read_bytes()).hexdigest();tag='wp71-'+digest[:12]
folder=Path('/tmp/loopbase-wp71-release-'+digest[:12]);folder.mkdir(mode=0o700,exist_ok=True)
with zipfile.ZipFile(jar) as z:
 assert not any('/com/loopbase/evidence/' in n or n.endswith('.env') for n in z.namelist())
 assert b'mode: real' in z.read('BOOT-INF/classes/application.yml')
 assert 'BOOT-INF/classes/com/loopbase/platform/RuntimeSafety.class' in z.namelist()
 assert z.read('BOOT-INF/classes/static/api.js')==(root/'backend/src/main/resources/static/api.js').read_bytes()
shutil.copyfile(jar,folder/'app.jar');shutil.copyfile(root/'deploy/Dockerfile',folder/'Dockerfile')
(folder/'.dockerignore').write_text('*\n!app.jar\n!Dockerfile\n')
with (root/'notes/wp7-1-evidence/image-build.log').open('w') as log:r=subprocess.run(['docker','build','--tag','loopbase-backend:'+tag,str(folder)],stdout=log,stderr=subprocess.STDOUT)
assert r.returncode==0
image=subprocess.check_output(['docker','image','inspect','loopbase-backend:'+tag,'--format','{{.Id}}'],text=True).strip()
manifest={'tag':tag,'jarSha256':digest,'imageId':image,'stagingDirectory':str(folder),'testFixturesPackaged':False,'credentialsPackaged':False,'deployed':False}
(root/'notes/wp7-1-evidence/release-manifest.json').write_text(json.dumps(manifest,indent=2))
print('PASS isolated image',tag,'; current static API, fixtures/credentials excluded; not deployed')
