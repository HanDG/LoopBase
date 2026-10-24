"""Read-only full-row hashes of 16 WP5.2 business tables, never sessions/tokens."""
import hashlib,json,subprocess,sys
from pathlib import Path

assert sys.argv[1] in ('before','after')
tables=('identity wechat_credential tenant role platform_admin_grant clinic_patient patient_history patient_operation '
        'point_account point_operation point_entry clinic_point_setting member_authorization member_patient_link '
        'point_exchange_request point_redemption').split()
def sql(query):
    return subprocess.check_output(['docker','exec','loopbase-pg','psql','-XAt','-U','loopbase','-d','loopbase_wp52_20261024','-c',query],text=True)
result={}
for table in tables:
    output=sql(f"SELECT COALESCE(jsonb_agg(to_jsonb(t) ORDER BY to_jsonb(t)::text),'[]'::jsonb) FROM {table} t")
    result[table]={'count':len(json.loads(output)),'sha256':hashlib.sha256(output.encode()).hexdigest()}
result['balances']=sql('SELECT patient_id,balance::text FROM point_account ORDER BY patient_id').splitlines()
result['requests']=sql("SELECT id,patient_id,requested_points,redeemed_points,status,CASE WHEN status='OPEN' THEN requested_points-redeemed_points ELSE 0 END FROM point_exchange_request ORDER BY id").splitlines()
target=Path(__file__).parent/f'snapshot-{sys.argv[1]}.json'
target.write_text(json.dumps(result,indent=2)+'\n')
if sys.argv[1]=='after':assert result==json.loads(target.with_name('snapshot-before.json').read_text()),'business rows changed across restart'
print('PASS',sys.argv[1],result['balances'],'16 complete business-table row hashes, plus all Q/A/P states')
