#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
build=/tmp/loopbase-wp41-build-20261027
pid=$(cat /tmp/loopbase-wp41-native.pid)
command=$(tr '\0' ' ' < "/proc/$pid/cmdline")
[[ "$command" == *"$build/target/loopbase-backend-0.0.1-SNAPSHOT.jar"* && "$command" == *'/tmp/loopbase-wp41-native.properties'* ]] || { echo 'Refuse process ownership mismatch';exit 1; }
kill -TERM "$pid"
for n in $(seq 1 30);do if ! kill -0 "$pid" 2>/dev/null;then break;fi;sleep 1;done
if kill -0 "$pid" 2>/dev/null;then echo 'Owned process not stopped';exit 1;fi
if [[ "${1:-}" != restart ]];then mvn -ntp -f "$build/pom.xml" package -DskipTests > notes/wp4-1-evidence/native/package.log 2>&1;fi
nohup java -jar "$build/target/loopbase-backend-0.0.1-SNAPSHOT.jar" --spring.config.additional-location=file:/tmp/loopbase-wp41-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp41-empty.properties > /tmp/loopbase-wp41-native.log 2>&1 &
echo "$!" > /tmp/loopbase-wp41-native.pid
for n in $(seq 1 45);do if curl -s http://127.0.0.1:18941/api/me | grep -q unauthorized;then echo 'PASS owned WP4.1 runtime rebuilt/restarted, same isolated DB';exit 0;fi;sleep 1;done
exit 1
