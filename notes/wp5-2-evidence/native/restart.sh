#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
python3 notes/wp5-2-evidence/native/snapshot.py before
pid=$(cat /tmp/loopbase-wp52-native.pid)
expected=/tmp/loopbase-wp52-build-20261024/target/loopbase-backend-0.0.1-SNAPSHOT.jar
test "$pid" = 36093
tr '\0' ' ' < "/proc/$pid/cmdline" | grep -F -- "$expected" > /dev/null
tr '\0' ' ' < "/proc/$pid/cmdline" | grep -F -- 'file:/tmp/loopbase-wp52-native.properties' > /dev/null
kill -TERM "$pid"
for attempt in $(seq 1 30); do
  if ! kill -0 "$pid" 2>/dev/null || test "$(ps -o stat= -p "$pid" | cut -c1)" = Z; then break; fi
  sleep 1
done
sha256sum "$expected"
nohup java -jar "$expected" --spring.config.additional-location=file:/tmp/loopbase-wp52-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp52-empty.properties > /tmp/loopbase-wp52-restarted.log 2>&1 &
echo "$!" > /tmp/loopbase-wp52-native.pid
echo "Restarted only WP5.2 pid $(cat /tmp/loopbase-wp52-native.pid); WP3.2 still $(ps -p 28767 -o comm=)"
for attempt in $(seq 1 45); do
  if test "$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:18952/api/member/exchange-summary || true)" = 401; then exit 0; fi
  sleep 1
done
echo 'WP5.2 did not become ready' >&2
exit 1
