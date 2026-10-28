"""Read-only authorized host inventory. Password stays in memory and an inherited pipe only."""
import json,sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[2]/'deploy'))
from ssh_transport import HOST,ssh
command="""set -eu
printf '==SYSTEM==\n'; uname -sm; sed -n '/^ID=/p;/^VERSION_ID=/p' /etc/os-release
printf '==DOCKER==\n'; docker version --format '{{.Server.Version}}'; docker compose version --short
printf '==CONTAINERS==\n'; docker ps --format '{{.Names}}\t{{.Image}}\t{{.Ports}}\t{{.Status}}'
printf '==CONTAINER_IDENTITY==\n'; docker ps -q | xargs -r docker inspect --format '{{.Name}} {{.Id}} {{.State.StartedAt}} {{.State.Status}}'
printf '==PORTS==\n'; ss -lntH | awk '{print $4}'
printf '==CAPACITY==\n'; df -Pk / /opt /var; free -m
printf '==LOOPBASE_PATHS==\n'; for p in /opt/loopbase /var/backups/loopbase; do if test -e "$p"; then ls -ld "$p"; else echo "$p ABSENT"; fi; done
printf '==PROJECTS==\n'; docker compose ls --format json
printf '==VOLUMES==\n'; docker volume ls --format '{{.Name}}'
printf '==REQUESTED_DOMAIN_ROUTING==\n'; docker exec nginx-app sh -c 'for f in /data/nginx/proxy_host/*.conf; do if grep -q "techspacex.tech" "$f"; then echo "$f"; grep -E "server_name|location |proxy_pass|set .*forward|set .*server|ssl_certificate " "$f"; fi; done'
"""
result=ssh(command)
out=Path(__file__).parent/'cloud-preflight.json'
out.write_text(json.dumps({'host':HOST,'trustedKnownHost':True,'readOnly':True,'exitCode':result.returncode,'inventory':result.stdout.decode(),'diagnostic':result.stderr.decode()},ensure_ascii=False,indent=2))
print('Read-only cloud inventory exit',result.returncode,'; trusted known_hosts enforced; credential not exported')
raise SystemExit(result.returncode)
