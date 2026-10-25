"""Read-only snapshots of exercised business tables; exclude session/credential/auth material."""
import hashlib,json,subprocess,sys
from pathlib import Path
tables=['clinic_patient','patient_history','patient_operation','point_account','point_operation','point_entry','point_exchange_request','point_redemption','business_notice','notice_attempt','notice_action','clinic_point_setting']
result={}
for table in tables:
    rows=subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp53_20261025','-Atc',f'SELECT to_jsonb(t)::text FROM {table} t ORDER BY to_jsonb(t)::text'],text=True)
    result[table]={'rows':len(rows.splitlines()),'sha256':hashlib.sha256(rows.encode()).hexdigest()}
result['balances']=subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp53_20261025','-Atc','SELECT patient_id,balance FROM point_account ORDER BY patient_id'],text=True).strip()
target=Path(__file__).with_name('snapshot-'+sys.argv[1]+'.json')
target.write_text(json.dumps(result,indent=2));print(target.name,json.dumps(result,ensure_ascii=False))
