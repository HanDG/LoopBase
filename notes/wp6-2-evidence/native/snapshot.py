"""Read-only business snapshots; exclude credentials, sessions and authorization material."""
from pathlib import Path
import hashlib,json,subprocess,sys
tables=['visit_template','visit_plan','visit_plan_step','visit_plan_operation','appointment_reminder','clinic_patient','patient_history','patient_operation','clinic_opening','clinic_appointment','appointment_operation','business_notice','notice_attempt','notice_action','point_account','point_operation','point_entry','point_exchange_request','point_redemption','clinic_point_setting']
result={}
for table in tables:
 rows=subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp62_20261026','-Atc',f'SELECT to_jsonb(t)::text FROM {table} t ORDER BY to_jsonb(t)::text'],text=True)
 result[table]={'rows':len(rows.splitlines()),'sha256':hashlib.sha256(rows.encode()).hexdigest()}
result['appointments']=subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp62_20261026','-Atc','SELECT id,status,version,coalesce(actual_date::text,\'\') FROM clinic_appointment ORDER BY id'],text=True).strip()
result['migration']=subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp62_20261026','-Atc','SELECT max(version::int) FROM flyway_schema_history'],text=True).strip()
target=Path(__file__).with_name('snapshot-'+sys.argv[1]+'.json');target.write_text(json.dumps(result,indent=2));print(target.name,json.dumps(result))
