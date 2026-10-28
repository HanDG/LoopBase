"""Read-only assertions over fixed artificial real-provider evidence; makes no HTTP calls."""
import json
from decimal import Decimal
from pathlib import Path
p=Path(__file__).parent
load=lambda name:json.loads((p/name).read_text())
rows=load('accounting.json'); cases={x['id']:x for x in load('results.json')}
date=load('results-date-capture1.json')[0]
assert len(rows)==6 and len({r['operation_id'] for r in rows})==6
assert (p/'accounting.json').read_bytes()==(p/'before-replay-accounting.json').read_bytes()
assert all(r['requested_model']==r['returned_model']=='deepseek-flash' and r['currency']=='CNY' for r in rows)
assert sum(r['state']=='READY' for r in rows)==5
assert cases['date']['result']['reason']=='INVALID_OUTPUT'
assert cases['empty']['result']['reason']=='EMPTY' and 'operationId' not in cases['empty']['result']
assert all(c['artificialOnly'] for c in [*cases.values(),date])
assert all(not c['result']['simulated'] for c in [*cases.values(),date])
for key,words in [('price',['还没决定','回去考虑']),('missed',['未接通','尚未联系上'])]:
 text=cases[key]['result']['result']['summary']
 assert all(word in text for word in words)
assert date['result']['state']=='READY' and '2026-11-02' in date['result']['result']['summary']
partial=json.dumps(cases['partial']['result']['result'],ensure_ascii=False)
assert all(word in partial for word in ['60','20','40','未查询消费数据'])
unknown=json.dumps(cases['unknown']['result']['result'],ensure_ascii=False)
assert all(word in unknown for word in ['2','历史未全部补录','日期未知','没有记录不等于从未发生'])
cost=sum(Decimal(str(r['settled_cost'])) for r in rows)
assert cost==Decimal('0.006282') and cost<3 and len(rows)<=10
print('PASS six artificial cases; 6 real calls, 5 READY / 1 refused, empty zero-call; replay unchanged. Conservative peak-rate settlement CNY',cost,'(not provider invoice).')
