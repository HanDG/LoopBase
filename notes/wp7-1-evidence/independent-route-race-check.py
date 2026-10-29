"""Independent local counterexample; never contacts NPM, SSH, Docker or a real database."""
import json
from pathlib import Path
import sqlite3
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'deploy'))
from npm_route import apply, digest

original = 'server {\n server_name techspacex.tech;\n location / { return 200 "existing"; }\n}\n'
administrator = original.replace('"existing"', '"administrator-new-value"')
with tempfile.TemporaryDirectory(prefix='loopbase-wp71-independent-race-') as temporary:
    data = Path(temporary)
    config = data / 'nginx/proxy_host/2.conf'
    config.parent.mkdir(parents=True)
    config.write_text(original)
    db = sqlite3.connect(str(data / 'database.sqlite'))
    db.execute('CREATE TABLE proxy_host(id INTEGER PRIMARY KEY,domain_names TEXT,advanced_config TEXT,is_deleted INTEGER)')
    db.execute('INSERT INTO proxy_host VALUES(2,?,?,0)', ('["techspacex.tech"]', 'original management'))
    db.commit()
    calls = []

    def nginx(action):
        calls.append(action)
        if len(calls) == 1:
            config.write_text(administrator)
            raise RuntimeError('Simulated syntax failure after concurrent rendered-file update')

    try:
        apply(data, data / 'backup', digest(original), digest('original management'), nginx)
        raise AssertionError('Expected failure was swallowed')
    except RuntimeError as error:
        failure = str(error)
    result = {
        'scope': 'isolated temporary SQLite and rendered file only',
        'failure': failure,
        'nginxCalls': calls,
        'concurrentAdministratorFilePreserved': config.read_text() == administrator,
        'overwrittenWithStaleOriginal': config.read_text() == original,
        'managementTransactionRolledBack': db.execute('SELECT advanced_config FROM proxy_host WHERE id=2').fetchone()[0] == 'original management',
    }
    db.close()
    print(json.dumps(result, indent=2))
    assert result['concurrentAdministratorFilePreserved'], 'P2: pre-commit rollback overwrote a concurrent administrator file update'
