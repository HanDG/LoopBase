package com.loopbase.kernel.ledger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.mapper.*;
import com.loopbase.kernel.identity.service.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Offline facts only; customer projections never serialize an internal operation. */
@Service
public class PointExchangeService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final SessionService sessions;
    private final SessionMapper rows;
    private final IdentityMapper identities;
    private final MemberProofService proofs;
    private final PlatformAdminGrantService grants;
    private final PointService ledger;
    private final com.loopbase.kernel.notification.NoticeEvents notices;
    private record Actor(long source,long identity,long tenant,Long patient,RoleType role,boolean member) { }
    public PointExchangeService(JdbcTemplate db,ObjectMapper json,SessionService sessions,SessionMapper rows,
            IdentityMapper identities,MemberProofService proofs,PlatformAdminGrantService grants,PointService ledger,com.loopbase.kernel.notification.NoticeEvents notices) {
        this.db=db;this.json=json;this.sessions=sessions;this.rows=rows;this.identities=identities;this.proofs=proofs;this.grants=grants;this.ledger=ledger;this.notices=notices;
    }
    private PointService.Rejected reject(int status,String message) {return new PointService.Rejected(status,"exchange_rejected",message);}
    private SessionService.SessionView valid(long source) {return sessions.validateById(source).orElseThrow(()->reject(401,"访问已失效，请重新进入"));}
    private void role(SessionService.SessionView s,boolean member,boolean write) {
        if(s.kind()!=SessionKind.TENANT || s.restricted() || (member ? s.roleType()!=RoleType.MEMBER || s.channel()!=SessionChannel.MINIAPP
                : s.roleType()!=RoleType.OWNER && s.roleType()!=RoleType.FRONTDESK))throw reject(403,"请使用对应身份的入口");
        if(!member && s.roleType()!=RoleType.OWNER && (write || !Boolean.TRUE.equals(db.queryForObject(
                "SELECT COALESCE((SELECT allow_dentist_view_points FROM clinic_point_setting WHERE tenant_id=?),false)",Boolean.class,s.tenantId()))))
            throw reject(403,write?"仅老板可处理兑现":"老板尚未开放积分查看权限");
    }
    private Actor actor(long source,boolean member,Long patient,boolean write) {
        var s=valid(source);role(s,member,write);
        if(member) {
            var row=rows.selectCurrentById(source);if(row==null)throw reject(401,"访问已失效");
            proofs.lockMemberPrefix(row);
            s=valid(source);role(s,true,write);
            var own=db.queryForList("SELECT p.id FROM member_patient_link l JOIN clinic_patient p ON p.id=l.patient_id AND p.tenant_id=l.tenant_id "
                    +"WHERE l.authorization_id=? AND l.identity_id=? AND l.tenant_id=? AND p.identity_id=?",Long.class,
                    row.getAuthorizationId(),s.identityId(),s.tenantId(),s.identityId());
            if(own.size()!=1)throw reject(401,"本人资料关联已失效");patient=own.get(0);
        } else {
            if(write)grants.lockGrantDomain();
            Long target=null;
            if(patient!=null) {
                var found=db.queryForList("SELECT identity_id FROM clinic_patient WHERE tenant_id=? AND id=?",Long.class,s.tenantId(),patient);
                if(found.isEmpty())throw reject(404,"未找到本诊所的记录");target=found.get(0);
            }
            var ids=new TreeSet<Long>();ids.add(s.identityId());if(write && target!=null)ids.add(target);
            for(long id:ids) {
                var state=write && Objects.equals(target,id)?identities.lockStatusById(id):identities.lockStatusByIdNoKeyUpdate(id);
                if(!"ACTIVE".equals(state))throw reject(409,"身份已变化，请重新查找");
            }
            db.queryForList("SELECT id FROM tenant WHERE id=? FOR NO KEY UPDATE",s.tenantId());
            s=valid(source);role(s,false,write);
        }
        if(write && patient!=null)db.queryForList("SELECT id FROM clinic_patient WHERE tenant_id=? AND id=? FOR UPDATE",s.tenantId(),patient);
        return new Actor(source,s.identityId(),s.tenantId(),patient,s.roleType(),member);
    }
    private void finish(Actor c) {
        db.queryForList("SELECT id FROM session WHERE id=? FOR UPDATE",c.source());
        var s=valid(c.source());role(s,c.member(),false);
        if(s.identityId()!=c.identity() || !Objects.equals(s.tenantId(),c.tenant()) || s.roleType()!=c.role())throw reject(401,"访问已变化，请重新进入");
        if(db.queryForObject("SELECT count(*) FROM session WHERE id=? AND revoked=false AND expires_at>clock_timestamp()",Long.class,c.source())!=1)
            throw reject(401,"访问已失效，请重新进入");
    }
    private long id(String value) {
        if(value==null || !value.matches("[1-9][0-9]{0,18}"))throw reject(400,"请核对记录编号或正整数数量");
        try{return Long.parseLong(value);}catch(NumberFormatException e){throw reject(400,"数量超出可保存范围");}
    }
    private Long optional(JsonNode f,String key) {return !f.hasNonNull(key)?null:id(f.path(key).asText());}
    private long required(JsonNode f,String key) {if(!f.path(key).isTextual())throw reject(400,"数量及编号请使用正整数字符串");return id(f.path(key).asText());}
    private ObjectNode form(JsonNode f,Set<String> keys) {
        if(f==null || !f.isObject())throw reject(400,"请核对填写内容");
        var copy=((ObjectNode)f).deepCopy();
        f.fieldNames().forEachRemaining(k->{if(!keys.contains(k))throw reject(400,"包含不支持的字段");});
        for(String key:List.of("operationId","reason","preferredMethod","method"))if(copy.has(key)) {
            if(!copy.path(key).isTextual())throw reject(400,"请核对填写内容");copy.put(key,copy.path(key).asText().trim());
        }
        String op=copy.path("operationId").asText();if(op.isEmpty() || op.length()>80)throw reject(400,"请核对提交编号");
        for(String key:List.of("requestId","expectedRequestVersion","expectedActiveRequestId"))if(copy.hasNonNull(key))required(copy,key);
        return copy;
    }
    private String method(JsonNode f,String key) {
        String value=f.path(key).asText();if(!Set.of("WECHAT","CASH","OFFSET").contains(value))throw reject(400,"请选择兑现方式");return value;
    }
    private void confirmed(JsonNode f,String key) {if(!f.path(key).isBoolean() || !f.path(key).asBoolean())throw reject(400,"请先核对并确认本次操作");}
    private long balance(Actor c,long patient) {return db.queryForObject("SELECT COALESCE((SELECT balance FROM point_account WHERE tenant_id=? AND patient_id=?),0)",Long.class,c.tenant(),patient);}
    private Map<String,Object> account(Actor c) {
        var found=db.queryForList("SELECT id,balance FROM point_account WHERE tenant_id=? AND patient_id=? FOR UPDATE",c.tenant(),c.patient());
        if(found.isEmpty())throw reject(409,"当前积分余额不足，本次未保存");return found.get(0);
    }
    private long number(Map<String,Object> r,String k) {return ((Number)r.get(k)).longValue();}
    private Long nullable(Map<String,Object> r,String k) {return r.get(k)==null?null:number(r,k);}
    private Map<String,Object> find(Actor c,String table,long target,boolean lock) {
        String sql="SELECT * FROM "+table+" WHERE tenant_id=? AND id=?"+(c.patient()!=null?" AND patient_id=?":"")+(lock?" FOR UPDATE":"");
        var args=new ArrayList<Object>(List.of(c.tenant(),target));if(c.patient()!=null)args.add(c.patient());
        var found=db.queryForList(sql,args.toArray());if(found.isEmpty())throw reject(404,"未找到本人的或本诊所的记录");return found.get(0);
    }
    private Long target(long source,boolean member,String table,long target) {
        if(member)return null;
        var s=valid(source);role(s,false,true);
        var found=db.queryForList("SELECT patient_id FROM "+table+" WHERE tenant_id=? AND id=?",Long.class,s.tenantId(),target);
        if(found.isEmpty())throw reject(404,"未找到本诊所的记录");return found.get(0);
    }
    private Long active(Actor c) {
        var found=db.queryForList("SELECT id FROM point_exchange_request WHERE tenant_id=? AND patient_id=? AND status='OPEN'",Long.class,c.tenant(),c.patient());
        return found.isEmpty()?null:found.get(0);
    }
    private ObjectNode scope(Actor c) {
        var out=json.createObjectNode().put("role",c.role().name());
        if(c.member())out.put("patientId",Long.toString(c.patient()));else out.put("actorId",Long.toString(c.identity())).put("tenantId",Long.toString(c.tenant()));return out;
    }
    private ObjectNode request(Actor c,Map<String,Object> r) {
        long quantity=number(r,"requested_points"),redeemed=number(r,"redeemed_points"),patient=number(r,"patient_id");
        boolean open="OPEN".equals(r.get("status"));long pending=open?quantity-redeemed:0;
        var out=json.createObjectNode().put("id",r.get("id").toString()).put("points",Long.toString(quantity))
                .put("preferredMethod",r.get("preferred_method").toString()).put("redeemed",Long.toString(redeemed)).put("pending",Long.toString(pending))
                .put("state",r.get("status").toString()).put("version",r.get("version").toString()).put("createdAt",r.get("created_at").toString())
                .put("endedAt",r.get("ended_at")==null?null:r.get("ended_at").toString()).put("endKind",(String)r.get("end_kind"))
                .put("endedByRole",(String)r.get("ended_role")).put("insufficient",open && balance(c,patient)<pending);
        if(!c.member())out.set("patient",patient(c,patient));return out;
    }
    private ObjectNode patient(Actor c,long id) {
        return db.queryForObject("SELECT p.id,p.name,COALESCE(i.phone,'') AS phone FROM clinic_patient p LEFT JOIN identity i ON i.id=p.identity_id WHERE p.tenant_id=? AND p.id=?",
                (r,n)->{String phone=r.getString("phone");return json.createObjectNode().put("id",r.getString("id")).put("name",r.getString("name")).put("phoneTail",phone.substring(Math.max(0,phone.length()-4)));},c.tenant(),id);
    }
    private ObjectNode redemption(Actor c,Map<String,Object> r) {
        var out=json.createObjectNode().put("id",r.get("id").toString()).put("requestId",r.get("request_id")==null?null:r.get("request_id").toString())
                .put("originalPoints",r.get("original_points").toString()).put("actualPoints",r.get("actual_points").toString())
                .put("method",r.get("actual_method").toString()).put("version",r.get("version").toString()).put("recordedAt",r.get("recorded_at").toString());
        if(!c.member())out.set("patient",patient(c,number(r,"patient_id")));return out;
    }
    private ObjectNode page(List<ObjectNode> rows) {
        var out=json.createObjectNode();boolean more=rows.size()>50;var selected=rows.subList(0,Math.min(50,rows.size()));
        out.set("items",json.valueToTree(selected));out.put("hasMore",more);
        if(more)out.put("nextBeforeId",selected.get(49).path("id").asText());else out.putNull("nextBeforeId");return out;
    }
    private ObjectNode history(Actor c,String key,long target,String beforeId) {
        long before=beforeId==null?Long.MAX_VALUE:id(beforeId);
        var out=db.query("SELECT o.id,o.kind,o.actor_role,o.recorded_at,o.source_snapshot->>'before' AS before,o.source_snapshot->>'after' AS after,"
                +"o.source_snapshot->>'delta' AS delta,e.id AS entry_id"+(!c.member()?",o.actor_id,o.source_snapshot->>'reason' AS reason":"")
                +" FROM point_operation o LEFT JOIN point_entry e ON e.operation_id=o.id WHERE o.tenant_id=? AND o."+key+"=? AND (? OR o.id<?) ORDER BY o.id DESC LIMIT 51",(r,n)->{
                    var v=json.createObjectNode().put("id",r.getString("id")).put("action",r.getString("kind")).put("pointsBefore",r.getString("before"))
                            .put("pointsAfter",r.getString("after")).put("delta",r.getString("delta")).put("actorRole",r.getString("actor_role"))
                            .put("recordedAt",r.getString("recorded_at")).put("entryId",r.getString("entry_id"));
                    if(!c.member())v.put("actorId",r.getString("actor_id")).put("reason",r.getString("reason"));return v;
                },c.tenant(),target,beforeId==null,before);
        return page(out);
    }
    private ObjectNode requestDetail(Actor c,Map<String,Object> r,String before) {
        var out=request(c,r);out.set("history",history(c,"request_id",number(r,"id"),before));
        var found=db.queryForList("SELECT * FROM point_redemption WHERE tenant_id=? AND request_id=? ORDER BY id DESC LIMIT 51",c.tenant(),number(r,"id"));
        out.set("redemptions",page(found.stream().map(x->redemption(c,x)).toList()));return out;
    }
    private ObjectNode redemptionDetail(Actor c,Map<String,Object> r,String before) {
        var out=redemption(c,r);out.set("history",history(c,"redemption_id",number(r,"id"),before));
        Long linked=nullable(r,"request_id");out.set("request",linked==null?json.nullNode():request(c,find(c,"point_exchange_request",linked,false)));return out;
    }
    @Transactional public ObjectNode summary(long source,boolean member,String patientId) {
        var c=actor(source,member,patientId==null?null:id(patientId),false);var out=json.createObjectNode();out.set("scope",scope(c));
        if(c.patient()!=null) {
            out.put("balance",Long.toString(balance(c,c.patient()))).put("asOf",db.queryForObject("SELECT clock_timestamp()::text",String.class));
            Long open=active(c);out.set("activeRequest",open==null?json.nullNode():request(c,find(c,"point_exchange_request",open,false)));
            if(!member)out.set("patient",patient(c,c.patient()));
        } else out.put("openCount",db.queryForObject("SELECT count(*)::text FROM point_exchange_request WHERE tenant_id=? AND status='OPEN'",String.class,c.tenant()));
        finish(c);return out;
    }
    @Transactional public ObjectNode list(long source,boolean member,boolean requests,String patientId,String state,String beforeId,String requestId) {
        var c=actor(source,member,patientId==null?null:id(patientId),false);
        if(!requests && c.patient()==null)throw reject(400,"请先选择本诊所客户");
        if(state!=null && !Set.of("OPEN","ENDED","ALL").contains(state))throw reject(400,"请核对状态筛选");
        long before=beforeId==null?Long.MAX_VALUE:id(beforeId);
        String sql="SELECT * FROM "+(requests?"point_exchange_request":"point_redemption")+" WHERE tenant_id=?";
        var args=new ArrayList<Object>(List.of(c.tenant()));
        if(c.patient()!=null){sql+=" AND patient_id=?";args.add(c.patient());}
        if(requestId!=null) {
            if(requests)throw reject(400,"不支持的筛选");
            find(c,"point_exchange_request",id(requestId),false);sql+=" AND request_id=?";args.add(id(requestId));
        }
        if(requests && state!=null && !state.equals("ALL")){sql+=" AND status=?";args.add(state);}
        sql+=" AND (? OR id<?) ORDER BY id DESC LIMIT 51";args.add(beforeId==null);args.add(before);
        var result=page(db.queryForList(sql,args.toArray()).stream().map(r->requests?request(c,r):redemption(c,r)).toList());finish(c);return result;
    }
    @Transactional public ObjectNode detail(long source,boolean member,boolean requests,String target,String beforeId) {
        var c=actor(source,member,null,false);long entry=id(target);
        var row=find(c,requests?"point_exchange_request":"point_redemption",entry,false);
        var result=requests?requestDetail(c,row,beforeId):redemptionDetail(c,row,beforeId);finish(c);return result;
    }
    private ObjectNode payload(Actor c,String kind,ObjectNode f) {
        var out=json.createObjectNode().put("kind",kind).put("role",c.role().name()).put("patientId",Long.toString(c.patient()));out.set("form",f);return out;
    }
    private JsonNode replay(Actor c,ObjectNode payload) {
        var found=db.queryForList("SELECT actor_role,payload::text,result::text FROM point_operation WHERE tenant_id=? AND actor_id=? AND operation_id=?",c.tenant(),c.identity(),payload.path("form").path("operationId").asText());
        if(found.isEmpty())return null;
        try {
            var row=found.get(0);
            if(!c.role().name().equals(row.get("actor_role")) || !json.readTree(row.get("payload").toString()).equals(payload))throw reject(409,"这次提交编号已用于其他内容");
            return json.readTree(row.get("result").toString());
        }catch(java.io.IOException e){throw new IllegalStateException(e);}
    }
    private long operation(Actor c,ObjectNode payload,Long request,Long redemption,ObjectNode facts) {
        return db.queryForObject("INSERT INTO point_operation(tenant_id,actor_id,actor_role,operation_id,kind,exchange_patient_id,request_id,redemption_id,payload,source_snapshot) VALUES (?,?,?,?,?,?,?,?,?::jsonb,?::jsonb) RETURNING id",
                Long.class,c.tenant(),c.identity(),c.role().name(),payload.path("form").path("operationId").asText(),payload.path("kind").asText(),c.patient(),request,redemption,payload.toString(),facts.toString());
    }
    private JsonNode saved(Actor c,long op,JsonNode result) {
        db.update("UPDATE point_operation SET result=?::jsonb WHERE id=?",result.toString(),op);notices.record(c.tenant(),op);finish(c);return result;
    }
    private void version(Map<String,Object> r,long expected) {if(number(r,"version")!=expected)throw reject(409,"记录已变化，请重新读取后核对");}
    @Transactional public JsonNode apply(long source,JsonNode raw) {
        var f=form(raw,Set.of("operationId","points","preferredMethod"));long amount=required(f,"points");String method=method(f,"preferredMethod");
        var c=actor(source,true,null,true);var p=payload(c,"REQUEST",f);var old=replay(c,p);if(old!=null){finish(c);return old;}
        var account=account(c);if(number(account,"balance")<amount)throw reject(409,"当前积分余额不足，请按当前余额申请");
        if(active(c)!=null)throw reject(409,"已有一笔未处理申请，请先取消后重新申请");
        long request=db.queryForObject("INSERT INTO point_exchange_request(tenant_id,patient_id,account_id,requested_points,preferred_method) VALUES (?,?,?,?,?) RETURNING id",Long.class,c.tenant(),c.patient(),account.get("id"),amount,method);
        long op=operation(c,p,request,null,json.createObjectNode().put("before","0").put("after",Long.toString(amount)).put("delta","0"));
        return saved(c,op,request(c,find(c,"point_exchange_request",request,false)));
    }
    @Transactional public JsonNode cancel(long source,boolean member,String target,JsonNode raw) {
        var f=form(raw,member?Set.of("operationId","expectedVersion"):Set.of("operationId","expectedVersion","communicated"));
        long request=id(target),expected=required(f,"expectedVersion");if(!member)confirmed(f,"communicated");
        var c=actor(source,member,target(source,member,"point_exchange_request",request),true);
        find(c,"point_exchange_request",request,false);
        var p=payload(c,"CANCEL",f);p.put("requestId",target);var old=replay(c,p);if(old!=null){finish(c);return old;}
        account(c);var row=find(c,"point_exchange_request",request,true);version(row,expected);
        if(!"OPEN".equals(row.get("status")))throw reject(409,"申请已经结束，请查看历史经过");
        long pending=number(row,"requested_points")-number(row,"redeemed_points");
        db.update("UPDATE point_exchange_request SET status='ENDED',end_kind='CANCELLED',ended_at=clock_timestamp(),ended_by=?,ended_role=?,version=version+1 WHERE id=?",c.identity(),c.role().name(),request);
        long op=operation(c,p,request,null,json.createObjectNode().put("before",Long.toString(pending)).put("after","0").put("delta","0").put("communicated",!member));
        return saved(c,op,request(c,find(c,"point_exchange_request",request,false)));
    }
    private void updateRequest(Actor c,Map<String,Object> row,long redeemed) {
        if(redeemed<0 || redeemed>number(row,"requested_points"))throw reject(409,"本次操作超过原申请数量，本次未保存");
        boolean end="OPEN".equals(row.get("status")) && redeemed==number(row,"requested_points");
        if(end)db.update("UPDATE point_exchange_request SET redeemed_points=?,version=version+1,status='ENDED',end_kind='FULFILLED',ended_at=clock_timestamp(),ended_by=?,ended_role='OWNER' WHERE id=?",redeemed,c.identity(),row.get("id"));
        else db.update("UPDATE point_exchange_request SET redeemed_points=?,version=version+1 WHERE id=?",redeemed,row.get("id"));
    }
    @Transactional public JsonNode redeem(long source,String patientId,JsonNode raw) {
        var f=form(raw,Set.of("operationId","points","method","confirmedActual","requestId","expectedRequestVersion","expectedActiveRequestId","unlinkedConfirmed"));
        long amount=required(f,"points");String method=method(f,"method");confirmed(f,"confirmedActual");
        Long linked=optional(f,"requestId"),expectedOpen=optional(f,"expectedActiveRequestId");
        if(!f.has("expectedActiveRequestId"))throw reject(400,"请重新读取当前申请后核对");
        if(linked==null)confirmed(f,"unlinkedConfirmed");else required(f,"expectedRequestVersion");
        var c=actor(source,false,id(patientId),true);var p=payload(c,"REDEEM",f);var old=replay(c,p);if(old!=null){finish(c);return old;}
        if(linked!=null)find(c,"point_exchange_request",linked,false);
        var account=account(c);if(number(account,"balance")<amount)throw reject(409,"当前积分余额不足，本次未保存");
        if(!Objects.equals(active(c),expectedOpen))throw reject(409,"当前申请已变化，请重新核对关联");
        if(linked!=null) {
            if(!Objects.equals(linked,expectedOpen))throw reject(409,"请核对对应申请");
            var row=find(c,"point_exchange_request",linked,true);version(row,required(f,"expectedRequestVersion"));
            if(!"OPEN".equals(row.get("status")))throw reject(409,"申请已结束");
            if(amount>number(row,"requested_points")-number(row,"redeemed_points"))throw reject(409,"本次兑现超过申请待处理数");
            updateRequest(c,row,number(row,"redeemed_points")+amount);
        }
        long record=db.queryForObject("INSERT INTO point_redemption(tenant_id,patient_id,account_id,request_id,original_points,actual_points,actual_method,recorded_by) VALUES (?,?,?,?,?,?,?,?) RETURNING id",
                Long.class,c.tenant(),c.patient(),account.get("id"),linked,amount,amount,method,c.identity());
        long op=operation(c,p,linked,record,json.createObjectNode().put("before","0").put("after",Long.toString(amount)).put("delta",Long.toString(-amount)));
        ledger.append(new PointService.Context(c.source(),c.identity(),c.tenant()),op,c.patient(),"REDEEM",null,-amount,null);
        return saved(c,op,redemptionDetail(c,find(c,"point_redemption",record,false),null));
    }
    @Transactional public JsonNode correct(long source,String target,JsonNode raw) {
        var f=form(raw,Set.of("operationId","expectedVersion","expectedRequestVersion","actualPoints","reason"));
        long record=id(target),actual=required(f,"actualPoints"),expected=required(f,"expectedVersion");
        String reason=f.path("reason").asText();if(reason.isEmpty() || reason.length()>2000)throw reject(400,"请填写更正原因（最多2000字）");
        var c=actor(source,false,target(source,false,"point_redemption",record),true);var p=payload(c,"REDEEM_CORRECT",f);p.put("redemptionId",target);
        var old=replay(c,p);if(old!=null){finish(c);return old;}
        account(c);var located=find(c,"point_redemption",record,false);Long linked=nullable(located,"request_id");
        Map<String,Object> request=linked==null?null:find(c,"point_exchange_request",linked,true);
        var row=find(c,"point_redemption",record,true);version(row,expected);long before=number(row,"actual_points");
        if(before==actual)throw reject(400,"核对后的数量未变化，无需更正");
        if(request!=null){version(request,required(f,"expectedRequestVersion"));
            long after;try{after=Math.addExact(number(request,"redeemed_points")-before,actual);}catch(ArithmeticException e){throw reject(409,"数量超出可保存范围");}
            updateRequest(c,request,after);
        }
        long delta=before-actual;
        db.update("UPDATE point_redemption SET actual_points=?,version=version+1 WHERE id=?",actual,record);
        long op=operation(c,p,linked,record,json.createObjectNode().put("before",Long.toString(before)).put("after",Long.toString(actual)).put("delta",Long.toString(delta)).put("reason",reason));
        ledger.append(new PointService.Context(c.source(),c.identity(),c.tenant()),op,c.patient(),"REDEEM_CORRECT",null,delta,null);
        return saved(c,op,redemptionDetail(c,find(c,"point_redemption",record,false),null));
    }
}
