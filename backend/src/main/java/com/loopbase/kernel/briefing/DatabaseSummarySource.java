package com.loopbase.kernel.briefing;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.loopbase.kernel.memory.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

public class DatabaseSummarySource implements SummarySource {
    private final BriefingService briefing;
    private final PatientService patients;
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final AiSettings settings;
    public DatabaseSummarySource(BriefingService briefing,PatientService patients,JdbcTemplate db,ObjectMapper json,AiSettings settings){this.briefing=briefing;this.patients=patients;this.db=db;this.json=json;this.settings=settings;}
    public Snapshot capture(long source,String kind,Long patient){
        var me=briefing.context(source);long actor=Long.parseLong(me.path("actorId").asText()),tenant=Long.parseLong(me.path("tenantId").asText());
        var facts=json.createObjectNode();var refs=json.createObjectNode();var version=json.createObjectNode();
        String today=db.queryForObject("SELECT (clock_timestamp() AT TIME ZONE 'Asia/Shanghai')::date::text",String.class);
        if(kind.equals("PATIENT_NOTE")){
            if(patient==null)throw new BriefingException(400,"请核对客户编号");
            JsonNode p;try{p=patients.get(new PatientService.Context(source,actor,tenant),patient);}catch(PatientException e){throw new BriefingException(e.status(),"未找到当前诊所可见的客户记录");}
            version.set("patient",p);String url="/pages/patients/patients?id="+patient;
            add(facts,refs,"N1","备注原话",p.path("note").asText(),url,"客户联系原记录");
            if(p.hasNonNull("contactDate"))add(facts,refs,"D1","约定联系日期",p.path("contactDate").asText(),url,"联系约定");
        }else if(kind.equals("BRIEFING")){
            if(!me.path("allowBriefing").asBoolean())throw new BriefingException(403,"老板尚未开放简报查看");
            var b=briefing.briefing(source,null,0).deepCopy();((ObjectNode)b).remove("generatedAt");version.set("briefing",b);
            int n=0;
            for(String field:List.of("contactsCount","bookedAppointmentsCount","bookedCustomerCount","changesCount","requestsCount"))
                if(b.has(field))add(facts,refs,"F"+(++n),field,b.path(field).asText(),"/pages/briefing/briefing?section="+(field.equals("requestsCount")?"requests":field.equals("contactsCount")?"contacts":field.equals("changesCount")?"changes":"appointments"),field);
            if(b.has("points"))for(String field:List.of("balance","redeemed","reward"))add(facts,refs,"F"+(++n),"Point "+field,b.path("points").path(field).asText(),"/pages/briefing/briefing?section=points","Point计算依据");
            for(String section:List.of("contacts","bookedAppointments","requests","attention","changes")){
                int index=0;
                for(var row:b.path(section)){
                    if(++index>5)break;
                    String target=section.equals("changes")?row.path("patientId").asText():row.path("patientId").asText(row.path("id").asText());
                    String url="/pages/patients/patients?id="+target;
                    for(String field:List.of("contactDate","contactText","time","remaining","directCount","indirectCount","action"))
                        if(row.hasNonNull(field))add(facts,refs,"F"+(++n),section+" 客户代号C"+index+" "+field,row.path(field).asText(),url,"当前业务原记录");
                }
            }
            add(facts,refs,"C1","覆盖范围",b.path("coverageText").asText(),"/pages/briefing/briefing","事实覆盖说明");
        }else throw new BriefingException(400,"整理范围无效");
        version.set("permissions",me);version.put("day",today).put("kind",kind).put("config",settings.fingerprint());
        String hash=AiSettings.hash(version.toString());
        return new Snapshot(actor,tenant,me.path("role").asText(),kind,patient,TextOrganizer.Origin.DATABASE,facts,refs,hash,db.queryForObject("SELECT clock_timestamp()::text",String.class),today);
    }
    private void add(ObjectNode facts,ObjectNode refs,String key,String label,String value,String url,String sourceLabel){facts.set(key,json.createObjectNode().put("label",label).put("value",value));refs.set(key,json.createObjectNode().put("id",key).put("label",sourceLabel).put("url",url));}
    public void finish(long source){briefing.context(source);}
}
