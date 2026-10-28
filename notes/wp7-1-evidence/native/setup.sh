#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
owned=/tmp/loopbase-wp71-native-20261029
test ! -e "$owned"
existing=$(docker exec loopbase-pg psql -U loopbase -d postgres -qAtc "SELECT datname FROM pg_database WHERE datname='loopbase_wp71_20261029'")
test -z "$existing"
mkdir -m 700 -p "$owned/fixture/com/loopbase/evidence"
cp backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar "$owned/application.jar"
cp backend/target/test-classes/com/loopbase/evidence/Wp71Native*.class "$owned/fixture/com/loopbase/evidence/"
docker exec loopbase-pg psql -U loopbase -d postgres -v ON_ERROR_STOP=1 -c 'CREATE DATABASE loopbase_wp71_20261029 OWNER loopbase'
cat > "$owned/application.properties" <<'EOF'
server.address=0.0.0.0
server.port=18971
spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_wp71_20261029
spring.datasource.username=loopbase
spring.datasource.password=loopbase
spring.datasource.hikari.minimum-idle=0
spring.datasource.hikari.maximum-pool-size=4
loopbase.wechat.mode=fake
loopbase.notifications.mode=fake
loopbase.notifications.scheduled=false
loopbase.ai.mode=disabled
loopbase.member.fake-enabled=true
loopbase.member.application-id=wp71-local
loopbase.member.scenes.clinic-a=1
loopbase.member.fake-fixtures[0]=wp71-a|wp71-a-login|wp71-a-phone|sim-member71-a|13800007101|wp71-local
loopbase.member.fake-fixtures[1]=wp71-b|wp71-b-login|wp71-b-phone|sim-member71-b|13800007102|wp71-local
loopbase.member.fake-fixtures[2]=wp71-c|wp71-c-login|wp71-c-phone|sim-member71-c|13800007103|wp71-local
EOF
nohup java -Dloader.main=com.loopbase.evidence.Wp71Native -Dloader.path="$owned/fixture" -cp "$owned/application.jar" org.springframework.boot.loader.launch.PropertiesLauncher --spring.config.additional-location="file:$owned/application.properties" --spring.config.import=optional:file:/tmp/loopbase-wp71-empty.properties > "$owned/server.log" 2>&1 &
echo "$!" > "$owned/server.pid"
for n in $(seq 1 45);do
 if curl -s http://127.0.0.1:18971/api/me | grep -q unauthorized;then echo 'PASS owned native local runtime18971; no real provider';exit 0;fi
 sleep 1
done
echo 'Owned native startup failed';exit 1
