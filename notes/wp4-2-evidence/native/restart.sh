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
python3 notes/wp4-2-evidence/native/snapshot.py before
kill -TERM "$pid"
for n in $(seq 1 15);do if ! kill -0 "$pid" 2>/dev/null;then break;fi;sleep 1;done
if kill -0 "$pid" 2>/dev/null;then echo 'Owned server has not stopped; no replacement started';exit 1;fi
cp backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar "$owned/application.jar"
cp backend/target/test-classes/com/loopbase/evidence/SyntheticOrganizer.class "$owned/fixture/com/loopbase/evidence/"
cp backend/target/test-classes/com/loopbase/evidence/Wp42Native*.class "$owned/fixture/com/loopbase/evidence/"
nohup java -Dloader.main=com.loopbase.evidence.Wp42Native -Dloader.path="$owned/fixture" -cp "$owned/application.jar" org.springframework.boot.loader.launch.PropertiesLauncher --spring.config.additional-location="file:$owned/application.properties" --spring.config.import=optional:file:/tmp/loopbase-wp42-empty.properties > "$owned/server-final.log" 2>&1 &
echo "$!" > "$owned/server.pid"
for n in $(seq 1 30);do
 if curl -s http://127.0.0.1:18942/api/me | grep -q unauthorized;then python3 notes/wp4-2-evidence/native/snapshot.py after;exit 0;fi
 sleep 1
done
echo 'Owned runtime not ready; inspect its safe log';exit 1
