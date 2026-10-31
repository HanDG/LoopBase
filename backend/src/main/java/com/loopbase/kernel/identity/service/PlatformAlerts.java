package com.loopbase.kernel.identity.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 平台告警（D8）：结构化日志行——绑定流中「需要平台管理员人工介入」事件的可审计落账。
 * v1 无 SMS / 无外部通知渠道（v19 §3a 无 SMS 结构不变量，ArchitectureWallTest 断言）。
 * 调用点在绑定事务提交之后（控制器层）——日志丢失不影响已提交数据。
 */
public final class PlatformAlerts {

    private static final Logger log = LoggerFactory.getLogger("PlatformAlerts");

    private PlatformAlerts() {
    }

    /** 首次绑定完成（§3a 认领边界：平台应核对无凭证身份的认领是否可疑）。 */
    public static void firstBindCompleted(Long identityId, String phone, String openid) {
        log.warn("event=first_bind_completed identityId={} phoneTail={}", identityId, tail(phone));
    }

    /** 绑定分类拒绝（§5：OPENID_CONFLICT / REPLACE / ADD 需人工裁决）。 */
    public static void bindRejected(String reason, String phone, String openid) {
        log.warn("event=bind_rejected reason={} phoneTail={}", reason, tail(phone));
    }

    private static String tail(String phone) {
        return phone != null && phone.matches("[0-9]{6,20}") ? "****" + phone.substring(phone.length()-4) : "****";
    }
}
