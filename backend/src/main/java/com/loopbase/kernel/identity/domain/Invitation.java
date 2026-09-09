package com.loopbase.kernel.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;

/**
 * 商户邀请（invitation 表，v19 收录——取代已删除的 sms_code）。单次消费、永不复活（§4）。
 * roleType 值域本切片仅 FRONTDESK（D17：老板角色唯一来源 = 管理员直接物化，永不经邀请；
 * DDL ck_invitation_role_type 收紧）；invalidateReason 仅 status = INVALIDATED 行携带。
 */
@TableName("invitation")
public class Invitation {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long tenantId;

    private String phone;

    private RoleType roleType;

    private InvitationStatus status;

    private InvitationInvalidateReason invalidateReason;

    private Long createdByIdentityId;

    private OffsetDateTime createdAt;

    private OffsetDateTime consumedAt;

    private Long consumedByIdentityId;

    private OffsetDateTime invalidatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public RoleType getRoleType() {
        return roleType;
    }

    public void setRoleType(RoleType roleType) {
        this.roleType = roleType;
    }

    public InvitationStatus getStatus() {
        return status;
    }

    public void setStatus(InvitationStatus status) {
        this.status = status;
    }

    public InvitationInvalidateReason getInvalidateReason() {
        return invalidateReason;
    }

    public void setInvalidateReason(InvitationInvalidateReason invalidateReason) {
        this.invalidateReason = invalidateReason;
    }

    public Long getCreatedByIdentityId() {
        return createdByIdentityId;
    }

    public void setCreatedByIdentityId(Long createdByIdentityId) {
        this.createdByIdentityId = createdByIdentityId;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getConsumedAt() {
        return consumedAt;
    }

    public void setConsumedAt(OffsetDateTime consumedAt) {
        this.consumedAt = consumedAt;
    }

    public Long getConsumedByIdentityId() {
        return consumedByIdentityId;
    }

    public void setConsumedByIdentityId(Long consumedByIdentityId) {
        this.consumedByIdentityId = consumedByIdentityId;
    }

    public OffsetDateTime getInvalidatedAt() {
        return invalidatedAt;
    }

    public void setInvalidatedAt(OffsetDateTime invalidatedAt) {
        this.invalidatedAt = invalidatedAt;
    }
}
