#!/usr/bin/env bash
set -euo pipefail
outcome=${1:-ACCEPTED}
mode=${2:-fake}
scheduled=${3:-true}
case "$outcome" in ACCEPTED|REJECTED|UNKNOWN) ;; *) exit 2;; esac
case "$mode" in fake|disabled) ;; *) exit 2;; esac
case "$scheduled" in true|false) ;; *) exit 2;; esac
pid=$(cat /tmp/loopbase-wp53-native.pid)
command=$(tr '\0' ' ' < "/proc/$pid/cmdline")
[[ "$command" == *'/tmp/loopbase-wp53-build-20261025/target/loopbase-backend-0.0.1-SNAPSHOT.jar'* && "$command" == *'/tmp/loopbase-wp53-native.properties'* ]] || { echo 'Refuse restart: process ownership mismatch';exit 1; }
kill -TERM "$pid"
for unused in $(seq 1 30); do if ! kill -0 "$pid" 2>/dev/null; then break;fi;sleep 1;done
if kill -0 "$pid" 2>/dev/null; then echo 'Old owned process has not stopped';exit 1;fi
sed -i '/^loopbase.notifications.fake-outcome=/d;/^loopbase.notifications.mode=/d;/^loopbase.notifications.scheduled=/d' /tmp/loopbase-wp53-native.properties
echo "loopbase.notifications.mode=$mode" >> /tmp/loopbase-wp53-native.properties
echo "loopbase.notifications.fake-outcome=$outcome" >> /tmp/loopbase-wp53-native.properties
echo "loopbase.notifications.scheduled=$scheduled" >> /tmp/loopbase-wp53-native.properties
nohup java -jar /tmp/loopbase-wp53-build-20261025/target/loopbase-backend-0.0.1-SNAPSHOT.jar --spring.config.additional-location=file:/tmp/loopbase-wp53-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp53-empty.properties > /tmp/loopbase-wp53-native.log 2>&1 &
echo "$!" > /tmp/loopbase-wp53-native.pid
for unused in $(seq 1 45);do if curl -s http://127.0.0.1:18953/api/me | grep -q 'unauthorized';then echo "PASS restarted only WP5.3 ($pid -> $(cat /tmp/loopbase-wp53-native.pid)), mode=$mode outcome=$outcome";exit 0;fi;sleep 1;done
exit 1
