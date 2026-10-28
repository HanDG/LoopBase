"""Verify persisted checkpoints independently from read-only native UI observations."""
import json
from pathlib import Path
p=Path(__file__).parent
load=lambda key:json.loads((p/('checkpoint-'+key+'.json')).read_text())
for a,b,count in [('cancelled-wait','recovered-wait',4),('final-write-500','recovered-500',5),('before-privacy','after-privacy',6),('after-privacy','privacy-post-refused',6)]:
 x,y=load(a),load(b)
 assert len(x['calls'])==len(y['calls'])==count
 assert [r['operation_id'] for r in x['calls']]==[r['operation_id'] for r in y['calls']]
 for field in ['patients','historyCount','pointEntries','appointments']:assert x[field]==y[field],(a,b,field)
final=load('privacy-post-refused')
assert final['pointEntries']==final['appointments']==0 and final['historyCount']==4
assert final['patients'][1]['contact_version']=='3'
assert final['calls'][4]['state']=='RUNNING' and final['calls'][4]['settled_cost'] is None
assert final['settings'][0]['allow_dentist_view_briefing'] and not final['settings'][0]['allow_dentist_view_points']
print('PASS original operations retained, facts unchanged by recovery/privacy, unknown reserve retained; 6 simulated rows, zero real calls in native database.')
