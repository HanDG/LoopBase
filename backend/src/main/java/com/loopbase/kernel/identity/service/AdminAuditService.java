package com.loopbase.kernel.identity.service;

import com.loopbase.kernel.identity.domain.AdminAudit;
import com.loopbase.kernel.identity.domain.AdminAuditOpCode;
import com.loopbase.kernel.identity.domain.AdminOperatorKind;
import com.loopbase.kernel.identity.domain.AuditScope;
import com.loopbase.kernel.identity.mapper.AdminAuditMapper;
import org.springframework.stereotype.Service;

/**
 * 管理审计 append-only 基座（计划 T4，§4a）：只 INSERT，不提供任何 UPDATE/DELETE 入口
 * （表注释即纪律）；bootstrap/授予/停用即有审计行，后续任务的操作域按 op_code 扩展。
 *
 * <p>平台级操作必须携带受影响租户清单（affectedTenantIds = 目标身份全部商户角色关系
 * 所在租户，去重）；裁决类证据描述（evidence_type/evidence_description）随 T12+ 裁决操作补。
 */
@Service
public class AdminAuditService {

    private final AdminAuditMapper auditMapper;

    public AdminAuditService(AdminAuditMapper auditMapper) {
        this.auditMapper = auditMapper;
    }

    /** 记录一条管理审计（随调用方事务提交；受影响租户清单可空数组，不可省略语义由调用方保证）。 */
    public void record(AuditScope scope, AdminAuditOpCode opCode, AdminOperatorKind operatorKind,
                       Long operatorIdentityId, Long targetIdentityId,
                       Long[] affectedTenantIds, String paramsSummary) {
        AdminAudit row = new AdminAudit();
        row.setScope(scope);
        row.setOpCode(opCode.name());
        row.setOperatorKind(operatorKind);
        row.setOperatorIdentityId(operatorIdentityId);
        row.setTargetIdentityId(targetIdentityId);
        row.setAffectedTenantIds(affectedTenantIds == null ? new Long[0] : affectedTenantIds);
        row.setParamsSummary(paramsSummary);
        auditMapper.insert(row);
    }

    /**
     * 记一条租户级操作审计（§4a：一律显式 target tenant——targetTenantId 必填）。
     * 操作人恒为自然身份（IDENTITY）；受影响租户清单 = 目标租户自身。
     */
    public void recordTenantTarget(AuditScope scope, AdminAuditOpCode opCode,
                                   Long operatorIdentityId, Long targetTenantId,
                                   Long targetIdentityId, String paramsSummary) {
        AdminAudit row = new AdminAudit();
        row.setScope(scope);
        row.setOpCode(opCode.name());
        row.setOperatorKind(AdminOperatorKind.IDENTITY);
        row.setOperatorIdentityId(operatorIdentityId);
        row.setTargetTenantId(targetTenantId);
        row.setTargetIdentityId(targetIdentityId);
        row.setAffectedTenantIds(targetTenantId == null ? new Long[0] : new Long[] {targetTenantId});
        row.setParamsSummary(paramsSummary);
        auditMapper.insert(row);
    }
}
