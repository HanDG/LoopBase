#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
build=/tmp/loopbase-wp52-build-20261024
test ! -e "$build"
mkdir "$build"
cp backend/pom.xml "$build/pom.xml"
ln -s /mnt/d/Project/LoopBase/backend/src "$build/src"
mvn -ntp -f "$build/pom.xml" package -DskipTests > notes/wp5-2-evidence/native-package.log 2>&1
docker exec loopbase-pg psql -U loopbase -d postgres -v ON_ERROR_STOP=1 -c 'CREATE DATABASE loopbase_wp52_20261024 OWNER loopbase'
cat > /tmp/loopbase-wp52-native.properties <<'EOF'
server.address=0.0.0.0
server.port=18952
spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_wp52_20261024
spring.datasource.username=loopbase
spring.datasource.password=loopbase
loopbase.wechat.mode=fake
loopbase.member.fake-enabled=true
loopbase.member.application-id=wp52-native
loopbase.member.scenes.clinic-a=1
loopbase.member.scenes.clinic-b=2
EOF
for index in $(seq 0 29); do
  if (( index % 2 == 0 )); then person=a; phone=13800009001; else person=b; phone=13800009002; fi
  echo "loopbase.member.fake-fixtures[$index]=wp52-attempt-$index|wp52-login-$index|wp52-phone-$index|sim-member52-$person|$phone|wp52-native" >> /tmp/loopbase-wp52-native.properties
done
nohup java -jar "$build/target/loopbase-backend-0.0.1-SNAPSHOT.jar" --spring.config.additional-location=file:/tmp/loopbase-wp52-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp52-empty.properties > /tmp/loopbase-wp52-native.log 2>&1 &
echo "$!" > /tmp/loopbase-wp52-native.pid
echo "Started isolated WP5.2 pid $(cat /tmp/loopbase-wp52-native.pid), 18952; WP3.2 remains untouched."
