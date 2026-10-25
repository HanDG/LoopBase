"""Use an actual explicit retry of an existing failed notice to prove durable restart, without new Point facts."""
import hashlib,json,subprocess,time,urllib.request,uuid,sys
from pathlib import Path
directory=Path(__file__).parent
def sql(query):
    return subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp53_20261025','-Atc',query],text=True).strip()
assert sql('SELECT current_database()')=='loopbase_wp53_20261025'
def call(path,body=None,token=None):
    headers={'Content-Type':'application/json'}
    if token:headers['Authorization']='Bearer '+token
    data=None if body is None else json.dumps(body).encode()
    with urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:18953'+path,data=data,headers=headers)) as response:return json.load(response)
def facts():
    return {t:hashlib.sha256(sql(f'SELECT to_jsonb(t)::text FROM {t} t ORDER BY to_jsonb(t)::text').encode()).hexdigest() for t in ['point_account','point_entry','point_operation','point_exchange_request','point_redemption']}
platform=call('/api/auth/miniapp/session',{'code':'dev:openid:sim-owner53'})['token']
owner=call('/api/session/select-tenant',{'tenantId':'1'},platform)['token']
if sys.argv[1]=='before':
    rows=json.loads('['+sql("SELECT string_agg(to_jsonb(t)::text,',') FROM business_notice t WHERE state='FAILED'")+']')
    assert len(rows)==1
    n=call('/api/clinic/notices/'+str(rows[0]['id']),token=owner)
    call('/api/clinic/notices/'+n['id']+'/retry',{'operationId':'wp53-restart-'+str(uuid.uuid4()),'expectedVersion':n['version'],'note':'本地显式重试；验证待发持久化'},owner)
    assert sql('SELECT state FROM business_notice WHERE id='+n['id'])=='PENDING','dispatcher must be paused for this fixture'
    value={'id':n['id'],'attemptCount':sql('SELECT count(*) FROM notice_attempt'),'noticeCount':sql('SELECT count(*) FROM business_notice'),'actionCount':sql('SELECT count(*) FROM notice_action'),'content':n['content'],'facts':facts()}
    (directory/'pending-before.json').write_text(json.dumps(value,ensure_ascii=False,indent=2));print('PASS committed real retry PENDING, dispatcher paused, no new business facts or notice created.')
else:
    before=json.loads((directory/'pending-before.json').read_text());n=None
    for _ in range(20):
        n=call('/api/clinic/notices/'+before['id'],token=owner)
        if n['state']=='ACCEPTED':break
        time.sleep(1)
    assert n['state']=='ACCEPTED' and n['content']==before['content']
    assert facts()==before['facts']
    assert sql('SELECT count(*) FROM business_notice')==before['noticeCount']
    assert sql('SELECT count(*) FROM notice_action')==before['actionCount']
    expected=str(int(before['attemptCount'])+1)
    assert sql('SELECT count(*) FROM notice_attempt')==expected
    assert any(a['state']=='FAILED' for a in n['attempts'])
    time.sleep(6)
    assert sql('SELECT count(*) FROM notice_attempt')==expected
    (directory/'pending-after.json').write_text(json.dumps({'id':n['id'],'state':n['state'],'attemptCount':expected,'businessUnchanged':True,'noticeCount':before['noticeCount'],'actionCount':before['actionCount']},indent=2))
    print('PASS committed PENDING survives process restart and is consumed exactly once; original FAILED attempt retained; account/ledger/request/redemption unchanged.')
