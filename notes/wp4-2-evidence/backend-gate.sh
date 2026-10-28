#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
# Preserve the CRLF historical gate; only normalize its shell copy and retain the repository root.
python3 - <<'PY'
from pathlib import Path
source=Path('scripts/backend-pg-tests.sh').read_text()
source=source.replace('ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"','ROOT="/mnt/d/Project/LoopBase"')
assert 'ROOT="/mnt/d/Project/LoopBase"' in source
Path('/tmp/loopbase-wp42-backend-gate.sh').write_text(source)
PY
bash /tmp/loopbase-wp42-backend-gate.sh
