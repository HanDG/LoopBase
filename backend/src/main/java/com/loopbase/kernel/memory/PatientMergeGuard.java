package com.loopbase.kernel.memory;

import com.loopbase.kernel.identity.port.IdentityMergeGuard;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class PatientMergeGuard implements IdentityMergeGuard {
    private final JdbcTemplate db;
    public PatientMergeGuard(JdbcTemplate db) { this.db = db; }
    @Override
    public boolean hasBusinessData(long identityId) {
        return Boolean.TRUE.equals(db.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM clinic_patient WHERE identity_id=?) OR EXISTS(SELECT 1 FROM patient_access_grant WHERE viewer_identity_id=?)", Boolean.class, identityId,identityId));
    }
}
