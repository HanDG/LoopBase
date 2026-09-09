package com.loopbase.kernel.identity.domain;

/** invitation.invalidate_reason 值域（ck_invitation_reason）；仅 INVALIDATED 行携带。 */
public enum InvitationInvalidateReason {
    REVOKED, MERGED, PHONE_CHANGED, ROLE_CONFLICT
}
