#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
node notes/wp2-2-evidence/member-page-check.cjs
node notes/wp2-2-evidence/phone-event-check.cjs
node notes/wp2-2-evidence/owner-access-page-check.cjs
node notes/first-flow-evidence/patient-page-check.cjs
node notes/wp5-1-evidence/point-page-check.cjs
node notes/t10-evidence/t10-miniapp-page-state-check.js
node notes/t7-evidence/t7-miniapp-state-check.js
set +e
MEMBER_UNSAFE_FLOW=1 node notes/wp2-2-evidence/member-page-check.cjs > notes/wp2-2-evidence/member-current-unsafe-negative.log 2>&1
negative=$?
set -e
test "$negative" -ne 0
grep -q ERR_ASSERTION notes/wp2-2-evidence/member-current-unsafe-negative.log
echo 'PASS: current member ownership negative fails; no new timer was introduced; legacy scheduled timer/retry boundaries tested above.'
