#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
bash notes/wp5-2-evidence/run-pages.sh
node notes/wp5-2-evidence/exchange-page-check.cjs
node notes/wp5-2-evidence/id-page-check.cjs
node notes/wp5-3-evidence/notice-page-check.cjs
node notes/wp5-3-evidence/notice-entry-check.cjs
node notes/t7-evidence/t7-pc-poll-check.js
set +e
NOTICE_UNSAFE=1 node notes/wp5-3-evidence/notice-page-check.cjs > notes/wp5-3-evidence/notice-ownership-negative.log 2>&1
unsafe=$?
set -e
if [[ $unsafe -eq 0 ]]; then echo 'FAIL unsafe notice ownership was not detected'; exit 1; fi
echo "PASS ownership negative control failed as expected (exit $unsafe), production source unchanged."
