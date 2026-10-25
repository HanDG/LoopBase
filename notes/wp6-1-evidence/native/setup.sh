#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
build=/tmp/loopbase-wp61-build-20261025
test ! -e "$build"
mkdir "$build"
cp backend/pom.xml "$build/pom.xml"
ln -s /mnt/d/Project/LoopBase/backend/src "$build/src"
mvn -ntp -f "$build/pom.xml" package -DskipTests > notes/wp6-1-evidence/native/package.log 2>&1
docker exec loopbase-pg psql -U loopbase -d postgres -v ON_ERROR_STOP=1 -c 'CREATE DATABASE loopbase_wp61_20261025 OWNER loopbase'
cat > /tmp/loopbase-wp61-native.properties <<'EOF'
server.address=0.0.0.0
server.port=18961
spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_wp61_20261025
spring.datasource.username=loopbase
spring.datasource.password=loopbase
spring.datasource.hikari.minimum-idle=0
spring.datasource.hikari.maximum-pool-size=6
loopbase.wechat.mode=fake
loopbase.member.fake-enabled=true
loopbase.member.application-id=wp61-native
loopbase.member.scenes.clinic-a=1
loopbase.member.scenes.clinic-b=2
loopbase.notifications.mode=fake
loopbase.notifications.scheduled=true
EOF
for index in $(seq 0 39);do
 if (( index % 2 == 0 ));then person=a;phone=13800006101;else person=b;phone=13800006102;fi
 echo "loopbase.member.fake-fixtures[$index]=wp61-attempt-$index|wp61-login-$index|wp61-phone-$index|sim-member61-$person|$phone|wp61-native" >> /tmp/loopbase-wp61-native.properties
done
nohup java -jar "$build/target/loopbase-backend-0.0.1-SNAPSHOT.jar" --spring.config.additional-location=file:/tmp/loopbase-wp61-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp61-empty.properties > /tmp/loopbase-wp61-native.log 2>&1 &
echo "$!" > /tmp/loopbase-wp61-native.pid
for n in $(seq 1 45);do if curl -s http://127.0.0.1:18961/api/me | grep -q unauthorized;then echo 'PASS isolated WP6.1 runtime on18961; old resources untouched';exit 0;fi;sleep 1;done
exit 1
