#!/usr/bin/env bash
set -euo pipefail
cd /mnt/d/Project/LoopBase
classpath="backend/target/classes"
while IFS= read -r jar;do classpath="$classpath:$jar";done < <(find -L /home/hermes/.m2/repository/com/fasterxml/jackson/core -name '*.jar' | sort)
java -cp "$classpath" notes/wp4-2-evidence/QuoteStorageCheck.java
