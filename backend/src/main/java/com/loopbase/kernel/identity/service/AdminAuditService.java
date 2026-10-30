package com.loopbase.kernel.identity.service;

import com.loopbase.kernel.identity.domain.AdminAudit;
import com.loopbase.kernel.identity.domain.AdminAuditOpCode;
import com.loopbase.kernel.identity.domain.AdminOperatorKind;
import com.loopbase.kernel.identity.domain.AuditScope;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.mapper.AdminAuditMapper;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.mapper.TenantMapper;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理审计 append-only 基座（计划 T4，§4a）：只 INSERT，不提供任何 UPDATE/DELETE 入口
 * （表注释即纪律）；bootstrap/授予/停用即有审计行，后续任务的操作域按 op_code 扩展。
 *
 * <p>平台级操作必须携带受影响租户清单（affectedTenantIds = 目标身份全部商户角色关系
 * 所在租户，去重）；裁决类证据描述（evidence_type/evidence_description）随 T12+ 裁决操作补。
 *
 * <p>管理员审计查询（计划 T13，§4a 管理查询与租户查询分离）：显式 target 二选一
 * （租户域 tenantId / 平台域 scope=PLATFORM），独立 mapper 查询路径——不复用租户会话
 * 查询管线（租户查询的过滤在会话内部，管理查询的过滤在显式参数）；每次查询先落
 * AUDIT_QUERY 留痕再读数据（查询自身即结果集最新一行）；固定分页序 created_at DESC,
 * id DESC；操作人/目标身份手机号按页批量解析（页面展示操作人，缺档回退 身份 #id）。
 */
@Service
public class AdminAuditService {

    private static final int PAGE_SIZE = 20;

    /** 审计行视图（createdAt 统一 ISO-8601 字符串——页面稳定展示，不随序列化配置漂移）。 */
    public record AuditEntry(Long id, String createdAt, String operatorKind, Long operatorIdentityId,
                             String operatorPhone, String scope, String opCode, Long targetTenantId,
                             Long[] affectedTenantIds, Long targetIdentityId, String targetIdentityPhone,
                             String paramsSummary, String evidenceType, String evidenceDescription) {
    }

    /** 分页结果（hasMore 经 limit+1 预取判定）。 */
    public record AuditPage(int page, int pageSize, boolean hasMore, List<AuditEntry> rows) {
    }

    private final AdminAuditMapper auditMapper;
    private final TenantMapper tenantMapper;
    private final IdentityMapper identityMapper;

    public AdminAuditService(AdminAuditMapper auditMapper, TenantMapper tenantMapper,
                             IdentityMapper identityMapper) {
        this.auditMapper = auditMapper;
        this.tenantMapper = tenantMapper;
        this.identityMapper = identityMapper;
    }

    /** 记录一条管理审计（随调用方事务提交；受影响租户清单可空数组，不可省略语义由调用方保证）。 */
    public void record(AuditScope scope, AdminAuditOpCode opCode, AdminOperatorKind operatorKind,
                       Long operatorIdentityId, Long targetIdentityId,
                       Long[] affectedTenantIds, String paramsSummary) {
        record(scope, opCode, operatorKind, operatorIdentityId, targetIdentityId,
                affectedTenantIds, paramsSummary, null, null);
    }

    /** 带裁决证据的管理审计（计划 T14 解绑形态：evidence_type/evidence_description 落库）。 */
    public void record(AuditScope scope, AdminAuditOpCode opCode, AdminOperatorKind operatorKind,
                       Long operatorIdentityId, Long targetIdentityId,
                       Long[] affectedTenantIds, String paramsSummary,
                       String evidenceType, String evidenceDescription) {
        AdminAudit row = new AdminAudit();
        row.setScope(scope);
        row.setOpCode(opCode.name());
        row.setOperatorKind(operatorKind);
        row.setOperatorIdentityId(operatorIdentityId);
        row.setTargetIdentityId(targetIdentityId);
        row.setAffectedTenantIds(affectedTenantIds == null ? new Long[0] : affectedTenantIds);
        row.setParamsSummary(paramsSummary);
        row.setEvidenceType(evidenceType);
        row.setEvidenceDescription(evidenceDescription);
        auditMapper.insert(row);
    }

    /**
     * 合并拒绝处置出口审计（计划 T15）：REQUIRES_NEW 独立事务——调用方即便处于某事务中，
     * 该审计仍独立落库。仅凭证冲突拒绝写（其余拒绝面零审计，契约 §4a）。调用点在控制器
     * （AdminIdentityController.merge）：合并事务已回滚、from/keep 行锁已释放后才执行——
     * 不能在合并事务内写：REQUIRES_NEW 用独立连接、不继承外层事务的锁，其 INSERT 的
     * operator/target FK KEY SHARE 会与合并仍持有的 keep 行 FOR UPDATE 互等成僵局
     * （当轮实测死锁，锁序图见 MergeService javadoc），故拒绝审计移出合并事务
     * （CredentialConflictMergeException 携带审计所需字段）。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRejected(AuditScope scope, AdminAuditOpCode opCode, AdminOperatorKind operatorKind,
                               Long operatorIdentityId, Long targetIdentityId,
                               Long[] affectedTenantIds, String paramsSummary) {
        record(scope, opCode, operatorKind, operatorIdentityId, targetIdentityId,
                affectedTenantIds, paramsSummary);
    }

    /**
     * 记一条租户级操作审计（§4a：一律显式 target tenant——targetTenantId 必填）。
     * 操作人恒为自然身份（IDENTITY）；受影响租户清单 = 目标租户自身。
     */
    public void recordTenantTarget(AuditScope scope, AdminAuditOpCode opCode,
                                   Long operatorIdentityId, Long targetTenantId,
                                   Long targetIdentityId, String paramsSummary) {
        AdminAudit row = new AdminAudit();
        row.setScope(scope);
        row.setOpCode(opCode.name());
        row.setOperatorKind(AdminOperatorKind.IDENTITY);
        row.setOperatorIdentityId(operatorIdentityId);
        row.setTargetTenantId(targetTenantId);
        row.setTargetIdentityId(targetIdentityId);
        row.setAffectedTenantIds(targetTenantId == null ? new Long[0] : new Long[] {targetTenantId});
        row.setParamsSummary(paramsSummary);
        auditMapper.insert(row);
    }

