package com.loopbase.kernel.identity.domain;

/** identity.status 值域（ck_identity_status）；MERGED=合并终态：不可登录、手机号释放、行仅留痕（§4a v15/v16）。v19：无身份级受限标记。 */
public enum IdentityStatus {
    ACTIVE, MERGED
}
