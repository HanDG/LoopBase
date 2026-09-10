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
import org.springframework.stereotype.Service;

/**
 * 商户邀请消费服务（计划 T5 / 规格 §4 邀请生命周期——仅消费部分；发放端点在 T8）。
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

    private final InvitationMapper invitationMapper;
    private final RoleMapper roleMapper;

    public InvitationService(InvitationMapper invitationMapper, RoleMapper roleMapper) {
        this.invitationMapper = invitationMapper;
        this.roleMapper = roleMapper;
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
