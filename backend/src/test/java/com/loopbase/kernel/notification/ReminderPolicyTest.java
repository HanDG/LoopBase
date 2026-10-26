package com.loopbase.kernel.notification;
import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import org.junit.jupiter.api.Test;
class ReminderPolicyTest {
    @Test void exactlyTwentyFourHoursIsEligibleWithoutRounding(){var saved=Instant.parse("2026-10-26T01:23:45.123456Z");var start=saved.plus(Duration.ofHours(24));assertTrue(ReminderService.eligibleAt(start,saved));assertFalse(ReminderService.eligibleAt(start.minusNanos(1),saved));assertTrue(ReminderService.eligibleAt(start.plusNanos(1),saved));}
}
