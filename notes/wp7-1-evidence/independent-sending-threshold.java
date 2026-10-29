package com.loopbase.channel.member;

import com.loopbase.kernel.notification.OutboundSender;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.TestContextManager;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Independent reuse of the existing artificial test setup; no author native launcher or new server target. */
class IndependentSendingThreshold extends NotificationIT {
    public static void main(String[] args) throws Exception {
        System.setProperty("spring.config.import", "optional:file:/tmp/loopbase-wp71-independent-absent.properties");
        System.setProperty("loopbase.ai.mode", "disabled");
        var test = new IndependentSendingThreshold();
        var manager = new TestContextManager(IndependentSendingThreshold.class);
        try {
            manager.beforeTestClass();
            manager.prepareTestInstance(test);
            test.resetDatabase();
            test.clinic();
            var calls = new AtomicInteger();
            doAnswer(invocation -> { calls.incrementAndGet(); return new OutboundSender.Result(OutboundSender.Outcome.ACCEPTED,"INDEPENDENT_SIMULATED"); }).when(test.sender).send(any());
            var customer = test.customer();
            test.adjust(customer, "100", "ADD");
            long id = test.notice(customer).path("id").asLong();
            Object target = AopTestUtils.getUltimateTargetObject(test.notices);
            new TransactionTemplate(test.manager).executeWithoutResult(status -> ReflectionTestUtils.invokeMethod(target,"claim",id));
            test.exec("UPDATE notice_attempt SET started_at=clock_timestamp()-interval '30 seconds'");
            test.notices.tick();
            assertEquals("SENDING", test.ownerDetail(Long.toString(id)).path("state").asText());
            assertEquals(0, calls.get());
            assertEquals(1, test.db.queryForObject("SELECT count(*) FROM notice_attempt", Integer.class));
            test.exec("UPDATE notice_attempt SET started_at=clock_timestamp()-interval '61 seconds'");
            test.notices.tick();
            test.notices.tick();
            var detail = test.ownerDetail(Long.toString(id));
            assertEquals("UNKNOWN", detail.path("state").asText());
            assertEquals(true, detail.path("needsContact").asBoolean());
            assertEquals(0, calls.get());
            assertEquals(1, test.db.queryForObject("SELECT count(*) FROM notice_attempt", Integer.class));
            System.out.println("PASS independent C02 threshold: artificial attempt age30s remains SENDING, age61s becomes UNKNOWN/needsContact; repeated tick does not resend; one attempt, zero provider calls. Database timestamp injection only, no system-clock change or process-restart claim.");
        } finally {
            try { manager.afterTestClass(); }
            finally { if (manager.getTestContext().hasApplicationContext()) ((ConfigurableApplicationContext) manager.getTestContext().getApplicationContext()).close(); }
        }
    }
}
