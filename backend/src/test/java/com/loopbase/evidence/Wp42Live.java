package com.loopbase.evidence;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.kernel.briefing.*;
import com.loopbase.kernel.memory.BriefingService;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.service.SessionService;
import com.loopbase.platform.LoopBaseApplication;
import com.loopbase.assistant.CompatibleTextOrganizer;
import java.nio.file.*;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** Explicit test launcher, fixed artificial facts only; never included in the application jar. */
public class Wp42Live {
    private static final String RUN="wp42-20261028-first-live";
    private static final String CASE=System.getProperty("wp42.live.case","all"),ATTEMPT=System.getProperty("wp42.live.attempt","first");
    record Example(String id,String kind,String note,String date) { }
    static final List<Example> EXAMPLES=List.of(
        new Example("price","PATIENT_NOTE","只想先了解价格，还没决定；回去考虑。",null),
        new Example("missed","PATIENT_NOTE","电话未接通，尚未联系上。",null),
        new Example("empty","PATIENT_NOTE","",null),
        new Example("date","PATIENT_NOTE","先了解服务，约好到期再联系。","2026-11-02"),
        new Example("partial","BRIEFING",null,null),
        new Example("unknown","BRIEFING",null,null));
    public static void main(String[] args) throws Exception {
        if(!Set.of("all","date").contains(CASE)||!Set.of("first","capture1","retry1","retry2").contains(ATTEMPT)||CASE.equals("all")&&!ATTEMPT.equals("first"))throw new IllegalArgumentException("Only the approved fixed cases can run");
        var app=new SpringApplication(LoopBaseApplication.class,Fixture.class);app.setWebApplicationType(org.springframework.boot.WebApplicationType.NONE);app.setAdditionalProfiles("local","wp42-live-artificial-only");
        try(var context=app.run(args)){
            var db=context.getBean(JdbcTemplate.class);var settings=context.getBean(AiSettings.class);
            // Guard both the billing identity and the empty, separately provisioned test database.
            if(!db.queryForObject("SELECT current_database()",String.class).equals("loopbase_wp42_live_20261028")||!RUN.equals(settings.runId)||settings.invalid()!=null)throw new IllegalStateException("Live fixture configuration not ready");
            if(!settings.provider.equals("deepseek")||!settings.model.equals("deepseek-flash")||!settings.baseUrl.equals("https://api.deepseek.com")||!settings.currency.equals("CNY")||settings.maxInput<1048576||settings.inputRate.compareTo(new java.math.BigDecimal("2"))<0||settings.outputRate.compareTo(new java.math.BigDecimal("8"))<0)throw new IllegalStateException("This run has no verified pricing for that configuration");
            if(db.queryForObject("SELECT count(*) FROM identity",Long.class)==0){
                db.update("INSERT INTO tenant(id,name,business_type,status) VALUES(1,'WP42从零人工样例','CLINIC','ACTIVE')");
                db.update("INSERT INTO identity(id,phone,status) VALUES(1,'13800004280','ACTIVE')");
                db.update("INSERT INTO role(identity_id,tenant_id,role_type,status) VALUES(1,1,'OWNER','ACTIVE')");
                db.update("INSERT INTO clinic_patient(id,tenant_id,identity_id,name,created_by,created_role,registered_phone) VALUES(1,1,1,'仅人工夹具',1,'OWNER','13800004280')");
            }
            if(db.queryForObject("SELECT count(*) FROM identity WHERE id=1 AND phone='13800004280'",Long.class)!=1||db.queryForObject("SELECT count(*) FROM identity",Long.class)!=1||db.queryForObject("SELECT count(*) FROM clinic_patient WHERE id=1 AND name='仅人工夹具'",Long.class)!=1||db.queryForObject("SELECT count(*) FROM clinic_patient",Long.class)!=1)throw new IllegalStateException("Unexpected live fixture database contents");
            long session=context.getBean(SessionService.class).issue(new SessionService.IssueSpec(1L,SessionKind.TENANT,false,1L,RoleType.OWNER,0L,0L,SessionChannel.MINIAPP,"wp42-artificial-only")).sessionId();
            var service=context.getBean(AiSummaryService.class);var source=context.getBean(FixedSource.class);var json=context.getBean(ObjectMapper.class);var results=json.createArrayNode();
            for(var example:EXAMPLES){
                if(!CASE.equals("all")&&!example.id.equals(CASE))continue;
                source.current=example;Long target=example.kind.equals("PATIENT_NOTE")?1L:null;
                var state=service.status(session,example.kind,target);var form=json.createObjectNode().put("operationId","live_wp42_20261028_"+example.id+(ATTEMPT.equals("first")?"":"_"+ATTEMPT)).put("expectedSourceHash",state.path("sourceHash").asText());
                var result=service.generate(session,example.kind,target,form);
                var entry=results.addObject().put("id",example.id).put("artificialOnly",true);entry.set("facts",source.facts());entry.set("result",result);
                // Export after every case so a stopped process never conceals an earlier billed call.
                Files.writeString(Path.of("notes/wp4-2-evidence/live/results"+(CASE.equals("all")?"":"-"+CASE+"-"+ATTEMPT)+".json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(results));
            }
            Files.writeString(Path.of("notes/wp4-2-evidence/live/accounting.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(db.queryForList("SELECT operation_id,provider,requested_model,returned_model,budget_day::text,currency,pricing::text,reserved_cost,settled_cost,usage::text,state,reason FROM clinic_ai_interpretation ORDER BY id")));
            System.out.println("Artificial-only runner finished; inspect results and accounting. This is not automatic semantic acceptance.");
        }
    }
    @Configuration @Profile("wp42-live-artificial-only") static class Fixture {
        @Bean @Primary FixedSource artificialSource(BriefingService briefing,JdbcTemplate db,ObjectMapper json,AiSettings settings){return new FixedSource(briefing,db,json,settings);}
        @Bean @Primary TextOrganizer artificialResponseCapture(AiSettings settings,ObjectMapper json,FixedSource source){
            var delegate=new CompatibleTextOrganizer(settings,json);
            return new TextOrganizer(){
                public String unavailable(Origin origin){return delegate.unavailable(origin);}
                public Output organize(Input input){
                    if(input.origin()!=Origin.SYNTHETIC_FIXTURE)throw new Failure("PRIVACY");
                    var reply=delegate.organize(input);
                    // Fixed artificial content only; never capture wire headers, reasoning or error bodies.
                    try{Files.writeString(Path.of("notes/wp4-2-evidence/live/response-"+source.current.id+"-"+ATTEMPT+".json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(reply));}catch(Exception e){throw new Failure("EVIDENCE_WRITE");}
                    return reply;
                }
            };
        }
    }
    static final class FixedSource implements SummarySource {
        final BriefingService briefing;final JdbcTemplate db;final ObjectMapper json;final AiSettings settings;Example current;
        FixedSource(BriefingService b,JdbcTemplate d,ObjectMapper j,AiSettings s){briefing=b;db=d;json=j;settings=s;}
        ObjectNode facts(){
            var facts=json.createObjectNode();
            if(current.kind.equals("PATIENT_NOTE")){fact(facts,"N1","备注原话",current.note);if(current.date!=null)fact(facts,"D1","约定联系日期",current.date);}
            else if(current.id.equals("partial")){fact(facts,"F1","申请数量","60");fact(facts,"F2","已兑现数量","20");fact(facts,"F3","申请尚余数量","40");fact(facts,"C1","覆盖范围","仅本次从零编写人工样例，未查询消费数据。");}
            else {fact(facts,"F1","已登记直接推荐人数","2");fact(facts,"C1","覆盖范围","历史未全部补录，实际推荐日期未知；没有记录不等于从未发生。");}
            return facts;
        }
        void fact(ObjectNode facts,String id,String label,String value){facts.set(id,json.createObjectNode().put("label",label).put("value",value));}
        public Snapshot capture(long session,String kind,Long patient){
            var me=briefing.context(session);if(current==null||!current.kind.equals(kind))throw new IllegalStateException("No fixed fixture selected");
            String day=db.queryForObject("SELECT (clock_timestamp() AT TIME ZONE 'Asia/Shanghai')::date::text",String.class);var facts=facts();var refs=json.createObjectNode();facts.fieldNames().forEachRemaining(id->refs.set(id,json.createObjectNode().put("id",id).put("label","人工夹具原文").put("url","/pages/briefing/briefing")));
            return new Snapshot(Long.parseLong(me.path("actorId").asText()),Long.parseLong(me.path("tenantId").asText()),me.path("role").asText(),kind,patient,TextOrganizer.Origin.SYNTHETIC_FIXTURE,facts,refs,AiSettings.hash(current.id+facts+day+settings.fingerprint()),db.queryForObject("SELECT clock_timestamp()::text",String.class),day);
        }
        public void finish(long session){briefing.context(session);}
    }
}
