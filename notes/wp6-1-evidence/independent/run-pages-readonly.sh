#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
bash notes/wp5-2-evidence/run-pages.sh
node notes/wp5-2-evidence/exchange-page-check.cjs
node notes/wp5-2-evidence/id-page-check.cjs
node notes/wp5-3-evidence/notice-page-check.cjs
node notes/wp5-3-evidence/notice-entry-check.cjs
node notes/t7-evidence/t7-pc-poll-check.js
node notes/wp6-1-evidence/appointment-page-check.cjs
node notes/wp6-1-evidence/home-visit-ownership-check.cjs
set +e
APPOINTMENT_UNSAFE=1 node notes/wp6-1-evidence/appointment-page-check.cjs > /tmp/wp61-independent-20261025/ownership-negative.log 2>&1
code=$?
set -e
if [[ $code -eq 0 ]]; then echo 'FAIL missing flow ownership was undetected';exit 1;fi
echo "PASS process-only ownership mutation failed as expected ($code), shared source unchanged"
