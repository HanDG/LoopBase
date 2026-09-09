package com.loopbase.kernel.identity.domain;

/** session.kind 值域（D2 三值域）；select-tenant 是 TENANT 唯一入口。 */
public enum SessionKind {
    PLATFORM, PLATFORM_ADMIN, TENANT
}
