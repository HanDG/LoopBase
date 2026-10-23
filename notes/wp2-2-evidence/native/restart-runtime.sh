#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
evidence="$PWD/notes/wp2-2-evidence/native"
runtime_pid=13331
test -r /proc/$runtime_pid/cmdline
command="$(tr '\0' ' ' </proc/$runtime_pid/cmdline)"
[[ "$command" == java\ -jar* && "$command" == *spring.config.additional-location=file:/tmp/loopbase-wp22-native.properties* ]]
grep -qx 'spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/loopbase_wp22_20261023_0938' /tmp/loopbase-wp22-native.properties
grep -qx 'server.port=18922' /tmp/loopbase-wp22-native.properties
kill "$runtime_pid"
for attempt in {1..40};do test ! -e /proc/$runtime_pid && break;sleep .1;done
printf 'Stopped verified owned WP2.2 runtime PID%s; same isolated DB preserved.\n' "$runtime_pid" > "$evidence/restart-stop.log"
(cd backend && mvn -ntp -DskipTests package) > "$evidence/package-current.log" 2>&1
sha256sum backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar > "$evidence/jar-current-sha256.txt"
printf 'Replacement runtime PID%s; same config/DB; current source jar.\n' "$$" > "$evidence/restart-start.log"
exec java -jar backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar --spring.config.additional-location=file:/tmp/loopbase-wp22-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp22-empty.properties > /tmp/loopbase-wp22-native-current.log 2>&1
