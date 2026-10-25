"""Read-only native jar/current compiled output comparison."""
from pathlib import Path
import hashlib,zipfile
jar=Path('/tmp/loopbase-wp53-build-20261025/target/loopbase-backend-0.0.1-SNAPSHOT.jar')
classes=Path('/mnt/d/Project/LoopBase/backend/target/classes')
files=list(classes.rglob('*.class'))+list(classes.joinpath('db/migration').glob('*.sql'))
with zipfile.ZipFile(jar) as archive:
    for file in files:
        assert archive.read('BOOT-INF/classes/'+file.relative_to(classes).as_posix())==file.read_bytes(),file
print('PASS native jar matches',len(files),'current compiled classes/migrations; SHA256',hashlib.sha256(jar.read_bytes()).hexdigest())
