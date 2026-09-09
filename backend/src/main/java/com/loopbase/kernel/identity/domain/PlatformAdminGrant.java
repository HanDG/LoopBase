package com.loopbase.kernel.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;

/** 平台管理员授权的唯一权威关系（platform_admin_grant 表，v9）。表空 = bootstrap 可执行的唯一条件（§8）。 */
@TableName("platform_admin_grant")
public class PlatformAdminGrant {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long granteeIdentityId;

    /** 表示空间分离（v7）：SYSTEM_BOOTSTRAP ⇒ grantorIdentityId 为 null；NATURAL_IDENTITY ⇒ 非空（ck_grant_grantor）。 */
    private GrantorKind grantorKind;

    private Long grantorIdentityId;

    private GrantStatus status;

    private OffsetDateTime grantedAt;

    private OffsetDateTime revokedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getGranteeIdentityId() {
        return granteeIdentityId;
    }

    public void setGranteeIdentityId(Long granteeIdentityId) {
        this.granteeIdentityId = granteeIdentityId;
    }

    public GrantorKind getGrantorKind() {
        return grantorKind;
    }

    public void setGrantorKind(GrantorKind grantorKind) {
        this.grantorKind = grantorKind;
    }

    public Long getGrantorIdentityId() {
        return grantorIdentityId;
    }

    public void setGrantorIdentityId(Long grantorIdentityId) {
        this.grantorIdentityId = grantorIdentityId;
    }

    public GrantStatus getStatus() {
        return status;
    }

    public void setStatus(GrantStatus status) {
        this.status = status;
    }

    public OffsetDateTime getGrantedAt() {
        return grantedAt;
    }

    public void setGrantedAt(OffsetDateTime grantedAt) {
        this.grantedAt = grantedAt;
    }

    public OffsetDateTime getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(OffsetDateTime revokedAt) {
        this.revokedAt = revokedAt;
    }
}
