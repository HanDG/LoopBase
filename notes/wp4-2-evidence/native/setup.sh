#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
owned=/tmp/loopbase-wp42-native-20261028
test ! -e "$owned"
existing=$(docker exec loopbase-pg psql -U loopbase -d postgres -qAtc "SELECT datname FROM pg_database WHERE datname='loopbase_wp42_20261028'")
test -z "$existing"
mkdir -p "$owned/fixture/com/loopbase/evidence"
mvn -ntp -f backend/pom.xml package -DskipTests > notes/wp4-2-evidence/native/package.log 2>&1
cp backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar "$owned/application.jar"
cp backend/target/test-classes/com/loopbase/evidence/SyntheticOrganizer.class "$owned/fixture/com/loopbase/evidence/"
cp backend/target/test-classes/com/loopbase/evidence/Wp42Native*.class "$owned/fixture/com/loopbase/evidence/"
docker exec loopbase-pg psql -U loopbase -d postgres -v ON_ERROR_STOP=1 -c 'CREATE DATABASE loopbase_wp42_20261028 OWNER loopbase'
cat > "$owned/application.properties" <<'EOF'
server.address=0.0.0.0
server.port=18942
spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_wp42_20261028
spring.datasource.username=loopbase
spring.datasource.password=loopbase
spring.datasource.hikari.minimum-idle=0
spring.datasource.hikari.maximum-pool-size=4
loopbase.wechat.mode=fake
loopbase.notifications.mode=fake
loopbase.notifications.scheduled=false
loopbase.ai.mode=real
loopbase.ai.provider=synthetic
loopbase.ai.base-url=https://example.invalid
loopbase.ai.model=native-simulated
loopbase.ai.api-key=synthetic-noncredential
loopbase.ai.budget.currency=CNY
loopbase.ai.budget.daily-limit=10
loopbase.ai.test.cost-limit=3
loopbase.ai.test.max-calls=100
loopbase.ai.test.run-id=native-simulation-only
loopbase.ai.pricing.max-input-tokens=1000000
loopbase.ai.pricing.input-per-million=2
loopbase.ai.pricing.output-per-million=8
EOF
nohup java -Dloader.main=com.loopbase.evidence.Wp42Native -Dloader.path="$owned/fixture" -cp "$owned/application.jar" org.springframework.boot.loader.launch.PropertiesLauncher --spring.config.additional-location="file:$owned/application.properties" --spring.config.import=optional:file:/tmp/loopbase-wp42-empty.properties > "$owned/server.log" 2>&1 &
echo "$!" > "$owned/server.pid"
for n in $(seq 1 45);do
 if curl -s http://127.0.0.1:18942/api/me | grep -q unauthorized;then echo 'PASS owned native runtime18942 / V12 / synthetic organizer, no real provider calls';exit 0;fi
 sleep 1
done
tail -n 15 "$owned/server.log"
exit 1
