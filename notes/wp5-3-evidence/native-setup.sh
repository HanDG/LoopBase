#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
build=/tmp/loopbase-wp53-build-20261025
test ! -e "$build"
mkdir "$build"
cp backend/pom.xml "$build/pom.xml"
ln -s /mnt/d/Project/LoopBase/backend/src "$build/src"
mvn -ntp -f "$build/pom.xml" package -DskipTests > notes/wp5-3-evidence/native-package.log 2>&1
docker exec loopbase-pg psql -U loopbase -d postgres -v ON_ERROR_STOP=1 -c 'CREATE DATABASE loopbase_wp53_20261025 OWNER loopbase'
cat > /tmp/loopbase-wp53-native.properties <<'EOF'
server.address=0.0.0.0
server.port=18953
spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_wp53_20261025
spring.datasource.username=loopbase
spring.datasource.password=loopbase
loopbase.wechat.mode=fake
loopbase.member.fake-enabled=true
loopbase.member.application-id=wp53-native
loopbase.member.scenes.clinic-a=1
loopbase.member.scenes.clinic-b=2
loopbase.notifications.mode=fake
loopbase.notifications.scheduled=true
EOF
for index in $(seq 0 39); do
  if (( index % 2 == 0 )); then person=a; phone=13800009001; else person=b; phone=13800009002; fi
  echo "loopbase.member.fake-fixtures[$index]=wp53-attempt-$index|wp53-login-$index|wp53-phone-$index|sim-member53-$person|$phone|wp53-native" >> /tmp/loopbase-wp53-native.properties
done
nohup java -jar "$build/target/loopbase-backend-0.0.1-SNAPSHOT.jar" --spring.config.additional-location=file:/tmp/loopbase-wp53-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp53-empty.properties > /tmp/loopbase-wp53-native.log 2>&1 &
echo "$!" > /tmp/loopbase-wp53-native.pid
echo "Started isolated WP5.3 pid $(cat /tmp/loopbase-wp53-native.pid), 18953; older task resources untouched."
