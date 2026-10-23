#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
build=/tmp/loopbase-wp32-build-20261023
test ! -e "$build"
mkdir "$build"
cp backend/pom.xml "$build/pom.xml"
ln -s /mnt/d/Project/LoopBase/backend/src "$build/src"
# A separate target keeps the still-running WP2.2 jar intact.
mvn -ntp -f "$build/pom.xml" package -DskipTests > notes/wp3-2-evidence/native-package.log 2>&1
docker exec loopbase-pg psql -U loopbase -d postgres -v ON_ERROR_STOP=1 -c 'CREATE DATABASE loopbase_wp32_20261023 OWNER loopbase'
cat > /tmp/loopbase-wp32-native.properties <<'EOF'
server.address=0.0.0.0
server.port=18932
spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_wp32_20261023
spring.datasource.username=loopbase
spring.datasource.password=loopbase
loopbase.wechat.mode=fake
loopbase.member.fake-enabled=true
loopbase.member.application-id=wp32-native
loopbase.member.scenes.clinic-a=1
loopbase.member.scenes.clinic-b=2
EOF
for index in $(seq 0 19); do
  if (( index % 2 == 0 )); then person=a; phone=13800008001; else person=b; phone=13800008002; fi
  echo "loopbase.member.fake-fixtures[$index]=wp32-attempt-$index|wp32-login-$index|wp32-phone-$index|sim-member32-$person|$phone|wp32-native" >> /tmp/loopbase-wp32-native.properties
done
nohup java -jar "$build/target/loopbase-backend-0.0.1-SNAPSHOT.jar" --spring.config.additional-location=file:/tmp/loopbase-wp32-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp32-empty.properties > /tmp/loopbase-wp32-native.log 2>&1 &
echo "$!" > /tmp/loopbase-wp32-native.pid
echo 'Started isolated WP3.2 backend; original WP2.2 jar/process untouched.'
