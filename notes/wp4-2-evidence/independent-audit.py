"""Independent frozen-evidence audit. No real-provider request or database mutation."""
import collections
import json
import re
import subprocess
import xml.etree.ElementTree as ET
from decimal import Decimal
from pathlib import Path

root = Path('/mnt/d/Project/LoopBase')
out = root / 'notes/wp4-2-evidence'
load = lambda name: json.loads((out / name).read_text())

full = load('full-resume-reports.json')
totals = {key: sum(row[key] for row in full['reports']) for key in ['tests', 'failures', 'errors', 'skipped']}
assert totals == full['totals'] == dict(tests=901, failures=0, errors=0, skipped=0)
assert len(full['reports']) == 37
its = {row['class'] for row in full['reports'] if row['class'].endswith('IT')}
assert len(its) == 27
full_log = re.sub(r'\x1b\[[0-9;]*m', '', (out / 'full-backend-resume.log').read_text())
assert 'BUILD SUCCESS' in full_log and 'Tests run: 901, Failures: 0, Errors: 0, Skipped: 0' in full_log
assert '预期 27 个集成测试类全部实际执行' in full_log

classes = ['com.loopbase.architecture.ArchitectureWallTest', 'com.loopbase.assistant.CompatibleOrganizerTest',
           'com.loopbase.channel.clinic.AiGenerationIT', 'com.loopbase.channel.clinic.AiSummaryIT',
           'com.loopbase.kernel.briefing.SummaryOutputTest']
current = []
for name in classes:
    report = ET.parse(root / 'backend/target/surefire-reports' / ('TEST-' + name + '.xml')).getroot()
    row = {'class': name, **{key: int(report.attrib[key]) for key in totals}}
    assert row['tests'] > 0 and not any(row[key] for key in ['failures', 'errors', 'skipped'])
    current.append(row)
assert sum(row['tests'] for row in current) == 56
(out / 'independent-backend-reports.json').write_text(json.dumps(current, indent=2))

negative = subprocess.run(['env', 'WP42_UNSAFE_OWNERSHIP=1', 'node', 'notes/wp4-2-evidence/component-check.cjs'],
                          cwd=root, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
(out / 'independent-component-negative.log').write_text(negative.stdout + '\nExpected nonzero exit: ' + str(negative.returncode) + '\n')
assert negative.returncode != 0 and 'context/hide/200' in negative.stdout

rows = load('live/accounting.json')
assert len(rows) == 6 and len({row['operation_id'] for row in rows}) == 6
assert collections.Counter(row['state'] for row in rows) == {'READY': 5, 'UNAVAILABLE': 1}
assert (out / 'live/accounting.json').read_bytes() == (out / 'live/before-replay-accounting.json').read_bytes()
cost = Decimal('0')
for row in rows:
    usage, pricing = json.loads(row['usage']), json.loads(row['pricing'])
    charge = (Decimal(usage['inputTokens']) * Decimal(pricing['inputPerMillion']) +
              Decimal(usage['outputTokens']) * Decimal(pricing['outputPerMillion'])) / 1000000
    reserve = (Decimal(pricing['maxInput']) * Decimal(pricing['inputPerMillion']) +
               Decimal(pricing['maxOutput']) * Decimal(pricing['outputPerMillion'])) / 1000000
    assert charge == Decimal(str(row['settled_cost']))
    assert reserve == Decimal(str(row['reserved_cost'])) == Decimal('2.105344')
    assert charge <= reserve and cost + reserve <= 3
    assert row['requested_model'] == row['returned_model'] == 'deepseek-flash'
    assert row['currency'] == 'CNY' and row['budget_day'] == '2026-10-28'
    cost += charge
assert cost == Decimal('0.006282')

audit = [json.loads(line) for line in (out / 'native/session.jsonl').read_text(encoding='utf-8-sig').splitlines()]
tools = collections.Counter(row['tool'] for row in audit)
assert tools['automation_element_action'] > 0 and tools['simulator_screenshot'] > 0
for row in audit:
    if row['tool'] == 'automation_evaluate':
        source = ' '.join(row.get('options', []))
        assert not any(value in source for value in ['.setData(', 'callMethod(', 'setStorageSync(', 'removeStorageSync('])

# Reuse the existing read-only runtime checks while redirecting its sole evidence write.
verification = out / 'native/verify.py'
code = verification.read_text()
old = "(out/'runtime-proof.json').write_text"
assert code.count(old) == 1
code = code.replace(old, "(root/'notes/wp4-2-evidence/independent-runtime-proof.json').write_text")
exec(compile(code, str(verification), 'exec'), {})

summary = {'frozenFullSuite': {'reports': 37, 'concreteITClasses': 27, **totals},
           'independentSubset': {'reports': 5, 'tests': 56, 'failures': 0, 'errors': 0, 'skipped': 0},
           'negativeControlExit': negative.returncode, 'negativeControlFailure': 'context/hide/200',
           'recordedRealProviderCalls': 6, 'newRealProviderCalls': 0,
           'ledgerSettlementCNY': str(cost), 'providerInvoiceVerified': False,
           'nativeAuditEntries': len(audit), 'nativeTools': dict(tools)}
(out / 'independent-audit.json').write_text(json.dumps(summary, indent=2))
print(json.dumps(summary, ensure_ascii=False))
