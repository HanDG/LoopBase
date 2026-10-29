"""Read-only audit of frozen evidence, existing artificial databases, and native copy/package identity."""
import hashlib
import json
from pathlib import Path
import re
import subprocess
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'notes/wp7-1-evidence'
def sha(data): return hashlib.sha256(data).hexdigest()
def read(path): return json.loads(path.read_text(encoding='utf-8-sig'))
def sql(database, query):
    assert database in {'loopbase_wp71_20261029', 'loopbase_wp71_restore_business3'}
    return subprocess.check_output(['docker', 'exec', 'loopbase-pg', 'psql', '-v', 'ON_ERROR_STOP=1', '-U', 'loopbase', '-d', database, '-qAtc', 'BEGIN READ ONLY; ' + query + '; ROLLBACK;'], universal_newlines=True).strip()

gate = read(OUT / 'backend-final-reports.json')['reports']
gate_counts = {key: sum(row[key] for row in gate) for key in ['tests', 'failures', 'errors', 'skipped']}
assert gate_counts == {'tests': 915, 'failures': 0, 'errors': 0, 'skipped': 0}
assert len(gate) == 38 and sum(row['class'].endswith('IT') for row in gate) == 27
assert '合并 Tests run = 915' in (OUT / 'full-backend-final.log').read_text()
classes = ['com.loopbase.architecture.ArchitectureWallTest', 'com.loopbase.platform.RuntimeSafetyTest', 'com.loopbase.channel.member.PointExchangeIT', 'com.loopbase.channel.member.NotificationIT']
independent = []
for name in classes:
    root = ET.parse(str(ROOT / ('backend/target/surefire-reports/TEST-' + name + '.xml'))).getroot()
    independent.append({'class': name, **{key: int(root.attrib[key]) for key in ['tests', 'failures', 'errors', 'skipped']}})
assert sum(row['tests'] for row in independent) == 27
assert all(row[key] == 0 for row in independent for key in ['failures', 'errors', 'skipped'])

audit = read(OUT / 'native/final-audit.json')
project = read(OUT / 'native/projects.json')['main'].replace('C:\\Users\\HANDIA~1', '/mnt/c/Users/HanDianGuang').replace('\\', '/')
assert len(audit['nativeSourceFiles']) == 76
for relative, digest in audit['nativeSourceFiles'].items():
    assert sha((ROOT / 'miniapp' / relative).read_bytes()) == digest
    assert sha((Path(project) / 'miniapp' / relative).read_bytes()) == digest
jar = ROOT / 'backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar'
assert sha(jar.read_bytes()) == audit['jarSha256']
assert jar.read_bytes() == Path('/tmp/loopbase-wp71-native-20261029/application.jar').read_bytes()
with zipfile.ZipFile(jar) as archive:
    production = [name for name in archive.namelist() if name.startswith('BOOT-INF/classes/') and name.endswith('.class')]
    assert len(production) == 195
    assert not any('/com/loopbase/evidence/' in name or name.endswith('.env') for name in archive.namelist())
    for name in production:
        assert archive.read(name) == (ROOT / 'backend/target/classes' / name[len('BOOT-INF/classes/'):]).read_bytes()
    assert archive.read('BOOT-INF/classes/static/api.js') == (ROOT / 'backend/src/main/resources/static/api.js').read_bytes()
before = read(OUT / 'native/checkpoint-before-final-restart.json')
after = read(OUT / 'native/checkpoint-after-final-restart.json')
assert before['factsDigest'] == after['factsDigest'] and before['providerCalls'] == after['providerCalls']
assert len(after['providerCalls']) == 14
pid = int(Path('/tmp/loopbase-wp71-native-20261029/server.pid').read_text())
assert not Path('/proc', str(pid)).exists() or Path('/proc', str(pid), 'stat').read_text().split()[2] == 'Z'

backup = read(OUT / 'backup-restore-final-report.json')
source = 'loopbase_wp71_20261029'
for table, expected in backup['tables'].items():
    if table == 'sequences': continue
    assert re.fullmatch('[a-z_]+', table)
    rows = json.loads(sql(source, "SELECT coalesce(jsonb_agg(to_jsonb(r)),'[]'::jsonb) FROM (SELECT * FROM " + table + ' ORDER BY 1,2) r'))
    assert len(rows) == expected['rows'] and sha(json.dumps(rows, sort_keys=True).encode()) == expected['sha256'], table
sequences = sql(source, "SELECT sequencename||':'||coalesce(last_value::text,'NULL') FROM pg_sequences WHERE schemaname='public' ORDER BY sequencename")
assert sequences == backup['tables']['sequences']
constraints = "SELECT contype::text||':'||conrelid::regclass::text||':'||pg_get_constraintdef(oid) FROM pg_constraint WHERE connamespace='public'::regnamespace ORDER BY 1"
source_constraints = sql(source, constraints)
assert source_constraints == sql('loopbase_wp71_restore_business3', constraints)
assert sql(source, 'SELECT count(*) FROM business_notice WHERE reminder_id IS NOT NULL') == '0'
assert sql(source, 'SELECT state FROM appointment_reminder') == 'SUPERSEDED'
assert sql('loopbase_wp71_restore_business3', 'SELECT count(*) FROM session WHERE id<=34 AND NOT revoked') == '0'
assert sql('loopbase_wp71_restore_business3', 'SELECT count(*) FROM clinic_patient') == '2'
assert sql('loopbase_wp71_restore_business3', "SELECT count(*) FROM notice_attempt WHERE state='SENDING'") == '0'

result = {'authorFinalGate': {**gate_counts, 'reports': 38, 'concreteIT': 27, 'independentlyRecomputedNotRerun': True},
          'independentTargetedReports': independent, 'nativeSourceCopiesMatch': 76, 'productionClassesMatch': 195,
          'jarSha256': audit['jarSha256'], 'source34TablesFlywaySequencesStillMatchFinalBackup': True,
          'sourceAndRestoredConstraintsMatch': len(source_constraints.splitlines()), 'restoredOriginalSessionsRevoked': True,
          'restoredHasSecondPatient': True, 'nativeSourceServerStopped': True, 'nativeRestartWitnessCallsUnchanged': 14,
          'oldReminderStillSuperseded': True, 'newCloudOrGuiOrLlmCalls': 0}
(OUT / 'independent-evidence-audit.json').write_text(json.dumps(result, indent=2))
print(json.dumps(result, indent=2))
