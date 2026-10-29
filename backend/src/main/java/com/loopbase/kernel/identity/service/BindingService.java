package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.CredentialStatus;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.IdentityStatus;
import com.loopbase.kernel.identity.domain.Role;
import com.loopbase.kernel.identity.domain.RoleStatus;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.domain.Tenant;
import com.loopbase.kernel.identity.domain.TenantStatus;
import com.loopbase.kernel.identity.domain.WechatApplication;
import com.loopbase.kernel.identity.domain.WechatCredential;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.mapper.RoleMapper;
import com.loopbase.kernel.identity.mapper.TenantMapper;
import com.loopbase.kernel.identity.mapper.WechatCredentialMapper;
import com.loopbase.kernel.identity.port.MiniappSessionExchange;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 小程序绑定与登录服务（计划 T5 / 规格 §5 绑定唯一顺序 + §6.4 事务伪代码 + D2 会话签发）。
 *
 * <p>loginByCode（已绑定微信换会话）：exchange → 按 (MINIAPP, openid) 查 active 凭证 →
 * 空则 UNBOUND → 锁 identity 行锁内重验非 MERGED → 消费该身份手机号 PENDING 邀请（D5②，
 * 重新入职路径）→ 签发 MINIAPP 渠道会话。kind 一律平台级（D2）：有 active grant →
 * PLATFORM_ADMIN，否则 PLATFORM——无论有无商户角色（TENANT 只能经 select-tenant 换发，T9）。
 *
 * <p>bindByCodeAndPhone（§6.4 单请求单事务）：exchange（openid 冻结）→ locateOrCreateByPhone
 * （③手机号声明定位）→ 锁 identity 行锁内重验非 MERGED（身份行锁协议 v3.1，与 T15 合并同协议）
 * → classify → OPENID_CONFLICT / REPLACE / ADD / MERGED 统一拒绝（不泄露类别；凭证零变化、
 * 不签发会话）→ FIRST_BIND / NO_CHANGE 消费 PENDING 邀请 → 写凭证（仅 FIRST_BIND）+
 * 签发会话。并发冲突（两个 active 部分唯一索引）捕获 DuplicateKeyException 收敛为拒绝——
 * 一笔成功、另一笔拒绝，不留半绑定。
 *
 * <p>手机号仅声明（§3a）：不验证持有权——无凭证身份信任首次填写者认领。
 */
@Service
public class BindingService {

    private static final Logger log = LoggerFactory.getLogger(BindingService.class);

    /** 锁后手机号不匹配时的定位重试上限（超过即按统一拒绝收口——正常交错一轮即收敛）。 */
    private static final int MAX_LOCATE_ATTEMPTS = 3;

    /** §5 D6 绑定分类：纯函数（MERGED 防御由单测构造输入断言——v1 手机号路径结构性满足）。 */
    enum BindingClass {
        FIRST_BIND, NO_CHANGE, OPENID_CONFLICT, REPLACE, ADD, MERGED_IDENTITY
    }

    /** classify 输入：锁内读到的全部判定依据。 */
    record ClassificationInput(
            String identityStatus,
            Long identityId,
            String openid,
            WechatCredential openidOwner,      // (MINIAPP, openid) 的 active 凭证（可能属他身份）
            WechatCredential identityMiniapp,  // 该身份的 active MINIAPP 凭证（可能不同 openid）
            boolean hasOtherAppActive) {        // 该身份另有 OFFICE_ACCOUNT active 凭证
    }

    /** 端点响应载荷：控制器组装 JSON，firstBind/openid 供告警与测试断言。 */
    public record BindingResult(
            String token,
            SessionKind kind,
            Long identityId,
            String phone,
            String openid,
            boolean firstBind,
            List<MerchantSummary> merchants) {
    }

    /** merchants 概要（T5 最小实现；T9 select-tenant 细化）。 */
    public record MerchantSummary(Long tenantId, String tenantName, RoleType roleType) {
    }

    private final MiniappSessionExchange exchange;
    private final IdentityService identityService;
    private final CredentialService credentialService;
    private final IdentityMapper identityMapper;
    private final WechatCredentialMapper credentialMapper;
    private final RoleMapper roleMapper;
    private final TenantMapper tenantMapper;
    private final PlatformAdminGrantService grantService;
    private final InvitationService invitationService;
    private final SessionService sessionService;

    public BindingService(MiniappSessionExchange exchange, IdentityService identityService,
                          CredentialService credentialService, IdentityMapper identityMapper,
                          WechatCredentialMapper credentialMapper, RoleMapper roleMapper,
                          TenantMapper tenantMapper, PlatformAdminGrantService grantService,
                          InvitationService invitationService, SessionService sessionService) {
        this.exchange = exchange;
        this.identityService = identityService;
        this.credentialService = credentialService;
        this.identityMapper = identityMapper;
        this.credentialMapper = credentialMapper;
        this.roleMapper = roleMapper;
        this.tenantMapper = tenantMapper;
        this.grantService = grantService;
        this.invitationService = invitationService;
        this.sessionService = sessionService;
    }

