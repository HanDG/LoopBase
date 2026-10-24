#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
for script in notes/wp3-2-evidence/member-home-page-check.cjs notes/wp3-2-evidence/member-points-page-check.cjs notes/wp3-2-evidence/entry-home-check.cjs notes/wp2-2-evidence/member-page-check.cjs notes/wp2-2-evidence/phone-event-check.cjs notes/wp2-2-evidence/owner-access-page-check.cjs notes/first-flow-evidence/patient-page-check.cjs notes/wp5-1-evidence/point-page-check.cjs notes/t10-evidence/t10-miniapp-page-state-check.js notes/t7-evidence/t7-miniapp-state-check.js; do
  echo "$script"
  node "$script"
done
