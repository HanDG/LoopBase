#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
owned=/tmp/loopbase-wp42-native-20261028
pid=$(cat "$owned/server.pid")
python3 - "$pid" <<'PY'
from pathlib import Path
import sys
command=Path('/proc',sys.argv[1],'cmdline').read_bytes().replace(b'\0',b' ').decode()
assert '/tmp/loopbase-wp42-native-20261028/application.jar' in command and 'com.loopbase.evidence.Wp42Native' in command
PY
python3 notes/wp4-2-evidence/native/checkpoint.py before-privacy
kill -TERM "$pid"
for n in $(seq 1 15);do if ! kill -0 "$pid" 2>/dev/null;then break;fi;sleep 1;done
if kill -0 "$pid" 2>/dev/null;then echo 'Owned server not stopped';exit 1;fi
# Default production adapter, no test fixture classpath. DATABASE still refuses before DNS/HTTP.
nohup java -jar "$owned/application.jar" --spring.config.additional-location="file:$owned/application.properties" --spring.config.import=optional:file:/tmp/loopbase-wp42-empty.properties > "$owned/server-privacy.log" 2>&1 &
echo "$!" > "$owned/server.pid"
for n in $(seq 1 30);do
 if curl -s http://127.0.0.1:18942/api/me | grep -q unauthorized;then python3 notes/wp4-2-evidence/native/checkpoint.py after-privacy;exit 0;fi
 sleep 1
done
echo 'Default privacy runtime not ready';exit 1
