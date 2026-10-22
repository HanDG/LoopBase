"""WSL-only controlled counterexamples. Restore the sole production file byte-for-byte."""
from pathlib import Path
import hashlib
import subprocess

root = Path(__file__).resolve().parents[2]
source = root / 'backend/src/main/java/com/loopbase/kernel/ledger/PointService.java'
original = source.read_bytes()
cases = [
    ('replay', b'if(rows.isEmpty())return null;', b'if(rows.size()>=0)return null;',
     'sameOperationReplaysButExplicitNewRewardsAndCorrectedRelationsKeepSeparateFacts'),
    ('insufficient', 'if(after<0)throw reject(409,"point_insufficient","当前 Point 余额不足，本次未保存，请另行处理");'.encode(),
     b'if(after<0){delta=-before;after=0;}', 'correctionsAppendReasonsAndPreserveOriginalRewardAndNonnegativeBalance'),
    ('atomicity', b'    @Transactional\n    public JsonNode reward(', b'    public JsonNode reward(',
     'failureDuringTwoRecipientSaveRollsBackEveryAccountEntryAndOperation'),
    ('relation', b'if(direct!=expectedA||indirect!=expectedB)', b'if(false)',
     'referralCorrectionAndRewardHaveLegalCommitOrder'),
]
try:
    for name, old, new, test in cases:
        assert original.count(old) == 1, (name, 'mutation target must be unique')
        source.write_bytes(original.replace(old, new, 1))
        log = root / 'notes/wp5-1-evidence' / ('unsafe-' + name + '.log')
        with log.open('w') as output:
            result = subprocess.run(['mvn', '-ntp', 'test', '-Dloopbase.postgres.enabled=true', '-Dtest=ClinicPointIT#' + test],
                                    cwd=root / 'backend', stdout=output, stderr=subprocess.STDOUT)
        text = log.read_text()
        assert result.returncode != 0 and 'AssertionFailedError' in text and 'Compilation failure' not in text, (name, 'no valid behavioral red')
        print('PASS negative control:', name, 'produced an actual assertion failure', flush=True)
        source.write_bytes(original)
finally:
    source.write_bytes(original)
    assert source.read_bytes() == original
    print('Restored PointService SHA256:', hashlib.sha256(original).hexdigest(), flush=True)
