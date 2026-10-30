"""Retest the final packaged artifact in the same owned synthetic fixture."""
import hashlib,json,os,shutil,signal,subprocess,time
from pathlib import Path
from urllib.request import urlopen
root=Path('/mnt/d/Project/LoopBase');folder=Path('/tmp/loopbase-admin-console-ui-20261030')
record=json.loads((folder/'fixture.json').read_text());assert record['syntheticOnly'] and record['database']=='loopbase_admin_console_20261030'
pid=record['pid'];args=Path('/proc/'+str(pid)+'/cmdline').read_bytes().decode().strip('\0').split('\0')
assert args[args.index('-jar')+1]==str(folder/'app.jar')
assert '--spring.datasource.url=jdbc:postgresql://localhost:55432/'+record['database'] in args
os.kill(pid,signal.SIGTERM)
for _ in range(100):
    if not Path('/proc/'+str(pid)+'/cmdline').exists() or not Path('/proc/'+str(pid)+'/cmdline').read_bytes():break
    time.sleep(.1)
else:raise RuntimeError('Owned synthetic process did not stop')
jar=root/'backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar';shutil.copyfile(jar,folder/'app.jar')
args=[arg for arg in args if not arg.startswith('--spring.web.resources.static-locations=')]
with (folder/'server-final-package.log').open('wb') as log:
    process=subprocess.Popen(args,cwd=folder,stdin=subprocess.DEVNULL,stdout=log,stderr=subprocess.STDOUT,start_new_session=True)
for _ in range(90):
    assert process.poll() is None,'Synthetic packaged server stopped'
    try:
        with urlopen(record['url'],timeout=1) as response:assert response.status==200
        break
    except Exception:time.sleep(1)
else:raise RuntimeError('Synthetic packaged server not ready')
record.update(pid=process.pid,staticSource='package',jarSha256=hashlib.sha256(jar.read_bytes()).hexdigest())
(folder/'fixture.json').write_text(json.dumps(record,indent=2)+'\n')
(root/'notes/admin-console-evidence/final-ui-fixture.json').write_text(json.dumps(record,indent=2)+'\n')
print('Final packaged artifact running on isolated synthetic database; no workspace static override.')
