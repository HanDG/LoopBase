"""Simulation allowance only: this organizer has no HTTP client and cannot bill a model."""
from pathlib import Path
p=Path('/tmp/loopbase-wp42-native-20261028/application.properties')
assert not p.is_symlink()
s=p.read_text()
assert 'loopbase.ai.provider=synthetic' in s and 'loopbase.ai.test.run-id=native-simulation-only' in s
assert s.count('loopbase.ai.test.cost-limit=3')==1
p.write_text(s.replace('loopbase.ai.test.cost-limit=3','loopbase.ai.test.cost-limit=10'))
print('PASS only non-billing simulation allowance updated; real env cap remains 10 calls / 3 CNY')
