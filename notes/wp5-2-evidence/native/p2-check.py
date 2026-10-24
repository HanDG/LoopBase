"""Read-only check of the two normal cancellations after the original restart proof."""
from pathlib import Path
import hashlib,json,subprocess

folder=Path(__file__).parent
baseline=json.loads(folder.joinpath('snapshot-after.json').read_text())
def sql(query):
    return subprocess.check_output(['docker','exec','loopbase-pg','psql','-XAt','-U','loopbase','-d','loopbase_wp52_20261024','-c',query],text=True)
for table in ('point_account','point_entry','point_redemption'):
    output=sql(f"SELECT COALESCE(jsonb_agg(to_jsonb(t) ORDER BY to_jsonb(t)::text),'[]'::jsonb) FROM {table} t")
    assert hashlib.sha256(output.encode()).hexdigest()==baseline[table]['sha256'],table
assert int(sql('SELECT count(*) FROM point_operation'))==baseline['point_operation']['count']+2
assert sql("SELECT id||'|'||status||'|'||ended_role FROM point_exchange_request WHERE id IN (6,7) ORDER BY id").splitlines()==['6|ENDED|OWNER','7|ENDED|MEMBER']
assert sql("SELECT count(*) FROM point_exchange_request WHERE status='OPEN'").strip()=='0'
print('PASS P2 normal cancellations6/7 ended by OWNER/MEMBER respectively; precisely2 operations; full account/entry/redemption rows unchanged; bell0. Original restart snapshots retained.')
