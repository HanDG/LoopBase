"""WP4.1 targeted acceptance: isolated test DB; native runtime and business DB are read-only."""
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import xml.etree.ElementTree as ET
import zipfile

root = Path('/mnt/d/Project/LoopBase')
out = root / 'notes/wp4-1-evidence/independent'
native = root / 'notes/wp4-1-evidence/native'
work = Path('/tmp/loopbase-wp41-independent-final-20261027')
expected_head = '0d6d005dc0cab4ee8730f75cdb5dc717720da549'
assert subprocess.check_output(['git', '-C', str(root), 'rev-parse', 'HEAD'], text=True).strip() == expected_head
assert not work.exists(), 'Use a fresh temporary destination; do not overwrite earlier evidence.'
(work / 'backend').mkdir(parents=True)
shutil.copyfile(root / 'backend/pom.xml', work / 'backend/pom.xml')
shutil.copytree(root / 'backend/src', work / 'backend/src')
for name in ('wp4-1-evidence', 'wp5-3-evidence', 'wp6-1-evidence', 'wp6-2-evidence'):
    (work / 'notes' / name).mkdir(parents=True)

test_path = Path('backend/src/test/java/com/loopbase/channel/clinic/BriefingIT.java')
prior = Path('/tmp/loopbase-wp41-independent-20261027') / test_path
marker = '    @Test void independentRegisteredContactDetailsMustNotBeReportedAsUnrecorded()'
original = prior.read_text()
assert original.count(marker) == 1
counterexample = marker + original.split(marker, 1)[1].rsplit('}', 1)[0]
target = work / test_path
current = target.read_text()
assert marker not in current
target.write_text(current.rsplit('}', 1)[0] + counterexample + '}\n')
selection = 'BriefingIT#independentRegisteredContactDetailsMustNotBeReportedAsUnrecorded+registeredContactDetailsAreReportedWithoutInventingContactHistory'
command = ['mvn', '-ntp', 'test', '-Dtest=' + selection, '-Dloopbase.postgres.enabled=true']
with (out / 'final-focused-tests.log').open('w') as log:
    log.write('Independent command: ' + ' '.join(command) + '\n')
    log.flush()
    result = subprocess.run(command, cwd=work / 'backend', stdout=log, stderr=subprocess.STDOUT)
assert result.returncode == 0, 'See final-focused-tests.log'
report = ET.parse(work / 'backend/target/surefire-reports/TEST-com.loopbase.channel.clinic.BriefingIT.xml').getroot()
counts = {key: int(report.attrib[key]) for key in ('tests', 'failures', 'errors', 'skipped')}
assert counts == {'tests': 5, 'failures': 0, 'errors': 0, 'skipped': 0}, counts

def digest(data):
    return hashlib.sha256(data).hexdigest()

jar = Path('/tmp/loopbase-wp41-build-20261027/target/loopbase-backend-0.0.1-SNAPSHOT.jar')
pid = Path('/tmp/loopbase-wp41-native.pid').read_text().strip()
command_line = Path('/proc', pid, 'cmdline').read_bytes().replace(b'\0', b' ').decode()
assert str(jar) in command_line and '/tmp/loopbase-wp41-native.properties' in command_line
entries = ['com/loopbase/kernel/memory/BriefingService.class', 'com/loopbase/kernel/memory/PatientService.class',
           'com/loopbase/channel/clinic/ClinicBriefingController.class', 'com/loopbase/channel/clinic/ClinicPatientController.class',
           'com/loopbase/channel/shared/AuthTokenFilter.class', 'briefing.sql', 'db/migration/V11__briefing_contacts.sql']
proof = {'head': expected_head, 'tests': counts, 'testCases': [case.attrib['name'] for case in report.findall('testcase')],
         'runtimePid': pid, 'jarSha256': digest(jar.read_bytes()), 'entries': []}
author_proof = json.loads((native / 'runtime-proof.json').read_text())
assert proof['jarSha256'].upper() == author_proof['jarSha256']
assert pid == author_proof['processId']
with zipfile.ZipFile(jar) as package:
    for name in entries:
        packed = package.read('BOOT-INF/classes/' + name)
        independent = (work / 'backend/target/classes' / name).read_bytes()
        repository_build = (root / 'backend/target/classes' / name).read_bytes()
        assert packed == independent == repository_build, name
        proof['entries'].append({'path': name, 'sha256': digest(packed), 'matchesIndependentCompileAndRepositoryBuild': True})

projects = json.loads((native / 'projects.json').read_text(encoding='utf-8-sig'))
project = Path(subprocess.check_output(['wslpath', '-u', projects['main']], text=True).strip())
ui = []
for source in sorted((root / 'miniapp').rglob('*')):
    if source.is_file() and source.suffix in {'.js', '.json', '.wxml', '.wxss'} and source.name != 'config.js':
        relative = source.relative_to(root)
        assert source.read_bytes() == (project / relative).read_bytes(), str(relative)
        ui.append({'path': str(relative), 'sha256': digest(source.read_bytes())})
