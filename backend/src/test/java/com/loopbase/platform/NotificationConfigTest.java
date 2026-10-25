package com.loopbase.platform;

import static org.junit.jupiter.api.Assertions.*;
import com.loopbase.kernel.notification.OutboundSender;
import org.junit.jupiter.api.Test;

class NotificationConfigTest {
    @Test void fakeCannotBeEnabledAlongsideRealWechatOrByAnUnknownChannelName() {
        var config=new NotificationConfig();
        assertThrows(IllegalStateException.class,()->config.outboundSender("fake","real","ACCEPTED"));
        assertThrows(IllegalStateException.class,()->config.outboundSender("real","real","ACCEPTED"));
    }
    @Test void disabledNeverClaimsAcceptanceAndFakeOutcomeIsExplicit() {
        var config=new NotificationConfig();var message=new OutboundSender.Message(1,1,"LOCAL_SIMULATION","test");
        assertEquals(OutboundSender.Outcome.REJECTED,config.outboundSender("disabled","real","ACCEPTED").send(message).outcome());
        assertEquals(OutboundSender.Outcome.UNKNOWN,config.outboundSender("fake","fake","UNKNOWN").send(message).outcome());
    }
}
