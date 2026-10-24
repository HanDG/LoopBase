"""AUTHOR ONLY: temporarily mutates source/test DB, restores bytes and OPEN index.

Run serially in WSL. Never run during an independent read-only review.
"""
from pathlib import Path
import hashlib, subprocess

root = Path('/mnt/d/Project/LoopBase')
source = root / 'backend/src/main/java/com/loopbase/kernel/ledger/PointExchangeService.java'
evidence = root / 'notes/wp5-2-evidence'
original = source.read_bytes()
digest = hashlib.sha256(original).hexdigest()

def sql(statement):
    subprocess.run(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_test','-v','ON_ERROR_STOP=1','-c',statement],check=True,stdout=subprocess.DEVNULL)

mutants = [
    ('association', 'partialThenFullAndBothHistoriesAgree',
     'updateRequest(c,row,number(row,"redeemed_points")+amount);', '/* deliberately missing associated aggregate */'),
    ('ended', 'endedRequestNeverReopensOrAltersNewRequest',
     'else db.update("UPDATE point_exchange_request SET redeemed_points=?,version=version+1 WHERE id=?",redeemed,row.get("id"));',
     'else db.update("UPDATE point_exchange_request SET redeemed_points=?,version=version+1,status=\'OPEN\',end_kind=NULL,ended_at=NULL,ended_by=NULL,ended_role=NULL WHERE id=?",redeemed,row.get("id"));'),
    ('scope', 'anotherCustomerAndClinicCannotReadOrCancel',
     'var row=find(c,requests?"point_exchange_request":"point_redemption",entry,false);',
     'c=new Actor(c.source(),c.identity(),c.tenant(),null,c.role(),c.member());var row=find(c,requests?"point_exchange_request":"point_redemption",entry,false);'),
    ('dto', 'customerProjectionHasNoInternalReasonsOrThirdPartyFacts',
     'if(!c.member())v.put("actorId",r.getString("actor_id")).put("reason",r.getString("reason"));return v;',
     'if(!c.member())v.put("actorId",r.getString("actor_id")).put("reason",r.getString("reason"));else v.put("reason","内部李四13911112222消费888元");return v;'),
    ('open', 'simultaneousApplicationsHaveOneLiveRequest',
     'if(active(c)!=null)throw reject(409,"已有一笔未处理申请，请先取消后重新申请");', '/* deliberately missing OPEN guard and test DB unique index */'),
]
try:
    for name, test, before, after in mutants:
        content = original.decode('utf-8')
        assert content.count(before) == 1, name
        if name == 'open': sql('DROP INDEX uk_exchange_open')
        try:
            source.write_bytes(content.replace(before, after).encode('utf-8'))
            with (evidence / f'negative-{name}.log').open('w') as log:
                result = subprocess.run(['mvn','-ntp','test','-Dloopbase.postgres.enabled=true',f'-Dtest=PointExchangeIT#{test}'],cwd=root/'backend',stdout=log,stderr=subprocess.STDOUT)
            output = (evidence / f'negative-{name}.log').read_text()
            assert result.returncode != 0 and 'Failures: ' in output and 'Failures: 0, Errors: 0' not in output.split('Results:')[-1], name
            assert 'COMPILATION ERROR' not in output, name
            print(f'PASS negative {name}: existing assertion fails without protection',flush=True)
        finally:
            source.write_bytes(original)
            if name == 'open':
                sql("TRUNCATE point_exchange_request CASCADE; CREATE UNIQUE INDEX uk_exchange_open ON point_exchange_request(tenant_id,patient_id) WHERE status='OPEN'")
finally:
    source.write_bytes(original)
    assert hashlib.sha256(source.read_bytes()).hexdigest() == digest
    print('Restored original source SHA256 '+digest,flush=True)
