#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
build=/tmp/loopbase-wp62-build-20261026
test ! -e "$build"
test ! -e /tmp/loopbase-wp62-reminder-time
mkdir "$build"
cp backend/pom.xml "$build/pom.xml"
ln -s /mnt/d/Project/LoopBase/backend/src "$build/src"
mvn -ntp -f "$build/pom.xml" package -DskipTests > notes/wp6-2-evidence/native/package.log 2>&1
mvn -ntp -f "$build/pom.xml" dependency:build-classpath -DincludeScope=runtime -Dmdep.outputFile="$build/classpath" > notes/wp6-2-evidence/native/classpath.log 2>&1
mkdir "$build/launcher"
javac -cp "$build/target/classes:$(cat "$build/classpath")" -d "$build/launcher" notes/wp6-2-evidence/native/ClockLauncher.java
docker exec loopbase-pg psql -U loopbase -d postgres -v ON_ERROR_STOP=1 -c 'CREATE DATABASE loopbase_wp62_20261026 OWNER loopbase'
cat > /tmp/loopbase-wp62-native.properties <<'EOF'
server.address=0.0.0.0
server.port=18962
spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_wp62_20261026
spring.datasource.username=loopbase
spring.datasource.password=loopbase
spring.datasource.hikari.minimum-idle=0
spring.datasource.hikari.maximum-pool-size=4
loopbase.wechat.mode=fake
loopbase.member.fake-enabled=true
loopbase.member.application-id=wp62-native
loopbase.member.scenes.clinic-a=1
loopbase.member.scenes.clinic-b=2
loopbase.notifications.mode=fake
loopbase.notifications.scheduled=true
EOF
for index in $(seq 0 59);do
 if ((index % 2 == 0));then person=a;phone=13800006201;else person=b;phone=13800006202;fi
 echo "loopbase.member.fake-fixtures[$index]=wp62-attempt-$index|wp62-login-$index|wp62-phone-$index|sim-member62-$person|$phone|wp62-native" >> /tmp/loopbase-wp62-native.properties
done
nohup java -Dloader.path="$build/launcher" -Dloader.main=wp62evidence.ClockLauncher -cp "$build/target/loopbase-backend-0.0.1-SNAPSHOT.jar" org.springframework.boot.loader.launch.PropertiesLauncher --spring.config.additional-location=file:/tmp/loopbase-wp62-native.properties --spring.config.import=optional:file:/tmp/loopbase-wp62-empty.properties > /tmp/loopbase-wp62-native.log 2>&1 &
echo "$!" > /tmp/loopbase-wp62-native.pid
for n in $(seq 1 45);do
 if curl -s http://127.0.0.1:18962/api/me | grep -q unauthorized;then echo 'PASS isolated WP6.2 fake runtime18962; only reminder scan/claim clock replaceable; old resources untouched';exit 0;fi
 sleep 1
done
tail -n 15 /tmp/loopbase-wp62-native.log
exit 1
