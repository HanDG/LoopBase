#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
for file in \
 notes/wp3-2-evidence/member-home-page-check.cjs \
 notes/wp3-2-evidence/member-points-page-check.cjs \
 notes/wp4-1-evidence/exchange-regression.cjs \
 notes/wp5-3-evidence/notice-page-check.cjs \
 notes/wp6-1-evidence/appointment-page-check.cjs \
 notes/wp6-2-evidence/plan-page-check.cjs;do
 echo "CHECK $file"
 node "$file"
done
node notes/wp4-1-evidence/regression.cjs
node notes/t7-evidence/t7-miniapp-state-check.js
node notes/t7-evidence/t7-pc-poll-check.js
echo 'PASS current request/member-read callers and T7/T10 boundaries; historical harness files unchanged.'
