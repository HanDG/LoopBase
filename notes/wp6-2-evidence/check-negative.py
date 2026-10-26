"""Verify the deliberate mutation's actual JUnit result and that only the isolated guard differs."""
from pathlib import Path
import hashlib,json,xml.etree.ElementTree as ET
root=Path('/mnt/d/Project/LoopBase')
copy=Path('/tmp/loopbase-wp62-negative-20261026')
differences=[]
for source in (root/'backend/src').rglob('*'):
    if source.is_file():
        rel=source.relative_to(root/'backend/src')
        if source.read_bytes()!=(copy/'src'/rel).read_bytes():differences.append(str(rel))
assert differences==['main/java/com/loopbase/kernel/notification/ReminderService.java'],differences
report=ET.parse(copy/'target/surefire-reports/TEST-com.loopbase.channel.member.VisitPlanIT.xml').getroot()
assert [report.get(k) for k in ('tests','failures','errors','skipped')]==['1','1','0','0']
failure=report.find('testcase/failure')
assert failure is not None and 'NeverWantedButInvoked' in failure.get('type','')
value={'differences':differences,'tests':1,'failures':1,'errors':0,'skipped':0,'reason':'Guard removed only in temporary copy: outdated queued reminder actually invoked provider','sharedGuardSha256':hashlib.sha256((root/'backend/src'/differences[0]).read_bytes()).hexdigest()}
(root/'notes/wp6-2-evidence/reminder-negative-verified.json').write_text(json.dumps(value,indent=2))
print('PASS mutation 1/1 failure/0 errors: real provider invocation detected, shared source unchanged')
