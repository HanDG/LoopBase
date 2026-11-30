package com.loopbase.kernel.briefing;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.kernel.memory.BriefingException;
import com.loopbase.kernel.memory.BriefingService;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AiSummaryService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final SummarySource sources;
    private final TextOrganizer organizer;
    private final AiSettings settings;
    private final BriefingService briefing;
    private final TransactionTemplate tx;
    private final SummaryOutput output;
    public AiSummaryService(JdbcTemplate db,ObjectMapper json,SummarySource sources,TextOrganizer organizer,AiSettings settings,BriefingService briefing,PlatformTransactionManager transactions){this.db=db;this.json=json;this.sources=sources;this.organizer=organizer;this.settings=settings;this.briefing=briefing;tx=new TransactionTemplate(transactions);output=new SummaryOutput(json);}
    public JsonNode status(long session,String kind,Long patient){
        return tx.execute(t->{var s=sources.capture(session,kind,patient);var rows=db.queryForList("SELECT * FROM clinic_ai_interpretation WHERE tenant_id=? AND actor_id=? AND actor_role=? AND kind=? AND patient_id IS NOT DISTINCT FROM ? ORDER BY id DESC LIMIT 1",s.tenant(),s.actor(),s.role(),kind,patient);var result=view(s,rows.isEmpty()?null:rows.get(0));sources.finish(session);return result;});
    }
    public JsonNode operation(long session,String operation){
        operationId(operation);
        return tx.execute(t->{var me=briefing.context(session);var rows=db.queryForList("SELECT * FROM clinic_ai_interpretation WHERE tenant_id=? AND actor_id=? AND actor_role=? AND operation_id=?",Long.parseLong(me.path("tenantId").asText()),Long.parseLong(me.path("actorId").asText()),me.path("role").asText(),operation);
            if(rows.isEmpty())throw new BriefingException(404,"未找到当前身份的整理操作");var row=rows.get(0);var s=sources.capture(session,row.get("kind").toString(),(Long)row.get("patient_id"));var result=view(s,row);sources.finish(session);return result;});
    }
    private record Prepared(SummarySource.Snapshot snapshot,Map<String,Object> row,JsonNode immediate) { }
    public JsonNode generate(long session,String kind,Long patient,JsonNode form){
        if(form==null||!form.isObject()||form.size()!=2||!form.path("operationId").isTextual()||!form.path("expectedSourceHash").isTextual())throw new BriefingException(400,"请核对整理操作和来源版本");
        String op=form.path("operationId").asText(),hash=form.path("expectedSourceHash").asText();operationId(op);if(!hash.matches("[a-f0-9]{64}"))throw new BriefingException(400,"来源版本无效");
        Prepared prepared=tx.execute(t->{
            // Protect the single test run cap across tenants; release before any provider request.
            db.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?,0))","ai-test-run:"+settings.runId);
            var s=sources.capture(session,kind,patient);
            var old=db.queryForList("SELECT * FROM clinic_ai_interpretation WHERE tenant_id=? AND actor_id=? AND actor_role=? AND operation_id=?",s.tenant(),s.actor(),s.role(),op);
            if(!old.isEmpty()){
                var row=old.get(0);if(!kind.equals(row.get("kind"))||!Objects.equals(patient,row.get("patient_id"))||!hash.equals(row.get("source_hash")))throw new BriefingException(409,"原操作对应不同的整理内容");
                var result=view(s,row);sources.finish(session);return new Prepared(s,row,result);
            }
            if(!s.sourceHash().equals(hash))throw new BriefingException(409,"依据已变化，请重新核对后整理");
            String reason=unavailable(s);if(reason!=null){var result=empty(s,reason);sources.finish(session);return new Prepared(s,null,result);}
            if(db.queryForObject("SELECT count(*) FROM clinic_ai_interpretation WHERE tenant_id=? AND actor_id=? AND actor_role=? AND kind=? AND patient_id IS NOT DISTINCT FROM ? AND state='RUNNING' AND deadline>clock_timestamp()",Long.class,s.tenant(),s.actor(),s.role(),kind,patient)>0)throw new BriefingException(409,"当前范围已有整理在进行，请核对原操作");
            var day=db.queryForMap("WITH costs AS (SELECT tenant_id,budget_day,test_run,currency,reserved_cost,settled_cost FROM clinic_ai_interpretation UNION ALL SELECT tenant_id,budget_day,test_run,currency,reserved_cost,settled_cost FROM clinic_followup_draft WHERE engine='PROVIDER' AND reserved_cost>0) SELECT coalesce(sum(coalesce(settled_cost,reserved_cost)),0) cost,count(*) FILTER(WHERE currency<>?) currencies FROM costs WHERE tenant_id=? AND budget_day=?::date",settings.currency,s.tenant(),s.day());
            var run=db.queryForMap("WITH costs AS (SELECT tenant_id,budget_day,test_run,currency,reserved_cost,settled_cost FROM clinic_ai_interpretation UNION ALL SELECT tenant_id,budget_day,test_run,currency,reserved_cost,settled_cost FROM clinic_followup_draft WHERE engine='PROVIDER' AND reserved_cost>0) SELECT coalesce(sum(coalesce(settled_cost,reserved_cost)),0) cost,count(*) calls,count(*) FILTER(WHERE currency<>?) currencies FROM costs WHERE test_run=?",settings.currency,settings.runId);
            if(((Number)day.get("currencies")).longValue()!=0||((Number)run.get("currencies")).longValue()!=0)reason="BUDGET_CURRENCY";
            else if(((BigDecimal)day.get("cost")).add(settings.reserve()).compareTo(settings.dailyLimit)>0||((BigDecimal)run.get("cost")).add(settings.reserve()).compareTo(settings.testLimit)>0||((Number)run.get("calls")).longValue()>=settings.maxCalls)reason="BUDGET";
            if(reason!=null){var result=empty(s,reason);sources.finish(session);return new Prepared(s,null,result);}
            var id=db.queryForObject("INSERT INTO clinic_ai_interpretation(tenant_id,actor_id,actor_role,source_session,operation_id,kind,patient_id,source_hash,source_as_of,config_fingerprint,provider,requested_model,test_run,budget_day,currency,pricing,reserved_cost,deadline,state) VALUES(?,?,?,?,?,?,?,?,?::timestamptz,?,?,?,?,?::date,?,?::jsonb,?,clock_timestamp()+interval '20 seconds','RUNNING') RETURNING id",Long.class,s.tenant(),s.actor(),s.role(),session,op,kind,patient,hash,s.asOf(),settings.fingerprint(),settings.provider,settings.model,settings.runId,s.day(),settings.currency,settings.pricing(json),settings.reserve());
            var row=db.queryForMap("SELECT * FROM clinic_ai_interpretation WHERE id=?",id);sources.finish(session);return new Prepared(s,row,null);
        });
        if(prepared.immediate()!=null)return prepared.immediate();
        TextOrganizer.Output reply=null;String failure=null;JsonNode validated=null;
        try{reply=organizer.organize(new TextOrganizer.Input(prepared.snapshot().origin(),kind,prepared.snapshot().facts()));validated=output.validate(reply.content(),prepared.snapshot());}
        catch(TextOrganizer.Failure e){failure=e.code();}catch(Exception e){failure="PROVIDER_UNKNOWN";}
        final var answer=reply;final var result=validated;final String problem=failure;
        long id=((Number)prepared.row().get("id")).longValue();
        try{return tx.execute(t->{
            var current=sources.capture(session,kind,patient);String reason=problem;
            if(!prepared.snapshot().sourceHash().equals(current.sourceHash())||unavailable(current)!=null)reason="FACTS_CHANGED";
            if(db.queryForObject("SELECT clock_timestamp()>deadline FROM clinic_ai_interpretation WHERE id=?",Boolean.class,id))reason="PROVIDER_TIMEOUT";
            sources.finish(session);store(id,reason,result,answer);
            return view(current,db.queryForMap("SELECT * FROM clinic_ai_interpretation WHERE id=?",id));
        });}catch(BriefingException denied){
            // Auth failure rolls its transaction back; a separate accounting-only transaction keeps no private text.
            tx.execute(t->{store(id,"ACCESS_CHANGED",null,answer);return null;});throw denied;
        }
    }
    private void store(long id,String reason,JsonNode result,TextOrganizer.Output answer){
        BigDecimal charge=null;String usage=null;
        if(answer!=null&&answer.inputTokens()!=null&&answer.outputTokens()!=null&&answer.inputTokens()<=settings.maxInput&&answer.outputTokens()<=settings.maxOutput){charge=settings.cost(answer.inputTokens(),answer.outputTokens());usage=json.createObjectNode().put("inputTokens",answer.inputTokens().toString()).put("outputTokens",answer.outputTokens().toString()).toString();}
        boolean ready=reason==null&&result!=null;
        db.update("UPDATE clinic_ai_interpretation SET state=?,reason=?,result=?::jsonb,usage=?::jsonb,returned_model=?,settled_cost=?,finished_at=clock_timestamp() WHERE id=? AND state='RUNNING'",ready?"READY":"UNAVAILABLE",reason,ready?result.toString():null,usage,answer==null?null:answer.model(),charge,id);
    }
    private String unavailable(SummarySource.Snapshot s){
        if(s.kind().equals("PATIENT_NOTE")&&s.facts().path("N1").path("value").asText().isBlank())return "EMPTY";
        if(s.origin()==TextOrganizer.Origin.DATABASE&&!organizer.simulated())return "PRIVACY";
        String reason=organizer.unavailable(s.origin());if(reason!=null)return reason;
        return settings.invalid();
    }
    private ObjectNode empty(SummarySource.Snapshot s,String reason){return json.createObjectNode().put("state",reason==null?"NOT_REQUESTED":reason.equals("EMPTY")?"NOT_REQUESTED":"UNAVAILABLE").put("reason",reason).put("message",message(reason)).put("sourceHash",s.sourceHash()).put("sourceAsOf",s.asOf()).put("simulated",organizer.simulated()).put("canGenerate",reason==null);}
    private JsonNode view(SummarySource.Snapshot s,Map<String,Object> row){
        String unavailable=unavailable(s);var view=empty(s,unavailable);if(row==null)return view;
        view.put("operationId",row.get("operation_id").toString());if(unavailable!=null)return view;
        if(!s.sourceHash().equals(row.get("source_hash"))||!settings.fingerprint().equals(row.get("config_fingerprint")))return view.put("state","STALE").put("reason","FACTS_CHANGED").put("message",message("FACTS_CHANGED"));
        String state=row.get("state").toString(),reason=(String)row.get("reason");
        if(state.equals("RUNNING")&&db.queryForObject("SELECT clock_timestamp()>?::timestamptz",Boolean.class,row.get("deadline").toString())){state="UNAVAILABLE";reason="PROVIDER_UNKNOWN";}
        view.put("state",state).put("reason",reason).put("message",state.equals("RUNNING")?"已保存，稍后整理；可核对原操作。":state.equals("READY")?organizer.simulated()?"模拟整理，仅测试":"AI整理，原记录为准":message(reason));
        if(state.equals("READY"))try{view.set("result",output.render(json.readTree(row.get("result").toString()),s));view.put("generatedAt",row.get("finished_at").toString());}catch(Exception e){view.remove("result");return view.put("state","UNAVAILABLE").put("reason","INVALID_OUTPUT").put("message",message("INVALID_OUTPUT"));}
        return view;
    }
    private static void operationId(String op){if(op==null||!op.matches("[A-Za-z0-9_-]{12,80}"))throw new BriefingException(400,"整理操作编号无效");}
    private static String message(String code){if(code==null)return "尚未整理，可按需整理。";return switch(code){case "EMPTY"->"未填写情况，以下仅显示已有记录。";case "PRIVACY"->"尚未启用真实数据整理，以下为已登记记录。";case "BUDGET","BUDGET_CURRENCY"->"整理额度暂不可用，以下为已登记记录。";case "FACTS_CHANGED"->"依据已变化，旧整理不再作为最新内容，请核对后重新整理。";default->"整理暂不可用，以下为已登记记录。";};}
}
