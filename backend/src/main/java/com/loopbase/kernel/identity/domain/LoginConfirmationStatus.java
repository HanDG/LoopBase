package com.loopbase.kernel.identity.domain;

/** login_confirmation.status 值域（ck_login_confirmation_status；§8a）。 */
public enum LoginConfirmationStatus {
    PENDING, CONFIRMED, EXPIRED, CANCELLED, VOIDED
}
