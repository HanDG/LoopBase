import sys,subprocess
from pathlib import Path
root=Path('/mnt/d/Project/LoopBase');sys.path.insert(0,str(root/'deploy'))
from nginx_route import route,BLOCK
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
