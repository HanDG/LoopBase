#!/usr/bin/env bash
set -euo pipefail
outcome=${1:-ACCEPTED}
case "$outcome" in ACCEPTED|REJECTED|UNKNOWN) ;; *) exit 2;; esac
build=/tmp/loopbase-wp62-build-20261026
pid=$(cat /tmp/loopbase-wp62-native.pid)
command=$(tr '\0' ' ' < "/proc/$pid/cmdline")
[[ "$command" == *"$build/target/loopbase-backend-0.0.1-SNAPSHOT.jar"* && "$command" == *'/tmp/loopbase-wp62-native.properties'* && "$command" == *'wp62evidence.ClockLauncher'* ]] || { echo 'Refuse: process ownership mismatch';exit 1; }
kill -TERM "$pid"
for unused in $(seq 1 30);do if ! kill -0 "$pid" 2>/dev/null;then break;fi;sleep 1;done
if kill -0 "$pid" 2>/dev/null;then echo 'Owned process has not stopped';exit 1;fi
sed -i '/^loopbase.notifications.fake-outcome=/d' /tmp/loopbase-wp62-native.properties
echo "loopbase.notifications.fake-outcome=$outcome" >> /tmp/loopbase-wp62-native.properties
nohup java -Dloader.path="$build/launcher" -Dloader.main=wp62evidence.ClockLauncher -cp "$build/target/loopbase-backend-0.0.1-SNAPSHOT.jar" org.springframework.boot.loader.launch.PropertiesLauncher --spring.config.additional-location=file:/tmp/loopbase-wp62-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp62-empty.properties > /tmp/loopbase-wp62-native.log 2>&1 &
echo "$!" > /tmp/loopbase-wp62-native.pid
for unused in $(seq 1 45);do if curl -s http://127.0.0.1:18962/api/me | grep -q unauthorized;then echo "PASS restart only owned WP6.2 runtime ($pid -> $(cat /tmp/loopbase-wp62-native.pid)), outcome=$outcome, same jar/DB/reminder clock";exit 0;fi;sleep 1;done
exit 1
