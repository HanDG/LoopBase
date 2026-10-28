import hashlib,json,re,subprocess,sys
from pathlib import Path
assert len(sys.argv)==2 and re.fullmatch('[a-z0-9-]+',sys.argv[1])
def sql(q):return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp71_20261029','-qAtc',q],text=True).strip()
assert sql('SELECT current_database()')=='loopbase_wp71_20261029'
assert sql("SELECT count(*) FROM clinic_patient WHERE name NOT LIKE '人工虚构%'")=='0'
tables=['clinic_patient','patient_history','patient_operation','point_account','point_entry','point_operation','point_exchange_request','point_redemption','clinic_appointment','appointment_operation','visit_plan','visit_plan_step']
facts={t:json.loads(sql("SELECT coalesce(jsonb_agg(to_jsonb(r)),'[]'::jsonb) FROM (SELECT * FROM "+t+" ORDER BY 1,2) r")) for t in tables}
digest=hashlib.sha256(json.dumps(facts,sort_keys=True,ensure_ascii=False).encode()).hexdigest()
notices=json.loads(sql("SELECT coalesce(jsonb_agg(to_jsonb(r)),'[]'::jsonb) FROM (SELECT id::text,notice_type,state,version::text,current_attempt_id::text,needs_contact FROM business_notice ORDER BY id)r"))
attempts=json.loads(sql("SELECT coalesce(jsonb_agg(to_jsonb(r)),'[]'::jsonb) FROM (SELECT id::text,notice_id::text,state,result_code,started_at::text,finished_at::text FROM notice_attempt ORDER BY id)r"))
owned=Path('/tmp/loopbase-wp71-native-20261029');witness=owned/'provider-witness.jsonl'
data={'factsDigest':digest,'facts':facts,'notices':notices,'attempts':attempts,'providerCalls':[json.loads(l) for l in witness.read_text().splitlines()] if witness.exists() else []}
(Path(__file__).parent/('checkpoint-'+sys.argv[1]+'.json')).write_text(json.dumps(data,ensure_ascii=False,indent=2))
print('CAPTURE',sys.argv[1],'fact digest',digest[:12],'notices',len(notices),'provider simulation calls',len(data['providerCalls']))
