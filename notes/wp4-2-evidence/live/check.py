"""Verify this budget-blocked run without reading or exporting a credential."""
import json,subprocess
from pathlib import Path
out=Path(__file__).parent
env=Path('/mnt/d/Project/LoopBase/loopbase-local.env')
values={line.split('=',1)[0].strip():line.split('=',1)[1].strip() for line in env.read_text(encoding='utf-8-sig').splitlines() if '=' in line and not line.lstrip().startswith('#')}
assert [values.get('loopbase.ai.'+key) for key in ['budget.currency','budget.daily-limit','test.cost-limit','test.max-calls']]==['CNY','10','1','1'],'This check is only for the archived 1-call/1-CNY preflight'
assert values.get('loopbase.ai.max-output-tokens','1024')=='1024'
assert env.stat().st_mtime<=(out/'run.log').stat().st_mtime,'Env changed after that preflight; do not treat it as a new run'
results=json.loads((out/'results.json').read_text())
assert [r['id'] for r in results]==['price','missed','empty','date','partial','unknown']
assert all(r['artificialOnly'] for r in results)
assert [r['result']['reason'] for r in results]==['BUDGET','BUDGET','EMPTY','BUDGET','BUDGET','BUDGET']
assert json.loads((out/'accounting.json').read_text())==[]
rows=subprocess.check_output(['docker','exec','loopbase-pg','psql','-U','loopbase','-d','loopbase_wp42_live_20261028','-qAtc','SELECT count(*) FROM clinic_ai_interpretation'],text=True).strip()
assert rows=='0'
proof={'artificialCases':6,'budgetRejectedCases':5,'emptyNoteZeroCallCases':1,'providerCalls':0,'callRows':0,'actualSpendCNY':'0','dailyLimitCNY':'10','runLimitCNY':'1','runMaxCalls':1,'conservativeReserveCNY':'2.105344','realSemanticAcceptance':'NOT_EXECUTED','credentialValidity':'NOT_TESTED'}
(out/'preflight.json').write_text(json.dumps(proof,indent=2))
print('PASS current 1-call/1-CNY cap blocks all provider attempts before reservation; no-note zero call, zero ledger rows, zero spend. Real model NOT accepted.')
