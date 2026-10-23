package com.loopbase.kernel.identity.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.IdentityStatus;
import com.loopbase.kernel.identity.domain.Invitation;
import com.loopbase.kernel.identity.domain.InvitationInvalidateReason;
import com.loopbase.kernel.identity.domain.InvitationStatus;
import com.loopbase.kernel.identity.domain.WechatApplication;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.mapper.InvitationMapper;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 平台身份服务（计划 T3 / 身份规格 §2 第二层）：手机号定位与建档，供绑定流（T5）与
 * 登录分类（T6+）调用；换手机号自助（T12 / §8 会员换手机号）。
 *
 * <p>定位口径与 uk_identity_phone_active 同口径（{@code status <> 'MERGED'}）：已合并身份的
 * 手机号已随合并释放、不参与定位，该号再次出现 = 新建身份（§4a v16）。
 * 同号并发建档由该部分唯一索引承载——冲突不成为错误（ON CONFLICT DO NOTHING），
 * 同一事务内重查并入既有身份，不向调用方泄露冲突（计划 T3 事务边界）。
 */
@Service
public class IdentityService {

    private final IdentityMapper identityMapper;
    private final CredentialService credentialService;
    private final InvitationMapper invitationMapper;
    private final MemberProofService memberProofs;
    private final SessionService sessions;
    private final com.loopbase.kernel.identity.mapper.SessionMapper sessionMapper;
    private final org.springframework.jdbc.core.JdbcTemplate db;

    public IdentityService(IdentityMapper identityMapper, CredentialService credentialService,
                           InvitationMapper invitationMapper,MemberProofService memberProofs,SessionService sessions,
                           com.loopbase.kernel.identity.mapper.SessionMapper sessionMapper,org.springframework.jdbc.core.JdbcTemplate db) {
        this.identityMapper = identityMapper;
        this.credentialService = credentialService;
        this.invitationMapper = invitationMapper;
        this.memberProofs=memberProofs;this.sessions=sessions;this.sessionMapper=sessionMapper;this.db=db;
    }

    /** 按手机号定位非「已合并」身份；已合并号码返回 empty（该号将新建身份）。 */
    public Optional<Identity> locateActiveByPhone(String phone) {
        return Optional.ofNullable(identityMapper.selectOne(Wrappers.<Identity>lambdaQuery()
                .eq(Identity::getPhone, phone)
                .ne(Identity::getStatus, IdentityStatus.MERGED)));
    }

    /**
     * 按手机号定位任意状态身份（计划 T15 合并预检/执行的前置定位）：非 MERGED 身份优先
     * （合并释放手机号后可重声明，同号并存 MERGED 留痕行 + 新 ACTIVE 行），否则回退
     * MERGED 行——给出准确拒绝原因（keep 已合并等）而非"无记录"。
     */
    public Optional<Identity> locateAnyByPhone(String phone) {
        List<Identity> rows = identityMapper.selectList(Wrappers.<Identity>lambdaQuery()
                .eq(Identity::getPhone, phone));
        return rows.stream()
                .filter(i -> i.getStatus() != IdentityStatus.MERGED)
                .findFirst()
                .or(() -> rows.stream().findFirst());
    }

    /**
     * 按手机号定位，不存在则建档（ACTIVE）。并发同号至多一笔插入成行（部分唯一索引），
     * 冲突笔插入 0 行后同事务重查，返回同一身份。
     */
    @Transactional
    public Identity locateOrCreateByPhone(String phone) {
        Identity existing = locateActiveByPhone(phone).orElse(null);
        if (existing != null) {
            return existing;
        }
        identityMapper.insertActiveIgnoreConflict(phone);
        return locateActiveByPhone(phone)
                .orElseThrow(() -> new IllegalStateException("身份建档后不可见: " + phone));
    }

    /**
     * 会员换手机号自助（计划 T12 / §8）：单事务——先锁 identity 行（§5 身份行锁协议
     * v3.1），锁内重验身份状态（非 ACTIVE 拒绝，防 T15 合并交错）与 active MINIAPP 凭证
     * （防 T14 解绑后旧会话残留），再同号检查、占用检查（仅非 MERGED 身份占用号——
     * uk 部分索引口径，MERGED 留痕号可用），UPDATE phone（并发窗口内目标号被占由
     * uk_identity_phone_active 收口，翻译占用拒绝），末置失效该身份<b>旧</b>手机号在全部
     * 租户的 PENDING 邀请（§4 失效③，INVALIDATED(PHONE_CHANGED)——换号后送达的旧号
     * 邀请不再指向本人）。
     *
     * <p>身份 id、既有角色、既有会话/凭证不动（会话不换发：validate 按身份行现值读
     * 手机号，旧 token 下一请求即见新号）。
     *
     * <p>锁序：identity(FOR UPDATE) → invitation UPDATE（按旧号）——与绑定/重登
     * （identity → 凭证读 → 邀请消费）、撤权（域锁 → identity → 邀请 → 角色 → 会话）
     * 同序；无 INSERT → 无 FK KEY SHARE 取锁点。渠道门（仅 MINIAPP 渠道会话可调）由
     * 通道层承载，内核不耦合。
     */
    @Transactional
    public void changePhoneOwn(long identityId, String newPhone) {
        changePhoneOwn(identityId,newPhone,null);
    }

