#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
evidence=notes/wp4-1-evidence/native
for name in snapshot-before.json snapshot-after.json runtime-proof.json package.log; do
  test ! -e "$evidence/pre-contact-fix-$name"
  cp "$evidence/$name" "$evidence/pre-contact-fix-$name"
done
python3 "$evidence/snapshot.py" before > "$evidence/contact-fix-snapshot-before.log"
tr -d '\r' < "$evidence/update.sh" > /tmp/wp41-contact-fix-update.sh
bash /tmp/wp41-contact-fix-update.sh > "$evidence/contact-fix-restart.log" 2>&1
cat "$evidence/contact-fix-restart.log"
python3 "$evidence/verify.py" > "$evidence/contact-fix-runtime-proof.log"
cat "$evidence/contact-fix-runtime-proof.log"