assert {v['path']: v['sha256'].upper() for v in ui} == {v['path']: v['sha256'] for v in author_proof['ui']}
proof['ui'] = ui
proof['uiCount'] = len(ui)
# Only the isolated environment config differs; inspect its effective values without displaying credentials.
configs = json.loads(subprocess.check_output(['node', '-e',
    'console.log(JSON.stringify([require(process.argv[1]),require(process.argv[2])]))',
    str(root / 'miniapp/config.js'), str(project / 'miniapp/config.js')], text=True))
source_config, native_config = configs
assert source_config['storage'] == native_config['storage']
assert native_config['baseUrl'] == projects['baseUrl'] and native_config['baseUrl'].endswith(':18941')
assert native_config['fakeIdentity'] is True and native_config['fakeMemberAuthorization'] is True
assert native_config['simIdentities'] == ['sim-owner41', 'sim-dentist41', 'sim-member41']
assert all(f['reloginCode'] == 'dev:openid:sim-member41' for f in native_config['memberFixtures'])
proof['configException'] = {'path': 'miniapp/config.js', 'isolatedFakeConfigVerified': True,
                          'sourceSha256': digest((root / 'miniapp/config.js').read_bytes()),
                          'nativeSha256': digest((project / 'miniapp/config.js').read_bytes())}

tables = ['clinic_patient', 'patient_history', 'patient_operation', 'clinic_point_setting', 'briefing_setting_operation',
          'point_account', 'point_entry', 'point_operation', 'point_exchange_request', 'point_redemption',
          'clinic_appointment', 'appointment_operation', 'visit_plan', 'visit_plan_step']
before = json.loads((native / 'snapshot-before.json').read_text())
after = json.loads((native / 'snapshot-after.json').read_text())
assert set(before) == set(after) == set(tables)
assert before == after
snapshot_sql = 'jsonb_build_object(' + ','.join(
    "'" + table + "',(SELECT coalesce(jsonb_agg(to_jsonb(t)),'[]'::jsonb) FROM (SELECT * FROM " + table + ' ORDER BY 1,2) t)'
    for table in tables) + ')'
query = "BEGIN TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY; SELECT jsonb_build_object('database',current_database(),'readOnly',current_setting('transaction_read_only'),'migration',(SELECT max(version::int) FROM flyway_schema_history WHERE success),'businessTables',(SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE' AND table_name<>'flyway_schema_history'),'snapshot'," + snapshot_sql + '); COMMIT;'
observed = json.loads(subprocess.check_output(['docker', 'exec', 'loopbase-pg', 'psql', '-U', 'loopbase', '-d',
    'loopbase_wp41_20261027', '-X', '-v', 'ON_ERROR_STOP=1', '-qAtc', query], text=True))
assert observed['database'] == 'loopbase_wp41_20261027' and observed['readOnly'] == 'on'
assert observed['migration'] == 11 and observed['businessTables'] == 33
assert observed['snapshot'] == after, 'Current read-only native DB differs from the saved post-restart facts.'
patient = next(row for row in after['clinic_patient'] if row['id'] == 4)
assert patient['note'] == '客户约定当天晚饭后再联系' and patient['contact_date'] == '2026-10-27' and patient['contact_version'] == 1
history = [row for row in after['patient_history'] if row['patient_id'] == 4]
assert len(history) == 1 and history[0]['action'] == 'REGISTER'
proof['nativeDatabase'] = {key: value for key, value in observed.items() if key != 'snapshot'}
proof['snapshotsEqualBeforeAfterAndCurrentDB'] = True
proof['snapshotFilesByteEqual'] = (native / 'snapshot-before.json').read_bytes() == (native / 'snapshot-after.json').read_bytes()
proof['tables'] = [{'name': table, 'rows': len(after[table]),
                    'sha256': digest(json.dumps(after[table], ensure_ascii=False, sort_keys=True, separators=(',', ':')).encode())}
                   for table in tables]
proof['registeredContact'] = {'id': '4', 'contactVersion': '1', 'contactDate': patient['contact_date'],
                              'originalNotePreserved': True, 'historyActions': ['REGISTER']}
(out / 'final-runtime-and-db-proof.json').write_text(json.dumps(proof, ensure_ascii=False, indent=2) + '\n')
print(f'PASS independent targeted HTTP/PG tests: {counts}; runtime 7 entries match independent compilation; '
      f'{len(ui)} UI files equal native copy plus verified isolated config; V11/33 tables; '
      '14 fact tables equal before/after/current read-only DB; patient4 note/date/version1 and REGISTER-only history preserved.')
