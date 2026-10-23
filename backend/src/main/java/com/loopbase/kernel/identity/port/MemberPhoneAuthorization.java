package com.loopbase.kernel.identity.port;

import java.time.OffsetDateTime;

/** Only a server adapter may produce a verified pair; ordinary login is not phone consent. */
public interface MemberPhoneAuthorization {
    record Verified(String applicationId,String openid,String phone,OffsetDateTime verifiedAt,String source) { }
    Verified exchange(String loginCode,String phoneAuthorizationCode);
}
