"""Archive counts only; never copy system-property or environment sections into evidence."""
import json,sys,xml.etree.ElementTree as ET
from pathlib import Path
assert sys.argv[1] in {'full-pre-quote','final-focused','full-final','resume-focused','full-resume'}
rows=[]
for file in sorted(Path('backend/target/surefire-reports').glob('TEST-*.xml')):
 suite=ET.parse(file).getroot()
 if sys.argv[1].endswith('focused') and suite.attrib['name'] not in {'com.loopbase.channel.clinic.AiSummaryIT','com.loopbase.channel.clinic.AiGenerationIT','com.loopbase.kernel.briefing.SummaryOutputTest','com.loopbase.assistant.CompatibleOrganizerTest','com.loopbase.architecture.ArchitectureWallTest'}:continue
 rows.append({'class':suite.attrib['name'],**{key:int(suite.attrib[key]) for key in ('tests','failures','errors','skipped')}})
assert rows
if sys.argv[1].endswith('focused'):assert len(rows)==5
result={'label':sys.argv[1],'reports':rows,'totals':{key:sum(row[key] for row in rows) for key in ('tests','failures','errors','skipped')}}
Path('notes/wp4-2-evidence',sys.argv[1]+'-reports.json').write_text(json.dumps(result,indent=2))
assert all(result['totals'][key]==0 for key in ('failures','errors','skipped')),result['totals']
print('PASS',sys.argv[1],len(rows),'reports',result['totals'])
