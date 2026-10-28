"""Read only the owned synthetic database; no GUI action or mutation."""
import json, subprocess, sys
from pathlib import Path
out=Path(__file__).parent
def sql(q):
 return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp42_20261028','-qAtc',q],text=True).strip()
assert sql('SELECT current_database()')=='loopbase_wp42_20261028'
tables=['clinic_patient','patient_history','patient_operation','clinic_point_setting','briefing_setting_operation','point_account','point_entry','point_operation','point_exchange_request','point_redemption','clinic_appointment','appointment_operation','visit_plan','visit_plan_step','clinic_ai_interpretation']
snapshot={t:json.loads(sql("SELECT coalesce(jsonb_agg(to_jsonb(t)),'[]'::jsonb)::text FROM (SELECT * FROM "+t+" ORDER BY 1,2) t")) for t in tables}
assert snapshot['clinic_patient'] and all(p['name'].startswith('人工虚构') for p in snapshot['clinic_patient'])
assert any(p['name']=='人工虚构甲' for p in snapshot['clinic_patient'])
assert sys.argv[1] in {'before','after'}
(out/('snapshot-'+sys.argv[1]+'.json')).write_text(json.dumps(snapshot,ensure_ascii=False,indent=2))
if sys.argv[1]=='after':assert snapshot==json.loads((out/'snapshot-before.json').read_text())
print('PASS owned synthetic DB, 14 original fact tables plus derived/accounting table: '+sys.argv[1]+(' equals before' if sys.argv[1]=='after' else ' captured'))
