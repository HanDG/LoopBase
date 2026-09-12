package com.loopbase.kernel.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;

/** 管理员登录确认事务（login_confirmation 表，§8a）。同身份至多一个待确认事务由服务层承载（v7 ⑮）。 */
@TableName("login_confirmation")
public class LoginConfirmation {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long adminIdentityId;

    private Long expectedWechatCredentialId;

    private String pcAttemptId;

    private String codeHash;

    private OffsetDateTime expiresAt;

    /** 发起事务内同签的受限会话行（M1 修复 P1：complete 只接受该绑定会话；存量 NULL = 未绑定，不匹配即拒）。 */
    private Long restrictedSessionId;

    private Integer failCount;

    private LoginConfirmationStatus status;

    private OffsetDateTime createdAt;

    private OffsetDateTime confirmedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getAdminIdentityId() {
        return adminIdentityId;
    }

    public void setAdminIdentityId(Long adminIdentityId) {
        this.adminIdentityId = adminIdentityId;
    }

    public Long getExpectedWechatCredentialId() {
        return expectedWechatCredentialId;
    }

    public void setExpectedWechatCredentialId(Long expectedWechatCredentialId) {
        this.expectedWechatCredentialId = expectedWechatCredentialId;
    }

    public String getPcAttemptId() {
        return pcAttemptId;
    }

    public void setPcAttemptId(String pcAttemptId) {
        this.pcAttemptId = pcAttemptId;
    }

    public String getCodeHash() {
        return codeHash;
    }

    public void setCodeHash(String codeHash) {
        this.codeHash = codeHash;
    }

    public OffsetDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(OffsetDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Long getRestrictedSessionId() {
        return restrictedSessionId;
    }

    public void setRestrictedSessionId(Long restrictedSessionId) {
        this.restrictedSessionId = restrictedSessionId;
    }

    public Integer getFailCount() {
        return failCount;
    }

    public void setFailCount(Integer failCount) {
        this.failCount = failCount;
    }

    public LoginConfirmationStatus getStatus() {
        return status;
    }

    public void setStatus(LoginConfirmationStatus status) {
        this.status = status;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getConfirmedAt() {
        return confirmedAt;
    }

    public void setConfirmedAt(OffsetDateTime confirmedAt) {
        this.confirmedAt = confirmedAt;
    }
}
