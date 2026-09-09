package com.loopbase.kernel.identity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.loopbase.kernel.identity.domain.AdminAudit;

/** 管理审计（append-only：只 INSERT，不 UPDATE/DELETE——应用层纪律，§4a）。 */
public interface AdminAuditMapper extends BaseMapper<AdminAudit> {
}
