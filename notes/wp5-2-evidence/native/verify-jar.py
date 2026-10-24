"""Read-only comparison of the exercised native jar with current compiled output."""
from pathlib import Path
import hashlib,zipfile

jar=Path('/tmp/loopbase-wp52-build-20261024/target/loopbase-backend-0.0.1-SNAPSHOT.jar')
classes=Path('/mnt/d/Project/LoopBase/backend/target/classes')
files=list(classes.rglob('*.class'))+list(classes.joinpath('db/migration').glob('*.sql'))
with zipfile.ZipFile(jar) as archive:
    for file in files:
        name='BOOT-INF/classes/'+file.relative_to(classes).as_posix()
        assert archive.read(name)==file.read_bytes(),name
print('PASS native jar matches',len(files),'current compiled classes/migrations; jar SHA256',hashlib.sha256(jar.read_bytes()).hexdigest())
