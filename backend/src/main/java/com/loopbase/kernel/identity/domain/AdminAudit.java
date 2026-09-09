package com.loopbase.kernel.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.loopbase.kernel.identity.mapper.LongArrayTypeHandler;
import java.time.OffsetDateTime;

/**
 * 管理审计（admin_audit 表，append-only：应用层只 INSERT 不 UPDATE/DELETE 纪律，§4a）。
 * 平台级操作必须展开记录全部受影响租户清单（affectedTenantIds）。
 */
@TableName(value = "admin_audit", autoResultMap = true)
public class AdminAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    private AdminOperatorKind operatorKind;

    private Long operatorIdentityId;

    private AuditScope scope;

    private String opCode;

    private Long targetTenantId;

    /** bigint[] 列（受影响租户清单，平台级操作必填语义由写入方保证）。 */
    @TableField(typeHandler = LongArrayTypeHandler.class)
    private Long[] affectedTenantIds;

    private Long targetIdentityId;

    private String paramsSummary;

    private String evidenceType;

    private String evidenceDescription;

    private OffsetDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public AdminOperatorKind getOperatorKind() {
        return operatorKind;
    }

    public void setOperatorKind(AdminOperatorKind operatorKind) {
        this.operatorKind = operatorKind;
    }

    public Long getOperatorIdentityId() {
        return operatorIdentityId;
    }

    public void setOperatorIdentityId(Long operatorIdentityId) {
        this.operatorIdentityId = operatorIdentityId;
    }

    public AuditScope getScope() {
        return scope;
    }

    public void setScope(AuditScope scope) {
        this.scope = scope;
    }

    public String getOpCode() {
        return opCode;
    }

    public void setOpCode(String opCode) {
        this.opCode = opCode;
    }

    public Long getTargetTenantId() {
        return targetTenantId;
    }

    public void setTargetTenantId(Long targetTenantId) {
        this.targetTenantId = targetTenantId;
    }

    public Long[] getAffectedTenantIds() {
        return affectedTenantIds;
    }

    public void setAffectedTenantIds(Long[] affectedTenantIds) {
        this.affectedTenantIds = affectedTenantIds;
    }

    public Long getTargetIdentityId() {
        return targetIdentityId;
    }

    public void setTargetIdentityId(Long targetIdentityId) {
        this.targetIdentityId = targetIdentityId;
    }

    public String getParamsSummary() {
        return paramsSummary;
    }

    public void setParamsSummary(String paramsSummary) {
        this.paramsSummary = paramsSummary;
    }

    public String getEvidenceType() {
        return evidenceType;
    }

    public void setEvidenceType(String evidenceType) {
        this.evidenceType = evidenceType;
    }

    public String getEvidenceDescription() {
        return evidenceDescription;
    }

    public void setEvidenceDescription(String evidenceDescription) {
        this.evidenceDescription = evidenceDescription;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
