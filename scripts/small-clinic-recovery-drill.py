#!/usr/bin/env python3
"""Reproducible fixture drill: two NEW local PG clusters, actual dump/restore, Docker CLI test adapter.

Takes schema/history exported from the already validated test DB. Never connects to that DB,
starts the application, calls WeChat, or uses Docker/production containers.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import socket
import subprocess
import sys
import tempfile
from datetime import datetime
from zoneinfo import ZoneInfo


SEED = """
INSERT INTO tenant(name,business_type,status) VALUES ('恢复人工诊所','CLINIC','ACTIVE');
INSERT INTO identity(phone,status) VALUES ('13800009300','ACTIVE'),('13900009311','ACTIVE');
INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES (1,1,'OWNER','ACTIVE'),(2,1,'MEMBER','ACTIVE');
INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (2,'MINIAPP','recovery-fixture-only','ACTIVE');
INSERT INTO member_authorization(identity_id,credential_id,application,verified_phone,tenant_id,verified_at,source,status) VALUES (2,1,'MINIAPP','13900009311',1,clock_timestamp(),'FAKE','VALID');
INSERT INTO clinic_patient(tenant_id,name,registered_phone,created_by,created_role,identity_id) VALUES (1,'恢复孩子甲','',1,'OWNER',NULL),(1,'恢复孩子乙','',1,'OWNER',NULL),(1,'恢复母亲本人','13900009311',1,'OWNER',2);
INSERT INTO clinic_contact(tenant_id,name,phone,created_by,source) VALUES (1,'恢复母亲','13900009311',1,'STAFF');
INSERT INTO patient_contact(tenant_id,patient_id,contact_id,relationship,is_primary,created_by) VALUES (1,1,1,'PARENT',true,1),(1,2,1,'PARENT',true,1);
INSERT INTO patient_access_grant(tenant_id,patient_id,viewer_identity_id,grant_type,scope,status,version,verified_phone,verified_authorization_id,contact_id,contact_version,link_version,source,confirmed_by,reason) VALUES
 (1,1,2,'PROXY','VISITS_ONLY','ACTIVE',1,'13900009311',1,1,1,1,'OWNER_CONFIRMED',1,'恢复夹具'),
 (1,2,2,'PROXY','VISITS_ONLY','REVOKED',2,'13900009311',1,1,1,1,'OWNER_CONFIRMED',1,'恢复夹具已撤销'),
 (1,3,2,'SELF','SELF_FULL','ACTIVE',1,'13900009311',1,NULL,NULL,NULL,'SELF_ENTRY',2,'恢复夹具本人');
INSERT INTO member_patient_link(authorization_id,identity_id,tenant_id,patient_id) VALUES (1,2,1,3);
INSERT INTO session(token_hash,identity_id,kind,tenant_id,role_type,channel,openid,authorization_id,authorization_version,expires_at) VALUES (repeat('f',64),2,'TENANT',1,'MEMBER','MINIAPP','recovery-fixture-only',1,1,clock_timestamp()+interval '1 hour');
INSERT INTO member_subject_session(session_id,tenant_id,identity_id,patient_id,grant_id,grant_version) VALUES (1,1,2,1,1,1);
INSERT INTO patient_history(tenant_id,patient_id,actor_id,actor_role,action,form,after_data) VALUES (1,1,1,'OWNER','REGISTER','{"name":"恢复孩子甲"}','{"id":"1"}'),(1,2,1,'OWNER','REGISTER','{"name":"恢复孩子乙"}','{"id":"2"}');
INSERT INTO patient_operation(tenant_id,actor_id,operation_id,payload,result) VALUES (1,1,'recovery-original-operation','{"action":"REGISTER"}','{"id":"1"}');
INSERT INTO point_account(tenant_id,patient_id,balance) VALUES (1,1,10),(1,2,20),(1,3,30);
INSERT INTO point_operation(tenant_id,actor_id,actor_role,operation_id,kind,payload,source_snapshot) VALUES (1,1,'OWNER','recovery-point-1','ADD','{}','{}'),(1,1,'OWNER','recovery-point-2','ADD','{}','{}'),(1,1,'OWNER','recovery-point-3','ADD','{}','{}');
INSERT INTO point_entry(tenant_id,patient_id,account_id,operation_id,kind,delta,balance_before,balance_after) VALUES (1,1,1,1,'ADD',10,0,10),(1,2,2,2,'ADD',20,0,20),(1,3,3,3,'ADD',30,0,30);
INSERT INTO business_notice(tenant_id,operation_id,patient_id,recipient_identity_id,audience,notice_type,content,target_type,target_id,state,needs_contact,block_reason) VALUES
 (1,1,1,NULL,'MEMBER','ADD','{"title":"恢复夹具"}','ENTRY',1,'BLOCKED',true,'NO_ELIGIBLE_RECIPIENT'),
 (1,2,2,NULL,'MEMBER','ADD','{"title":"恢复夹具"}','ENTRY',2,'BLOCKED',true,'NO_ELIGIBLE_RECIPIENT'),
 (1,3,3,2,'MEMBER','ADD','{"title":"恢复夹具未知结果"}','ENTRY',3,'UNKNOWN',true,NULL);
