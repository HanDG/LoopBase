#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
evidence="$PWD/notes/wp2-2-evidence"
source_file="$PWD/backend/src/main/java/com/loopbase/kernel/identity/service/TenantService.java"
backup="$(mktemp)"
cp "$source_file" "$backup"
before="$(sha256sum "$source_file" | cut -d' ' -f1)"
trap 'cp "$backup" "$source_file"; rm -f "$backup"' EXIT
python3 - "$source_file" <<'PY'
from pathlib import Path
import sys
p=Path(sys.argv[1]);s=p.read_text()
audit='''        // Acquire the audit operator FK before the tenant write lock (member paths lock identity first).
        auditService.recordTenantTarget(AuditScope.TENANT,
                AdminAuditOpCode.TENANT_ENABLE,
                operatorIdentityId, tenantId, null, "tenantId=" + tenantId);
'''
update='''        tenantMapper.update(null, Wrappers.<Tenant>lambdaUpdate()
                .eq(Tenant::getId, tenantId)
                .eq(Tenant::getStatus, TenantStatus.DISABLED)
                .set(Tenant::getStatus, TenantStatus.ACTIVE));
'''
assert s.count(audit+update)==1
p.write_text(s.replace(audit+update,update+audit))
PY
set +e
(cd backend && mvn -ntp test -Dloopbase.postgres.enabled=true '-Dtest=MemberConcurrencyIT#tenantEnableAcquiresOperatorAuditFkBeforeTenantWrite') > "$evidence/enable-old-order-negative.log" 2>&1
old_result=$?
cp "$backup" "$source_file"
MEMBER_UNSAFE_FLOW=1 node notes/wp2-2-evidence/member-page-check.cjs > "$evidence/member-unsafe-flow-negative.log" 2>&1
flow_result=$?
set -e
test "$before" = "$(sha256sum "$source_file" | cut -d' ' -f1)"
test "$old_result" -ne 0
grep -q 'could not obtain lock on row in relation "tenant"' "$evidence/enable-old-order-negative.log"
test "$flow_result" -ne 0
grep -q 'ERR_ASSERTION' "$evidence/member-unsafe-flow-negative.log"
(cd backend && mvn -ntp test -Dloopbase.postgres.enabled=true '-Dtest=MemberConcurrencyIT#tenantEnableAcquiresOperatorAuditFkBeforeTenantWrite') > "$evidence/enable-restored-positive.log" 2>&1
node notes/wp2-2-evidence/member-page-check.cjs > "$evidence/member-restored-positive.log"
printf 'PASS: old enable lock order and removed page ownership both fail; exact source restored (%s); positives pass.\n' "$before"
