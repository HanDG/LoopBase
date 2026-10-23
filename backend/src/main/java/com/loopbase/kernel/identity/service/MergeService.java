package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.AdminAuditOpCode;
import com.loopbase.kernel.identity.domain.AdminOperatorKind;
import com.loopbase.kernel.identity.domain.AuditScope;
import com.loopbase.kernel.identity.domain.CredentialStatus;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.IdentityStatus;
import com.loopbase.kernel.identity.domain.Invitation;
import com.loopbase.kernel.identity.domain.InvitationInvalidateReason;
import com.loopbase.kernel.identity.domain.InvitationStatus;
import com.loopbase.kernel.identity.domain.Role;
import com.loopbase.kernel.identity.domain.RoleStatus;
import com.loopbase.kernel.identity.domain.WechatApplication;
import com.loopbase.kernel.identity.domain.WechatCredential;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.mapper.InvitationMapper;
import com.loopbase.kernel.identity.mapper.RoleMapper;
import com.loopbase.kernel.identity.mapper.WechatCredentialMapper;
import com.loopbase.kernel.identity.port.IdentityMergeGuard;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 身份合并（计划 T15 / §4a 平台级第 3 项·合并形态）：管理员在裁决页输入 fromPhone +
 * keepPhone，只读预检列出冲突与受影响租户；前置条件满足时单事务合并。合并与绑定共用
 * 同一身份行锁协议 v3.1——按 id 升序锁双方 identity 行（死锁预防），锁内重验全部决策
 * 前提（from/keep 状态、from≠keep、from 无 active 管理授权、无同应用双 ACTIVE 凭证），
 * 任一失败整体回滚。
 *
 * <p>合并语义（§4a v13–v19.1）：from 全部凭证行 identity_id → keep（行 id 不变、零新增、
 * 零解绑）→ 角色去重（keep 的 active 优先：from 的重复 active 行置 DISABLED 保留在 from
 * 下、不删除；from 的 DISABLED 留痕行不动）→ from 置 MERGED（CAS）释放手机号（
 * uk_identity_phone_active 部分索引口径，MERGED 行不占号；重新声明 = 新身份）→ from
 * 全部通道会话撤销 → from 手机号上全部 PENDING 邀请失效(INVALIDATED/MERGED，不迁移）→
 * IDENTITY_MERGE 双身份审计（target=keep，params 含 fromId/fromPhone/keepId/keepPhone）。
 *
 * <p>锁序（本轮画图，不引旧论证）：from/keep 身份行 FOR UPDATE（id 升序，唯一非依赖锁）
 * → 凭证行 / 角色行 / 会话行 / 邀请行 UPDATE（全部归属已持锁身份或其手机号——依赖行写者
 * 绑定/解绑/换手机号/撤权/转让均先取同一身份行 FOR UPDATE，已在本事务的行锁上串行化）
 * → 成功审计 INSERT（同事务、同连接，operator/target FK KEY SHARE 自持不冲突；operator
 * 行写者恒先取 operator 身份 FOR UPDATE、依赖行与本事务持有的 from/keep 依赖行不相交——
 * 单向等待无环）。凭证冲突拒绝的处置出口审计不在合并事务内写：REQUIRES_NEW 用独立连接、
 * 不继承外层事务的锁，其 INSERT 的 FK KEY SHARE 会与合并仍持有的 keep 行锁互等成僵局
 * （当轮实测死锁，见 CredentialConflictMergeException javadoc）——改为合并事务回滚
 * （行锁已释放）后由控制器补写。
 *
 * <p>grant-vs-merge 并发（P1 修复）：grant() 按 id 升序取操作人 + 被授予身份行锁——操作人
 * 行 FOR NO KEY UPDATE（与合并尾部审计的 operator KEY SHARE 兼容共享）、grantee 行 FOR
 * UPDATE（与合并 from/keep 锁同点串行化），锁内重验双方仍 ACTIVE——合并提交后授予锁内见
 * MERGED 拒绝，不再向 MERGED 身份插入 ACTIVE grant（原「grant 不锁身份行 → 僵尸授权 +
 * 惰性 401 兜底」残差 race 闭合，锁序图见 PlatformAdminGrantService.grant javadoc）。
 */
@Service
public class MergeService {

    /** 身份引用（预检视图）。 */
    public record IdentityRef(Long id, String phone, String status) {
    }

    /** 预检冲突（type 为机器可判闭集；message 供页面展示；application 仅同应用双 ACTIVE
     * 冲突非空——拒绝审计的 reason 据此 app 限定，契约 §4a）。 */
    public record PrecheckConflict(String type, String message, String application) {
    }

    /** 预检视图（只读）：双方身份 + 冲突清单 + 前置条件是否满足 + 受影响租户并集。 */
    public record MergePrecheckView(IdentityRef from, IdentityRef keep,
                                    List<PrecheckConflict> conflicts, boolean mergeable,
                                    Long[] affectedTenantIds) {
    }

    private final IdentityMapper identityMapper;
    private final IdentityService identityService;
    private final WechatCredentialMapper credentialMapper;
    private final RoleMapper roleMapper;
    private final InvitationMapper invitationMapper;
    private final SessionService sessionService;
    private final PlatformAdminGrantService grantService;
    private final AdminAuditService auditService;
    private final List<IdentityMergeGuard> businessGuards;
    private final MemberProofService memberProofs;

    public MergeService(IdentityMapper identityMapper, IdentityService identityService,
                        WechatCredentialMapper credentialMapper, RoleMapper roleMapper,
                        InvitationMapper invitationMapper, SessionService sessionService,
                        PlatformAdminGrantService grantService, AdminAuditService auditService,
                        List<IdentityMergeGuard> businessGuards,MemberProofService memberProofs) {
        this.identityMapper = identityMapper;
        this.identityService = identityService;
        this.credentialMapper = credentialMapper;
        this.roleMapper = roleMapper;
        this.invitationMapper = invitationMapper;
        this.sessionService = sessionService;
        this.grantService = grantService;
        this.auditService = auditService;
        this.businessGuards = businessGuards;
        this.memberProofs=memberProofs;
    }

    /** 参数校验（缺失 / 相同 / 无平台身份 → 400）。 */
    private static void validatePhones(String fromPhone, String keepPhone) {
        if (fromPhone == null || fromPhone.isBlank() || keepPhone == null || keepPhone.isBlank()) {
            throw new TenantOperationException("fromPhone 与 keepPhone 必填");
        }
        if (fromPhone.equals(keepPhone)) {
            throw new TenantOperationException("来源与保留手机号不能相同");
        }
    }

    /** 无平台身份（含仅 MERGED 留痕行——给准确拒绝原因）。 */
    private static TenantOperationException noIdentity(String phone) {
        return new TenantOperationException("该手机号无平台身份记录: " + phone);
    }

    /**
     * 合并预检（只读，不落审计）：定位双方身份（任意状态）→ 列出前置条件冲突（keep 已
     * MERGED / from 已 MERGED / from 持 active 管理授权 / 同应用双 ACTIVE 凭证）→
     * mergeable = 无冲突；受影响租户 = 双方身份租户并集（升序）。页面据此展示冲突与
     * 「先解绑再合并」处置提示。
     */
    public MergePrecheckView precheck(String fromPhone, String keepPhone) {
        validatePhones(fromPhone, keepPhone);
        Identity from = identityService.locateAnyByPhone(fromPhone).orElseThrow(() -> noIdentity(fromPhone));
        Identity keep = identityService.locateAnyByPhone(keepPhone).orElseThrow(() -> noIdentity(keepPhone));

        List<PrecheckConflict> conflicts = new ArrayList<>();
        if (hasBusinessData(from.getId(), keep.getId())) {
            conflicts.add(new PrecheckConflict("BUSINESS_DATA", "身份已有诊所业务资料，本期不支持合并，请保留原资料", null));
        }
        if (keep.getStatus() == IdentityStatus.MERGED) {
            conflicts.add(new PrecheckConflict("KEEP_MERGED", "保留身份已合并（终态），不可重复合并", null));
        }
        if (from.getStatus() == IdentityStatus.MERGED) {
            conflicts.add(new PrecheckConflict("FROM_MERGED", "来源身份已合并（终态），无需再次合并", null));
        }
        if (from.getStatus() == IdentityStatus.ACTIVE && grantService.hasActiveGrant(from.getId())) {
            conflicts.add(new PrecheckConflict("FROM_ACTIVE_GRANT",
                    "来源身份持有平台管理员授权，请先停用其授权后合并", null));
        }
        if (from.getStatus() == IdentityStatus.ACTIVE && keep.getStatus() == IdentityStatus.ACTIVE) {
            sameApplicationActiveConflict(from.getId(), keep.getId())
                    .ifPresent(conflict -> conflicts.add(conflict));
        }
        boolean mergeable = conflicts.isEmpty();
        return new MergePrecheckView(new IdentityRef(from.getId(), from.getPhone(), from.getStatus().name()),
                new IdentityRef(keep.getId(), keep.getPhone(), keep.getStatus().name()),
                conflicts, mergeable, affectedTenantIds(from.getId(), keep.getId()));
    }

    /** 同应用双 ACTIVE 凭证冲突探测（双方 id 集合查询后按应用分组；仅双方同应用均 ACTIVE 时列冲突）。 */
    private boolean hasBusinessData(long from, long keep) {
        return businessGuards.stream().anyMatch(guard -> guard.hasBusinessData(from) || guard.hasBusinessData(keep));
    }

    private Optional<PrecheckConflict> sameApplicationActiveConflict(Long fromId, Long keepId) {
        Map<WechatApplication, List<WechatCredential>> byApp = new EnumMap<>(WechatApplication.class);
        for (WechatCredential credential : credentialMapper.selectList(
                Wrappers.<WechatCredential>lambdaQuery()
                        .in(WechatCredential::getIdentityId, List.of(fromId, keepId)))) {
            if (credential.getStatus() == CredentialStatus.ACTIVE) {
                byApp.computeIfAbsent(credential.getApplication(), k -> new ArrayList<>()).add(credential);
            }
        }
        for (Map.Entry<WechatApplication, List<WechatCredential>> entry : byApp.entrySet()) {
            boolean fromHas = entry.getValue().stream()
                    .anyMatch(c -> c.getIdentityId().equals(fromId));
            boolean keepHas = entry.getValue().stream()
                    .anyMatch(c -> c.getIdentityId().equals(keepId));
            if (fromHas && keepHas) {
                return Optional.of(new PrecheckConflict("SAME_APP_BOTH_ACTIVE",
                        "同应用凭证冲突（" + entry.getKey().name() + "）：请先在凭证解绑裁决中"
                                + "解绑一方凭证后重新合并",
                        entry.getKey().name()));
            }
        }
        return Optional.empty();
    }

    /**
     * 合并单事务（契约 §4a）：任一步失败整体回滚——凭证零迁移、角色零变更、from 零置
     * MERGED、会话零撤销、邀请零失效、零成功审计。冲突拒绝面：keep 已 MERGED（含并发
     * 交错锁内重验）→ 409；from 已 MERGED → 409；from 持 active 管理授权 → 409；同应用
     * 双 ACTIVE 凭证 → 抛 {@link CredentialConflictMergeException}（唯一写拒绝审计的拒绝
     * 面，处置出口审计由控制器在本事务回滚后补写）。参数缺失 / 相同 / 无平台身份 → 400。
     */
    @Transactional
    public void merge(String fromPhone, String keepPhone, Long operatorIdentityId) {
        validatePhones(fromPhone, keepPhone);
        Identity from = identityService.locateAnyByPhone(fromPhone).orElseThrow(() -> noIdentity(fromPhone));
        Identity keep = identityService.locateAnyByPhone(keepPhone).orElseThrow(() -> noIdentity(keepPhone));

        // 身份行锁（v3.1）：按 id 升序锁双方——与绑定/解绑/换手机号同一行锁协议，双向交错
        // 均在此串行化；锁内重验全部决策前提（并发已提交的合并/绑定/解绑必被重验拒绝）。
        long firstId = Math.min(from.getId(), keep.getId());
        long secondId = Math.max(from.getId(), keep.getId());
        String firstStatus = identityMapper.lockStatusById(firstId);
        String secondStatus = identityMapper.lockStatusById(secondId);
        Map<Long, String> statusByLock = Map.of(firstId, firstStatus, secondId, secondStatus);
        String fromStatus = statusByLock.get(from.getId());
        String keepStatus = statusByLock.get(keep.getId());
        if (keepStatus == null || !IdentityStatus.ACTIVE.name().equals(keepStatus)) {
            throw new MergeException("保留身份已合并（终态），不可重复合并");
        }
        if (fromStatus == null || !IdentityStatus.ACTIVE.name().equals(fromStatus)) {
            throw new MergeException("来源身份已合并（终态），无需再次合并");
        }
        // Both identity locks are held; registration holds the same target lock through commit.
        if (hasBusinessData(from.getId(), keep.getId())) {
            throw new MergeException("身份已有诊所业务资料，本期不支持合并，请保留原资料");
        }
        if (grantService.hasActiveGrant(from.getId())) {
            throw new MergeException("来源身份持有平台管理员授权，请先停用其授权后合并");
        }
        // 受影响租户并集在锁后读取（锁内角色写路径已在同一身份行锁串行化）
        Long[] affectedTenants = affectedTenantIds(from.getId(), keep.getId());
        Optional<PrecheckConflict> conflict = sameApplicationActiveConflict(from.getId(), keep.getId());
        if (conflict.isPresent()) {
            // 拒绝面唯一写审计的拒绝路径：抛专用异常携带审计字段——处置出口审计由控制器
            // 在本事务回滚（行锁已释放）后补写，REQUIRES_NEW 不得在持锁事务内取 FK KEY SHARE。
            // reason 按契约 app 限定（type:application，如 SAME_APP_BOTH_ACTIVE:MINIAPP）。
            throw new CredentialConflictMergeException(conflict.get().message(), operatorIdentityId,
                    from.getId(), fromPhone, keep.getId(), keepPhone, affectedTenants,
                    conflict.get().type() + ":" + conflict.get().application());
        }

        memberProofs.invalidate(from.getId());
        memberProofs.invalidate(keep.getId());
        // 1) 凭证全迁：行 id 不变、零新增、零解绑（from 的全部行，含 UNBOUND 留痕）
        try {
            credentialMapper.update(null, Wrappers.<WechatCredential>lambdaUpdate()
                    .eq(WechatCredential::getIdentityId, from.getId())
                    .set(WechatCredential::getIdentityId, keep.getId()));
        } catch (DuplicateKeyException e) {
            // 防御收口：同应用双 ACTIVE 已在锁内排除（uk_credential_identity_app_active 结构性
            // 不可达，不写 IT）——真出现即拒绝而非半迁
            throw new MergeException("凭证迁移冲突，合并已回滚");
        }
        // 2) 角色去重：keep 的 active 优先；from 的重复 active 行置 DISABLED 保留在 from 下
        //（不删除），from 的 DISABLED 留痕行不动；唯一 active 行迁 keep（行 id 不变）
        List<Role> fromActiveRoles = roleMapper.selectList(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, from.getId())
                .eq(Role::getStatus, RoleStatus.ACTIVE));
        Set<String> keepActiveKeys = new HashSet<>();
        for (Role role : roleMapper.selectList(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, keep.getId())
                .eq(Role::getStatus, RoleStatus.ACTIVE))) {
            keepActiveKeys.add(role.getTenantId() + ":" + role.getRoleType().name());
        }
        for (Role role : fromActiveRoles) {
            if (keepActiveKeys.contains(role.getTenantId() + ":" + role.getRoleType().name())) {
                roleMapper.update(null, Wrappers.<Role>lambdaUpdate()
                        .eq(Role::getId, role.getId())
                        .eq(Role::getStatus, RoleStatus.ACTIVE)
                        .set(Role::getStatus, RoleStatus.DISABLED)
                        .set(Role::getDisabledAt, OffsetDateTime.now()));
            } else {
                roleMapper.update(null, Wrappers.<Role>lambdaUpdate()
                        .eq(Role::getId, role.getId())
                        .set(Role::getIdentityId, keep.getId()));
            }
        }
        // 3) from 置 MERGED（CAS，锁内重验已过仍按 ACTIVE 条件更新——幂等语义）
        identityMapper.update(null, Wrappers.<Identity>lambdaUpdate()
                .eq(Identity::getId, from.getId())
                .eq(Identity::getStatus, IdentityStatus.ACTIVE)
                .set(Identity::getStatus, IdentityStatus.MERGED));
        // 4) from 全部通道会话撤销（被合并身份不再存活）
        sessionService.revokeAllForIdentity(from.getId());
        // 5) from 手机号上全部 PENDING 邀请失效（INVALIDATED/MERGED，不迁移——送达旧号
        // 不再指向本人，与换手机号同语义）
        invitationMapper.update(null, Wrappers.<Invitation>lambdaUpdate()
                .eq(Invitation::getPhone, fromPhone)
                .eq(Invitation::getStatus, InvitationStatus.PENDING)
                .set(Invitation::getStatus, InvitationStatus.INVALIDATED)
                .set(Invitation::getInvalidateReason, InvitationInvalidateReason.MERGED)
                .set(Invitation::getInvalidatedAt, OffsetDateTime.now()));
        // 6) 双身份审计（target=keep；affectedTenantIds=双方并集；params 含 from/keep 双方信息）
        auditService.record(AuditScope.PLATFORM, AdminAuditOpCode.IDENTITY_MERGE,
                AdminOperatorKind.IDENTITY, operatorIdentityId, keep.getId(), affectedTenants,
                "fromId=" + from.getId() + ",fromPhone=" + fromPhone + ",keepId=" + keep.getId()
                        + ",keepPhone=" + keepPhone);
    }

    /** 受影响租户并集（双方身份全部商户角色关系所在租户，去重升序）。 */
    private Long[] affectedTenantIds(Long fromId, Long keepId) {
        Set<Long> tenants = new TreeSet<>(List.of(grantService.affectedTenantsOf(fromId)));
        tenants.addAll(List.of(grantService.affectedTenantsOf(keepId)));
        return tenants.toArray(Long[]::new);
    }
}
