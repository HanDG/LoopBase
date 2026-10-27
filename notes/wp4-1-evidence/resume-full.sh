#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
python3 - <<'PY'
from pathlib import Path
import re,xml.etree.ElementTree as E
root=Path('backend/src/test/java'); reports=Path('backend/target/surefire-reports');missing=[];expected=[]
for p in sorted(root.rglob('*.java')):
 if not p.stem.endswith(('IT','Test')) or p.stem.startswith('Abstract'):continue
 name=re.search(r'package\s+([\w.]+);',p.read_text()).group(1)+'.'+p.stem;expected.append(name)
 report=reports/('TEST-'+name+'.xml')
 if not report.exists():missing.append(name);continue
 r=E.parse(report).getroot()
 assert int(r.get('failures','0'))==0 and int(r.get('errors','0'))==0,name
 if int(r.get('tests','0'))==0 or int(r.get('skipped','0')):missing.append(name)
Path('/tmp/wp41-full-expected.txt').write_text('\n'.join(expected))
Path('/tmp/wp41-full-missing.txt').write_text(','.join(missing))
print('Completed report sets:',len(expected)-len(missing),'remaining:',len(missing))
PY
missing=$(cat /tmp/wp41-full-missing.txt)
if [[ -n "$missing" ]];then
 (cd backend && mvn -ntp test -Dloopbase.postgres.enabled=true -Dtest="$missing")
fi
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as E,json
names=Path('/tmp/wp41-full-expected.txt').read_text().splitlines();it=[n for n in names if n.endswith('IT')];assert len(it)==25
total=0;items=[]
for name in names:
 p=Path('backend/target/surefire-reports')/('TEST-'+name+'.xml');r=E.parse(p).getroot();n=int(r.get('tests','0'))
 assert n>0 and all(int(r.get(k,'0'))==0 for k in ('failures','errors','skipped')),name
 total+=n;items.append({'class':name,'tests':n,'failures':0,'errors':0,'skipped':0})
Path('notes/wp4-1-evidence/backend-final-report-index.json').write_text(json.dumps({'tests':total,'integrationClasses':len(it),'reportSets':len(names),'interruptedThenResumed':True,'items':items},indent=2))
print('PASS final complete report set:',total,'tests /',len(it),'IT classes /',len(names),'report sets; no failures/errors/skips. Interrupted first segment plus missing-class continuation, not one uninterrupted run.')
PY
