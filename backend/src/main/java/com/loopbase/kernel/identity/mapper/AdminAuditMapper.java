package com.loopbase.kernel.identity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.loopbase.kernel.identity.domain.AdminAudit;
import java.util.List;

/** 管理审计（append-only：只 INSERT，不 UPDATE/DELETE——应用层纪律，§4a）。 */
public interface AdminAuditMapper extends BaseMapper<AdminAudit> {

    default List<AdminAudit> selectFilteredPage(Long tenantId,String operation,
            java.time.OffsetDateTime from,java.time.OffsetDateTime until,int limit,long offset) {
        var query=Wrappers.<AdminAudit>lambdaQuery();
        if(tenantId!=null)query.and(q->q.eq(AdminAudit::getTargetTenantId,tenantId)
                .or().apply("{0} = ANY(affected_tenant_ids)",tenantId));
        query.eq(operation!=null,AdminAudit::getOpCode,operation)
                .ge(from!=null,AdminAudit::getCreatedAt,from).lt(until!=null,AdminAudit::getCreatedAt,until)
                .orderByDesc(AdminAudit::getCreatedAt).orderByDesc(AdminAudit::getId)
                .last("LIMIT "+limit+" OFFSET "+offset);
        return selectList(query);
    }

    /**
     * 租户域审计分页（计划 T13，§4a 管理查询独立路径——不复用租户会话查询管线）：
     * 行归属目标租户 = target_tenant_id 命中或受影响租户清单含目标租户；
     * 固定序 created_at DESC, id DESC。limit/offset 由服务层内部计算（页大小常量 × 页码），
     * 非用户输入——.last() 拼接无注入面。
     */
    default List<AdminAudit> selectTenantScopePage(long targetTenantId, int limit, long offset) {
        return selectList(Wrappers.<AdminAudit>lambdaQuery()
                .eq(AdminAudit::getTargetTenantId, targetTenantId)
                .or()
                .apply("{0} = ANY(affected_tenant_ids)", targetTenantId)
                .orderByDesc(AdminAudit::getCreatedAt)
                .orderByDesc(AdminAudit::getId)
                .last("LIMIT " + limit + " OFFSET " + offset));
    }

    /** 平台域审计分页（全量轨迹，无租户过滤；序与分页约定同上）。 */
    default List<AdminAudit> selectPlatformScopePage(int limit, long offset) {
        return selectList(Wrappers.<AdminAudit>lambdaQuery()
                .orderByDesc(AdminAudit::getCreatedAt)
                .orderByDesc(AdminAudit::getId)
                .last("LIMIT " + limit + " OFFSET " + offset));
    }
}
