#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
runtime_pid="$1"
[[ "$runtime_pid" =~ ^[1-9][0-9]*$ ]]
runtime_command="$(tr '\0' ' ' < "/proc/$runtime_pid/cmdline")"
[[ "$runtime_command" == java\ -jar\ backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar* ]]
[[ "$runtime_command" == *'--spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/loopbase_wp51_20261022 '* ]]
[[ "$runtime_command" == *'--loopbase.wechat.mode=fake '* && "$runtime_command" == *'--server.port=18911 '* ]]
ss -ltnp | grep '18911' | grep "pid=$runtime_pid,"
printf 'Verified dedicated fake runtime old PID=%s\n' "$runtime_pid"
cp /tmp/loopbase-wp51-runtime.log notes/wp5-1-evidence/runtime-before-restart.log
kill -TERM "$runtime_pid"
for ((i=0;i<100;i++)); do
  if ! kill -0 "$runtime_pid" 2>/dev/null; then
    printf 'Old PID=%s stopped; database preserved\n' "$runtime_pid"
    exit 0
  fi
  sleep 0.1
done
echo 'Old process did not stop; do not start a second service' >&2
exit 1
