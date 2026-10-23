package com.loopbase.kernel.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;

/** 会话（session 表）。kind 三值域（D2：PLATFORM / PLATFORM_ADMIN / TENANT）；restricted 为会话级受限标记（v19，唯一产生场景 = 管理员 PC 登录发起）。 */
@TableName("session")
public class Session {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String tokenHash;

    private Long identityId;

    private SessionKind kind;

    private Boolean restricted;

    /** 仅 TENANT 会话携带；PLATFORM / PLATFORM_ADMIN 为 null。 */
    private Long tenantId;

    /** 仅 TENANT 会话携带；PLATFORM / PLATFORM_ADMIN 为 null。 */
    private RoleType roleType;

    private Long roleVersion;

    private Long tenantVersion;

    private SessionChannel channel;

    /** MINIAPP 通道签发时冻结的 openid（服务端置换，§8a v10 确认凭证解析载体）；PC 会话为 null。 */
    private String openid;
    private Long authorizationId;
    private Long authorizationVersion;

    public Long getAuthorizationId() { return authorizationId; }
    public void setAuthorizationId(Long value) { authorizationId=value; }
    public Long getAuthorizationVersion() { return authorizationVersion; }
    public void setAuthorizationVersion(Long value) { authorizationVersion=value; }

    private OffsetDateTime expiresAt;

    private Boolean revoked;

    private OffsetDateTime revokedAt;

    private OffsetDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    public Long getIdentityId() {
        return identityId;
    }

    public void setIdentityId(Long identityId) {
        this.identityId = identityId;
    }

    public SessionKind getKind() {
        return kind;
    }

    public void setKind(SessionKind kind) {
        this.kind = kind;
    }

    public Boolean getRestricted() {
        return restricted;
    }

    public void setRestricted(Boolean restricted) {
        this.restricted = restricted;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public RoleType getRoleType() {
        return roleType;
    }

    public void setRoleType(RoleType roleType) {
        this.roleType = roleType;
    }

    public Long getRoleVersion() {
        return roleVersion;
    }

    public void setRoleVersion(Long roleVersion) {
        this.roleVersion = roleVersion;
    }

    public Long getTenantVersion() {
        return tenantVersion;
    }

    public void setTenantVersion(Long tenantVersion) {
        this.tenantVersion = tenantVersion;
    }

    public SessionChannel getChannel() {
        return channel;
    }

    public void setChannel(SessionChannel channel) {
        this.channel = channel;
    }

    public String getOpenid() {
        return openid;
    }

    public void setOpenid(String openid) {
        this.openid = openid;
    }

    public OffsetDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(OffsetDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Boolean getRevoked() {
        return revoked;
    }

    public void setRevoked(Boolean revoked) {
        this.revoked = revoked;
    }

    public OffsetDateTime getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(OffsetDateTime revokedAt) {
        this.revokedAt = revokedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
