package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.CredentialStatus;
import com.loopbase.kernel.identity.domain.WechatApplication;
import com.loopbase.kernel.identity.domain.WechatCredential;
import com.loopbase.kernel.identity.mapper.WechatCredentialMapper;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * 凭证查询服务（计划 T3 / 身份规格 §9 凭证不变量——查询部分）：供绑定流（T5）与
 * 登录分类读取 active 微信凭证；解绑（T14）另行扩展。
 *
 * <p>两条查询各由 active 部分唯一索引保证至多一行：同身份每应用至多一条 active
 * （uk_credential_identity_app_active）；(应用, openid) 在 active 凭证中唯一
 * （uk_credential_app_openid_active）。UNBOUND 留痕行不命中、不阻塞重绑。
 */
@Service
public class CredentialService {

    private final WechatCredentialMapper credentialMapper;

    public CredentialService(WechatCredentialMapper credentialMapper) {
        this.credentialMapper = credentialMapper;
    }

    /** 按身份 × 应用查 active 凭证（同应用重绑前检查 / 会话签发读身份凭证）。 */
    public Optional<WechatCredential> findActiveByIdentityAndApp(Long identityId,
                                                                 WechatApplication application) {
        return Optional.ofNullable(credentialMapper.selectOne(Wrappers.<WechatCredential>lambdaQuery()
                .eq(WechatCredential::getIdentityId, identityId)
                .eq(WechatCredential::getApplication, application)
                .eq(WechatCredential::getStatus, CredentialStatus.ACTIVE)));
    }

    /** 按应用 × openid 查 active 凭证（openid → 身份 的登录定位路径）。 */
    public Optional<WechatCredential> findActiveByAppAndOpenid(WechatApplication application,
                                                               String openid) {
        return Optional.ofNullable(credentialMapper.selectOne(Wrappers.<WechatCredential>lambdaQuery()
                .eq(WechatCredential::getApplication, application)
                .eq(WechatCredential::getOpenid, openid)
                .eq(WechatCredential::getStatus, CredentialStatus.ACTIVE)));
    }
}
