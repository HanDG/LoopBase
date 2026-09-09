package com.loopbase.kernel.identity.domain;

/** admin_audit.op_code 值域（T4 审计基座；后续任务按操作域扩展）。 */
public enum AdminAuditOpCode {
    /** 空库 bootstrap 首位管理员（§8 ② v5–v8 冻结项）。 */
    ADMIN_BOOTSTRAP,
    /** 授予平台管理员 grant（§4a 平台级操作）。 */
    ADMIN_GRANT,
    /** 停用平台管理员 grant（§4a 平台级操作）。 */
    ADMIN_REVOKE
}
