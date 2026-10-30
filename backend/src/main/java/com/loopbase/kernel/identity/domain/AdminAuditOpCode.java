package com.loopbase.kernel.identity.domain;

/** admin_audit.op_code 值域（T4 审计基座；T6 登录确认五态全量 + 换发；T8 开租户；T11 治理四操作）。 */
public enum AdminAuditOpCode {
    ADMIN_PASSWORD_CHANGED,
    ADMIN_OTHER_WEB_SESSIONS_ENDED,
    TENANT_PROFILE_CHANGED,
    ADMIN_PASSWORD_LOGIN,
    ADMIN_INITIAL_PASSWORD_CHANGED,
    /** 空库 bootstrap 首位管理员（§8 ② v5–v8 冻结项）。 */
    ADMIN_BOOTSTRAP,
    /** 授予平台管理员 grant（§4a 平台级操作）。 */
    ADMIN_GRANT,
    /** 停用平台管理员 grant（§4a 平台级操作）。 */
    ADMIN_REVOKE,
    /** 管理员 PC 登录发起（三查通过，创建受限会话 + 确认事务，§8a）。 */
    LOGIN_CONFIRM_INITIATED,
    /** 小程序确认登录事务（四项等值校验通过，§8a v10）。 */
    LOGIN_CONFIRM_CONFIRMED,
    /** 小程序拒绝本人当前待确认事务（拒绝即作废，§8a v19.1）。 */
    LOGIN_CONFIRM_REJECTED,
    /** 确认事务惰性过期（查询时收口，无后台任务，§8a）。 */
    LOGIN_CONFIRM_EXPIRED,
    /** PC 发起方主动取消本次尝试（§8a）。 */
    LOGIN_CONFIRM_CANCELLED,
    /** 确认事务作废（新发起替代 / 确认码错满三次，§8a）。 */
    LOGIN_CONFIRM_VOIDED,
    /** PC 换发全权 PLATFORM_ADMIN 会话（§8a 确认成功后的唯一放行出口）。 */
    LOGIN_CONFIRM_COMPLETED,
    /** 平台管理员开租户（§4.1 v1 唯一路径；租户级操作，target tenant 审计，T8）。 */
    TENANT_CREATE,
    /** 管理员面撤销前台角色（§8 v19 撤权；老板面无管理审计——双操作面语义，T11）。 */
    ROLE_REVOKE,
    /** 转让老板（§8 v19；旧老板角色停用+会话撤销+邀请失效，新老板直接物化，T11）。 */
    OWNER_TRANSFER,
    /** 停用租户（§8 v4；version+1 + 该租户全部会话撤销，幂等重停审计照落，T11）。 */
    TENANT_DISABLE,
    /** 启用租户（§8 v4；不递增版本、不复活已撤销会话，幂等重启审计照落，T11）。 */
    TENANT_ENABLE,
    /** 管理员审计查询自身留痕（计划 T13 / §4a：查询先落审计后读数据）。 */
    AUDIT_QUERY,
    /** 管理员解绑裁决（计划 T14 / §4a 平台级第 2 项·解绑形态；凭证置 UNBOUND + 撤 MINIAPP 会话，含证据类型与描述）。 */
    CREDENTIAL_UNBIND,
    /** 身份合并（计划 T15 / §4a 平台级第 3 项·合并形态；from 凭证迁 keep + from 置 MERGED
     * 释放手机号 + 角色去重 + from 会话全撤 + from 号 PENDING 邀请失效 + 双身份审计）。 */
    IDENTITY_MERGE,
    /** 身份合并拒绝（计划 T15：仅凭证冲突写处置出口审计，其余拒绝面零审计）。 */
    IDENTITY_MERGE_REJECTED
}
