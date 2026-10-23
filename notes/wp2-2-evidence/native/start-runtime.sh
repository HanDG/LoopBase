#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
evidence="$PWD/notes/wp2-2-evidence/native"
# Stop only the prior owned WP5.1 fake runtime; preserve that database.
if test -r /proc/5492/cmdline; then
  old_command="$(tr '\0' ' ' </proc/5492/cmdline)"
  if [[ "$old_command" == *loopbase_wp51_20261022* && "$old_command" == *server.port=18911* ]]; then
    kill 5492
    printf 'Stopped verified prior owned fake runtime PID5492; old DB preserved.\n' > "$evidence/runtime-stop.log"
    for attempt in {1..40}; do test ! -e /proc/5492 && break; sleep .1; done
  fi
fi
(cd backend && mvn -ntp -DskipTests package) > "$evidence/package.log" 2>&1
db_name=loopbase_wp22_20261023_0938
existing="$(docker exec loopbase-pg psql -U loopbase -d postgres -Atqc "SELECT count(*) FROM pg_database WHERE datname='$db_name'")"
test "$existing" = 0 || { echo 'Refusing to overwrite existing runtime DB'; exit 1; }
docker exec loopbase-pg createdb -U loopbase "$db_name"
python3 - <<'PY'
from pathlib import Path
lines=['spring.config.import=optional:file:/tmp/loopbase-wp22-empty.properties',
 'spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/loopbase_wp22_20261023_0938',
 'spring.datasource.username=loopbase','spring.datasource.password=loopbase',
 'loopbase.wechat.mode=fake','loopbase.admin.bootstrap-phone=13900002200',
 'loopbase.member.fake-enabled=true','loopbase.member.application-id=wp22-native-local',
 'loopbase.member.scenes.clinic-a=1','loopbase.member.scenes.clinic-b=2',
 'server.address=0.0.0.0','server.port=18922']
for i in range(16):
 person='li' if i in (1,5) else 'frontdesk' if i==6 else 'zhang'
 phone={'li':'13800002202','zhang':'13800002201','frontdesk':'13900002202'}[person]
 lines.append(f'loopbase.member.fake-fixtures[{i}]=native-{i}|wp22-native-login-{i}|wp22-native-phone-{i}|sim-customer-{person}|{phone}|wp22-native-local')
Path('/tmp/loopbase-wp22-native.properties').write_text('\n'.join(lines)+'\n')
Path('/tmp/loopbase-wp22-empty.properties').write_text('')
PY
sha256sum backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar > "$evidence/jar-sha256.txt"
exec java -jar backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar --spring.config.additional-location=file:/tmp/loopbase-wp22-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp22-empty.properties > /tmp/loopbase-wp22-native-runtime.log 2>&1
