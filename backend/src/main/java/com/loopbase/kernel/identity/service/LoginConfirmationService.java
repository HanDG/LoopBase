package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.AdminAuditOpCode;
import com.loopbase.kernel.identity.domain.AdminOperatorKind;
import com.loopbase.kernel.identity.domain.AuditScope;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.IdentityStatus;
import com.loopbase.kernel.identity.domain.LoginConfirmation;
import com.loopbase.kernel.identity.domain.LoginConfirmationStatus;
import com.loopbase.kernel.identity.domain.Session;
import com.loopbase.kernel.identity.domain.SessionChannel;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.domain.WechatApplication;
import com.loopbase.kernel.identity.domain.WechatCredential;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.mapper.LoginConfirmationMapper;
import com.loopbase.kernel.identity.mapper.SessionMapper;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理员 PC 登录确认服务（计划 T6 / 规格 §8a v19.1 + §8 ②受限会话）。
 *
 * <p>发起（{@link #initiatePcLogin}，单事务）：三查（身份 ACTIVE ∧ active grant ∧
 * active 小程序凭证）任一不满足 → 统一拒绝（防枚举，不区分原因）；通过则
 * <b>同一事务内</b>作废该身份既有 PENDING 事务、撤销既有受限会话（单一在途尝试，
 * 旧 PC 轮询 401 收口——不承诺旧 PC 读到作废终态）、创建确认事务（冻结
 * expected_wechat_credential_id + 随机 pc_attempt_id + 码哈希，5 分钟有效）并签发
 * 受限平台会话（PLATFORM + restricted + PC 通道）。确认码明文仅发起结果返回一次。
 *
 * <p>确认（{@link #confirm}，单事务）：仅小程序全权会话（过滤器已裁决通道形态）；
 * 凭证由**会话 openid** 解析（会话行签发时冻结，§8a v10）——四项等值校验
 * （credential.id == expected ∧ credential.identity_id == 管理员身份 ∧ 应用 == 小程序
 * ∧ 事务 PENDING 未过期）全部成立才 CAS 置 CONFIRMED——并发确认仅一笔成功；
 * 码错计失败，3 次即作废（须重新走登录流程）。拒绝（{@link #reject}）同门凭证校验。
 *
 * <p>过期为查询时惰性判定（无后台任务）：PENDING 且过 expires_at → CAS EXPIRED + 审计。
 * 拒绝（v19.1）= 小程序全权会话对本人名下当前 PENDING 原子置 VOIDED（与 PC 主动取消的
 * CANCELLED 区分；终态/不存在 → 无可拒绝项，不迁移状态）。取消 = 受限会话（发起方）
 * 对本人尝试置 CANCELLED，幂等。换发（{@link #complete}）= 仅 CONFIRMED 事务换发
 * PLATFORM_ADMIN 全权会话并撤销受限会话——PC 全权会话的唯一放行门。
 *
 * <p>五态全量审计：发起/确认/拒绝/过期/取消/作废（+换发）全部落 admin_audit。
 *
 * <p>锁序（对称扫描 F4 修复）：全部终态迁移（confirm/reject/cancel/complete 与
 * pendingCard/statusOf 的惰性过期）在写确认行/受限会话行之前先持管理员 identity 行锁
 * （{@link IdentityMapper#lockStatusById}）——与 initiate（identity FOR UPDATE →
 * 作废旧 PENDING + 撤销旧受限会话）单向一致。修复前迁移方先写共享行、再经审计
 * INSERT（或 complete 的换发 session INSERT identity FK）对 identity 行取 FOR KEY
 * SHARE——与 initiate 反序互等成环，PG 死锁检测杀其一（500）。锁只定序不改语义：
 * 状态迁移仍由各自 CAS 裁决（锁内不重验，CAS 谓词即重验）。complete 的 identity 锁
 * 在 grant 域锁**之后**取得——若反序（identity → advisory），与持 advisory 等
 * KEY SHARE 的 grant 域操作（授予/停用的 grantee FK 审计）成新环。
 */
@Service
public class LoginConfirmationService {

    /** 确认码有效期（§8a 冻结：5 分钟）。 */
    public static final Duration CODE_TTL = Duration.ofMinutes(5);

    /** 码错作废阈值（§8a：验证失败 3 次即作废该事务）。 */
    private static final int MAX_CODE_FAILURES = 3;

    /** 发起限流（§8a：同一身份 PC 登录尝试 5 次/小时）。 */
    private static final long HOURLY_ATTEMPT_LIMIT = 5;

    /** 发起结果：确认码明文仅此一次返回（服务端只存哈希）。 */
    public record PcLoginInitiation(
            String token, String attemptId, String confirmCode,
            String phoneTail, OffsetDateTime expiresAt) {
    }

    /** 小程序确认页待确认卡片（尾号 + 发起时间；警示文案由页面承载）。 */
    public record PendingCard(
            String attemptId, String phoneTail,
            OffsetDateTime createdAt, OffsetDateTime expiresAt) {
    }

    /** PC 状态轮询视图。 */
    public record AttemptStatus(String status, OffsetDateTime expiresAt) {
    }

    /** complete 换发结果（全权会话明文 token 仅此一次）。 */
    public record CompletedSession(String token, OffsetDateTime expiresAt) {
    }

    private final LoginConfirmationMapper confirmationMapper;
    private final IdentityMapper identityMapper;
    private final SessionMapper sessionMapper;
    private final CredentialService credentialService;
    private final PlatformAdminGrantService grantService;
    private final SessionService sessionService;
    private final AdminAuditService auditService;
    private final TokenGenerator tokenGenerator;

    public LoginConfirmationService(LoginConfirmationMapper confirmationMapper,
                                    IdentityMapper identityMapper, SessionMapper sessionMapper,
                                    CredentialService credentialService,
                                    PlatformAdminGrantService grantService,
                                    SessionService sessionService,
                                    AdminAuditService auditService,
                                    TokenGenerator tokenGenerator) {
        this.confirmationMapper = confirmationMapper;
        this.identityMapper = identityMapper;
        this.sessionMapper = sessionMapper;
        this.credentialService = credentialService;
        this.grantService = grantService;
        this.sessionService = sessionService;
        this.auditService = auditService;
        this.tokenGenerator = tokenGenerator;
    }

    /**
     * PC 登录发起（仅手机号声明，不构成认证）。三查失败统一抛
     * {@link PcLoginRejectedException}（防枚举）；限流命中抛
     * {@link PcLoginRateLimitedException}。
     *
     * <p>身份行锁（协议 v3.1）：锁前按手机号定位仅为取得锁目标；锁内重验状态并
     * 承载「作废旧 PENDING + 撤销旧受限会话 + 建新事务」——并发发起对同一身份串行化，
     * 「同身份至多一个待确认事务」由此成立（DDL 注释 v7 ⑮）。
     */
    @Transactional
    public PcLoginInitiation initiatePcLogin(String phone) {
        if (!sessionService.miniappAdminEnabled()) throw new PcLoginRejectedException();
        Identity located = identityMapper.selectOne(Wrappers.<Identity>lambdaQuery()
                .eq(Identity::getPhone, phone)
                .eq(Identity::getStatus, IdentityStatus.ACTIVE));
        if (located == null) {
            throw new PcLoginRejectedException();
        }
        String statusAfterLock = identityMapper.lockStatusById(located.getId());
        if (!IdentityStatus.ACTIVE.name().equals(statusAfterLock)) {
            // 锁内重验：并发合并/换号交错 → 与身份不存在同文案拒绝
            throw new PcLoginRejectedException();
        }
        // 锁内重载整行核对手机号（协议 v3.1，同 T5 bind 修复）：并发换号已提交时，
        // 锁前定位的旧号不再属于此身份——旧号发起按统一拒绝收口，不得沿用锁前定位结果
        Identity reloaded = identityMapper.selectById(located.getId());
        if (reloaded == null || !phone.equals(reloaded.getPhone())) {
            throw new PcLoginRejectedException();
        }
        // 三查之二三（锁内读）：active grant + active 小程序凭证（期望凭证即冻结对象）
        if (!grantService.hasActiveGrant(located.getId())) {
            throw new PcLoginRejectedException();
        }
        WechatCredential credential = credentialService
                .findActiveByIdentityAndApp(located.getId(), WechatApplication.MINIAPP)
                .orElseThrow(PcLoginRejectedException::new);

        // 限流（锁内计数，防并发发起双双过限）：近 1 小时已发起（含已作废）达上限 → 429
        Long recentAttempts = confirmationMapper.selectCount(
                Wrappers.<LoginConfirmation>lambdaQuery()
                        .eq(LoginConfirmation::getAdminIdentityId, located.getId())
                        .gt(LoginConfirmation::getCreatedAt, OffsetDateTime.now().minusHours(1)));
        if (recentAttempts != null && recentAttempts >= HOURLY_ATTEMPT_LIMIT) {
            throw new PcLoginRateLimitedException();
        }

        // 同一事务：作废旧 PENDING（审计作废态）+ 撤销旧受限会话（旧 PC 轮询 401 收口）
        for (LoginConfirmation stale : currentPendingList(located.getId())) {
            voidPending(stale, "superseded");
        }
        sessionMapper.update(null, Wrappers.<Session>lambdaUpdate()
                .eq(Session::getIdentityId, located.getId())
                .eq(Session::getRestricted, true)
                .eq(Session::getRevoked, false)
                .set(Session::getRevoked, true)
                .set(Session::getRevokedAt, OffsetDateTime.now()));

        // 受限平台会话（v19 唯一产生场景；权限面 = 仅 status/cancel/complete，过滤器承载）
        SessionService.IssuedSession restricted = sessionService.issue(new SessionService.IssueSpec(
                located.getId(), SessionKind.PLATFORM, true, null, null, null, null,
                SessionChannel.PC, null));

        // 新确认事务：随机不可预测 attemptId + 码哈希 + 5 分钟有效
        String attemptId = tokenGenerator.newToken();
        String confirmCode = tokenGenerator.newConfirmCode();
        LoginConfirmation confirmation = new LoginConfirmation();
        confirmation.setAdminIdentityId(located.getId());
        confirmation.setExpectedWechatCredentialId(credential.getId());
        confirmation.setPcAttemptId(attemptId);
        // M1 修复（Astra P1）：确认尝试与发起它的受限会话同事务持久绑定——complete
        // 只接受该绑定会话（V3 列）；不得以客户端 attemptId 或内存状态代替持久绑定
        confirmation.setRestrictedSessionId(restricted.sessionId());
        confirmation.setCodeHash(tokenGenerator.hash(confirmCode));
        confirmation.setExpiresAt(OffsetDateTime.now().plus(CODE_TTL));
        confirmation.setFailCount(0);
        confirmation.setStatus(LoginConfirmationStatus.PENDING);
        confirmationMapper.insert(confirmation);

        audit(AdminAuditOpCode.LOGIN_CONFIRM_INITIATED, located.getId(),
                "attemptId=" + attemptId + " phone=" + phone);
        return new PcLoginInitiation(restricted.token(), attemptId, confirmCode,
                phoneTail(phone), confirmation.getExpiresAt());
    }

    /** 小程序确认页卡片：本人名下当前待确认事务（惰性过期后无卡片）。 */
    @Transactional
    public Optional<PendingCard> pendingCard(Long sessionIdentityId) {
        LoginConfirmation confirmation = currentPending(sessionIdentityId);
        if (confirmation == null) {
            return Optional.empty();
        }
        identityMapper.lockStatusById(confirmation.getAdminIdentityId()); // F4 锁序：惰性过期写前持 identity 行锁
        confirmation = expireIfDue(confirmation);
        if (confirmation.getStatus() != LoginConfirmationStatus.PENDING) {
            return Optional.empty();
        }
        Identity identity = identityMapper.selectById(confirmation.getAdminIdentityId());
        return Optional.of(new PendingCard(confirmation.getPcAttemptId(),
                phoneTail(identity.getPhone()), confirmation.getCreatedAt(),
                confirmation.getExpiresAt()));
    }

    /**
     * 小程序确认（§8a v10 单次原子消费）：四项等值 + 码校验 + CAS 置 CONFIRMED。
     * 凭证解析入口 = **调用会话的 openid**（会话行签发时冻结，非「身份当前 active 凭证」）——
     * 换绑后旧凭证签发的会话解析不到 active 凭证（openid → 已 UNBOUND）即拒，
     * 新会话解析到的新凭证 id ≠ 发起时冻结的期望 id 同样拒。
     * false = 拒绝（无待确认 / 已过期 / 凭证不符 / 码错 / 并发败者）——不泄露细分原因，
     * 码错与凭证不符均不签发任何会话。并发确认仅一笔成功（CAS 载体）。
     */
    @Transactional
    public boolean confirm(Long sessionIdentityId, String sessionOpenid, String code) {
        LoginConfirmation confirmation = currentPending(sessionIdentityId);
        if (confirmation == null) {
            return false;
        }
        identityMapper.lockStatusById(confirmation.getAdminIdentityId()); // F4 锁序：CAS 前持 identity 行锁
        confirmation = expireIfDue(confirmation);
        if (confirmation.getStatus() != LoginConfirmationStatus.PENDING) {
            return false;
        }
        // 四项等值校验之一二三：**会话 openid** 解析的 active 小程序凭证 == 期望凭证
        // （冻结于发起）∧ 凭证属管理员身份（应用 == 小程序由解析路径承载）。
        // 服务号凭证/已解绑凭证/换绑后旧会话/他身份会话均解析不等值
        Optional<WechatCredential> credential = sessionOpenid == null ? Optional.empty()
                : credentialService.findActiveByAppAndOpenid(WechatApplication.MINIAPP, sessionOpenid);
        if (credential.isEmpty()
                || !credential.get().getId().equals(confirmation.getExpectedWechatCredentialId())
                || !credential.get().getIdentityId().equals(confirmation.getAdminIdentityId())) {
            return false;
        }
        // 码校验（第四项之外独立计）：错则 SQL 侧自增计数（并发错码不丢更新），
        // 满 3 次作废（须重新走登录流程）；过期事务不计码错——过期谓词用 SQL 侧
        // clock_timestamp()（执行时刻求值），不用绑定参数（冻结于语句发出时刻，
        // 见下方 CONFIRMED CAS 处的锚说明）
        if (!tokenGenerator.hash(code).equals(confirmation.getCodeHash())) {
            confirmationMapper.update(null, Wrappers.<LoginConfirmation>lambdaUpdate()
                    .eq(LoginConfirmation::getId, confirmation.getId())
                    .eq(LoginConfirmation::getStatus, LoginConfirmationStatus.PENDING)
                    .apply("expires_at > clock_timestamp()")
                    .setSql("fail_count = COALESCE(fail_count, 0) + 1"));
            LoginConfirmation reloaded = confirmationMapper.selectById(confirmation.getId());
            if (reloaded != null && reloaded.getStatus() == LoginConfirmationStatus.PENDING
                    && reloaded.getFailCount() != null
                    && reloaded.getFailCount() >= MAX_CODE_FAILURES) {
                voidPending(reloaded, "code_fail_limit");
            }
            return false;
        }
        // 第四项 + 原子置已确认：CAS WHERE PENDING ∧ 未过期——并发确认仅一笔成功。
        // 过期判定锚 = 执行时刻（clock_timestamp()，volatile 逐次求值）：READ COMMITTED
        // 下被行锁阻塞的 UPDATE 在锁释放后经 EPQ 对最新行版本重评估 WHERE 谓词，
        // 但不重绑参数——绑定参数（Java 侧 now()）冻结于语句发出时刻，「语句发出时
        // 未过期、排队跨过 expires_at 后执行」将用旧时刻误放行（Sol 修复轮复审 F6
        // 实测证伪旧注释的「TOCTOU 闭合」宣称；回归 expiryAnchorIsExecutionTimeNotStatementStart）
        int updated = confirmationMapper.update(null, Wrappers.<LoginConfirmation>lambdaUpdate()
                .eq(LoginConfirmation::getId, confirmation.getId())
                .eq(LoginConfirmation::getStatus, LoginConfirmationStatus.PENDING)
                .apply("expires_at > clock_timestamp()")
                .set(LoginConfirmation::getStatus, LoginConfirmationStatus.CONFIRMED)
                .set(LoginConfirmation::getConfirmedAt, OffsetDateTime.now()));
        if (updated == 0) {
            return false;
        }
        audit(AdminAuditOpCode.LOGIN_CONFIRM_CONFIRMED, confirmation.getAdminIdentityId(),
                "attemptId=" + confirmation.getPcAttemptId());
        return true;
    }

    /**
     * 小程序拒绝（§8a v19.1）：本人名下当前 PENDING 事务原子置 VOIDED（拒绝即作废，
     * 与 PC 主动取消的 CANCELLED 区分）；无需输码。与 confirm 同门凭证校验
     * （v19.1「凭证校验与确认端点同门」）：会话 openid 解析的 active 小程序凭证 ==
     * 期望凭证才可置 VOIDED——换绑后旧会话/他身份会话不可拒绝他人事务。
     * 终态/不存在 → false（无可拒绝项，不产生任何状态迁移）。拒绝后发起方受限会话
     * 仍有效（PC 可轮询到 VOIDED 终态）。
     */
    @Transactional
    public boolean reject(Long sessionIdentityId, String sessionOpenid) {
        LoginConfirmation confirmation = currentPending(sessionIdentityId);
        if (confirmation == null) {
            return false;
        }
        identityMapper.lockStatusById(confirmation.getAdminIdentityId()); // F4 锁序：CAS 前持 identity 行锁
        confirmation = expireIfDue(confirmation);
        if (confirmation.getStatus() != LoginConfirmationStatus.PENDING) {
            return false;
        }
        // 同门凭证校验（与 confirm 一致）：会话 openid 解析凭证 == 发起时冻结的期望凭证
        Optional<WechatCredential> credential = sessionOpenid == null ? Optional.empty()
                : credentialService.findActiveByAppAndOpenid(WechatApplication.MINIAPP, sessionOpenid);
        if (credential.isEmpty()
                || !credential.get().getId().equals(confirmation.getExpectedWechatCredentialId())
                || !credential.get().getIdentityId().equals(confirmation.getAdminIdentityId())) {
            return false;
        }
        // CAS WHERE PENDING ∧ 未过期——与 confirm 同谓词同锚（clock_timestamp()
        // 执行时刻判定，排队跨过期不误置 VOIDED）
        int updated = confirmationMapper.update(null, Wrappers.<LoginConfirmation>lambdaUpdate()
                .eq(LoginConfirmation::getId, confirmation.getId())
                .eq(LoginConfirmation::getStatus, LoginConfirmationStatus.PENDING)
                .apply("expires_at > clock_timestamp()")
                .set(LoginConfirmation::getStatus, LoginConfirmationStatus.VOIDED));
        if (updated == 0) {
            return false;
        }
        audit(AdminAuditOpCode.LOGIN_CONFIRM_REJECTED, confirmation.getAdminIdentityId(),
                "attemptId=" + confirmation.getPcAttemptId());
        return true;
    }

    /** PC 状态轮询（受限会话）：attemptId 须归属本会话身份且由本会话发起（绑定核对，
     * M1 修复轮 2 Sol P1）；PENDING 过期在此惰性收口。 */
    @Transactional
    public Optional<AttemptStatus> statusOf(Long sessionIdentityId, Long restrictedSessionId,
            String attemptId) {
        LoginConfirmation confirmation = byAttemptId(attemptId);
        if (confirmation == null
                || !confirmation.getAdminIdentityId().equals(sessionIdentityId)
                // M1 修复轮 2（Sol P1）：与 complete 同一绑定核对，闭合在途竞态——
                // 旧会话 A 的请求通过过滤器验证后、新尝试 B 签出后才执行，身份级
                // 归属恒真但 B 绑定 SB ≠ SA → 拒绝；核对在事务执行时刻读 DB，
                // 不信任过滤器验证时刻的快照结论。存量行绑定 NULL 同样拒绝
                || !restrictedSessionId.equals(confirmation.getRestrictedSessionId())) {
            return Optional.empty();
        }
        identityMapper.lockStatusById(sessionIdentityId); // F4 锁序：惰性过期写前持 identity 行锁
        confirmation = expireIfDue(confirmation);
        return Optional.of(new AttemptStatus(confirmation.getStatus().name(),
                confirmation.getExpiresAt()));
    }

    /** PC 发起方取消（受限会话）：本人 PENDING 置 CANCELLED；幂等（终态/不存在/非本
     * 会话发起 → false，绑定核对同 statusOf，M1 修复轮 2 Sol P1）。 */
    @Transactional
    public boolean cancel(Long sessionIdentityId, Long restrictedSessionId, String attemptId) {
        LoginConfirmation confirmation = byAttemptId(attemptId);
        if (confirmation == null
                || !confirmation.getAdminIdentityId().equals(sessionIdentityId)
                // M1 修复轮 2（Sol P1）：在途竞态——A 会话的迟到 cancel 不得取消
                // 并发新尝试 B（B 恰 PENDING，身份级核对拦不住）
                || !restrictedSessionId.equals(confirmation.getRestrictedSessionId())) {
            return false;
        }
        identityMapper.lockStatusById(sessionIdentityId); // F4 锁序：CAS 前持 identity 行锁
        int updated = confirmationMapper.update(null, Wrappers.<LoginConfirmation>lambdaUpdate()
                .eq(LoginConfirmation::getId, confirmation.getId())
                .eq(LoginConfirmation::getStatus, LoginConfirmationStatus.PENDING)
                .set(LoginConfirmation::getStatus, LoginConfirmationStatus.CANCELLED));
        if (updated == 0) {
            return false;
        }
        audit(AdminAuditOpCode.LOGIN_CONFIRM_CANCELLED, confirmation.getAdminIdentityId(),
                "attemptId=" + attemptId);
        return true;
    }

    /**
     * PC 换发全权会话（受限会话）：仅 CONFIRMED 事务放行——且仅该事务发起时同签绑定的
     * 受限会话（restricted_session_id，M1 修复 P1）可换发——签发 PLATFORM_ADMIN 全权
     * 会话（PC 通道）并撤销本受限会话（重放即 401）。empty = 不存在/不归属/未确认/
     * 会话非绑定发起方/授权已失效/并发败者。
     *
     * <p>单次原子消费（Sol 复审 P1 修复）：先入 grant 域串行化临界区（与授予/停用
     * 互斥）锁内重验 active grant——撤权并发窗口内不签发管理员会话；再以受限会话行
     * CAS（revoked false→true ∧ expires_at > clock_timestamp()）为换发门闩：胜者
     * （影响 1 行）才签发全权会话，同一受限 token 并发换发恰一笔成功，败者与重放
     * 均 empty。过期谓词与 T9 轮换撤销 CAS 同锚（执行时刻逐次求值，排队跨过期
     * EPQ 重评估拒收——过滤器校验后恰过期的受限会话不得换发全权会话，Sol P1
     * 同类面）。
     */
    @Transactional
    public Optional<CompletedSession> complete(Long sessionIdentityId, Long restrictedSessionId,
                                               String attemptId) {
        LoginConfirmation confirmation = byAttemptId(attemptId);
        if (confirmation == null
                || !confirmation.getAdminIdentityId().equals(sessionIdentityId)
                || confirmation.getStatus() != LoginConfirmationStatus.CONFIRMED
                // M1 修复（Astra P1）：仅发起事务绑定的受限会话可换发——新尝试 B 的会话
                // 不得完成旧 CONFIRMED 尝试 A；存量行绑定 NULL 同样拒绝（fail-closed）
                || !restrictedSessionId.equals(confirmation.getRestrictedSessionId())) {
            return Optional.empty();
        }
        // grant 域锁（与授予/停用互斥）+ 锁内重验 active grant：本事务持锁期间
        // 任何停用无法提交——重验结果到提交为止稳定
        grantService.lockGrantDomain();
        if (!grantService.hasActiveGrant(sessionIdentityId)) {
            return Optional.empty();
        }
        identityMapper.lockStatusById(sessionIdentityId); // F4 锁序：域锁后、门闩 CAS 前持 identity 行锁（javadoc：不得先于域锁）
        // 单次原子消费门闩：受限会话行 CAS（revoked false→true ∧ 执行时刻未过期）——
        // 胜者换发并撤销（本条 UPDATE 即撤销，不再另调 revoke）；并发/重放均 0 行 →
        // empty。过期谓词锚 = clock_timestamp()（F6 实证的排队跨过期 EPQ 重评估；与
        // T9 轮换撤销 CAS 同形——过滤器校验后恰过期的受限会话不得换发全权会话）
        int won = sessionMapper.update(null, Wrappers.<Session>lambdaUpdate()
                .eq(Session::getId, restrictedSessionId)
                .eq(Session::getRevoked, false)
                .apply("expires_at > clock_timestamp()")
                .set(Session::getRevoked, true)
                .set(Session::getRevokedAt, OffsetDateTime.now()));
        if (won == 0) {
            return Optional.empty();
        }
        SessionService.IssuedSession full = sessionService.issue(new SessionService.IssueSpec(
                sessionIdentityId, SessionKind.PLATFORM_ADMIN, false, null, null, null, null,
                SessionChannel.PC, null));
        audit(AdminAuditOpCode.LOGIN_CONFIRM_COMPLETED, sessionIdentityId,
                "attemptId=" + attemptId);
        return Optional.of(new CompletedSession(full.token(), full.expiresAt()));
    }

    // ---------------------------------------------------------------- helpers

    /** 本人名下当前 PENDING（发起侧串行化保证至多一行；防御性取列表首行）。 */
    private LoginConfirmation currentPending(Long adminIdentityId) {
        List<LoginConfirmation> rows = currentPendingList(adminIdentityId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private List<LoginConfirmation> currentPendingList(Long adminIdentityId) {
        return confirmationMapper.selectList(Wrappers.<LoginConfirmation>lambdaQuery()
                .eq(LoginConfirmation::getAdminIdentityId, adminIdentityId)
                .eq(LoginConfirmation::getStatus, LoginConfirmationStatus.PENDING));
    }

    private LoginConfirmation byAttemptId(String attemptId) {
        return confirmationMapper.selectOne(Wrappers.<LoginConfirmation>lambdaQuery()
                .eq(LoginConfirmation::getPcAttemptId, attemptId));
    }

    /** PENDING 事务作废（新发起替代 / 码错满三次）；CAS 载体 + 审计留痕（fail_count 不动）。 */
    private void voidPending(LoginConfirmation confirmation, String reason) {
        int updated = confirmationMapper.update(null, Wrappers.<LoginConfirmation>lambdaUpdate()
                .eq(LoginConfirmation::getId, confirmation.getId())
                .eq(LoginConfirmation::getStatus, LoginConfirmationStatus.PENDING)
                .set(LoginConfirmation::getStatus, LoginConfirmationStatus.VOIDED));
        if (updated > 0) {
            audit(AdminAuditOpCode.LOGIN_CONFIRM_VOIDED, confirmation.getAdminIdentityId(),
                    "attemptId=" + confirmation.getPcAttemptId() + " reason=" + reason);
        }
    }

    /**
     * 惰性过期（§8a：无后台任务——到期由查询时收口）：PENDING 且过 expires_at →
     * CAS EXPIRED + 审计；返回重载后的行（调用方以新状态继续判定）。
     */
    private LoginConfirmation expireIfDue(LoginConfirmation confirmation) {
        if (confirmation.getStatus() != LoginConfirmationStatus.PENDING
                || confirmation.getExpiresAt() == null
                || confirmation.getExpiresAt().isAfter(OffsetDateTime.now())) {
            return confirmation;
        }
        int updated = confirmationMapper.update(null, Wrappers.<LoginConfirmation>lambdaUpdate()
                .eq(LoginConfirmation::getId, confirmation.getId())
                .eq(LoginConfirmation::getStatus, LoginConfirmationStatus.PENDING)
                .set(LoginConfirmation::getStatus, LoginConfirmationStatus.EXPIRED));
        if (updated > 0) {
            audit(AdminAuditOpCode.LOGIN_CONFIRM_EXPIRED, confirmation.getAdminIdentityId(),
                    "attemptId=" + confirmation.getPcAttemptId());
        }
        return confirmationMapper.selectById(confirmation.getId());
    }

    private void audit(AdminAuditOpCode opCode, Long adminIdentityId, String params) {
        auditService.record(AuditScope.PLATFORM, opCode, AdminOperatorKind.IDENTITY,
                adminIdentityId, adminIdentityId, null, params);
    }

    private static String phoneTail(String phone) {
        if (phone == null || phone.length() <= 4) {
            return phone;
        }
        return phone.substring(phone.length() - 4);
    }
}
