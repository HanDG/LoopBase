package com.loopbase.kernel.memory;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.service.*;
import java.util.*;
import java.time.LocalDate;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BriefingService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final SessionService sessions;
    private final IdentityMapper identities;
    private final PlatformAdminGrantService grants;
    private final String snapshotSql;
    public BriefingService(JdbcTemplate db,ObjectMapper json,SessionService sessions,IdentityMapper identities,PlatformAdminGrantService grants){this.db=db;this.json=json;this.sessions=sessions;this.identities=identities;this.grants=grants;try(var stream=new ClassPathResource("briefing.sql").getInputStream()){snapshotSql=new String(stream.readAllBytes(),StandardCharsets.UTF_8);}catch(java.io.IOException e){throw new IllegalStateException(e);}}
    private SessionService.SessionView valid(long source){
        var s=sessions.validateById(source).orElseThrow(()->new BriefingException(401,"访问已失效，请重新进入"));
        if(s.kind()!=SessionKind.TENANT || s.restricted() || !Set.of(RoleType.OWNER,RoleType.FRONTDESK).contains(s.roleType()))throw new BriefingException(403,"请从诊所工作台进入");
        return s;
    }
    private SessionService.SessionView actor(long source,boolean write){
        var s=valid(source);if(write)grants.lockGrantDomain();
        if(!"ACTIVE".equals(identities.lockStatusByIdNoKeyUpdate(s.identityId())))throw new BriefingException(409,"身份已变化，请重新进入");
        db.queryForList("SELECT id FROM tenant WHERE id=? FOR NO KEY UPDATE",s.tenantId());
        return valid(source);
    }
    private void finish(long source,SessionService.SessionView c){
        db.queryForList("SELECT id FROM session WHERE id=? FOR UPDATE",source);
        var s=valid(source);
        if(s.identityId()!=c.identityId() || !Objects.equals(s.tenantId(),c.tenantId()) || s.roleType()!=c.roleType() || db.queryForObject("SELECT count(*) FROM session WHERE id=? AND NOT revoked AND expires_at>clock_timestamp()",Long.class,source)!=1)throw new BriefingException(401,"访问已失效，本次未保存");
    }
    private ObjectNode setting(long tenant){
        var rows=db.queryForList("SELECT allow_dentist_view_briefing,allow_dentist_view_points,briefing_version FROM clinic_point_setting WHERE tenant_id=?",tenant);
        var out=json.createObjectNode().put("allowDentistViewBriefing",false).put("allowDentistViewPoints",false).put("version","0");
        if(!rows.isEmpty()){var r=rows.get(0);out.put("allowDentistViewBriefing",(Boolean)r.get("allow_dentist_view_briefing")).put("allowDentistViewPoints",(Boolean)r.get("allow_dentist_view_points")).put("version",r.get("briefing_version").toString());}
        return out;
    }
    @Transactional
    public JsonNode context(long source) {
        var c = actor(source, false);
        var s = setting(c.tenantId());
        boolean owner = c.roleType() == RoleType.OWNER;
        var out = json.createObjectNode().put("actorId", Long.toString(c.identityId()))
                .put("tenantId", Long.toString(c.tenantId())).put("role", c.roleType().name())
                .put("tenantName", db.queryForObject("SELECT name FROM tenant WHERE id=?", String.class, c.tenantId()))
                .put("allowBriefing", owner || s.path("allowDentistViewBriefing").asBoolean())
                .put("allowPoints", owner || s.path("allowDentistViewPoints").asBoolean());
        finish(source, c);
        return out;
    }
    private record Range(LocalDate start,LocalDate end) { }
    private Range range(String start,String end){if(start==null&&end==null)return new Range(null,null);try{if(start==null||end==null||!start.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")||!end.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new IllegalArgumentException();var a=LocalDate.parse(start);var b=LocalDate.parse(end);if(a.isAfter(b))throw new IllegalArgumentException();return new Range(a,b);}catch(Exception e){throw new BriefingException(400,"请填写有效的起止日期");}}
    private ObjectNode snapshot(SessionService.SessionView c,Range range){var s=(ObjectNode)parse(db.queryForObject(snapshotSql,String.class,c.tenantId(),range.start(),range.end()));if(c.roleType()!=RoleType.OWNER&&!s.path("allowBriefing").asBoolean())throw new BriefingException(403,"老板尚未开放简报查看");return s;}
    private ObjectNode metadata(JsonNode s,Range r){return json.createObjectNode().put("title","事实摘要").put("generatedAt",s.path("generatedAt").asText()).put("today",s.path("today").asText()).put("timeZone","Asia/Shanghai").put("start",r.start()==null?null:r.start().toString()).put("end",r.end()==null?null:r.end().toString()).put("missingReferralDates",s.path("missingReferralDates").asText()).put("coverageText","仅依据本诊所系统已有记录；未知推荐日期只计累计。历史奖励与兑现未必全量补录，未登记不等于未发生；不含消费或收入数据。").put("attentionText","从已登记关系看，可考虑保持联络。");}
    private List<JsonNode> patients(JsonNode snapshot){var out=new ArrayList<JsonNode>();snapshot.path("patients").forEach(out::add);return out;}
    private List<JsonNode> ranked(JsonNode snapshot,String level){if(!Set.of("direct","indirect").contains(level))throw new BriefingException(400,"请选择直接或二级推荐");String first=level+"Count",second=level.equals("direct")?"indirectCount":"directCount";var all=patients(snapshot);all.removeIf(p->p.path("directCount").asText().equals("0")&&p.path("indirectCount").asText().equals("0"));all.sort(Comparator.<JsonNode,BigInteger>comparing(p->new BigInteger(p.path(first).asText())).reversed().thenComparing(p->new BigInteger(p.path(second).asText()),Comparator.reverseOrder()).thenComparing(p->new BigInteger(p.path("id").asText())));return all;}
    private void section(ObjectNode out, String key, List<JsonNode> values, int limit, int offset) {
        out.put(key + "Count", Integer.toString(values.size()));
        out.put(key + "HasMore", values.size() > offset + limit);
        out.set(key, json.valueToTree(values.subList(Math.min(offset, values.size()), Math.min(offset + limit, values.size()))));
    }
    @Transactional public JsonNode briefing(long source,String section,int page){
        var c=actor(source,false);var r=range(null,null);var s=snapshot(c,r);var out=metadata(s,r);
        boolean points=c.roleType()==RoleType.OWNER||s.path("allowPoints").asBoolean();out.put("allowPoints",points);
        if(section!=null&&!Set.of("contacts","appointments","changes","attention","requests").contains(section))throw new BriefingException(400,"列表无效");
        if("requests".equals(section)&&!points)throw new BriefingException(403,"老板尚未开放Point查看");
        var due=patients(s);due.removeIf(p->!p.hasNonNull("contactDate")||p.path("contactDate").asText().compareTo(s.path("today").asText())>0);due.sort(Comparator.comparing((JsonNode p)->p.path("contactDate").asText()).thenComparing(p->new BigInteger(p.path("id").asText())));
        section(out,"contacts",due,"contacts".equals(section)?50:5,"contacts".equals(section)?page*50:0);
        section(out,"attention",ranked(s,"direct"),"attention".equals(section)?50:5,"attention".equals(section)?page*50:0);
        for(String key:List.of("appointments","changes","requests")){if(key.equals("requests")&&!points)continue;var list=new ArrayList<JsonNode>();s.path(key).forEach(list::add);section(out,key,list,key.equals(section)?50:5,key.equals(section)?page*50:0);}
        var today=new ArrayList<JsonNode>();s.path("appointments").forEach(p->{if(p.path("state").asText().equals("BOOKED"))today.add(p);});
        section(out,"bookedAppointments",today,5,0);out.put("bookedCustomerCount",Long.toString(today.stream().map(p->p.path("patientId").asText()).distinct().count()));
        if(points)out.set("points",s.path("points"));finish(source,c);return out;
    }
    @Transactional public JsonNode statistics(long source,String start,String end,String level,String cursor,Long root){
        var c=actor(source,false);var r=range(start,end);var s=snapshot(c,r);var out=metadata(s,r);
        var values=ranked(s,level);
        if(root!=null){String id=Long.toString(root);if(patients(s).stream().noneMatch(p->p.path("id").asText().equals(id)))throw new BriefingException(404,"未找到本诊所客户");var ids=new HashSet<String>();s.path("edges").forEach(e->{if(e.path("root").asText().equals(id)&&e.path("level").asText().equals(level))ids.add(e.path("child").asText());});values=patients(s);values.removeIf(p->!ids.contains(p.path("id").asText()));values.sort(Comparator.comparing(p->new BigInteger(p.path("id").asText())));}
        var binding=json.createObjectNode().put("actor",Long.toString(c.identityId())).put("tenant",Long.toString(c.tenantId())).put("role",c.roleType().name()).put("start",start).put("end",end).put("level",level).put("root",root==null?null:root.toString()).put("fingerprint",s.path("fingerprint").asText());
        int offset=0;if(cursor!=null){try{if(cursor.length()>2000)throw new IllegalArgumentException();var decoded=(ObjectNode)parse(new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.UTF_8));String raw=decoded.path("offset").asText();decoded.remove("offset");if(!raw.matches("[0-9]{1,7}")||!decoded.equals(binding))throw new IllegalArgumentException();offset=Integer.parseInt(raw);if(offset%50!=0)throw new IllegalArgumentException();}catch(Exception e){throw new BriefingException(409,"推荐记录或查询范围已变化，请刷新第一页");}}
        section(out,"items",values,50,offset);out.put("level",level);out.put("root",root==null?null:root.toString());out.put("fingerprint",s.path("fingerprint").asText());
        out.put("nextCursor",values.size()>offset+50?Base64.getUrlEncoder().withoutPadding().encodeToString(binding.put("offset",Integer.toString(offset+50)).toString().getBytes(StandardCharsets.UTF_8)):null);
        finish(source,c);return out;
    }
    @Transactional public JsonNode settings(long source){var c=actor(source,false);owner(c);var out=setting(c.tenantId());finish(source,c);return out;}
    private void owner(SessionService.SessionView c){if(c.roleType()!=RoleType.OWNER)throw new BriefingException(403,"只有老板可以设置查看权限");}
    @Transactional public JsonNode changeSetting(long source,JsonNode form){
        var c=actor(source,true);owner(c);
        fields(form,Set.of("operationId","expectedVersion","allowDentistViewBriefing"));
        String op=text(form,"operationId");if(!op.matches("[A-Za-z0-9_-]{12,80}"))throw new BriefingException(400,"提交编号无效");
        String version=decimal(form,"expectedVersion",true);
        if(!form.path("allowDentistViewBriefing").isBoolean())throw new BriefingException(400,"请选择查看权限");
        db.update("INSERT INTO clinic_point_setting(tenant_id) VALUES (?) ON CONFLICT DO NOTHING",c.tenantId());
        db.queryForList("SELECT tenant_id FROM clinic_point_setting WHERE tenant_id=? FOR UPDATE",c.tenantId());
        var old=db.queryForList("SELECT payload::text,result::text FROM briefing_setting_operation WHERE tenant_id=? AND actor_id=? AND operation_id=?",c.tenantId(),c.identityId(),op);
        if(!old.isEmpty()){if(!parse(old.get(0).get("payload").toString()).equals(form))throw new BriefingException(409,"提交编号已用于其他内容");var result=parse(old.get(0).get("result").toString());finish(source,c);return result;}
        var before=setting(c.tenantId());if(!before.path("version").asText().equals(version))throw new BriefingException(409,"设置已变化，请核对后重新保存");
        db.update("UPDATE clinic_point_setting SET allow_dentist_view_briefing=?,briefing_version=briefing_version+1 WHERE tenant_id=?",form.path("allowDentistViewBriefing").asBoolean(),c.tenantId());
        var result=setting(c.tenantId());db.update("INSERT INTO briefing_setting_operation(tenant_id,actor_id,operation_id,payload,before_data,result) VALUES (?,?,?,?::jsonb,?::jsonb,?::jsonb)",c.tenantId(),c.identityId(),op,form.toString(),before.toString(),result.toString());finish(source,c);return result;
    }
    @Transactional
    public JsonNode settingHistory(long source, int page) {
        var c = actor(source, false);
        owner(c);
        var items = db.query("SELECT id::text,actor_id::text,recorded_at::text,before_data::text,result::text "
                + "FROM briefing_setting_operation WHERE tenant_id=? ORDER BY id DESC LIMIT 51 OFFSET ?", (r,n) -> {
            var item = json.createObjectNode().put("id", r.getString(1)).put("actorId", r.getString(2))
                    .put("recordedAt", r.getString(3));
            item.set("before", parse(r.getString(4)));
            item.set("after", parse(r.getString(5)));
            return item;
        }, c.tenantId(), page * 50);
        var out = json.createObjectNode();
        out.set("items", json.valueToTree(items.subList(0, Math.min(50, items.size()))));
        out.put("hasMore", items.size() > 50);
        finish(source, c);
        return out;
    }
    private JsonNode parse(String s){try{return json.readTree(s);}catch(Exception e){throw new IllegalStateException(e);}}
    private void fields(JsonNode form,Set<String> allowed){if(form==null||!form.isObject())throw new BriefingException(400,"请填写表单");form.fieldNames().forEachRemaining(k->{if(!allowed.contains(k))throw new BriefingException(400,"不支持的字段："+k);});}
    private String text(JsonNode form,String key){if(!form.path(key).isTextual())throw new BriefingException(400,"请核对"+key);return form.path(key).asText();}
    private String decimal(JsonNode form,String key,boolean zero){var s=text(form,key);if(!s.matches(zero?"0|[1-9][0-9]{0,18}":"[1-9][0-9]{0,18}"))throw new BriefingException(400,"请核对"+key);try{Long.parseLong(s);}catch(NumberFormatException e){throw new BriefingException(400,"请核对"+key);}return s;}
}
