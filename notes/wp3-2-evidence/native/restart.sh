#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
python3 notes/wp3-2-evidence/native/snapshot.py before
pid=$(cat /tmp/loopbase-wp32-native.pid)
expected='/tmp/loopbase-wp32-build-20261023/target/loopbase-backend-0.0.1-SNAPSHOT.jar'
test "$pid" = 23961
tr '\0' ' ' < "/proc/$pid/cmdline" | grep -F -- "$expected" > /dev/null
kill -TERM "$pid"
for attempt in $(seq 1 30); do
  if ! kill -0 "$pid" 2>/dev/null || test "$(ps -o stat= -p "$pid" | cut -c1)" = Z; then break; fi
  sleep 1
done
sha256sum "$expected"
nohup java -jar "$expected" --spring.config.additional-location=file:/tmp/loopbase-wp32-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp32-empty.properties > /tmp/loopbase-wp32-restarted.log 2>&1 &
echo "$!" > /tmp/loopbase-wp32-native.pid
echo "Restarted WP3.2 pid $(cat /tmp/loopbase-wp32-native.pid); WP2.2 remains $(ps -p 17436 -o comm=)"
