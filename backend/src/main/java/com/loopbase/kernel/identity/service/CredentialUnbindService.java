package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.AdminAuditOpCode;
import com.loopbase.kernel.identity.domain.AdminOperatorKind;
import com.loopbase.kernel.identity.domain.AuditScope;
import com.loopbase.kernel.identity.domain.CredentialStatus;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.WechatCredential;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.mapper.WechatCredentialMapper;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 凭证解绑裁决（计划 T14 / §4a 平台级第 2 项·解绑形态）：按手机号查询身份及其凭证
 * （显式 target），单事务解绑——grant 域锁内重验操作人 active grant（TOCTOU 闭合，
 * 同授予/停用）→ 锁目标 identity 行 → 锁内重验凭证仍 ACTIVE → 凭证置 UNBOUND +
 * unbound_at（CAS 兜底）→ 撤销该身份全部 MINIAPP 通道会话 → CREDENTIAL_UNBOUND
 * 平台审计（target 身份 + 受影响租户清单 + 证据类型与描述）。
 *
 * <p>证据契约（§4a）：仅接受 {@code WRITTEN_RECORD} / {@code IN_PERSON_VERIFICATION}
 * 且描述非空（≤500）；「新手机号声明 + 新 openid」与自由文本均不可作为证据。
 *
 * <p>锁序（本轮画图，不引旧论证）：grant 域 advisory(920501) → 目标 identity FOR UPDATE
 * → 凭证 NO KEY UPDATE → MINIAPP 会话 NO KEY UPDATE → 审计 INSERT（operator/target FK
 * KEY SHARE）。与停用（F3 反序修复）的关键差异：本路径在触碰任何会话行之前已持目标
 * identity FOR UPDATE——以该身份行锁为第一行锁的路径（绑定/换绑/轮换/换手机号）要么
 * 先提交（本路径等其行锁），要么在身份行锁上排队（先于其会话 CAS/INSERT），故审计
 * KEY SHARE 对 operator 身份行只可能等 operator 自身轮换路径（selectTenant/backToPlatform
 * 持 operator 身份 FOR UPDATE）——其会话 CAS 落在 operator 自己的会话行，不在本路径
 * 锁定的目标 MINIAPP 会话行内；operator == target 时两路径已在该身份行锁上串行化
 * （本路径先持锁 → 轮换在行锁排队；轮换先持锁 → 本路径在行锁排队，未锁任何会话行）。
 * 全部交叉均为单向等待，无环。
 *
 * <p>「锁前读」仅用于定位目标：pre-lock 按凭证 id 读 identityId → 锁内重验重新按 id 读
 * 凭证（状态 ACTIVE 且 identityId 未漂移）——并发已提交的解绑必被重验见 UNBOUND 拒绝，
 * 零重复留痕、零重复撤会话（CredentialUnbindIT.concurrentUnbindReVerifiesAfterConcurrentUnbind）。
 */
@Service
public class CredentialUnbindService {

    /** 证据类型闭集（§4a 解绑形态：仅两类现场核验，页面下拉与服务端校验共用同一值域）。 */
    public static final Set<String> EVIDENCE_TYPES =
            Set.of("WRITTEN_RECORD", "IN_PERSON_VERIFICATION");

    /** 证据描述上限（对齐 admin_audit.evidence_description varchar(500)）。 */
    private static final int MAX_DESCRIPTION_LENGTH = 500;

    /** 凭证视图行。 */
    public record CredentialView(Long id, String application, String openid, String status,
                                 OffsetDateTime boundAt, OffsetDateTime unboundAt) {
    }

    /** 身份视图行。 */
    public record IdentityView(Long id, String phone, String status) {
    }

    /** 按手机号查询响应：身份 + 受影响租户清单 + 凭证列表（含 UNBOUND 留痕行——页面
     * 须可见「为何解绑被拒」，且不得宣称仅原持有人可重绑）。 */
    public record IdentityCredentialView(IdentityView identity, Long[] affectedTenantIds,
                                         List<CredentialView> credentials) {
    }

    private final WechatCredentialMapper credentialMapper;
    private final IdentityMapper identityMapper;
    private final IdentityService identityService;
    private final PlatformAdminGrantService grantService;
    private final SessionService sessionService;
    private final AdminAuditService auditService;
    private final MemberProofService memberProofs;

    public CredentialUnbindService(WechatCredentialMapper credentialMapper,
                                   IdentityMapper identityMapper, IdentityService identityService,
                                   PlatformAdminGrantService grantService,
                                   SessionService sessionService, AdminAuditService auditService,MemberProofService memberProofs) {
        this.credentialMapper = credentialMapper;
        this.identityMapper = identityMapper;
        this.identityService = identityService;
        this.grantService = grantService;
        this.sessionService = sessionService;
        this.auditService = auditService;
        this.memberProofs=memberProofs;
    }

