package com.loopbase.kernel.identity.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import static org.junit.jupiter.api.Assertions.*;

class PlatformAlertsTest {
    @Test void alertsKeepAuditClassificationWithoutRawPhoneOrOpenid() {
        var logger=(Logger)LoggerFactory.getLogger("PlatformAlerts");
        var appender=new ListAppender<ILoggingEvent>();appender.start();logger.addAppender(appender);
        try {
            PlatformAlerts.firstBindCompleted(42L,"13800001234","synthetic-openid");
            PlatformAlerts.bindRejected("OPENID_CONFLICT","13800001234","synthetic-openid");
            PlatformAlerts.bindRejected("ADD","bad\nphone","synthetic-openid");
            assertEquals(3,appender.list.size());
            for(var event:appender.list) {
                var text=event.getFormattedMessage();
                assertFalse(text.contains("13800001234"));assertFalse(text.contains("synthetic-openid"));assertFalse(text.contains("\n"));
            }
            assertTrue(appender.list.get(0).getFormattedMessage().contains("identityId=42 phoneTail=****1234"));
            assertTrue(appender.list.get(1).getFormattedMessage().contains("reason=OPENID_CONFLICT"));
        } finally {logger.detachAppender(appender);appender.stop();}
    }
}
