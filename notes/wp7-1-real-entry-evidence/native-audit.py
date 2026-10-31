"""Read only the fixed artificial database; export no raw phones, tokens or codes."""
import json,subprocess
from pathlib import Path
root=Path(__file__).resolve().parents[2]
database='loopbase_entry_20261031_v2'
def query(sql):
 return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d',database,'-qAtc',sql],text=True).strip()
assert query('SELECT current_database()')==database
profiles=json.loads(query("SELECT json_agg(x ORDER BY id) FROM (SELECT id,tenant_id,identity_id,name,created_by,created_role FROM clinic_patient) x"))
counts={table:int(query('SELECT count(*) FROM '+table)) for table in ('clinic_patient','member_patient_link','member_authorization','point_entry','point_exchange_request','clinic_appointment','visit_plan')}
assert counts['clinic_patient']==2 and counts['member_patient_link']==2
assert all(counts[t]==0 for t in ('point_entry','point_exchange_request','clinic_appointment','visit_plan'))
assert int(query('SELECT count(*) FROM clinic_patient WHERE referrer_id IS NOT NULL'))==0
assert profiles[0]=={'id':1,'tenant_id':1,'identity_id':3,'name':'人工客户甲','created_by':1,'created_role':'OWNER'}
assert profiles[1]['tenant_id']==2 and profiles[1]['name']=='人工客户乙' and profiles[1]['created_role']=='MEMBER'
assert query("SELECT string_agg(DISTINCT source,',') FROM member_authorization")=='FAKE'
result={'database':database,'artificialOnly':True,'profiles':profiles,'counts':counts,'referrals':0,
 'proofSources':['FAKE'],'existingProfileUnchanged':True,'newProfileOnlyOnce':True,'automaticRewardsPlansAppointments':False}
(root/'notes/wp7-1-real-entry-evidence/native-db-readback.json').write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n')
print('PASS owned DB: existing customer unchanged, one new customer, two isolated links, FAKE only, no automatic business facts.')