    /**
     * 按手机号查询身份及其凭证（管理员 PC 页解绑表单的显式 target 定位；只读，不落审计
     * ——与 GET /api/admin/tenants 同规，解绑操作本身全量留痕）。手机号缺失 → 400；
     * 无该手机号平台身份 → 400（不得静默全量）。
     */
    public IdentityCredentialView viewByPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            throw new TenantOperationException("phone 必填");
        }
        Identity identity = identityService.locateActiveByPhone(phone).orElseThrow(
                () -> new TenantOperationException("该手机号无平台身份记录"));
        List<WechatCredential> credentials = credentialMapper.selectList(
                Wrappers.<WechatCredential>lambdaQuery()
                        .eq(WechatCredential::getIdentityId, identity.getId())
                        .orderByAsc(WechatCredential::getId));
        return new IdentityCredentialView(
                new IdentityView(identity.getId(), identity.getPhone(), identity.getStatus().name()),
                grantService.affectedTenantsOf(identity.getId()),
                credentials.stream()
                        .map(c -> new CredentialView(c.getId(), c.getApplication().name(),
                                c.getOpenid(), c.getStatus().name(), c.getBoundAt(), c.getUnboundAt()))
                        .toList());
    }

    /**
     * 解绑裁决单事务（契约 §4a）：凭证不存在 / 非 ACTIVE（含已 UNBOUND）→ 409
     * （{@link CredentialUnbindException}）；证据缺失 / 非法 / 描述空或过长 → 400
     * （{@link TenantOperationException}）。任一步失败整体回滚：凭证零变化、零审计、
     * 零撤会话。
     */
    @Transactional
    public void unbind(Long credentialId, String evidenceType, String description,
                       Long operatorIdentityId) {
        String trimmed = validateEvidence(evidenceType, description);
        // 授权域写路径统一入 grant 域锁 + 锁内重验操作人 active grant（Guard 放行后被停用并提交的窗口 → 409）
        grantService.lockGrantDomain();
        grantService.requireActiveOperator(operatorIdentityId);

        // 锁前读仅定位目标（凭证 id → 其身份）
        WechatCredential located = credentialMapper.selectById(credentialId);
        if (located == null) {
            throw new CredentialUnbindException("凭证不存在或已解绑");
        }
        String statusAfterLock = identityMapper.lockStatusById(located.getIdentityId());
        if (statusAfterLock == null || !"ACTIVE".equals(statusAfterLock)) {
            throw new CredentialUnbindException("目标身份不存在或已失效");
        }
        // 锁内重验：并发已提交的解绑必在此见 UNBOUND → 拒绝（零重复留痕）
        WechatCredential reverified = credentialMapper.selectById(credentialId);
        if (reverified == null || reverified.getStatus() != CredentialStatus.ACTIVE
                || !reverified.getIdentityId().equals(located.getIdentityId())) {
            throw new CredentialUnbindException("凭证不存在或已解绑");
        }
        // 受影响租户清单在身份行锁后读取：锁内角色写路径（撤权/转让）已在同一身份行锁串行化
        Long[] affectedTenants = grantService.affectedTenantsOf(located.getIdentityId());
        // CAS 兜底（锁内重验已过，此处仍按 ACTIVE 条件更新——幂等语义与停用同型）
        int updated = credentialMapper.update(null, Wrappers.<WechatCredential>lambdaUpdate()
                .eq(WechatCredential::getId, credentialId)
                .eq(WechatCredential::getStatus, CredentialStatus.ACTIVE)
                .set(WechatCredential::getStatus, CredentialStatus.UNBOUND)
                .set(WechatCredential::getUnboundAt, OffsetDateTime.now()));
        if (updated == 0) {
            throw new CredentialUnbindException("凭证不存在或已解绑");
        }
        memberProofs.invalidate(located.getIdentityId());
        // 该身份全部 MINIAPP 通道会话随凭证失效收口（最小实现面 = MINIAPP 通道；PC 会话由 grant/kind 校验承载）
        sessionService.revokeMiniappForIdentity(located.getIdentityId());
        // 平台审计：target 身份 + 受影响租户清单 + 证据类型与描述（javadoc：锁序无环论证）
        auditService.record(AuditScope.PLATFORM, AdminAuditOpCode.CREDENTIAL_UNBIND,
                AdminOperatorKind.IDENTITY, operatorIdentityId, located.getIdentityId(),
                affectedTenants, "credentialId=" + credentialId, evidenceType, trimmed);
    }

    /** 证据契约（§4a）：类型 ∈ 闭集且描述非空（trim 后 ≤500）。 */
    private String validateEvidence(String evidenceType, String description) {
        if (evidenceType == null || !EVIDENCE_TYPES.contains(evidenceType)) {
            throw new TenantOperationException("证据类型仅接受 WRITTEN_RECORD 或 IN_PERSON_VERIFICATION");
        }
        if (description == null || description.isBlank()) {
            throw new TenantOperationException("证据描述必填");
        }
        String trimmed = description.trim();
        if (trimmed.length() > MAX_DESCRIPTION_LENGTH) {
            throw new TenantOperationException("证据描述过长（最多 500 字）");
        }
        return trimmed;
    }
}
