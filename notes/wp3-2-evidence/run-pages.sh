#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
node notes/wp3-2-evidence/member-home-page-check.cjs
node notes/wp3-2-evidence/member-points-page-check.cjs
node notes/wp3-2-evidence/entry-home-check.cjs
node notes/wp2-2-evidence/member-page-check.cjs
node notes/wp2-2-evidence/phone-event-check.cjs
node notes/wp2-2-evidence/owner-access-page-check.cjs
node notes/first-flow-evidence/patient-page-check.cjs
node notes/wp5-1-evidence/point-page-check.cjs
node notes/t10-evidence/t10-miniapp-page-state-check.js
node notes/t7-evidence/t7-miniapp-state-check.js
if MEMBER_READ_UNSAFE=1 node notes/wp3-2-evidence/member-home-page-check.cjs > notes/wp3-2-evidence/member-read-unsafe-negative.log 2>&1; then
  echo 'FAIL ownership mutant survived'; exit 1
fi
grep -q ERR_ASSERTION notes/wp3-2-evidence/member-read-unsafe-negative.log
echo 'PASS removal of customer read ownership guard fails the real Page regression; no new timer.'
