"""Author-only serial mutants; restores the exact source bytes even when Maven fails."""
import hashlib, subprocess
from pathlib import Path
root=Path(__file__).resolve().parents[2]
source=root/'backend/src/main/java/com/loopbase/kernel/ledger/MemberPointService.java'
original=source.read_bytes();text=original.decode()
cases=[('scope','WHERE e.tenant_id=? AND e.patient_id=?','WHERE e.tenant_id=? AND ?>0','anotherCustomerClinicAndOriginalEntryAreNeverReadable'),
       ('dto','o.recorded_at,','o.recorded_at,o.source_snapshot::text AS unsafe_source,','rewardsAdjustmentsAndLinkedHistoryHaveSafeNamesAndNoInternalSources'),
       ('final-clock','barrier(source);return','return','expirationWhileReadingIsRejectedByFinalDatabaseClockBarrier')]
try:
    for name,old,new,test in cases:
        assert old in text
        changed=text.replace(old,new)
        if name=='dto':changed=changed.replace('.put("recordedAt",r.getString("recorded_at"));','.put("recordedAt",r.getString("recorded_at")).put("source",r.getString("unsafe_source"));')
        source.write_bytes(changed.encode())
        target=Path(__file__).with_name('negative-'+name+'.log')
        with target.open('wb') as log:
            result=subprocess.run(['mvn','-ntp','test','-Dloopbase.postgres.enabled=true','-Dtest=MemberPointIT#'+test],cwd=root/'backend',stdout=log,stderr=subprocess.STDOUT)
        assert result.returncode!=0 and 'AssertionFailedError' in target.read_text() and 'Compilation failure' not in target.read_text(),name+' mutant must fail a real assertion'
        source.write_bytes(original)
        print('PASS '+name+' mutant fails; original source restored',flush=True)
finally:
    source.write_bytes(original)
    assert hashlib.sha256(source.read_bytes()).digest()==hashlib.sha256(original).digest()
    print('RESTORED SHA256 '+hashlib.sha256(original).hexdigest(),flush=True)