    /**
     * 已绑定微信登录换会话（D2）：无凭证 → UnboundException（控制器 403 UNBOUND）。
     * NO_CHANGE 语义但无须分类——重登对凭证零变化；身份手机号上的 PENDING 邀请照常消费（D5②）。
     * 锁后重验凭证前提：并发解绑在锁窗口内提交后，锁前读到的 ACTIVE 已过时——
     * 重查确认仍 active 且仍指向本身份，否则按未绑定拒绝（不签发）。
     */
    @Transactional
    public BindingResult loginByCode(String code) {
        MiniappSessionExchange.Session session = exchange.exchange(code);
        String openid = session.openid();
        // 锁前定位：openid → 身份（仅为取得锁目标，状态不作决策依据）
        WechatCredential credential = credentialService
                .findActiveByAppAndOpenid(WechatApplication.MINIAPP, openid)
                .orElseThrow(() -> new UnboundException("微信未绑定"));
        Identity identity = lockIdentityAndVerify(credential.getIdentityId());
        WechatCredential current = credentialService
                .findActiveByAppAndOpenid(WechatApplication.MINIAPP, openid)
                .orElseThrow(() -> new UnboundException("微信已解绑（并发）"));
        if (!current.getIdentityId().equals(identity.getId())) {
            throw new UnboundException("openid 已改指他身份（并发）: " + openid);
        }
        invitationService.consumePendingFor(identity.getId(), identity.getPhone());
        return issueBindingResult(identity, openid, false);
    }

    /**
     * 绑定 / 重绑入口（§6.4 伪代码逐句落位）。分类拒绝抛 BindingRejectedException，
     * 事务回滚保证凭证零变化、邀请零消费、会话零签发。
     * 锁内重验全部决策前提：status、手机号归属（并发换号提交后旧号已释放 → 重试定位，
     * 旧号此刻自由 → 新建身份，openid 不得落到已换号的原身份）、凭证形态（classify 查询均在锁后）。
     */
    @Transactional
    public BindingResult bindByCodeAndPhone(String code, String phone) {
        MiniappSessionExchange.Session session = exchange.exchange(code);
        String openid = session.openid();
        for (int attempt = 1; ; attempt++) {
            Identity located = identityService.locateOrCreateByPhone(phone);
            // 身份行锁（v3.1）：防 T15 合并 / T14 解绑换号交错
            String statusAfterLock = identityMapper.lockStatusById(located.getId());
            Identity identity = identityMapper.selectById(located.getId());
            if (identity == null) {
                throw new BindingRejectedException(BindingRejectedException.Reason.MERGED_IDENTITY,
                        "身份行已消失（合并删行）: identityId=" + located.getId());
            }
            if (!phone.equals(identity.getPhone())) {
                // 锁前定位过时：并发换号已提交——重试（下一轮旧号定位为空 → 新建身份）
                if (attempt >= MAX_LOCATE_ATTEMPTS) {
                    throw new BindingRejectedException(BindingRejectedException.Reason.RETRY_EXHAUSTED,
                            "并发换号交错，定位重试用尽: phone=" + phone);
                }
                continue;
            }
            return bindLockedIdentity(identity, statusAfterLock, openid, session.unionid());
        }
    }

    /** 锁内分类与写入（bindByCodeAndPhone 的锁后部分）：三凭证查询均在锁内。 */
    private BindingResult bindLockedIdentity(Identity identity, String statusAfterLock,
                                             String openid, String unionid) {
        BindingClass bindingClass = classify(new ClassificationInput(
                statusAfterLock, identity.getId(), openid,
                credentialService.findActiveByAppAndOpenid(WechatApplication.MINIAPP, openid).orElse(null),
                credentialService.findActiveByIdentityAndApp(identity.getId(), WechatApplication.MINIAPP).orElse(null),
                credentialService.findActiveByIdentityAndApp(identity.getId(), WechatApplication.OFFICE_ACCOUNT).isPresent()));
        switch (bindingClass) {
            case MERGED_IDENTITY -> throw new BindingRejectedException(
                    BindingRejectedException.Reason.MERGED_IDENTITY,
                    "身份已合并: identityId=" + identity.getId());
            case OPENID_CONFLICT -> throw new BindingRejectedException(
                    BindingRejectedException.Reason.OPENID_CONFLICT,
                    "openid 已属其他身份: openid=" + openid);
            case REPLACE -> throw new BindingRejectedException(
                    BindingRejectedException.Reason.REPLACE,
                    "身份已有小程序凭证，换绑需管理员裁决: identityId=" + identity.getId());
            case ADD -> throw new BindingRejectedException(
                    BindingRejectedException.Reason.ADD,
                    "身份已有其他应用 active 凭证，多凭证属 v2+: identityId=" + identity.getId());
            case FIRST_BIND -> {
                invitationService.consumePendingFor(identity.getId(), identity.getPhone());
                WechatCredential credential = new WechatCredential();
                credential.setIdentityId(identity.getId());
                credential.setApplication(WechatApplication.MINIAPP);
                credential.setOpenid(openid);
                credential.setUnionid(unionid);
                credential.setStatus(CredentialStatus.ACTIVE);
                try {
                    credentialMapper.insert(credential);
                } catch (DuplicateKeyException e) {
                    // 并发收口：另一笔已按同 openid 或同身份插入 active 凭证——本笔拒绝，回滚邀请消费
                    log.warn("并发绑定冲突回滚: identityId={}, openid={}", identity.getId(), openid);
                    throw new BindingRejectedException(BindingRejectedException.Reason.OPENID_CONFLICT,
                            "并发绑定冲突，一笔已成功");
                }
                return issueBindingResult(identity, openid, true);
            }
            case NO_CHANGE -> {
                // 重登语义：凭证零变化（openid 相同），消费身份手机号 PENDING 邀请（D5②）后直接签发
                invitationService.consumePendingFor(identity.getId(), identity.getPhone());
                return issueBindingResult(identity, openid, false);
            }
        }
        throw new IllegalStateException("不可达分类: " + bindingClass);
    }

