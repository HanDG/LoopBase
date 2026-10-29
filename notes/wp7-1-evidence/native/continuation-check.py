"""Read-only assertions over actual native workflow checkpoints, not business fixture writes."""
import json
from pathlib import Path
base=Path(__file__).parent
data=json.loads((base/'checkpoint-after-contact.json').read_text())
facts=data['facts'];account=facts['point_account'][0];old,new=facts['point_exchange_request']
assert account['balance']==90
assert (old['status'],old['requested_points'],old['redeemed_points'])==('ENDED',60,10)
assert (new['status'],new['requested_points'],new['redeemed_points'])==('OPEN',30,0)
redemption=facts['point_redemption'][0]
assert (redemption['request_id'],redemption['original_points'],redemption['actual_points'])==(old['id'],20,10)
patient=facts['clinic_patient'][0]
assert patient['contact_date']=='2026-11-02' and patient['note']=='先了解价格，尚未决定。'
history=facts['patient_history'];assert [h['action'] for h in history]==['REGISTER','CONTACT_PROCESS','CONTACT']
assert history[1]['before_data']['contactDate']=='2026-10-29' and history[1]['after_data']['contactDate'] is None
assert history[2]['form']['expectedContactVersion']=='2'
assert len(data['providerCalls'])==6 and data['notices'][3]['state']=='UNKNOWN'
print('PASS actual native A: balance90, oldENDED10, independent newOPEN30; C: ended original contact, new date, original note and history retained; prior UNKNOWN not resent.')
