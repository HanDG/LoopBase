package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.Invitation;
import com.loopbase.kernel.identity.domain.InvitationInvalidateReason;
import com.loopbase.kernel.identity.domain.InvitationStatus;
import com.loopbase.kernel.identity.domain.Role;
import com.loopbase.kernel.identity.domain.RoleStatus;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.mapper.InvitationMapper;
import com.loopbase.kernel.identity.mapper.RoleMapper;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 商户邀请服务（计划 T5 消费 + T8 生成 / 规格 §4 邀请生命周期）。
 *
 * <p>消费语义（单次原子、不可重放）：仅 PENDING 行可被消费；(租户, 手机号, FRONTDESK)
 * PENDING 部分唯一索引保证定位至多一行。三态：
 * ①无 active 同角色行 → 物化新 ACTIVE role 行 + 邀请 CONSUMED；
 * ②已有 active 同角色行 → 幂等——邀请置 CONSUMED，不新增角色行；
 * ③已有 active 异角色商户行（老板/前台互斥）→ 不产生角色，邀请 INVALIDATED(ROLE_CONFLICT)，
 * 绑定流继续（§6.1——邀请是绑定流的旁路钩子，永不阻塞绑定本身）。
 * DISABLED 角色行永不复活——①③只看 active 行，DISABLED 邀请（REVOKED 等）根本不进消费。
 *
 * <p>消费仅两处（D5）：FIRST_BIND 按声明手机号、NO_CHANGE 重登按身份手机号（重新入职路径）。
 * 调用点在绑定事务内（BindingService，身份行锁之后）——与凭证写入同一提交点。
 */
@Service
public class InvitationService {

    /** 待加入前台邀请条目（T10 员工页）。 */
    public record PendingInvitationEntry(String phone, RoleType roleType) {
    }

    private final InvitationMapper invitationMapper;
    private final RoleMapper roleMapper;
    private final PlatformAdminGrantService grantService;

    public InvitationService(InvitationMapper invitationMapper, RoleMapper roleMapper,
                             PlatformAdminGrantService grantService) {
        this.invitationMapper = invitationMapper;
        this.roleMapper = roleMapper;
        this.grantService = grantService;
    }

