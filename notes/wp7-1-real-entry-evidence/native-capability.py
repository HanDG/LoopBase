"""Change only the owned local copy to inspect a closed UI, never a real phone capability."""
import json,sys
from pathlib import Path
root=Path(__file__).resolve().parents[2]
mode=sys.argv[1]
assert mode in ('closed','fake')
record_file=root/'notes/wp7-1-real-entry-evidence/native-project.json'
record=json.loads(record_file.read_text())
target=Path(record['project']).resolve()
assert target.parent==Path('/mnt/c/Users/HanDianGuang/AppData/Local/Temp') and target.name.startswith('loopbase-entry-local-')
file=target/'miniapp/config.js'
config=json.loads(file.read_text().removeprefix('module.exports = ').strip().removesuffix(';'))
assert config['baseUrl'].startswith('http://172.') and config['baseUrl'].endswith(':18981') and config['fakeIdentity'] is True
config['fakeMemberAuthorization']=mode=='fake'
config['phoneAuthorizationEnabled']=False
file.write_text('module.exports = '+json.dumps(config,ensure_ascii=False,indent=2)+';\n')
record['uiCapabilityPhase']=mode
record_file.write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n')
print('PASS owned local UI phase:',mode,'; real phone capability stays false, no account or backend configuration changed')
