package com.loopbase.kernel.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;

/** 微信凭证（wechat_credential 表）。同身份每应用至多一条 active；UNBOUND 为解绑留痕行。 */
@TableName("wechat_credential")
public class WechatCredential {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long identityId;

    private WechatApplication application;

    private String openid;

    private String unionid;

    private CredentialStatus status;

    private OffsetDateTime boundAt;

    private OffsetDateTime unboundAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getIdentityId() {
        return identityId;
    }

    public void setIdentityId(Long identityId) {
        this.identityId = identityId;
    }

    public WechatApplication getApplication() {
        return application;
    }

    public void setApplication(WechatApplication application) {
        this.application = application;
    }

    public String getOpenid() {
        return openid;
    }

    public void setOpenid(String openid) {
        this.openid = openid;
    }

    public String getUnionid() {
        return unionid;
    }

    public void setUnionid(String unionid) {
        this.unionid = unionid;
    }

    public CredentialStatus getStatus() {
        return status;
    }

    public void setStatus(CredentialStatus status) {
        this.status = status;
    }

    public OffsetDateTime getBoundAt() {
        return boundAt;
    }

    public void setBoundAt(OffsetDateTime boundAt) {
        this.boundAt = boundAt;
    }

    public OffsetDateTime getUnboundAt() {
        return unboundAt;
    }

    public void setUnboundAt(OffsetDateTime unboundAt) {
        this.unboundAt = unboundAt;
    }
}
