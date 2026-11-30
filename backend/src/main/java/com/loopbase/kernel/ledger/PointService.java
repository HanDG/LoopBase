package com.loopbase.kernel.ledger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.service.PlatformAdminGrantService;
import com.loopbase.kernel.identity.service.SessionService;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manual clinic Point only. Every write owns its scope, source session and immutable result. */
@Service
public class PointService {
    public record Context(long sessionId, long actorId, long tenantId) { }
    public static class Rejected extends RuntimeException {
        private final int status;
        private final String code;
        public Rejected(int status, String code, String message) { super(message); this.status=status; this.code=code; }
        public int status() { return status; }
        public String code() { return code; }
    }
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final IdentityMapper identities;
    private final PlatformAdminGrantService grants;
    private final SessionService sessions;
    private final com.loopbase.kernel.notification.NoticeEvents notices;
    public PointService(JdbcTemplate db, ObjectMapper json, IdentityMapper identities,
                        PlatformAdminGrantService grants, SessionService sessions,com.loopbase.kernel.notification.NoticeEvents notices) {
        this.db=db; this.json=json; this.identities=identities; this.grants=grants; this.sessions=sessions;this.notices=notices;
    }
    private Rejected reject(int status, String code, String message) { return new Rejected(status,code,message); }
    private RoleType authorize(Context c, boolean write, boolean capability) {
        var s=sessions.validateById(c.sessionId()).orElseThrow(() -> reject(401,"session_expired","会话已失效，请重新登录"));
        if (s.kind()!=SessionKind.TENANT || s.restricted() || s.identityId()!=c.actorId()
                || s.tenantId()==null || s.tenantId()!=c.tenantId()
                || (s.roleType()!=RoleType.OWNER && s.roleType()!=RoleType.FRONTDESK))
            throw reject(403,"point_forbidden","请从诊所工作台进入");
        if (s.roleType()!=RoleType.OWNER && (write || (!capability && !allowed(c))))
            throw reject(403,"point_forbidden",write?"仅老板可登记或调整积分":"老板尚未开放积分查看权限");
        return s.roleType();
    }
    private boolean allowed(Context c) {
        return Boolean.TRUE.equals(db.queryForObject("SELECT COALESCE((SELECT allow_dentist_view_points FROM clinic_point_setting WHERE tenant_id=?),false)",Boolean.class,c.tenantId()));
    }
    private ObjectNode patient(Context c, long id) {
        var rows=db.query("SELECT p.id,p.identity_id,p.name,p.referrer_id,COALESCE(i.phone,'') AS phone FROM clinic_patient p LEFT JOIN identity i ON i.id=p.identity_id WHERE p.tenant_id=? AND p.id=?",
                (r,n) -> {
                    var p=json.createObjectNode().put("id",r.getString("id")).put("identityId",r.getString("identity_id")).put("name",r.getString("name"));
                    Long ref=r.getObject("referrer_id",Long.class); if(ref==null)p.putNull("referrerId");else p.put("referrerId",Long.toString(ref));
                    String phone=r.getString("phone"); return p.put("phoneTail",phone.substring(Math.max(0,phone.length()-4)));
                },c.tenantId(),id);
        if(rows.isEmpty())throw reject(404,"point_not_found","未找到本诊所的记录"); return rows.get(0);
    }
    private ObjectNode chain(Context c,long id) {
        var source=json.createObjectNode(); var consumer=patient(c,id); source.set("consumer",consumer);
        JsonNode direct=consumer.path("referrerId").isNull()?json.nullNode():patient(c,consumer.path("referrerId").asLong());
        JsonNode indirect=direct.isNull()||direct.path("referrerId").isNull()?json.nullNode():patient(c,direct.path("referrerId").asLong());
        source.set("direct",direct);source.set("indirect",indirect); return source;
    }
    public JsonNode rewardContext(Context c,long id) { authorize(c,false,false); return chain(c,id); }
    public JsonNode summary(Context c,long id) {
        var role=authorize(c,false,false); patient(c,id);
        return json.createObjectNode().put("patientId",Long.toString(id)).put("balance",Long.toString(currentBalance(c,id))).put("canWrite",role==RoleType.OWNER);
    }
    private long currentBalance(Context c,long id) {
        return db.queryForObject("SELECT COALESCE((SELECT balance FROM point_account WHERE tenant_id=? AND patient_id=?),0)",Long.class,c.tenantId(),id);
    }
    private void fields(JsonNode f,Set<String> keys) {
        if(f==null||!f.isObject())throw reject(400,"point_invalid","请核对填写内容");
        f.fieldNames().forEachRemaining(k -> {if(!keys.contains(k))throw reject(400,"point_invalid","包含不支持的字段："+k);});
    }
    private String text(JsonNode f,String key,int max,boolean required) {
        var v=f.get(key); if(v!=null&&!v.isNull()&&!v.isTextual())throw reject(400,"point_invalid","请核对"+key);
        String value=v==null||v.isNull()?"":v.asText().trim();
        if(value.length()>max||(required&&value.isEmpty()))throw reject(400,"point_invalid",key.equals("reason")?"请填写调整原因":"请核对"+key);
        return value;
    }
    private long id(JsonNode f,String key,boolean nullable) {
        var v=f.get(key); if(v!=null&&v.isNull()&&nullable)return 0;
        if(v==null || (!v.isIntegralNumber() && !v.isTextual()) || !v.asText().matches("[1-9][0-9]{0,18}"))throw reject(400,"point_invalid","请核对来源对象");
        try{return Long.parseLong(v.asText());}catch(NumberFormatException e){throw reject(400,"point_invalid","请核对来源对象");}
    }
    private Long points(JsonNode f,String key) {
        var v=f.get(key); if(v==null||v.isNull())return null;
        if(!v.isTextual()||!v.asText().matches("[1-9][0-9]*"))throw reject(400,"point_integer","积分数量只接受正整数，请勿填写小数或零");
        try{return Long.parseLong(v.asText());}catch(NumberFormatException e){throw reject(400,"point_integer","积分数量超出可保存范围");}
    }
    private JsonNode parse(String value) {try{return json.readTree(value);}catch(Exception e){throw new IllegalStateException(e);}}
    private JsonNode payload(String kind,Long patient,JsonNode f) {
        var out=json.createObjectNode().put("kind",kind); if(patient!=null)out.put("patientId",patient);out.set("form",f);return parse(out.toString());
    }
    private JsonNode effectivePayload(JsonNode raw) {
        var normalized=raw.deepCopy();
        if(!(normalized.path("form") instanceof ObjectNode form))return normalized;
        for(String key:List.of("consumerPatientId","expectedDirectPatientId","expectedIndirectPatientId","originalRewardEntryId"))
            if(form.hasNonNull(key))form.put(key,form.path(key).asText());
        form.put("operationId",form.path("operationId").asText("").trim());
        String kind=normalized.path("kind").asText();
        if(kind.equals("REWARD")) {
            form.put("note",form.path("note").asText("").trim());
            for(String field:List.of("directPoints","indirectPoints"))if(!form.hasNonNull(field))form.remove(field);
        } else if(kind.equals("ADD")||kind.equals("DEDUCT")) {
            form.put("direction",form.path("direction").asText("").trim());
            form.put("reason",form.path("reason").asText("").trim());
            form.put("historicalOutstanding",form.path("historicalOutstanding").asBoolean(false));
            if(!form.hasNonNull("originalRewardEntryId"))form.remove("originalRewardEntryId");
        }
        return normalized;
    }
    private JsonNode replay(Context c,String op,JsonNode payload) {
        var rows=db.queryForList("SELECT payload::text,result::text FROM point_operation WHERE tenant_id=? AND actor_id=? AND operation_id=?",c.tenantId(),c.actorId(),op);
        if(rows.isEmpty())return null;
        // Compare effective fields on both sides so existing raw audit payloads remain replayable.
        if(!effectivePayload(parse((String)rows.get(0).get("payload"))).equals(effectivePayload(payload)))throw reject(409,"point_operation_conflict","这次提交编号已用于其他内容，请重新提交");
        return wireIds(parse((String)rows.get(0).get("result")));
    }
    private JsonNode wireIds(JsonNode node) {
        if(node.isObject()) {
            var object=(ObjectNode)node;var names=new ArrayList<String>();object.fieldNames().forEachRemaining(names::add);
            for(String key:names) {var value=object.get(key);
                if(value.isIntegralNumber() && Set.of("id","patientId","identityId","actorId","referrerId","operationId","originalRewardEntryId","nextBeforeId").contains(key))object.put(key,value.asText());
                else wireIds(value);
            }
        } else if(node.isArray())node.forEach(this::wireIds);
        return node;
    }
    private void lock(Context c,Collection<ObjectNode> patients) {
        var targets=new TreeSet<Long>(); for(var p:patients)if(p.hasNonNull("identityId"))targets.add(p.path("identityId").asLong());
        var ids=new TreeSet<>(targets);ids.add(c.actorId());
        for(long identity:ids) {
            var status=targets.contains(identity)?identities.lockStatusById(identity):identities.lockStatusByIdNoKeyUpdate(identity);
            if(!"ACTIVE".equals(status))throw reject(409,"point_identity_changed","身份已变化，请重新查找后重试");
        }
        db.queryForList("SELECT id FROM tenant WHERE id=? FOR NO KEY UPDATE",c.tenantId());
        var patientIds=new TreeSet<Long>();for(var p:patients)patientIds.add(p.path("id").asLong());
        for(long p:patientIds)db.queryForList("SELECT id FROM clinic_patient WHERE tenant_id=? AND id=? FOR UPDATE",c.tenantId(),p);
        authorize(c,true,false);
    }
    private void finishSession(Context c) {
        db.queryForList("SELECT id FROM session WHERE id=? FOR UPDATE",c.sessionId());authorize(c,true,false);
    }
    private long operation(Context c,String kind,Long consumer,String op,JsonNode payload,JsonNode source) {
        String actorPhone=db.queryForObject("SELECT phone FROM identity WHERE id=?",String.class,c.actorId());
        ((ObjectNode)source).put("actorPhoneTail",actorPhone.substring(Math.max(0,actorPhone.length()-4)));
        return db.queryForObject("INSERT INTO point_operation(tenant_id,actor_id,actor_role,operation_id,kind,consumer_patient_id,payload,source_snapshot) VALUES (?,?,'OWNER',?,?,?,?::jsonb,?::jsonb) RETURNING id",
                Long.class,c.tenantId(),c.actorId(),op,kind,consumer,payload.toString(),source.toString());
    }
    private void remember(Context c,long op,JsonNode result) {
        db.update("UPDATE point_operation SET result=?::jsonb WHERE tenant_id=? AND id=?",result.toString(),c.tenantId(),op);
    }
    private ObjectNode operationView(Context c,long op) {
        var rows=db.query("SELECT id,kind,actor_id,actor_role,recorded_at,source_snapshot::text,request_id,redemption_id FROM point_operation WHERE tenant_id=? AND id=?",
                (r,n)-> {var v=json.createObjectNode().put("id",r.getString("id")).put("kind",r.getString("kind")).put("actorId",r.getString("actor_id"))
                        .put("actorRole",r.getString("actor_role")).put("recordedAt",r.getString("recorded_at"));v.set("source",parse(r.getString("source_snapshot")));
                    if(r.getString("redemption_id")!=null)v.put("redemptionId",r.getString("redemption_id"));
                    if(r.getString("request_id")!=null)v.put("requestId",r.getString("request_id"));return v;},c.tenantId(),op);
        if(rows.isEmpty())throw reject(404,"point_not_found","未找到本诊所的记录");return rows.get(0);
    }
    ObjectNode append(Context c,long op,long patient,String kind,String level,long delta,Long original) {
        var account=db.queryForMap("SELECT id,balance FROM point_account WHERE tenant_id=? AND patient_id=? FOR UPDATE",c.tenantId(),patient);
        long before=((Number)account.get("balance")).longValue(),after;
        try{after=Math.addExact(before,delta);}catch(ArithmeticException e){throw reject(409,"point_overflow","余额超出可保存范围，本次未保存");}
        if(after<0)throw reject(409,"point_insufficient","当前积分余额不足，本次未保存，请另行处理");
        long entry=db.queryForObject("INSERT INTO point_entry(tenant_id,patient_id,account_id,operation_id,kind,level,delta,balance_before,balance_after,original_reward_entry_id) VALUES (?,?,?,?,?,?,?,?,?,?) RETURNING id",
                Long.class,c.tenantId(),patient,account.get("id"),op,kind,level,delta,before,after,original);
        db.update("UPDATE point_account SET balance=? WHERE tenant_id=? AND patient_id=?",after,c.tenantId(),patient);
        var out=json.createObjectNode().put("id",Long.toString(entry)).put("patientId",Long.toString(patient)).put("kind",kind).put("delta",Long.toString(delta))
                .put("balanceBefore",Long.toString(before)).put("balanceAfter",Long.toString(after));
        if(level==null)out.putNull("level");else out.put("level",level);
        if(original==null)out.putNull("originalRewardEntryId");else out.put("originalRewardEntryId",Long.toString(original));
        return out;
    }
    private void accounts(Context c,SortedSet<Long> patientIds) {
        for(long p:patientIds) {
            db.update("INSERT INTO point_account(tenant_id,patient_id) VALUES (?,?) ON CONFLICT DO NOTHING",c.tenantId(),p);
            db.queryForList("SELECT id FROM point_account WHERE tenant_id=? AND patient_id=? FOR UPDATE",c.tenantId(),p);
        }
    }
    @Transactional
    public JsonNode reward(Context c,JsonNode f) {
        authorize(c,true,false);
        fields(f,Set.of("operationId","consumerPatientId","expectedDirectPatientId","expectedIndirectPatientId","directPoints","indirectPoints","note"));
        String op=text(f,"operationId",80,true);long consumer=id(f,"consumerPatientId",false);
        long expectedA=id(f,"expectedDirectPatientId",true),expectedB=id(f,"expectedIndirectPatientId",true);
        Long a=points(f,"directPoints"),b=points(f,"indirectPoints");text(f,"note",2000,false);
        if(a==null&&b==null)throw reject(400,"point_invalid","请至少填写一位推荐人的正整数积分数量");
        grants.lockGrantDomain();var payload=payload("REWARD",consumer,f);var previous=replay(c,op,payload);
        if(previous!=null){lock(c,List.of());finishSession(c);return previous;}
        var source=chain(c,consumer);var involved=new ArrayList<ObjectNode>();
        for(String key:List.of("consumer","direct","indirect"))if(!source.path(key).isNull())involved.add((ObjectNode)source.path(key));
        lock(c,involved);source=chain(c,consumer);
        long direct=source.path("direct").path("id").asLong(),indirect=source.path("indirect").path("id").asLong();
        if(direct!=expectedA||indirect!=expectedB)throw reject(409,"point_relation_changed","推荐关系已更新，请核对后重新登记");
        if((a!=null&&direct==0)||(b!=null&&indirect==0)||direct==consumer||indirect==consumer||(direct!=0&&direct==indirect))
            throw reject(400,"point_invalid","请先核对已登记的推荐关系");
        source.put("note",text(f,"note",2000,false));
        var recipients=new TreeSet<Long>();if(a!=null)recipients.add(direct);if(b!=null)recipients.add(indirect);accounts(c,recipients);
        long batch=operation(c,"REWARD",consumer,op,payload,source);
        var out=operationView(c,batch);var entries=out.putArray("entries");
        if(a!=null)entries.add(append(c,batch,direct,"REWARD","DIRECT",a,null));
        if(b!=null)entries.add(append(c,batch,indirect,"REWARD","INDIRECT",b,null));
        remember(c,batch,out);notices.record(c.tenantId(),batch);finishSession(c);return out;
    }
    public JsonNode rewards(Context c,long patient,Long beforeId) {
        authorize(c,false,false);patient(c,patient);
        var found=db.queryForList("SELECT id FROM point_operation WHERE tenant_id=? AND consumer_patient_id=? AND kind='REWARD' AND (? OR id<?) ORDER BY id DESC LIMIT 51",Long.class,c.tenantId(),patient,beforeId==null,cursor(beforeId));
        return page(found.stream().limit(50).map(id -> (JsonNode)rewardDetail(c,id)).toList(),found.size()>50);
    }
    public JsonNode rewardDetail(Context c,long id) {
        authorize(c,false,false);var out=operationView(c,id);
        if(!out.path("kind").asText().equals("REWARD"))throw reject(404,"point_not_found","未找到本诊所的奖励");
        var rows=db.queryForList("SELECT id FROM point_entry WHERE tenant_id=? AND operation_id=? ORDER BY id",Long.class,c.tenantId(),id);
        var entries=out.putArray("entries");for(long entry:rows)entries.add(entryRow(c,entry));return out;
    }
    @Transactional
    public JsonNode adjust(Context c,long patientId,JsonNode f) {
        authorize(c,true,false);
        fields(f,Set.of("operationId","direction","points","reason","originalRewardEntryId","historicalOutstanding"));
        String kind=text(f,"direction",16,true),op=text(f,"operationId",80,true),reason=text(f,"reason",2000,true);
        if(!Set.of("ADD","DEDUCT").contains(kind))throw reject(400,"point_invalid","请选择补加或扣减");
        Long amount=points(f,"points");if(amount==null)throw reject(400,"point_integer","请填写正整数积分数量");
        Long original=f.hasNonNull("originalRewardEntryId")?id(f,"originalRewardEntryId",false):null;
        if(f.has("historicalOutstanding")&&!f.path("historicalOutstanding").isBoolean())throw reject(400,"point_invalid","请核对历史补录选项");
        boolean historical=f.path("historicalOutstanding").asBoolean();
        if(historical&&!kind.equals("ADD"))throw reject(400,"point_invalid","历史未兑现奖励请使用补加");
        grants.lockGrantDomain();var payload=payload(kind,patientId,f);var previous=replay(c,op,payload);
        if(previous!=null){lock(c,List.of());finishSession(c);return previous;}
        var p=patient(c,patientId);lock(c,List.of(p));
        if(original!=null) {
            var entry=entryRow(c,original);
            if(entry.path("patientId").asLong()!=patientId||!entry.path("kind").asText().equals("REWARD"))throw reject(404,"point_not_found","未找到该客户的原奖励");
        }
        accounts(c,new TreeSet<>(Set.of(patientId)));
        var source=json.createObjectNode().put("reason",reason).put("historicalOutstanding",historical);source.set("patient",patient(c,patientId));
        long operation=operation(c,kind,null,op,payload,source);
        var out=operationView(c,operation);out.putArray("entries").add(append(c,operation,patientId,kind,null,kind.equals("ADD")?amount:-amount,original));
        remember(c,operation,out);notices.record(c.tenantId(),operation);finishSession(c);return out;
    }
    public JsonNode entries(Context c,long patientId,Long beforeId,String kind) {
        authorize(c,false,false);patient(c,patientId);
        String filter=kind==null?"":kind;
        if(!filter.isEmpty()&&!Set.of("REWARD","ADD","DEDUCT","ADJUSTMENT").contains(filter))throw reject(400,"point_invalid","请核对记录筛选");
        var found=db.queryForList("SELECT id FROM point_entry WHERE tenant_id=? AND patient_id=? AND (? OR id<?) AND (?='' OR kind=? OR (?='ADJUSTMENT' AND kind IN ('ADD','DEDUCT'))) ORDER BY id DESC LIMIT 51",
                Long.class,c.tenantId(),patientId,beforeId==null,cursor(beforeId),filter,filter,filter);
        return page(found.stream().limit(50).map(id -> (JsonNode)entryWithOperation(c,id)).toList(),found.size()>50);
    }
    private ObjectNode entryWithOperation(Context c,long id) {
        var entry=entryRow(c,id);entry.set("operation",operationView(c,entry.path("operationId").asLong()));return entry;
    }
    public JsonNode entryDetail(Context c,long id) {
        authorize(c,false,false);var out=entryWithOperation(c,id);
        var adjustments=out.putArray("adjustments");
        var ids=db.queryForList("SELECT id FROM point_entry WHERE tenant_id=? AND original_reward_entry_id=? ORDER BY id DESC",Long.class,c.tenantId(),id);
        for(long linked:ids)adjustments.add(entryWithOperation(c,linked));return out;
    }
    public JsonNode settings(Context c,boolean history,Long beforeId) {
        var role=authorize(c,history,true);boolean allow=allowed(c);
        var out=json.createObjectNode().put("allowDentistViewPoints",allow).put("canViewPoints",role==RoleType.OWNER||allow).put("canWrite",role==RoleType.OWNER);
        if(history) {
            var ids=db.queryForList("SELECT id FROM point_operation WHERE tenant_id=? AND kind='SETTING' AND (? OR id<?) ORDER BY id DESC LIMIT 51",Long.class,c.tenantId(),beforeId==null,cursor(beforeId));
            out.set("history",page(ids.stream().limit(50).map(id->(JsonNode)operationView(c,id)).toList(),ids.size()>50));
        }
        return out;
    }
    @Transactional
    public JsonNode changeSetting(Context c,JsonNode f) {
        authorize(c,true,true);fields(f,Set.of("operationId","allowDentistViewPoints"));
        if(!f.path("allowDentistViewPoints").isBoolean())throw reject(400,"point_invalid","请核对查看权限开关");
        String op=text(f,"operationId",80,true);var payload=payload("SETTING",null,f);
        grants.lockGrantDomain();var previous=replay(c,op,payload);
        lock(c,List.of());
        if(previous!=null){finishSession(c);return previous;}
        boolean before=allowed(c),after=f.path("allowDentistViewPoints").asBoolean();
        var source=json.createObjectNode().put("before",before).put("after",after);
        long operation=operation(c,"SETTING",null,op,payload,source);
        db.update("INSERT INTO clinic_point_setting(tenant_id,allow_dentist_view_points) VALUES (?,?) ON CONFLICT (tenant_id) DO UPDATE SET allow_dentist_view_points=EXCLUDED.allow_dentist_view_points",c.tenantId(),after);
        var out=operationView(c,operation);out.put("allowDentistViewPoints",after);remember(c,operation,out);finishSession(c);return out;
    }
    private long cursor(Long value) {if(value!=null&&value<1)throw reject(400,"point_invalid","请重新读取记录");return value==null?Long.MAX_VALUE:value;}
    private ObjectNode page(List<JsonNode> items,boolean more) {
        var out=json.createObjectNode();out.set("items",json.valueToTree(items));out.put("hasMore",more);
        if(more&&!items.isEmpty())out.put("nextBeforeId",items.get(items.size()-1).path("id").asText());else out.putNull("nextBeforeId");return out;
    }
    private ObjectNode entryRow(Context c,long id) {
        var rows=db.query("SELECT * FROM point_entry WHERE tenant_id=? AND id=?",(r,n)->{
            var out=json.createObjectNode().put("id",r.getString("id")).put("operationId",r.getString("operation_id")).put("patientId",r.getString("patient_id"))
                    .put("kind",r.getString("kind")).put("level",r.getString("level")).put("delta",r.getString("delta"))
                    .put("balanceBefore",r.getString("balance_before")).put("balanceAfter",r.getString("balance_after"));
            Long original=r.getObject("original_reward_entry_id",Long.class);if(original==null)out.putNull("originalRewardEntryId");else out.put("originalRewardEntryId",Long.toString(original));return out;
        },c.tenantId(),id);if(rows.isEmpty())throw reject(404,"point_not_found","未找到本诊所的积分记录");return rows.get(0);
    }
}
