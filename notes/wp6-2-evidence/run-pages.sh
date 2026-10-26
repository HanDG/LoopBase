#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
bash notes/wp5-2-evidence/run-pages.sh
node notes/wp5-2-evidence/exchange-page-check.cjs
node notes/wp5-2-evidence/id-page-check.cjs
node notes/wp5-3-evidence/notice-page-check.cjs
node notes/wp5-3-evidence/notice-entry-check.cjs
node notes/t7-evidence/t7-pc-poll-check.js
node notes/wp6-1-evidence/appointment-page-check.cjs
node notes/wp6-1-evidence/home-visit-ownership-check.cjs
node notes/wp6-2-evidence/plan-page-check.cjs
node notes/wp6-2-evidence/booked-label-check.cjs
set +e
PLAN_UNSAFE=1 node notes/wp6-2-evidence/plan-page-check.cjs > notes/wp6-2-evidence/ownership-negative.log 2>&1
code=$?
set -e
if [[ $code -eq 0 ]];then echo 'FAIL missing ownership guard undetected';exit 1;fi
echo "PASS process-only plan ownership mutation failed as expected ($code); shared source unchanged"
