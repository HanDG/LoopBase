package com.loopbase.channel.clinic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.loopbase.kernel.briefing.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.*;
import org.springframework.http.HttpMethod;

@EnabledIfSystemProperty(named="loopbase.postgres.enabled",matches="true")
class FollowupDraftProviderIT extends SmallClinicFixture {
    @MockBean TextOrganizer organizer;
    @DynamicPropertySource static void provider(DynamicPropertyRegistry p){p.add("loopbase.followup-drafts.mode",()->"provider");p.add("loopbase.ai.mode",()->"real");p.add("loopbase.ai.provider",()->"fixture");p.add("loopbase.ai.base-url",()->"https://example.invalid/v1");p.add("loopbase.ai.model",()->"fixture-model");p.add("loopbase.ai.api-key",()->"fixture-not-a-real-key");p.add("loopbase.ai.max-output-tokens",()->"256");p.add("loopbase.ai.pricing.max-input-tokens",()->"8192");p.add("loopbase.ai.pricing.input-per-million",()->"1");p.add("loopbase.ai.pricing.output-per-million",()->"1");p.add("loopbase.ai.budget.currency",()->"USD");p.add("loopbase.ai.budget.daily-limit",()->"1");p.add("loopbase.ai.test.cost-limit",()->"1");p.add("loopbase.ai.test.max-calls",()->"1");p.add("loopbase.ai.test.run-id",()->"followup-provider-test");}
    @BeforeEach void fake(){reset(organizer);when(organizer.simulated()).thenReturn(true);when(organizer.unavailable(any())).thenReturn(null);}
    @Test void humanInputIsNeverRelabelledAsSyntheticAndRealProviderRemainsBlocked(){
        when(organizer.simulated()).thenReturn(false);String pid=child("测试孩子").path("id").asText();String path="/api/clinic/patients/"+pid+"/followup-drafts";String hash=ok(HttpMethod.GET,path+"/context",owner,null).path("sourceHash").asText();
        var f=form("operationId",op(),"expectedSourceHash",hash,"text","人工输入真实来源");assertEquals("PRIVACY",ok(HttpMethod.POST,path,owner,f).path("reason").asText());verify(organizer,never()).organize(any());
        f.put("origin","SYNTHETIC_FIXTURE");assertEquals(400,call(HttpMethod.POST,path,owner,f).getStatusCode().value());
    }
    @Test void unknownResultKeepsReservationAndRetryNeverCallsProviderAgain(){
        when(organizer.organize(any())).thenAnswer(invocation->{assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());var input=(TextOrganizer.Input)invocation.getArgument(0);assertEquals(TextOrganizer.Origin.DATABASE,input.origin());assertFalse(input.facts().has("patientId"));throw new TextOrganizer.Failure("PROVIDER_UNKNOWN");});
        String pid=child("测试孩子").path("id").asText(),path="/api/clinic/patients/"+pid+"/followup-drafts";String hash=ok(HttpMethod.GET,path+"/context",owner,null).path("sourceHash").asText();var f=form("operationId",op(),"expectedSourceHash",hash,"text","下周三下午联系");
        assertEquals("PROVIDER_UNKNOWN",ok(HttpMethod.POST,path,owner,f).path("reason").asText());ok(HttpMethod.POST,path,owner,f);verify(organizer,times(1)).organize(any());
        assertTrue(db.queryForObject("SELECT reserved_cost>0 AND settled_cost IS NULL FROM clinic_followup_draft",Boolean.class));f.put("operationId",op());assertEquals("BUDGET",ok(HttpMethod.POST,path,owner,f).path("reason").asText());verify(organizer,times(1)).organize(any());assertEquals(0,db.queryForObject("SELECT count(*) FROM clinic_followup_task",Integer.class));
    }
    @Test void providerCannotChooseAnotherPatientOrInventDate(){
        when(organizer.organize(any())).thenReturn(new TextOrganizer.Output("{\"title\":\"test\",\"note\":\"改天再说\",\"dueDate\":\"2027-01-01\",\"duePeriod\":\"ANY\",\"dueTime\":null,\"warnings\":[],\"patientId\":\"999\"}","fixture-model",10L,10L));
        String pid=child("测试孩子").path("id").asText(),path="/api/clinic/patients/"+pid+"/followup-drafts";String hash=ok(HttpMethod.GET,path+"/context",owner,null).path("sourceHash").asText();var draft=ok(HttpMethod.POST,path,owner,form("operationId",op(),"expectedSourceHash",hash,"text","改天再说"));
        assertEquals("UNAVAILABLE",draft.path("state").asText());assertEquals("INVALID_OUTPUT",draft.path("reason").asText());assertFalse(draft.has("proposal"));assertEquals(0,db.queryForObject("SELECT count(*) FROM clinic_followup_task",Integer.class));
    }
}
