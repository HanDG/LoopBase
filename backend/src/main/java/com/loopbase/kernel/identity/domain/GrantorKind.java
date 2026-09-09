package com.loopbase.kernel.identity.domain;

/** platform_admin_grant.grantor_kind 值域；表示空间分离（v7）：bootstrap 不携带自然身份 id。 */
public enum GrantorKind {
    SYSTEM_BOOTSTRAP, NATURAL_IDENTITY
}
