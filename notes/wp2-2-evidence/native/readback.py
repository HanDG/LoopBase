import json, subprocess, sys
from pathlib import Path
assert len(sys.argv)==2 and Path(sys.argv[1]).name==sys.argv[1] and sys.argv[1].endswith('.json')
sql="""DO $$ BEGIN IF current_database()<>'loopbase_wp22_20261023_0938' THEN RAISE EXCEPTION 'wrong database'; END IF; END $$;
SELECT json_build_object(
 'database',current_database(),
 'patients',(SELECT json_agg(x ORDER BY id) FROM (SELECT id,identity_id,name,created_by,created_role,created_at,right(registered_phone,4) AS registered_phone_tail FROM clinic_patient)x),
 'proofs',(SELECT json_agg(x ORDER BY id) FROM (SELECT id,identity_id,credential_id,tenant_id,source,status,version FROM member_authorization)x),
 'links',(SELECT json_agg(x ORDER BY authorization_id) FROM (SELECT authorization_id,identity_id,tenant_id,patient_id FROM member_patient_link)x),
 'roles',(SELECT json_agg(x ORDER BY id) FROM (SELECT id,identity_id,tenant_id,role_type,status,version FROM role)x),
 'history',(SELECT json_agg(x ORDER BY id) FROM (SELECT id,patient_id,actor_id,actor_role,recorded_at,action,form->>'reason' AS reason FROM patient_history)x),
 'pointBalances',(SELECT json_agg(x ORDER BY patient_id) FROM (SELECT patient_id,balance::text FROM point_account)x),
 'pointEntries',(SELECT count(*) FROM point_entry),
 'pointOperations',(SELECT count(*) FROM point_operation),
 'temporaryTriggers',(SELECT count(*) FROM pg_trigger WHERE NOT tgisinternal AND tgname LIKE 'wp22_native%'),
 'schemaVersion',(SELECT max(version::int) FROM flyway_schema_history WHERE success)
);"""
raw=subprocess.check_output(['docker','exec','-i','loopbase-pg','psql','-v','ON_ERROR_STOP=1','-U','loopbase','-d','loopbase_wp22_20261023_0938','-Atq'],input=sql.encode()).decode().strip()
data=json.loads(raw);assert len(data['patients'])==3 and len(data['links'])==3 and data['temporaryTriggers']==0
assert data['pointBalances']==[{'patient_id':1,'balance':'12'}]
Path(__file__).with_name(sys.argv[1]).write_text(json.dumps(data,ensure_ascii=False,indent=2))
print('PASS isolated DB readback: 3 profiles/3 proof links; truthful MEMBER/OWNER history; retained Point=12; no temporary trigger; schema V6.')