INSERT INTO notice_attempt(notice_id,tenant_id,sequence,recipient_identity_id,channel,account_key,state,result_code) VALUES (3,1,1,2,'FAKE','LOCAL_SIMULATION','UNKNOWN','RESULT_UNKNOWN');
UPDATE business_notice SET current_attempt_id=1 WHERE id=3;
INSERT INTO clinic_followup_task(tenant_id,patient_id,title,due_date,source,created_by) VALUES (1,1,'恢复回访甲','2026-12-20','MANUAL',1),(1,2,'恢复回访乙','2026-12-21','MANUAL',1);
INSERT INTO clinic_followup_action(tenant_id,patient_id,task_id,actor_id,actor_role,operation_id,result_type,payload,result) VALUES (1,1,1,1,'OWNER','recovery-followup-1','CREATE','{}','{"id":"1"}'),(1,2,2,1,'OWNER','recovery-followup-2','CREATE','{}','{"id":"2"}');
INSERT INTO visit_plan(tenant_id,patient_id,identity_id,title) VALUES (1,1,NULL,'恢复计划');
INSERT INTO visit_plan_step(plan_id,tenant_id,patient_id,position,title,gap_days,duration_minutes) VALUES (1,1,1,0,'恢复步骤',0,30);
INSERT INTO clinic_appointment(tenant_id,patient_id,identity_id,starts_at,duration_minutes,plan_id,step_id) VALUES (1,1,NULL,'2026-12-22 10:00:00+08',30,1,1);
INSERT INTO appointment_operation(tenant_id,actor_id,actor_role,operation_id,action,appointment_id,patient_id,payload,result) VALUES (1,1,'OWNER','recovery-booking','BOOK',1,1,'{}','{"id":"1"}');
INSERT INTO appointment_reminder(appointment_id,tenant_id,patient_id,recipient_identity_id,appointment_version,starts_at,due_at) VALUES (1,1,1,NULL,1,'2026-12-22 10:00:00+08','2026-12-21 10:00:00+08');
"""


def free_port():
    with socket.socket() as handle:
        handle.bind(('127.0.0.1', 0))
        return handle.getsockname()[1]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--pg-bin', required=True)
    parser.add_argument('--schema', required=True)
    parser.add_argument('--history', required=True)
    parser.add_argument('--output', required=True)
    args = parser.parse_args()
    pg_bin = Path(args.pg_bin).resolve()
    schema, history, output = Path(args.schema).resolve(), Path(args.history).resolve(), Path(args.output).resolve()
    if output.exists():
        raise ValueError('Use a new report path')
    root = Path(tempfile.mkdtemp(prefix='loopbase-wp71-recovery-'))
    env = os.environ.copy()
    env.update(PGHOST='127.0.0.1', PGUSER='loopbase', PGOPTIONS='-c TimeZone=UTC')
    started = []

    def run(command, **kwargs):
        return subprocess.run([str(x) for x in command], check=True, env=env, **kwargs)

    def query(port, database, sql):
        return subprocess.check_output([str(pg_bin/'psql'), '-h','127.0.0.1','-p',str(port),'-U','loopbase','-d',database,'-v','ON_ERROR_STOP=1','-qAtc',sql], env=env, text=True).strip()

    def snapshot(port, database):
        result = {}
        tables = query(port,database,"SELECT table_name FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE' ORDER BY table_name").splitlines()
        for table in tables:
            if not re.fullmatch('[a-z_][a-z0-9_]*',table):
                raise ValueError('Unexpected table name')
            rows = query(port,database,f'SELECT to_jsonb(t)::text FROM "{table}" t ORDER BY to_jsonb(t)::text')
            result[table] = {'rows':int(query(port,database,f'SELECT count(*) FROM "{table}"')),'sha256':hashlib.sha256(rows.encode()).hexdigest()}
        sequences = query(port,database,"SELECT sequencename||':'||coalesce(last_value::text,'NULL') FROM pg_sequences WHERE schemaname='public' ORDER BY sequencename")
        return result, hashlib.sha256(sequences.encode()).hexdigest()

    try:
        ports = []
        for name in ['source','target']:
            port = free_port()
            while port in ports:
                port = free_port()
            ports.append(port)
            data = root/name
            run([pg_bin/'initdb','-D',data,'-U','loopbase','-A','trust','--no-locale','--encoding=UTF8'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
            with (data/'postgresql.conf').open('a') as config:
                config.write(f"\nlisten_addresses='127.0.0.1'\nunix_socket_directories=''\nport={port}\n")
            run([pg_bin/'pg_ctl','-D',data,'-l',root/(name+'.log'),'-w','start'],stdout=subprocess.DEVNULL)
            started.append(data)
        source_port, target_port = ports
        source_system = query(source_port,'postgres','SELECT system_identifier FROM pg_control_system()')
        target_system = query(target_port,'postgres','SELECT system_identifier FROM pg_control_system()')
        assert source_system != target_system, 'The target must be a different actual PG cluster'
        source_db, target_db = 'loopbase_source_fixture', 'loopbase_restore_fixture'
        run([pg_bin/'createdb','-h','127.0.0.1','-p',source_port,'-U','loopbase',source_db])
        for file in [schema,history]:
            run([pg_bin/'psql','-h','127.0.0.1','-p',source_port,'-U','loopbase','-d',source_db,'-v','ON_ERROR_STOP=1','-q','-f',file],stdout=subprocess.DEVNULL)
        query(source_port,source_db,SEED)
        before, sequences = snapshot(source_port,source_db)

        # Only the transport is a fixture. pg_dump/createdb/pg_restore/psql below are real binaries.
        adapter = root/'bin'
        adapter.mkdir()
        docker = adapter/'docker'
        docker.write_text('''#!/usr/bin/env python3
import json,os,sys
a=sys.argv[1:];source='a'*64;target='b'*64
if a[0]=='inspect':
 name=a[-1];identifier=source if name=='source-fixture' else target if name=='target-fixture' else None
 if identifier is None:sys.exit(2)
 print(json.dumps({'id':identifier,'project':'loopbase'}));sys.exit()
if a[0]!='exec':sys.exit(2)
a=a[1:]
if a[0]=='-i':a=a[1:]
container=a.pop(0)
if container not in (source,target):sys.exit(2)
os.environ['PGPORT']=os.environ['DRILL_SOURCE_PORT'] if container==source else os.environ['DRILL_TARGET_PORT']
program=os.path.join(os.environ['DRILL_PG_BIN'],a[0]);os.execv(program,[program,*a[1:]])
''')
        docker.chmod(0o700)
        env.update(PATH=str(adapter)+os.pathsep+env.get('PATH',''),DRILL_SOURCE_PORT=str(source_port),DRILL_TARGET_PORT=str(target_port),DRILL_PG_BIN=str(pg_bin))
        script = Path(__file__).with_name('loopbase-backup.py')
        backup = run([sys.executable,script,'backup','--container','source-fixture','--database',source_db,'--directory',root/'backups'],capture_output=True,text=True)
        manifest = json.loads(backup.stdout)
        restore = [sys.executable,script,'restore','--container','target-fixture','--database',target_db,'--backup',manifest['backup']]
        refused = subprocess.run([str(x) for x in restore],env=env,capture_output=True)
        assert refused.returncode != 0
        assert not query(target_port,'postgres',f"SELECT datname FROM pg_database WHERE datname='{target_db}'")
        restore += ['--expected-source-container-id','a'*64,'--expected-target-container-id','b'*64]
        run(restore,capture_output=True,text=True)
        after, restored_sequences = snapshot(target_port,target_db)
        assert before == after, 'Every table must preserve its rows and values'
        assert sequences == restored_sequences, 'Sequence state must be preserved'
        assert snapshot(source_port,source_db) == (before,sequences), 'The source must remain unchanged'
        repeated = subprocess.run([str(x) for x in restore],env=env,capture_output=True)
        assert repeated.returncode != 0, 'An existing restore target must never be overwritten'
        assert snapshot(target_port,target_db) == (after,restored_sequences)
        assert query(target_port,target_db,"SELECT state FROM business_notice WHERE id=3") == 'UNKNOWN'
        assert query(target_port,target_db,"SELECT sum(balance)::text FROM point_account") == '60'
        assert query(target_port,target_db,"SELECT count(*) FROM clinic_patient WHERE identity_id IS NULL") == '2'
        next_id = query(target_port,target_db,"INSERT INTO clinic_patient(tenant_id,name,registered_phone,created_by,created_role) VALUES (1,'恢复后新档案','',1,'OWNER') RETURNING id")
        assert next_id.splitlines()[0] == '4'
        report = {'generatedAt':datetime.now(ZoneInfo('Asia/Shanghai')).isoformat(),'fixtureOnly':True,
            'transport':'Docker CLI test adapter; actual PostgreSQL binaries and two new local clusters',
            'differentPostgresClusters':True,'productionServerTested':False,'applicationStarted':False,'externalCalls':0,
            'schemaVersion':query(source_port,source_db,'SELECT max(version::integer) FROM flyway_schema_history WHERE success'),
            'businessTables':len(before)-1,'allTableRowsAndValuesEqual':True,'sequencesEqual':True,'sourceUnchanged':True,
            'missingTargetIdentityRefused':True,'existingTargetRefused':True,'unknownDeliveryPreserved':True,
            'pointBalance':'60','patientsWithoutIdentity':'2','newPatientSequence':'4','dumpSha256':manifest['sha256'],'tables':before}
        output.parent.mkdir(parents=True,exist_ok=True)
        with output.open('x') as file:
            json.dump(report,file,ensure_ascii=False,indent=2)
            file.write('\n')
        print(json.dumps({key:report[key] for key in ['businessTables','allTableRowsAndValuesEqual','sequencesEqual','sourceUnchanged','externalCalls']},ensure_ascii=False))
    finally:
        stopped = True
        for data in reversed(started):
            stop = subprocess.run([str(pg_bin/'pg_ctl'),'-D',str(data),'-m','fast','-w','stop'],env=env,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
            stopped = stopped and stop.returncode == 0
        if stopped:
            shutil.rmtree(root)
        else:
            print('Fixture clusters retained for inspection: '+str(root),file=sys.stderr)


if __name__ == '__main__':
    main()
