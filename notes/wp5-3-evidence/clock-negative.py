"""Run after the full suite: copied-source mutation proves the DB deadline fixture rejects a frozen Java deadline."""
from pathlib import Path
import shutil,subprocess,tempfile
root=Path('/mnt/d/Project/LoopBase')
temp=Path(tempfile.mkdtemp(prefix='loopbase-wp53-clock-negative-'))
shutil.copy2(root/'backend/pom.xml',temp/'pom.xml')
shutil.copytree(root/'backend/src',temp/'src')
source=temp/'src/main/java/com/loopbase/kernel/identity/service/LoginConfirmationService.java'
text=source.read_text()
needle='.apply("expires_at > clock_timestamp()")'
assert text.count(needle)>=3
source.write_text(text.replace(needle,'.gt(LoginConfirmation::getExpiresAt, OffsetDateTime.now())',3))
log=root/'notes/wp5-3-evidence/clock-negative.log'
with log.open('w') as output:
    result=subprocess.run(['mvn','-ntp','test','-Dloopbase.postgres.enabled=true','-Dtest=LoginConfirmationIT#expiryAnchorIsExecutionTimeNotStatementStart'],cwd=temp,stdout=output,stderr=subprocess.STDOUT)
body=log.read_text()
assert result.returncode!=0 and '本段过期更新不得迁移状态' in body and 'CLOCK_BOUNDARY' in body,body[-3000:]
print('PASS copied-source frozen-deadline negative rejected by actual HTTP assertion; repository production source never changed; log:',log.name)