    /**
     * 生成前台邀请（§4 生命周期·生成；端点随 T9 挂租户会话，本切片以服务直调 IT 验收）：
     * 仅本租户老板（OWNER ∧ active，调用方上下文校验——查本租户行，跨租户声称一并拒绝）、
     * 本人租户、role_type 仅 FRONTDESK；(租户, 手机号) 已有 PENDING → 唯一索引拒绝
     * （uk_invitation_tenant_phone_pending 承载，提示「已有待消费邀请」）。
     *
     * <p>锁序（对称扫描 F2 修复，P1-3 撤权同型）：OWNER 纯读校验先进转让共用 grant
     * 域锁（{@code pg_advisory_xact_lock(920501)} 事务级，本方法因此 @Transactional）。
     * 修复前校验不进域锁：请求过检后阻塞在邀请 INSERT 的 created_by FK FOR KEY SHARE
     * 上时，并发转让可径直提交（旧老板停用、新老板物化），邀请仍生成 PENDING——转让的
     * 失效①只按旧老板手机号收口，不失效其创建的邀请。修复后转让必排队其后，校验时点
     * 即与转让的串行点；域锁内校验与插入同事务原子。
     */
    @Transactional
    public void generateFrontdesk(Long tenantId, String phone, Long creatorIdentityId) {
        grantService.lockGrantDomain();
        if (phone == null || phone.isBlank()) {
            throw new InvitationOperationException("phone 必填");
        }
        Role ownerRole = roleMapper.selectOne(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, creatorIdentityId)
                .eq(Role::getTenantId, tenantId)
                .eq(Role::getRoleType, RoleType.OWNER)
                .eq(Role::getStatus, RoleStatus.ACTIVE));
        if (ownerRole == null) {
            throw new InvitationOperationException("仅本租户老板可生成邀请");
        }
        Invitation invitation = new Invitation();
        invitation.setTenantId(tenantId);
        invitation.setPhone(phone);
        invitation.setRoleType(RoleType.FRONTDESK);
        invitation.setStatus(InvitationStatus.PENDING);
        invitation.setCreatedByIdentityId(creatorIdentityId);
        try {
            invitationMapper.insert(invitation);
        } catch (DuplicateKeyException e) {
            // uk_invitation_tenant_phone_pending：该 (租户, 手机号) 已有待消费邀请（并发同态收口）
            throw new InvitationOperationException("已有待消费邀请（该手机号在本租户已有待消费邀请）");
        }
    }

    /** 本租户尚未消费的前台邀请，按创建顺序返回。 */
    public List<PendingInvitationEntry> pendingFrontdesk(Long tenantId) {
        return invitationMapper.selectList(Wrappers.<Invitation>lambdaQuery()
                        .eq(Invitation::getTenantId, tenantId)
                        .eq(Invitation::getRoleType, RoleType.FRONTDESK)
                        .eq(Invitation::getStatus, InvitationStatus.PENDING)
                        .orderByAsc(Invitation::getId))
                .stream()
                .map(invitation -> new PendingInvitationEntry(
                        invitation.getPhone(), invitation.getRoleType()))
                .toList();
    }

    /**
     * 失效①（计划 T11 / §4 邀请生命周期）：该手机号在本租户的全部 PENDING 前台邀请 →
     * INVALIDATED(REVOKED)，撤权/转让在同一事务内调用。条件 UPDATE（仅 PENDING 行），
     * 与消费（{@link #consumePendingFor}）经同一身份行锁串行——先提交者生效：
     * 消费先提交则本 UPDATE 命中 0 行；撤权先提交则消费的 PENDING 读取看不到该行
     * （绑定不复活停用角色，§4「撤权后送达的旧邀请消费无效果」）。
     */
    public void invalidatePendingFrontdeskFor(Long tenantId, String phone) {
        invitationMapper.update(null, Wrappers.<Invitation>lambdaUpdate()
                .eq(Invitation::getTenantId, tenantId)
                .eq(Invitation::getPhone, phone)
                .eq(Invitation::getRoleType, RoleType.FRONTDESK)
                .eq(Invitation::getStatus, InvitationStatus.PENDING)
                .set(Invitation::getStatus, InvitationStatus.INVALIDATED)
                .set(Invitation::getInvalidateReason, InvitationInvalidateReason.REVOKED)
                .set(Invitation::getInvalidatedAt, OffsetDateTime.now()));
    }

    /**
     * 消费该手机号的全部 PENDING 邀请（绑定事务内调用；单条 PENDING 到多条理论上受
     * 部分唯一索引限制为每 (租户, 手机号) 一条，但同一手机号可在多租户各持一条 PENDING）。
     */
    public void consumePendingFor(Long identityId, String phone) {
        List<Invitation> pending = invitationMapper.selectList(Wrappers.<Invitation>lambdaQuery()
                .eq(Invitation::getPhone, phone)
                .eq(Invitation::getStatus, InvitationStatus.PENDING));
        for (Invitation invitation : pending) {
            consumeOne(invitation, identityId);
        }
    }

    private void consumeOne(Invitation invitation, Long identityId) {
        RoleType invited = invitation.getRoleType();
        Role activeSameRole = roleMapper.selectOne(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, identityId)
                .eq(Role::getTenantId, invitation.getTenantId())
                .eq(Role::getRoleType, invited)
                .eq(Role::getStatus, RoleStatus.ACTIVE));
        if (activeSameRole != null) {
            // ②幂等：已有 active 同角色行，仅落 CONSUMED
            markConsumed(invitation, identityId);
            return;
        }
        Role activeOtherMerchant = roleMapper.selectOne(Wrappers.<Role>lambdaQuery()
                .eq(Role::getIdentityId, identityId)
                .eq(Role::getTenantId, invitation.getTenantId())
                .in(Role::getRoleType, RoleType.OWNER, RoleType.FRONTDESK)
                .eq(Role::getStatus, RoleStatus.ACTIVE));
        if (activeOtherMerchant != null) {
            // ③老板/前台互斥：不产生角色，邀请作废，绑定继续
            invitation.setStatus(InvitationStatus.INVALIDATED);
            invitation.setInvalidateReason(InvitationInvalidateReason.ROLE_CONFLICT);
            invitation.setInvalidatedAt(OffsetDateTime.now());
            invitationMapper.updateById(invitation);
            return;
        }
        // ①物化新 ACTIVE 角色（version 走列默认 0）
        Role role = new Role();
        role.setIdentityId(identityId);
        role.setTenantId(invitation.getTenantId());
        role.setRoleType(invited);
        role.setStatus(RoleStatus.ACTIVE);
        roleMapper.insert(role);
        markConsumed(invitation, identityId);
    }

    private void markConsumed(Invitation invitation, Long identityId) {
        invitation.setStatus(InvitationStatus.CONSUMED);
        invitation.setConsumedAt(OffsetDateTime.now());
        invitation.setConsumedByIdentityId(identityId);
        invitationMapper.updateById(invitation);
    }
}
