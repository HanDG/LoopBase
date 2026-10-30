"""Build the tested LoopBase artifact locally; no cloud mutations."""
import hashlib,json,shutil,subprocess,zipfile
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');jar=root/'backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar'
evidence=root/'notes/admin-console-evidence';digest=hashlib.sha256(jar.read_bytes()).hexdigest()
tag='admin-console-'+digest[:12];folder=Path('/tmp/loopbase-'+tag)
assert not folder.exists(),'Inspect the existing build before reuse'
report=json.loads((evidence/'backend-final-reports.json').read_text())
assert report['tests']==942 and report['failures']==report['errors']==report['skipped']==0
verified=[]
with zipfile.ZipFile(jar) as package:
    for source in (root/'backend/src/main/resources/static').iterdir():
        if source.is_file():
            assert package.read('BOOT-INF/classes/static/'+source.name)==source.read_bytes();verified.append(source.name)
    classes=root/'backend/target/classes'
    for file in classes.rglob('*.class'):
        assert package.read('BOOT-INF/classes/'+file.relative_to(classes).as_posix())==file.read_bytes()
    assert not any(name.endswith('.env') or '/com/loopbase/evidence/' in name for name in package.namelist())
folder.mkdir(mode=0o700);shutil.copyfile(jar,folder/'app.jar');shutil.copyfile(root/'deploy/Dockerfile',folder/'Dockerfile')
(folder/'.dockerignore').write_text('*\n!app.jar\n!Dockerfile\n')
with (folder/'image-build.log').open('w') as log:
    subprocess.run(['docker','build','-t','loopbase-backend:'+tag,str(folder)],stdout=log,stderr=subprocess.STDOUT,check=True)
archive=folder/'app-image.tar.gz'
with archive.open('wb') as out:
    export=subprocess.Popen(['docker','save','loopbase-backend:'+tag],stdout=subprocess.PIPE)
    subprocess.run(['gzip','-c'],stdin=export.stdout,stdout=out,check=True);export.stdout.close();assert export.wait()==0
record={'tag':tag,'jarSha256':digest,'imageId':subprocess.check_output(['docker','image','inspect','loopbase-backend:'+tag,'--format','{{.Id}}'],text=True).strip(),
    'stagingDirectory':str(folder),'archiveSha256':hashlib.sha256(archive.read_bytes()).hexdigest(),
    'allCompiledClassesVerified':True,'allStaticAssetsVerified':verified,'sourceCommit':subprocess.check_output(['git','rev-parse','HEAD'],cwd=root,text=True).strip(),'deployed':False}
(evidence/'build.json').write_text(json.dumps(record,indent=2)+'\n');print(json.dumps(record))
