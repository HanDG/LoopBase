"""Run bounded independent checks and retain exact exit codes; no cloud or credential reads."""
import json
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'notes/wp7-1-evidence'
results = []
checks = [
    ('route-race', ['python3', str(OUT / 'independent-route-race-check.py')], 1),
    ('release-origin', ['node', str(OUT / 'independent-release-origin-check.cjs')], 1),
    ('existing-release', ['node', 'notes/wp7-1-evidence/release-check.cjs'], 0),
    ('existing-prefix', ['node', 'notes/wp7-1-evidence/pc-prefix-check.cjs'], 0),
    ('existing-route', ['python3', 'notes/wp7-1-evidence/route-check.py'], 0),
]
for name, command, expected in checks:
    with (OUT / ('independent-' + name + '.log')).open('w') as log:
        result = subprocess.run(command, cwd=str(ROOT), stdout=log, stderr=subprocess.STDOUT)
    results.append({'check': name, 'command': command, 'exitCode': result.returncode, 'expectedAtReviewedBaseline': expected})
    assert result.returncode == expected, results[-1]
report = ET.parse(str(ROOT / 'backend/target/surefire-reports/TEST-com.loopbase.channel.member.NotificationIT.xml')).getroot()
classpath = next(p.attrib['value'] for p in report.find('properties') if p.attrib['name'] == 'java.class.path')
classes = Path('/tmp/loopbase-wp71-independent-threshold-classes')
classes.mkdir(mode=0o700, exist_ok=True)
commands = [
    ['javac', '-cp', classpath, '-d', str(classes), str(OUT / 'independent-sending-threshold.java')],
    ['java', '-ea', '-cp', str(classes) + ':' + classpath, 'com.loopbase.channel.member.IndependentSendingThreshold'],
]
with (OUT / 'independent-sending-threshold.log').open('w') as log:
    for command in commands:
        result = subprocess.run(command, cwd=str(ROOT / 'backend'), stdout=log, stderr=subprocess.STDOUT)
        results.append({'check': 'C02-threshold-' + command[0], 'exitCode': result.returncode, 'expectedAtReviewedBaseline': 0})
        if result.returncode:
            break
(OUT / 'independent-check-results.json').write_text(json.dumps(results, indent=2))
print(json.dumps(results, indent=2))
assert all(r['exitCode'] == r['expectedAtReviewedBaseline'] for r in results)
