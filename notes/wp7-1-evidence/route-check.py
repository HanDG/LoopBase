import sys,subprocess,json,sqlite3,tempfile
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');sys.path.insert(0,str(root/'deploy'))
from nginx_route import route,BLOCK
from npm_route import apply,digest
original='server {\n listen 8080;\n server_name techspacex.tech;\n location / { return 200 "existing"; }\n location /shopcove { return 200 "existing"; }\n}\n'
changed=route(original)
assert changed.replace(BLOCK,'')==original
assert route(changed)==changed
for invalid in [original.replace('techspacex.tech','example.com'),original+'server {\n}\n',original.replace('/shopcove','/loopbase')]:
 try:route(invalid)
 except ValueError:pass
 else:raise AssertionError('Conflicting route accepted')
assert 'proxy_pass http://172.17.0.1:18090/;' in changed
assert 'location = /loopbase/ { return 302 /loopbase/login.html; }' in changed
folder=Path('/tmp/loopbase-wp71-route-check');folder.mkdir(mode=0o700,exist_ok=True)
file=folder/'nginx.conf';file.write_text('events {}\nhttp {\n'+changed+'\n}\n')
subprocess.run(['docker','run','--rm','--network','none','-v',str(file)+':/tmp/route.conf:ro','nginx:alpine','nginx','-t','-c','/tmp/route.conf'],check=True)
print('PASS approved route preserves original configuration, is idempotent, rejects three conflicts; actual isolated nginx syntax passes. No cloud route changed.')

for scenario in ['success','stale-file','stale-management','syntax-failure','reload-failure']:
 with tempfile.TemporaryDirectory(prefix='loopbase-wp71-npm-') as temporary:
  data=Path(temporary);config=data/'nginx/proxy_host/2.conf';config.parent.mkdir(parents=True);config.write_text(original)
  db=sqlite3.connect(str(data/'database.sqlite'))
  db.execute('CREATE TABLE proxy_host(id INTEGER PRIMARY KEY,domain_names TEXT,advanced_config TEXT,is_deleted INTEGER)')
  db.executemany('INSERT INTO proxy_host VALUES(?,?,?,0)',[(2,'["techspacex.tech"]','existing management'),(3,'["other.example"]','leave untouched')]);db.commit()
  calls=[]
  def nginx(action):
   calls.append(action)
   if scenario=='syntax-failure' and len(calls)==1:raise RuntimeError('simulated syntax failure')
   if scenario=='reload-failure' and len(calls)==2:raise RuntimeError('simulated reload failure')
  try:
   result=apply(data,data/'backup','0'*64 if scenario=='stale-file' else digest(original),'0'*64 if scenario=='stale-management' else digest('existing management'),nginx)
   assert scenario=='success' and result['persistent']
  except (ValueError,RuntimeError):assert scenario!='success'
  assert db.execute('SELECT advanced_config FROM proxy_host WHERE id=3').fetchone()[0]=='leave untouched'
  actual=db.execute('SELECT advanced_config FROM proxy_host WHERE id=2').fetchone()[0]
  assert actual==('existing management'+BLOCK if scenario=='success' else 'existing management')
  assert config.read_text()==(changed if scenario=='success' else original)
  if scenario.startswith('stale'):assert not calls and not (data/'backup').exists()
  else:
   assert (data/'backup').stat().st_mode & 0o777==0o700
   assert (data/'backup/2.conf').stat().st_mode & 0o777==0o600
  db.close()
print('PASS NPM persistence, unrelated record preservation, stale rendered/management refusal, syntax rollback and reload rollback (five isolated cases). No cloud route changed.')
