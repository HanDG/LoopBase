package com.loopbase.kernel.identity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.loopbase.kernel.identity.domain.Session;
import java.time.OffsetDateTime;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Options;

public interface SessionMapper extends BaseMapper<Session> {

    @Select("SELECT * FROM session WHERE id=#{id} FOR UPDATE")
    @Options(useCache=false, flushCache=Options.FlushCachePolicy.TRUE)
    Session lockCurrent(@Param("id") long id);

    @Update("UPDATE session SET expires_at=expires_at WHERE id=#{id} AND revoked=false AND expires_at>clock_timestamp()")
    int fenceCurrent(@Param("id") long id);

    @Update("UPDATE session SET revoked=true,revoked_at=clock_timestamp() WHERE identity_id=#{identityId} AND channel='PC' AND revoked=false AND (CAST(#{keepId} AS bigint) IS NULL OR id<>#{keepId})")
    int revokeWeb(@Param("identityId") long identityId,@Param("keepId") Long keepId);

    /** Business lock waits must not reuse MyBatis' earlier authorization snapshot. */
    @Select("SELECT * FROM session WHERE id = #{id}")
    @Options(useCache = false, flushCache = Options.FlushCachePolicy.TRUE)
    Session selectCurrentById(@Param("id") Long id);

    /**
     * 续期 CAS（规格 §8「触发的失效不可续」的构造性满足，计划 §6.3）：
     * WHERE 谓词承载完整有效性——撤销、过期、身份状态（MERGED 全拒）与 kind 对应校验
     * （PLATFORM_ADMIN 需 active grant；TENANT 需 active 角色 + 版本相等 + active 租户 + 版本相等），
     * 与 {@code SessionService.validateRow} 的校验序一致；任何一条不成立即影响 0 行（不可续）。
     * role_version / tenant_version 与源列均 NOT NULL DEFAULT 0，直接等值比较。
     */
    @Update("UPDATE session s SET expires_at = #{newExpiresAt} "
            + "WHERE s.id = #{id} "
            + "AND s.revoked = false AND s.expires_at > clock_timestamp() "
            + "AND EXISTS (SELECT 1 FROM identity i WHERE i.id = s.identity_id AND i.status = 'ACTIVE') "
            + "AND CASE s.kind "
            + "WHEN 'PLATFORM' THEN true "
            + "WHEN 'PLATFORM_ADMIN' THEN EXISTS (SELECT 1 FROM platform_admin_grant g "
            + "WHERE g.grantee_identity_id = s.identity_id AND g.status = 'ACTIVE') "
            + "WHEN 'TENANT' THEN EXISTS (SELECT 1 FROM role r "
            + "WHERE r.identity_id = s.identity_id AND r.tenant_id = s.tenant_id "
            + "AND r.role_type = s.role_type AND r.status = 'ACTIVE' AND r.version = s.role_version) "
            + "AND EXISTS (SELECT 1 FROM tenant t "
            + "WHERE t.id = s.tenant_id AND t.status = 'ACTIVE' AND t.version = s.tenant_version) "
            + "ELSE false END")
    int casExtend(@Param("id") Long id, @Param("newExpiresAt") OffsetDateTime newExpiresAt);

    @Update("UPDATE session s SET expires_at=#{expires} WHERE s.id=#{id} AND s.kind='TENANT' AND s.role_type='MEMBER' AND s.channel='MINIAPP' "
            +"AND s.revoked=false AND s.expires_at>clock_timestamp() AND EXISTS (SELECT 1 FROM member_authorization a "
            +"JOIN identity i ON i.id=a.identity_id JOIN wechat_credential c ON c.id=a.credential_id JOIN member_patient_link l ON l.authorization_id=a.id "
            +"JOIN tenant t ON t.id=a.tenant_id JOIN role r ON r.identity_id=a.identity_id AND r.tenant_id=a.tenant_id "
            +"WHERE a.id=s.authorization_id AND a.version=s.authorization_version AND a.identity_id=s.identity_id AND a.tenant_id=s.tenant_id "
            +"AND a.status='VALID' AND a.application='MINIAPP' AND a.verified_phone=i.phone AND i.status='ACTIVE' "
            +"AND c.status='ACTIVE' AND c.identity_id=i.id AND c.application=a.application AND c.openid=s.openid "
            +"AND (a.source='WECHAT' OR (a.source='FAKE' AND #{allowFake})) AND t.status='ACTIVE' AND t.version=s.tenant_version "
            +"AND r.role_type='MEMBER' AND r.status='ACTIVE' AND r.version=s.role_version)")
    int casExtendMember(@Param("id") Long id,@Param("expires") OffsetDateTime expires,@Param("allowFake") boolean allowFake);
    @Update("UPDATE session s SET expires_at=#{expires} WHERE s.id=#{id} AND s.kind='TENANT' AND s.role_type='MEMBER' AND s.channel='MINIAPP' AND NOT s.revoked AND s.expires_at>clock_timestamp() AND EXISTS ("
        +"SELECT 1 FROM member_authorization a JOIN identity i ON i.id=a.identity_id JOIN wechat_credential c ON c.id=a.credential_id "
        +"JOIN member_subject_session m ON m.session_id=s.id AND m.identity_id=a.identity_id AND m.tenant_id=a.tenant_id JOIN patient_access_grant g ON g.id=m.grant_id AND g.version=m.grant_version "
        +"JOIN clinic_patient p ON p.id=m.patient_id AND p.tenant_id=m.tenant_id JOIN tenant t ON t.id=a.tenant_id JOIN role r ON r.identity_id=i.id AND r.tenant_id=t.id "
        +"WHERE a.id=s.authorization_id AND a.version=s.authorization_version AND a.identity_id=s.identity_id AND a.tenant_id=s.tenant_id "
        +"AND a.status='VALID' AND a.application='MINIAPP' AND a.verified_phone=i.phone AND i.status='ACTIVE' AND c.status='ACTIVE' AND c.identity_id=i.id AND c.application=a.application AND c.openid=s.openid "
        +"AND (a.source='WECHAT' OR (a.source='FAKE' AND #{allowFake})) AND t.status='ACTIVE' AND t.version=s.tenant_version AND r.role_type='MEMBER' AND r.status='ACTIVE' AND r.version=s.role_version AND "
        +com.loopbase.kernel.identity.service.MemberProofService.SUBJECT_ELIGIBLE+" AND (g.grant_type='PROXY' OR EXISTS(SELECT 1 FROM member_patient_link l WHERE l.authorization_id=a.id AND l.patient_id=g.patient_id AND l.identity_id=i.id AND l.tenant_id=a.tenant_id)))")
    int casExtendSubjectMember(@Param("id") Long id,@Param("expires") OffsetDateTime expires,@Param("allowFake") boolean allowFake);

}
