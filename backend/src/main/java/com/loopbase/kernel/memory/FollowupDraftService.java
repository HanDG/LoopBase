package com.loopbase.kernel.memory;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.loopbase.kernel.briefing.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;

/** Draft generation has no business side effects. Only confirm enters FollowupService. */
@Service
public class FollowupDraftService {
    private final JdbcTemplate db;private final ObjectMapper json;private final VisitAccess access;
    private final FollowupService followups;private final TextOrganizer organizer;private final AiSettings settings;
    private final TransactionTemplate tx;private final String mode;
    public FollowupDraftService(JdbcTemplate db,ObjectMapper json,VisitAccess access,FollowupService followups,TextOrganizer organizer,AiSettings settings,PlatformTransactionManager manager,@Value("${loopbase.followup-drafts.mode:local}") String mode){this.db=db;this.json=json;this.access=access;this.followups=followups;this.organizer=organizer;this.settings=settings;this.tx=new TransactionTemplate(manager);this.mode=mode;}
    private PatientException reject(int status,String message){return new PatientException(status,message);}
    private JsonNode parse(Object value){try{return json.readTree(value.toString());}catch(Exception e){throw new IllegalStateException(e);}}
    private String text(JsonNode f,String key,int max,boolean required){var v=f.path(key);if(!v.isMissingNode()&&!v.isNull()&&!v.isTextual())throw reject(400,"请核对"+key);String s=v.isNull()?"":v.asText("").trim();if(s.length()>max||(required&&s.isEmpty()))throw reject(400,"请核对"+key);return s;}
    private void fields(JsonNode f,Set<String> allowed){if(f==null||!f.isObject())throw reject(400,"请填写草稿表单");f.fieldNames().forEachRemaining(k->{if(!allowed.contains(k))throw reject(400,"不支持的草稿字段："+k);});}
    private long id(String value){try{if(value==null||!value.matches("[1-9][0-9]{0,18}"))throw new NumberFormatException();return Long.parseLong(value);}catch(NumberFormatException e){throw reject(400,"请核对编号");}}
    private String operation(JsonNode f){String s=text(f,"operationId",80,true);if(!s.matches("[A-Za-z0-9_-]{12,80}"))throw reject(400,"操作编号无效");return s;}
    private record Context(VisitAccess.Actor actor,String hash,LocalDate today) { }
    private Context capture(long source,long patient,boolean write){var c=access.actor(source,false,write,patient);String patientRow=db.queryForObject("SELECT to_jsonb(p)::text FROM clinic_patient p WHERE tenant_id=? AND id=?",String.class,c.tenant(),patient);var contacts=db.queryForList("SELECT jsonb_build_object('relation',to_jsonb(p),'contact',to_jsonb(c))::text FROM patient_contact p JOIN clinic_contact c ON c.id=p.contact_id AND c.tenant_id=p.tenant_id WHERE p.tenant_id=? AND p.patient_id=? ORDER BY p.contact_id",String.class,c.tenant(),patient);var today=db.queryForObject("SELECT (clock_timestamp() AT TIME ZONE 'Asia/Shanghai')::date",LocalDate.class);String hash=AiSettings.hash(c.tenant()+":"+patient+":"+c.identity()+":"+c.role()+":"+today+":"+patientRow+":"+contacts);return new Context(c,hash,today);}
    @Transactional public JsonNode context(long source,String patient){var c=capture(source,id(patient),false);access.finish(c.actor());return json.createObjectNode().put("sourceHash",c.hash()).put("today",c.today().toString()).put("engine",mode.equals("local")?"LOCAL_RULES":"PROVIDER").put("canGenerate",mode.equals("local")||unavailable()==null);}
    private String unavailable(){if(!mode.equals("provider"))return "DISABLED";if(!organizer.simulated())return "PRIVACY";String reason=organizer.unavailable(TextOrganizer.Origin.DATABASE);return reason==null?settings.invalid():reason;}
    private Map<String,Object> find(Context c,long target,boolean lock){var rows=db.queryForList("SELECT * FROM clinic_followup_draft WHERE tenant_id=? AND patient_id=? AND actor_id=? AND actor_role=? AND id=?"+(lock?" FOR UPDATE":""),c.actor().tenant(),c.actor().patient(),c.actor().identity(),c.actor().role().name(),target);if(rows.isEmpty())throw reject(404,"未找到当前身份的草稿");return rows.get(0);}
    private ObjectNode view(Context c,Map<String,Object> r){var out=json.createObjectNode().put("id",r.get("id").toString()).put("operationId",r.get("operation_id").toString()).put("sourceHash",r.get("source_hash").toString()).put("engine",r.get("engine").toString()).put("state",r.get("state").toString()).put("reason",(String)r.get("reason"));
        if(r.get("state").equals("CONFIRMED")){out.set("saved",parse(r.get("confirmed_result")));return out;}
        if(!c.hash().equals(r.get("source_hash")))return out.put("state","STALE").put("reason","FACTS_CHANGED");
        if(r.get("state").equals("RUNNING")&&db.queryForObject("SELECT clock_timestamp()>?::timestamptz",Boolean.class,r.get("deadline").toString()))return out.put("state","UNKNOWN").put("reason","PROVIDER_UNKNOWN");
        if(r.get("state").equals("READY"))out.set("proposal",parse(r.get("proposal")));return out;
    }
    @Transactional public JsonNode get(long source,String target){var s=access.valid(source,false);var located=db.queryForList("SELECT patient_id FROM clinic_followup_draft WHERE tenant_id=? AND actor_id=? AND actor_role=? AND id=?",Long.class,s.tenantId(),s.identityId(),s.roleType().name(),id(target));if(located.isEmpty())throw reject(404,"未找到当前身份的草稿");var c=capture(source,located.get(0),false);var out=view(c,find(c,id(target),false));access.finish(c.actor());return out;}
    private record Prepared(Context context,Map<String,Object> row,JsonNode immediate) { }
    private String budget(Context c){
        String costs="WITH costs AS (SELECT tenant_id,budget_day,test_run,currency,reserved_cost,settled_cost FROM clinic_ai_interpretation UNION ALL SELECT tenant_id,budget_day,test_run,currency,reserved_cost,settled_cost FROM clinic_followup_draft WHERE engine='PROVIDER' AND reserved_cost>0) ";
        var day=db.queryForMap(costs+"SELECT coalesce(sum(coalesce(settled_cost,reserved_cost)),0) cost,count(*) FILTER(WHERE currency<>?) currencies FROM costs WHERE tenant_id=? AND budget_day=?",settings.currency,c.actor().tenant(),c.today());
        var run=db.queryForMap(costs+"SELECT coalesce(sum(coalesce(settled_cost,reserved_cost)),0) cost,count(*) calls,count(*) FILTER(WHERE currency<>?) currencies FROM costs WHERE test_run=?",settings.currency,settings.runId);
        if(((Number)day.get("currencies")).longValue()>0||((Number)run.get("currencies")).longValue()>0)return "BUDGET_CURRENCY";
        return ((BigDecimal)day.get("cost")).add(settings.reserve()).compareTo(settings.dailyLimit)>0||((BigDecimal)run.get("cost")).add(settings.reserve()).compareTo(settings.testLimit)>0||((Number)run.get("calls")).longValue()>=settings.maxCalls?"BUDGET":null;
    }
    public JsonNode generate(long source,String patientId,JsonNode f){
        if(TransactionSynchronizationManager.isActualTransactionActive())throw new IllegalStateException("Draft generation must start outside a transaction");
        fields(f,Set.of("operationId","expectedSourceHash","text"));String op=operation(f),hash=text(f,"expectedSourceHash",64,true),raw=text(f,"text",2000,true);if(!hash.matches("[a-f0-9]{64}"))throw reject(400,"草稿依据版本无效");long patient=id(patientId);String digest=AiSettings.hash(hash+"\n"+raw);
        Prepared prepared=tx.execute(t->{
            if(mode.equals("provider"))db.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?,0))","ai-test-run:"+settings.runId);
            var c=capture(source,patient,true);var old=db.queryForList("SELECT * FROM clinic_followup_draft WHERE tenant_id=? AND actor_id=? AND actor_role=? AND operation_id=?",c.actor().tenant(),c.actor().identity(),c.actor().role().name(),op);
            if(!old.isEmpty()){var row=old.get(0);if(!row.get("patient_id").toString().equals(patientId)||!digest.equals(row.get("payload_digest")))throw reject(409,"原操作属于不同的草稿内容");var out=view(c,row);access.finish(c.actor());return new Prepared(c,row,out);}
            if(!hash.equals(c.hash()))throw reject(409,"客户或联系人已变化，请重新核对");String engine=mode.equals("local")?"LOCAL_RULES":"PROVIDER",reason=mode.equals("local")?null:unavailable();
            if(reason==null&&engine.equals("PROVIDER"))reason=raw.getBytes(java.nio.charset.StandardCharsets.UTF_8).length+4096>settings.maxInput?"INPUT_TOO_LARGE":budget(c);
            if(db.queryForObject("SELECT count(*) FROM clinic_followup_draft WHERE tenant_id=? AND actor_id=? AND patient_id=? AND state='RUNNING' AND deadline>clock_timestamp()",Long.class,c.actor().tenant(),c.actor().identity(),patient)>0)throw reject(409,"已有整理在进行，请核对原操作");
            BigDecimal reserve=reason==null&&engine.equals("PROVIDER")?settings.reserve():BigDecimal.ZERO;
            long target=db.queryForObject("INSERT INTO clinic_followup_draft(tenant_id,patient_id,actor_id,actor_role,source_session,operation_id,payload_digest,source_hash,raw_text,engine,state,reason,deadline,test_run,currency,reserved_cost) VALUES (?,?,?,?,?,?,?,?,?,?,?, ?,clock_timestamp()+interval '20 seconds',?,?,?) RETURNING id",Long.class,c.actor().tenant(),patient,c.actor().identity(),c.actor().role().name(),source,op,digest,hash,raw,engine,reason==null?"RUNNING":"UNAVAILABLE",reason,engine.equals("PROVIDER")?settings.runId:null,reserve.signum()>0?settings.currency:null,reserve);
            var row=find(c,target,false);access.finish(c.actor());return new Prepared(c,row,reason==null?null:view(c,row));
        });
        if(prepared.immediate()!=null)return prepared.immediate();
        JsonNode proposal=null;TextOrganizer.Output answer=null;String failure=null;
        try{if(prepared.row().get("engine").equals("LOCAL_RULES"))proposal=FollowupDraftRules.draft(json,raw,prepared.context().today());else{var facts=json.createObjectNode().put("text",raw).put("today",prepared.context().today().toString());answer=organizer.organize(new TextOrganizer.Input(TextOrganizer.Origin.DATABASE,"FOLLOWUP_DRAFT",facts));proposal=validate(parse(answer.content()),raw,prepared.context().today(),true);}}
        catch(TextOrganizer.Failure e){failure=Set.of("PROVIDER_TIMEOUT","PROVIDER_UNKNOWN","INVALID_OUTPUT","PROVIDER_AUTH","PROVIDER_LIMIT","PROVIDER_ERROR","PRIVACY","INPUT_TOO_LARGE").contains(e.code())?e.code():"PROVIDER_UNKNOWN";}catch(Exception e){failure="INVALID_OUTPUT";}
        final var result=proposal;final var usage=answer;final String reason=failure;long target=((Number)prepared.row().get("id")).longValue();
        try{return tx.execute(t->{var current=capture(source,patient,true);String problem=reason;if(!current.hash().equals(hash))problem="FACTS_CHANGED";if(db.queryForObject("SELECT clock_timestamp()>deadline FROM clinic_followup_draft WHERE id=?",Boolean.class,target))problem="PROVIDER_TIMEOUT";access.finish(current.actor());settle(target,problem,result,usage,prepared.row().get("engine").equals("LOCAL_RULES"));return view(current,find(current,target,false));});}
        catch(PatientException|com.loopbase.kernel.ledger.PointService.Rejected denied){tx.executeWithoutResult(t->settle(target,"ACCESS_CHANGED",null,usage,false));throw denied;}
    }
    private void settle(long target,String reason,JsonNode proposal,TextOrganizer.Output usage,boolean local){
        Long in=null,out=null;BigDecimal cost=local?BigDecimal.ZERO:null;String model=null;
        if(usage!=null){model=usage.model()!=null&&usage.model().length()<=160?usage.model():null;if(usage.inputTokens()!=null&&usage.outputTokens()!=null&&usage.inputTokens()>=0&&usage.outputTokens()>=0&&usage.inputTokens()<=settings.maxInput&&usage.outputTokens()<=settings.maxOutput){in=usage.inputTokens();out=usage.outputTokens();cost=settings.cost(in,out);}}
        db.update("UPDATE clinic_followup_draft SET state=?,reason=?,proposal=?::jsonb,settled_cost=?,input_tokens=?,output_tokens=?,returned_model=?,finished_at=clock_timestamp() WHERE id=? AND state='RUNNING'",reason==null&&proposal!=null?"READY":"UNAVAILABLE",reason,reason==null&&proposal!=null?proposal.toString():null,cost,in,out,model,target);
    }
    private ObjectNode validate(JsonNode raw,String original,LocalDate today,boolean generated){
        fields(raw,Set.of("title","note","dueDate","duePeriod","dueTime","warnings"));String title=text(raw,"title",200,true),note=text(raw,"note",2000,false),day=text(raw,"dueDate",10,false),period=text(raw,"duePeriod",16,true),time=text(raw,"dueTime",5,false);
        if(!Set.of("ANY","MORNING","AFTERNOON","EVENING").contains(period)||!raw.path("warnings").isArray()||raw.path("warnings").size()>8)throw reject(400,"草稿结构无效");
        try{if(!day.isEmpty()&&(!day.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")||LocalDate.parse(day).getYear()<1))throw new IllegalArgumentException();if(!time.isEmpty()&&(!time.matches("[0-9]{2}:[0-9]{2}")||LocalTime.parse(time)==null))throw new IllegalArgumentException();}catch(Exception e){throw reject(400,"草稿日期或时间无效");}
        if(day.isEmpty()&&(!period.equals("ANY")||!time.isEmpty())||!time.isEmpty()&&!period.equals("ANY"))throw reject(400,"请核对草稿日期与时段");
        var out=json.createObjectNode().put("title",title).put("note",note).put("dueDate",day.isEmpty()?null:day).put("duePeriod",period).put("dueTime",time.isEmpty()?null:time);var warnings=out.putArray("warnings");for(var warning:raw.path("warnings")){if(!warning.isTextual()||warning.asText().length()>200)throw reject(400,"草稿提示无效");warnings.add(warning.asText());}
        if(generated){var reference=FollowupDraftRules.draft(json,original,today);if(!note.equals(original)||!Objects.equals(out.get("dueDate"),reference.get("dueDate"))||!Objects.equals(out.get("dueTime"),reference.get("dueTime"))||!period.equals(reference.path("duePeriod").asText()))throw reject(400,"草稿未能保留原话和日期依据");for(var warning:reference.path("warnings"))if(!warnings.toString().contains(warning.asText()))warnings.add(warning);}
        return out;
    }
    @Transactional public JsonNode confirm(long source,String draftId,JsonNode f){
        fields(f,Set.of("operationId","expectedSourceHash","confirmed","proposal","contactId"));String op=operation(f),hash=text(f,"expectedSourceHash",64,true);if(!f.path("confirmed").isBoolean()||!f.path("confirmed").asBoolean())throw reject(400,"请先核对并确认草稿");
        var s=access.valid(source,false);var candidates=db.queryForList("SELECT patient_id FROM clinic_followup_draft WHERE tenant_id=? AND actor_id=? AND actor_role=? AND id=?",Long.class,s.tenantId(),s.identityId(),s.roleType().name(),id(draftId));if(candidates.isEmpty())throw reject(404,"未找到当前身份的草稿");var c=capture(source,candidates.get(0),true);var row=find(c,id(draftId),true);String digest=AiSettings.hash(db.queryForObject("SELECT ?::jsonb::text",String.class,f.toString()));
        if(row.get("state").equals("CONFIRMED")){if(!op.equals(row.get("confirmed_operation"))||!digest.equals(row.get("confirmed_digest")))throw reject(409,"此草稿已保存，请打开原事项");access.finish(c.actor());return parse(row.get("confirmed_result"));}
        if(!row.get("state").equals("READY")||!hash.equals(row.get("source_hash"))||!hash.equals(c.hash()))throw reject(409,"草稿依据已变化，请重新核对客户和联系人");
        var proposal=validate(f.path("proposal"),row.get("raw_text").toString(),c.today(),false);var body=proposal.deepCopy();body.remove("warnings");body.put("operationId",op).put("patientId",Long.toString(c.actor().patient()));if(f.hasNonNull("contactId"))body.put("contactId",text(f,"contactId",19,true));
        var saved=followups.createConfirmed(source,body,"AI_CONFIRMED");db.update("UPDATE clinic_followup_draft SET state='CONFIRMED',confirmed_operation=?,confirmed_digest=?,confirmed_result=?::jsonb,confirmed_task_id=? WHERE id=?",op,digest,saved.toString(),id(saved.path("id").asText()),id(draftId));access.finish(c.actor());return saved;
    }
}
