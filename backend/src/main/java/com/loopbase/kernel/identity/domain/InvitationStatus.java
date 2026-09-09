package com.loopbase.kernel.identity.domain;

/** invitation.status 值域（ck_invitation_status）；单次消费、永不复活（§4）。 */
public enum InvitationStatus {
    PENDING, CONSUMED, INVALIDATED
}
