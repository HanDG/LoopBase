#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
# One persistent run/database: never reset it or change run-id to evade the saved test limits.
owned=/tmp/loopbase-wp42-live-20261028
database=loopbase_wp42_live_20261028
case_name=${1:-all}
attempt=${2:-first}
[[ "$case_name" == all || "$case_name" == date ]]
[[ "$attempt" == first || "$attempt" == capture1 || "$attempt" == retry1 || "$attempt" == retry2 ]]
mkdir -p "$owned/fixture/com/loopbase/evidence"
existing=$(docker exec loopbase-pg psql -U loopbase -d postgres -qAtc "SELECT datname FROM pg_database WHERE datname='$database'")
if [[ -z "$existing" ]];then
 docker exec loopbase-pg psql -U loopbase -d postgres -v ON_ERROR_STOP=1 -c "CREATE DATABASE $database OWNER loopbase" >/dev/null
fi
cp backend/target/loopbase-backend-0.0.1-SNAPSHOT.jar "$owned/application.jar"
cp backend/target/test-classes/com/loopbase/evidence/Wp42Live*.class "$owned/fixture/com/loopbase/evidence/"
# No credential arguments or copied env: Spring reads the user's ignored file in memory.
# Pricing was verified against the official DeepSeek peak CNY rates; the launcher rejects other configurations.
java -Dwp42.live.case="$case_name" -Dwp42.live.attempt="$attempt" -Dloader.main=com.loopbase.evidence.Wp42Live -Dloader.path="$owned/fixture" -cp "$owned/application.jar" \
 org.springframework.boot.loader.launch.PropertiesLauncher \
 '--spring.config.import=optional:file:/mnt/d/Project/LoopBase/loopbase-local.env[.properties]' \
 --spring.datasource.url="jdbc:postgresql://localhost:55432/$database" \
 --spring.datasource.username=loopbase --spring.datasource.password=loopbase \
 --spring.datasource.hikari.minimum-idle=0 --spring.datasource.hikari.maximum-pool-size=4 \
 --loopbase.wechat.mode=fake --loopbase.notifications.mode=fake --loopbase.notifications.scheduled=false \
 --loopbase.ai.mode=real --loopbase.ai.test.run-id=wp42-20261028-first-live \
 --loopbase.ai.pricing.max-input-tokens=1048576 \
 --loopbase.ai.pricing.input-per-million=2 --loopbase.ai.pricing.output-per-million=8
