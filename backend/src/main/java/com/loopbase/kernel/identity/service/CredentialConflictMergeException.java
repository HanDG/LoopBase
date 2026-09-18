package com.loopbase.kernel.identity.service;

/**
 * 同应用双 ACTIVE 凭证冲突导致的合并拒绝（计划 T15）：唯一写 {@code IDENTITY_MERGE_REJECTED}
 * 处置出口审计的拒绝面。审计不能在合并事务内写——合并已持 from/keep 身份行锁，REQUIRES_NEW
 * 用独立连接（不继承外层事务的锁），其 INSERT 的 operator/target FK KEY SHARE 会与已持
 * keep 行锁互等成僵局；故本异常携带审计所需全部字段，由通道层在合并事务回滚（行锁已释放）
 * 后补写审计再返回 409。其余拒绝面（keep/from 已合并、from 持授权）零审计，走
 * {@link MergeException}。
 */
public class CredentialConflictMergeException extends MergeException {

    private final Long operatorIdentityId;
    private final Long fromId;
    private final String fromPhone;
    private final Long keepId;
    private final String keepPhone;
    private final Long[] affectedTenantIds;
    private final String reason;

    public CredentialConflictMergeException(String message, Long operatorIdentityId,
                                            Long fromId, String fromPhone, Long keepId,
                                            String keepPhone, Long[] affectedTenantIds,
                                            String reason) {
        super(message);
        this.operatorIdentityId = operatorIdentityId;
        this.fromId = fromId;
        this.fromPhone = fromPhone;
        this.keepId = keepId;
        this.keepPhone = keepPhone;
        this.affectedTenantIds = affectedTenantIds;
        this.reason = reason;
    }

    public Long operatorIdentityId() {
        return operatorIdentityId;
    }

    public Long keepId() {
        return keepId;
    }

    public Long[] affectedTenantIds() {
        return affectedTenantIds;
    }

    /** 处置出口审计 params（含 from/keep 双方信息与冲突类型——契约 IDENTITY_MERGE 同型）。 */
    public String auditParams() {
        return "fromId=" + fromId + ",fromPhone=" + fromPhone + ",keepId=" + keepId
                + ",keepPhone=" + keepPhone + ",reason=" + reason;
    }
}
