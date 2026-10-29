"""Bounded recheck of 1b82483: original counterexamples, existing regressions, and completed recovery audit."""
import json
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'notes/wp7-1-evidence'
results = []
checks = [
    ('route-race', ['python3', 'notes/wp7-1-evidence/independent-route-race-check.py']),
    ('release-origin', ['node', 'notes/wp7-1-evidence/independent-release-origin-check.cjs']),
    ('existing-route', ['python3', 'notes/wp7-1-evidence/route-check.py']),
    ('existing-release', ['node', 'notes/wp7-1-evidence/release-check.cjs']),
    ('evidence-audit', ['python3', 'notes/wp7-1-evidence/independent-evidence-audit.py']),
]
for name, command in checks:
    result = subprocess.run(command, cwd=str(ROOT), stdout=subprocess.PIPE, stderr=subprocess.STDOUT, universal_newlines=True)
    (OUT / ('independent-final-' + name + '.log')).write_text(result.stdout)
    results.append({'check': name, 'command': command, 'exitCode': result.returncode})
    assert result.returncode == 0, results[-1]
    if name == 'route-race':
        witness = json.loads(result.stdout)
        assert witness['nginxCalls'] == ['test']
        assert witness['managementTransactionRolledBack'] and witness['concurrentAdministratorFilePreserved']
        assert not witness['overwrittenWithStaleOriginal']
        assert 'manual reconciliation required' in witness['failure']
(OUT / 'independent-final-check-results.json').write_text(json.dumps(results, indent=2))
print(json.dumps(results, indent=2))
