"""Read-only business snapshot of the named WP3.2 fake database, never sessions/tokens."""
import hashlib, json, subprocess, sys
from pathlib import Path

assert sys.argv[1] in ('before', 'after')
tables = ('identity wechat_credential tenant role platform_admin_grant clinic_patient '
          'patient_history patient_operation point_account point_operation point_entry '
          'clinic_point_setting member_authorization member_patient_link').split()
result = {}
for table in tables:
    sql = f"SELECT COALESCE(jsonb_agg(to_jsonb(t) ORDER BY to_jsonb(t)::text),'[]'::jsonb) FROM {table} t"
    output = subprocess.check_output(['docker', 'exec', 'loopbase-pg', 'psql', '-XAt', '-U',
                                     'loopbase', '-d', 'loopbase_wp32_20261023', '-c', sql], text=True)
    rows = json.loads(output)
    result[table] = {'count': len(rows), 'sha256': hashlib.sha256(output.encode()).hexdigest()}
sql = 'SELECT patient_id,balance::text FROM point_account ORDER BY patient_id'
result['balances'] = subprocess.check_output(['docker', 'exec', 'loopbase-pg', 'psql', '-XAt', '-U',
                                            'loopbase', '-d', 'loopbase_wp32_20261023', '-c', sql], text=True).splitlines()
target = Path(__file__).parent / f'snapshot-{sys.argv[1]}.json'
target.write_text(json.dumps(result, indent=2) + '\n')
if sys.argv[1] == 'after':
    assert result == json.loads(target.with_name('snapshot-before.json').read_text()), 'business data changed'
print('PASS', sys.argv[1], result['balances'], '14 business table counts and full row hashes')
