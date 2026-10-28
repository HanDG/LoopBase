"""Read-only evidence of the single owned artificial clinic, including original-operation identity."""
import json,re,subprocess,sys
from pathlib import Path
assert len(sys.argv)==2 and re.fullmatch(r'[a-z0-9-]+',sys.argv[1])
def sql(q):return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp42_20261028','-qAtc',q],text=True).strip()
assert sql('SELECT current_database()')=='loopbase_wp42_20261028'
query="""SELECT jsonb_build_object(
'patients',(SELECT coalesce(jsonb_agg(to_jsonb(t)),'[]'::jsonb) FROM (SELECT id::text,name,note,contact_date::text,contact_version::text FROM clinic_patient ORDER BY id)t),
'calls',(SELECT coalesce(jsonb_agg(to_jsonb(t)),'[]'::jsonb) FROM (SELECT id::text,actor_id::text,actor_role,kind,patient_id::text,operation_id,state,reason,source_hash,deadline::text,reserved_cost::text,settled_cost::text FROM clinic_ai_interpretation ORDER BY id)t),
'settings',(SELECT coalesce(jsonb_agg(to_jsonb(t)),'[]'::jsonb) FROM (SELECT tenant_id::text,allow_dentist_view_points,allow_dentist_view_briefing FROM clinic_point_setting ORDER BY tenant_id)t),
'historyCount',(SELECT count(*) FROM patient_history),'pointEntries',(SELECT count(*) FROM point_entry),'appointments',(SELECT count(*) FROM clinic_appointment))::text"""
data=json.loads(sql(query));assert all(p['name'].startswith('人工虚构') for p in data['patients'])
(Path(__file__).parent/('checkpoint-'+sys.argv[1]+'.json')).write_text(json.dumps(data,ensure_ascii=False,indent=2))
print('CAPTURE',sys.argv[1],'patients',len(data['patients']),'simulated call rows',len(data['calls']),'real provider calls 0')