    /**
     * §5 D6 分类序（纯函数，可单测）：MERGED → miniappCred 同 openid → openid 属他身份 →
     * miniappCred 异 openid → 他应用 active → FIRST_BIND。v1 手机号路径下 MERGED 结构性
     * 不可达（locateOrCreateByPhone 定位口径排除 MERGED），判定保留为防御（D6 冻结项）。
     */
    static BindingClass classify(ClassificationInput input) {
        // MERGED 或行不存在（合并删行语义 v3.1，lockStatusById 返回 null）均拒绝
        if (!IdentityStatus.ACTIVE.name().equals(input.identityStatus())) {
            return BindingClass.MERGED_IDENTITY;
        }
        WechatCredential mine = input.identityMiniapp();
        if (mine != null && mine.getOpenid().equals(input.openid())) {
            return BindingClass.NO_CHANGE;
        }
        WechatCredential owner = input.openidOwner();
        if (owner != null && !owner.getIdentityId().equals(input.identityId())) {
            return BindingClass.OPENID_CONFLICT;
        }
        if (owner != null) {
            // openid 属本身份（owner.identityId == identityId）——同 openid 重登
            return BindingClass.NO_CHANGE;
        }
        if (mine != null) {
            return BindingClass.REPLACE;
        }
        if (input.hasOtherAppActive()) {
            return BindingClass.ADD;
        }
        return BindingClass.FIRST_BIND;
    }

    /** 锁 identity 行并重验非 MERGED（登录路径共用；合并终态身份不可登录）。 */
    private Identity lockIdentityAndVerify(Long identityId) {
        String status = identityMapper.lockStatusById(identityId);
        if (IdentityStatus.MERGED.name().equals(status)) {
            throw new UnboundException("身份已合并，不可登录");
        }
        Identity identity = identityMapper.selectById(identityId);
        if (identity == null) {
            throw new UnboundException("身份不存在: " + identityId);
        }
        return identity;
    }

    /** 签发平台级会话（D2）并组装响应（merchants 概要）。 */
    private BindingResult issueBindingResult(Identity identity, String openid, boolean firstBind) {
        SessionKind kind = sessionService.miniappAdminEnabled() && grantService.hasActiveGrant(identity.getId())
                ? SessionKind.PLATFORM_ADMIN : SessionKind.PLATFORM;
        SessionService.IssuedSession issued = sessionService.issue(new SessionService.IssueSpec(
                identity.getId(), kind, false, null, null, null, null, SessionChannel.MINIAPP,
                openid));
        return new BindingResult(issued.token(), kind, identity.getId(), identity.getPhone(),
                openid, firstBind, merchantsOf(identity.getId()));
    }

    /** active 角色 × 租户名概要，按 tenantId 升序（T5 最小实现）。 */
    private List<MerchantSummary> merchantsOf(Long identityId) {
        List<Role> roles = roleMapper.selectList(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, identityId)
                .in(Role::getRoleType, RoleType.OWNER, RoleType.FRONTDESK)
                .eq(Role::getStatus, RoleStatus.ACTIVE)
                .orderByAsc(Role::getTenantId));
        List<MerchantSummary> merchants = new ArrayList<>(roles.size());
        for (Role role : roles) {
            Tenant tenant = tenantMapper.selectById(role.getTenantId());
            if (tenant != null && tenant.getStatus() == TenantStatus.ACTIVE) {
                merchants.add(new MerchantSummary(tenant.getId(), tenant.getName(), role.getRoleType()));
            }
        }
        return merchants;
    }
}
