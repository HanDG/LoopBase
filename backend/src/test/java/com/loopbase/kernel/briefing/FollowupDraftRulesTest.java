package com.loopbase.kernel.briefing;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class FollowupDraftRulesTest {
    final ObjectMapper json=new ObjectMapper();
    @Test void relativeDateIsAnchoredAndPeriodIsNotAnInventedTime(){var p=FollowupDraftRules.draft(json,"还没约，下周三下午联系",LocalDate.of(2026,11,30));assertEquals("2026-12-09",p.path("dueDate").asText());assertEquals("AFTERNOON",p.path("duePeriod").asText());assertTrue(p.path("dueTime").isNull());}
    @Test void ambiguousNegatedAndImpossibleDatesRequireHumanChoice(){for(String text:new String[]{"不是2026-12-20，改天再说","下周三改到下周四","2026-02-30联系","明天或者后天","暂不联系，下周三再说"}){var p=FollowupDraftRules.draft(json,text,LocalDate.of(2026,11,30));assertTrue(p.path("dueDate").isNull(),text);assertEquals(text,p.path("note").asText());}}
}
