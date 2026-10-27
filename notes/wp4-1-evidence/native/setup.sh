#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
build=/tmp/loopbase-wp41-build-20261027
test ! -e "$build"
mkdir "$build"
cp backend/pom.xml "$build/pom.xml"
ln -s /mnt/d/Project/LoopBase/backend/src "$build/src"
mvn -ntp -f "$build/pom.xml" package -DskipTests > notes/wp4-1-evidence/native/package.log 2>&1
docker exec loopbase-pg psql -U loopbase -d postgres -v ON_ERROR_STOP=1 -c 'CREATE DATABASE loopbase_wp41_20261027 OWNER loopbase'
cat > /tmp/loopbase-wp41-native.properties <<'EOF'
server.address=0.0.0.0
server.port=18941
spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_wp41_20261027
spring.datasource.username=loopbase
spring.datasource.password=loopbase
spring.datasource.hikari.minimum-idle=0
spring.datasource.hikari.maximum-pool-size=4
loopbase.wechat.mode=fake
loopbase.member.fake-enabled=true
loopbase.member.application-id=wp41-native
loopbase.member.scenes.clinic-a=1
loopbase.member.scenes.clinic-b=2
loopbase.notifications.mode=fake
loopbase.notifications.scheduled=false
EOF
for index in $(seq 0 9);do
 echo "loopbase.member.fake-fixtures[$index]=wp41-attempt-$index|wp41-login-$index|wp41-phone-$index|sim-member41|13800004101|wp41-native" >> /tmp/loopbase-wp41-native.properties
done
nohup java -jar "$build/target/loopbase-backend-0.0.1-SNAPSHOT.jar" --spring.config.additional-location=file:/tmp/loopbase-wp41-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp41-empty.properties > /tmp/loopbase-wp41-native.log 2>&1 &
echo "$!" > /tmp/loopbase-wp41-native.pid
for n in $(seq 1 45);do
 if curl -s http://127.0.0.1:18941/api/me | grep -q unauthorized;then echo 'PASS isolated WP4.1 runtime18941 / owned DB / no real outbound';exit 0;fi
 sleep 1
done
tail -n 15 /tmp/loopbase-wp41-native.log
exit 1