    @Transactional
    public void changePhoneOwn(long identityId,String newPhone,Long sourceSessionId) {
        String target = newPhone == null ? "" : newPhone.trim();
        if (target.isEmpty()) {
            throw new PhoneChangeException("newPhone 必填", false);
        }
        String status = identityMapper.lockStatusById(identityId);
        if (!IdentityStatus.ACTIVE.name().equals(status)) {
            throw new PhoneChangeException("身份状态不可变更手机号", true);
        }
        boolean memberSource=false;
        if(sourceSessionId!=null) {
            var source=sessionMapper.selectCurrentById(sourceSessionId);
            memberSource=source!=null && source.getRoleType()==com.loopbase.kernel.identity.domain.RoleType.MEMBER;
            if(memberSource) memberProofs.lockMember(source);
            var s=sessions.validateById(sourceSessionId).orElseThrow(()->new PhoneChangeException("会话已失效，请重新登录",true));
            if(s.identityId()!=identityId) throw new PhoneChangeException("会话已失效，请重新登录",true);
        }
        if (credentialService.findActiveByIdentityAndApp(identityId, WechatApplication.MINIAPP)
                .isEmpty()) {
            throw new PhoneChangeException("小程序凭证已变更，请重新登录后再试", true);
        }
        Identity identity = identityMapper.selectById(identityId);
        if (target.equals(identity.getPhone())) {
            throw new PhoneChangeException("新手机号与当前手机号相同", false);
        }
        if (locateActiveByPhone(target).isPresent()) {
            throw new PhoneChangeException(
                    "新手机号已被其他账号使用，如属同一人请联系平台处理", false);
        }
        try {
            identityMapper.update(null, Wrappers.<Identity>lambdaUpdate()
                    .eq(Identity::getId, identityId)
                    .set(Identity::getPhone, target));
        } catch (DuplicateKeyException e) {
            // uk_identity_phone_active：定位读未见、提交窗口内目标号被他身份占用（并发收口）
            throw new PhoneChangeException(
                    "新手机号已被其他账号使用，如属同一人请联系平台处理", false);
        }
        invalidatePendingForPhone(identity.getPhone());
        memberProofs.invalidate(identityId);
        // This operation deliberately invalidates its own proof; recheck liveness, not the old proof.
        if(memberSource && db.queryForObject("SELECT count(*) FROM session WHERE id=? AND revoked=false AND expires_at>clock_timestamp()",Long.class,sourceSessionId)!=1)
            throw new PhoneChangeException("会话已失效，请重新登录",true);
    }

    /**
     * 失效③（§4 邀请生命周期）：该手机号在全部租户的 PENDING 邀请 →
     * INVALIDATED(PHONE_CHANGED)，条件 UPDATE（仅 PENDING 行）。与消费
     * （InvitationService.consumePendingFor）经同一身份行锁串行——换号先提交则消费的
     * PENDING 读取看不到该行，消费先提交则本 UPDATE 命中 0 行。
     *
     * <p>落在本服务（经 InvitationMapper 直写）而非 InvitationService：后者依赖
     * PlatformAdminGrantService（generateFrontdesk 域锁），而 PlatformAdminGrantService
     * 又依赖本服务（locateOrCreateByPhone）——经 InvitationService 注入会成构造环。
     */
    private void invalidatePendingForPhone(String phone) {
        invitationMapper.update(null, Wrappers.<Invitation>lambdaUpdate()
                .eq(Invitation::getPhone, phone)
                .eq(Invitation::getStatus, InvitationStatus.PENDING)
                .set(Invitation::getStatus, InvitationStatus.INVALIDATED)
                .set(Invitation::getInvalidateReason, InvitationInvalidateReason.PHONE_CHANGED)
                .set(Invitation::getInvalidatedAt, OffsetDateTime.now()));
    }
}
