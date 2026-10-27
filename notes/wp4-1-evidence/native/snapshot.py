"""Capture only the isolated WP4.1 business facts; never modify them."""
import json,subprocess,sys
from pathlib import Path
def sql(query):
 return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp41_20261027','-qAtc',query],text=True).strip()
assert sql('SELECT current_database()')=='loopbase_wp41_20261027'
tables=['clinic_patient','patient_history','patient_operation','clinic_point_setting','briefing_setting_operation','point_account','point_entry','point_operation','point_exchange_request','point_redemption','clinic_appointment','appointment_operation','visit_plan','visit_plan_step']
snapshot={t:json.loads(sql('SELECT coalesce(jsonb_agg(to_jsonb(t)),\'[]\'::jsonb)::text FROM (SELECT * FROM '+t+' ORDER BY 1,2) t')) for t in tables}
assert snapshot['clinic_patient'][0]['contact_version']==7
assert sum(r['balance'] for r in snapshot['point_account'])==27
assert len(snapshot['point_exchange_request'])==1
assert snapshot['point_exchange_request'][0]['requested_points']-snapshot['point_exchange_request'][0]['redeemed_points']==3
assert sum(r['actual_points'] for r in snapshot['point_redemption'])==3
assert snapshot['clinic_appointment'][0]['status']=='BOOKED'
assert snapshot['clinic_appointment'][0]['version']==2
out=Path(__file__).parent
assert sys.argv[1] in {'before','after'}
(out/('snapshot-'+sys.argv[1]+'.json')).write_text(json.dumps(snapshot,ensure_ascii=False,indent=2))
if sys.argv[1]=='after':assert snapshot==json.loads((out/'snapshot-before.json').read_text())
print('PASS owned native DB: contact7 / balance27 / request remainder3 / actual redeemed3 / rescheduled BOOKED; '+sys.argv[1]+(' equals before across14 fact tables' if sys.argv[1]=='after' else ' captured'))