    /**
     * 租户域查询（显式 target）：租户不存在 → {@link TenantOperationException}（400），
     * 不得静默全量；同一事务内先落 AUDIT_QUERY 留痕再读数据。
     */
    @Transactional
    public AuditPage listForTenant(Long operatorIdentityId, Long targetTenantId, int page) {
        if (tenantMapper.selectById(targetTenantId) == null) {
            throw new TenantOperationException("该租户不存在");
        }
        recordTenantTarget(AuditScope.TENANT, AdminAuditOpCode.AUDIT_QUERY, operatorIdentityId,
                targetTenantId, null, "tenantId=" + targetTenantId + ",page=" + page);
        return toPage(page, auditMapper.selectTenantScopePage(targetTenantId,
                PAGE_SIZE + 1, (long) PAGE_SIZE * page));
    }

    /** 平台域查询（scope=PLATFORM 显式入口）：全量轨迹，先落 AUDIT_QUERY 留痕再读数据。 */
    @Transactional
    public AuditPage listForPlatform(Long operatorIdentityId, int page) {
        record(AuditScope.PLATFORM, AdminAuditOpCode.AUDIT_QUERY, AdminOperatorKind.IDENTITY,
                operatorIdentityId, null, new Long[0], "scope=PLATFORM,page=" + page);
        return toPage(page, auditMapper.selectPlatformScopePage(PAGE_SIZE + 1, (long) PAGE_SIZE * page));
    }

    @Transactional
    public AuditPage filtered(Long operatorId,Long tenantId,String operation,
            java.time.LocalDate from,java.time.LocalDate through,int page) {
        if(tenantId!=null && tenantMapper.selectById(tenantId)==null)
            throw new TenantOperationException("该租户不存在");
        if(operation!=null)try { AdminAuditOpCode.valueOf(operation); }
            catch(IllegalArgumentException e) { throw new TenantOperationException("请选择有效的操作类型"); }
        if(from!=null && through!=null && from.isAfter(through))throw new TenantOperationException("开始日期不能晚于结束日期");
        if(tenantId==null)record(AuditScope.PLATFORM,AdminAuditOpCode.AUDIT_QUERY,AdminOperatorKind.IDENTITY,
                operatorId,null,new Long[0],"scope=PLATFORM,page="+page);
        else recordTenantTarget(AuditScope.TENANT,AdminAuditOpCode.AUDIT_QUERY,operatorId,tenantId,null,"tenantId="+tenantId+",page="+page);
        var zone=java.time.ZoneId.of("Asia/Shanghai");
        return toPage(page,auditMapper.selectFilteredPage(tenantId,operation,
                from==null?null:from.atStartOfDay(zone).toOffsetDateTime(),
                through==null?null:through.plusDays(1).atStartOfDay(zone).toOffsetDateTime(),PAGE_SIZE+1,(long)PAGE_SIZE*page));
    }

    private AuditPage toPage(int page, List<AdminAudit> fetched) {
        boolean hasMore = fetched.size() > PAGE_SIZE;
        List<AdminAudit> rows = hasMore ? fetched.subList(0, PAGE_SIZE) : fetched;
        Map<Long, String> phones = phonesOf(rows);
        return new AuditPage(page, PAGE_SIZE, hasMore,
                rows.stream().map(row -> toEntry(row, phones)).toList());
    }

    private AuditEntry toEntry(AdminAudit row, Map<Long, String> phones) {
        return new AuditEntry(row.getId(),
                row.getCreatedAt() == null ? null
                        : row.getCreatedAt().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                row.getOperatorKind() == null ? null : row.getOperatorKind().name(),
                row.getOperatorIdentityId(), phones.get(row.getOperatorIdentityId()),
                row.getScope() == null ? null : row.getScope().name(),
                row.getOpCode(), row.getTargetTenantId(), row.getAffectedTenantIds(),
                row.getTargetIdentityId(), phones.get(row.getTargetIdentityId()),
                row.getParamsSummary(), row.getEvidenceType(), row.getEvidenceDescription());
    }

    /** 本页操作人/目标身份手机号批量解析（≤ 2×页大小 个 id，一次 selectBatchIds）。 */
    private Map<Long, String> phonesOf(List<AdminAudit> rows) {
        Set<Long> ids = new HashSet<>();
        for (AdminAudit row : rows) {
            if (row.getOperatorIdentityId() != null) {
                ids.add(row.getOperatorIdentityId());
            }
            if (row.getTargetIdentityId() != null) {
                ids.add(row.getTargetIdentityId());
            }
        }
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> phones = new HashMap<>();
        for (Identity identity : identityMapper.selectBatchIds(ids)) {
            phones.put(identity.getId(), identity.getPhone());
        }
        return phones;
    }
}
