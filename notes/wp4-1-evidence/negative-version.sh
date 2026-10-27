#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
temp=$(mktemp -d /tmp/loopbase-wp41-negative-XXXXXX)
cp backend/pom.xml "$temp/pom.xml"
cp -r backend/src "$temp/src"
python3 - "$temp/src/main/java/com/loopbase/kernel/memory/PatientService.java" <<'PY'
from pathlib import Path
import sys
p=Path(sys.argv[1]);s=p.read_text();old='if(!version.equals(before.path("contactVersion").asText()))'
assert s.count(old)==1
p.write_text(s.replace(old,'if(false)'))
PY
set +e
mvn -ntp -f "$temp/pom.xml" -Dloopbase.postgres.enabled=true -Dtest=BriefingIT#contactProcessingEndsOnlyTheVersionTheUserConfirmed test > notes/wp4-1-evidence/negative-version.log 2>&1
status=$?
set -e
test "$status" -ne 0
grep -q 'expected: <409> but was: <200>' notes/wp4-1-evidence/negative-version.log
echo 'PASS negative control: disabling only contact version guard in an isolated source copy makes real HTTP regression fail 409 vs200; workspace unmodified.'
