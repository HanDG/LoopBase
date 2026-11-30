package com.loopbase.kernel.notification;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.kernel.identity.domain.*;
import com.loopbase.kernel.identity.mapper.*;
import com.loopbase.kernel.identity.service.*;
import com.loopbase.kernel.ledger.PointService;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class NoticeService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final SessionService sessions;
    private final SessionMapper sessionRows;
    private final IdentityMapper identities;
    private final MemberProofService proofs;
    private final PlatformAdminGrantService grants;
    private final MemberSettings members;
    private final OutboundSender sender;
    private final ReminderService reminders;
    private final TransactionTemplate tx;
    private final boolean simulated,scheduled;
    private record Actor(long source,long identity,long tenant,Long patient,boolean member) { }
    private record Delivery(long notice,long attempt,long version,long identity,String content) { }
    public NoticeService(JdbcTemplate db,ObjectMapper json,SessionService sessions,SessionMapper sessionRows,
            IdentityMapper identities,MemberProofService proofs,PlatformAdminGrantService grants,MemberSettings members,
            OutboundSender sender,ReminderService reminders,PlatformTransactionManager manager,@Value("${loopbase.notifications.mode:disabled}") String mode,
            @Value("${loopbase.notifications.scheduled:true}") boolean scheduled) {
        this.db=db;this.json=json;this.sessions=sessions;this.sessionRows=sessionRows;this.identities=identities;this.proofs=proofs;
        this.grants=grants;this.members=members;this.sender=sender;this.reminders=reminders;this.tx=new TransactionTemplate(manager);this.simulated=mode.equals("fake");this.scheduled=scheduled;
    }
    private PointService.Rejected reject(int status,String message){return new PointService.Rejected(status,"notice_rejected",message);}
    private JsonNode parse(Object value){try{return json.readTree(value.toString());}catch(Exception e){throw new IllegalStateException(e);}}
    private long number(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
    private long id(String value){if(value==null || !value.matches("[1-9][0-9]{0,18}"))throw reject(400,"请核对记录编号或版本");try{return Long.parseLong(value);}catch(NumberFormatException e){throw reject(400,"编号超出范围");}}
    private SessionService.SessionView valid(long source,boolean member){
        var s=sessions.validateById(source).orElseThrow(()->reject(401,"访问已失效，请重新进入"));
        if(s.kind()!=SessionKind.TENANT || s.restricted() || (member?s.roleType()!=RoleType.MEMBER || s.channel()!=SessionChannel.MINIAPP:s.roleType()!=RoleType.OWNER))throw reject(403,"请使用客户本人或老板的对应入口");return s;
    }
    private Actor actor(long source,boolean member,boolean write){
        var s=valid(source,member);Long patient=null;
        if(member){
            var row=sessionRows.selectCurrentById(source);if(row==null)throw reject(401,"访问已失效");proofs.lockMemberPrefix(row);if(proofs.isProxy(row))throw reject(403,"家属授权仅包含来诊安排");
            s=valid(source,true);
            var found=db.queryForList("SELECT patient_id FROM member_patient_link WHERE authorization_id=? AND identity_id=? AND tenant_id=?",Long.class,row.getAuthorizationId(),s.identityId(),s.tenantId());
            if(found.size()!=1)throw reject(401,"本人资料关联已失效");patient=found.get(0);
        }else{
            if(write)grants.lockGrantDomain();
            if(!"ACTIVE".equals(identities.lockStatusByIdNoKeyUpdate(s.identityId())))throw reject(401,"身份已变化");
            db.queryForList("SELECT id FROM tenant WHERE id=? FOR NO KEY UPDATE",s.tenantId());s=valid(source,false);
        }
        return new Actor(source,s.identityId(),s.tenantId(),patient,member);
    }
    private void finish(Actor c){
        db.queryForList("SELECT id FROM session WHERE id=? FOR UPDATE",c.source());var s=valid(c.source(),c.member());
        if(s.identityId()!=c.identity() || !Objects.equals(s.tenantId(),c.tenant()) || db.queryForObject("SELECT count(*) FROM session WHERE id=? AND NOT revoked AND expires_at>clock_timestamp()",Long.class,c.source())!=1)throw reject(401,"访问已失效，请重新进入");
    }
    private Map<String,Object> find(Actor c,long id,boolean lock){
        var args=new ArrayList<Object>(List.of(c.tenant(),id));
        String sql="SELECT * FROM business_notice WHERE tenant_id=? AND id=?";
        if(c.member()){sql+=" AND audience='MEMBER' AND recipient_identity_id=? AND patient_id=?";args.add(c.identity());args.add(c.patient());}
        var rows=db.queryForList(sql+(lock?" FOR UPDATE":""),args.toArray());if(rows.isEmpty())throw reject(404,"未找到可访问的通知");return rows.get(0);
    }
    private ObjectNode view(Actor c,Map<String,Object> r,boolean detail){
        var out=json.createObjectNode().put("id",r.get("id").toString()).put("noticeType",r.get("notice_type").toString()).put("recordedAt",r.get("recorded_at").toString());
        out.set("content",parse(r.get("content")));out.set("latestTarget",json.createObjectNode().put("type",r.get("target_type").toString()).put("id",r.get("target_id").toString()));
        if(!c.member()){
            ((ObjectNode)out.path("latestTarget")).put("patientId",r.get("patient_id").toString());
            out.put("blockReason",(String)r.get("block_reason")).put("canRetry",simulated && (r.get("audience").equals("OWNER")||r.get("recipient_identity_id")!=null) && Set.of("FAILED","UNKNOWN","BLOCKED").contains(r.get("state").toString()));
            out.put("state",r.get("state").toString()).put("version",r.get("version").toString()).put("needsContact",(Boolean)r.get("needs_contact"));
            out.put("patientName",db.queryForObject("SELECT name FROM clinic_patient WHERE tenant_id=? AND id=?",String.class,c.tenant(),r.get("patient_id")));
            if(detail){
                out.set("attempts",json.valueToTree(db.query("SELECT id,sequence,channel,state,result_code,started_at,finished_at FROM notice_attempt WHERE tenant_id=? AND notice_id=? ORDER BY id",(rs,n)->json.createObjectNode()
                    .put("id",rs.getString("id")).put("sequence",rs.getString("sequence")).put("simulated",rs.getString("channel").equals("FAKE")).put("state",rs.getString("state"))
                    .put("resultCode",rs.getString("result_code")).put("startedAt",rs.getString("started_at")).put("finishedAt",rs.getString("finished_at")),c.tenant(),r.get("id"))));
                out.set("actions",json.valueToTree(db.query("SELECT id,actor_id,action,payload,recorded_at FROM notice_action WHERE tenant_id=? AND notice_id=? ORDER BY id",(rs,n)->json.createObjectNode()
                    .put("id",rs.getString("id")).put("actorId",rs.getString("actor_id")).put("action",rs.getString("action")).put("note",parse(rs.getString("payload")).path("note").asText())
                    .put("recordedAt",rs.getString("recorded_at")),c.tenant(),r.get("id"))));
            }
        }
        return out;
    }
    @Transactional public ObjectNode context(long source){var c=actor(source,false,false);var out=json.createObjectNode().put("role","OWNER").put("actorId",Long.toString(c.identity())).put("tenantId",Long.toString(c.tenant())).put("realSendingReady",false).put("channelState",simulated?"LOCAL_SIMULATION":"DISABLED");out.put("manualContactCount",db.queryForObject("SELECT count(*)::text FROM business_notice WHERE tenant_id=? AND needs_contact",String.class,c.tenant()));out.put("readinessMessage",simulated?"当前为本地模拟，未验证真实微信收件。":"真实消息通道尚未完成验收；业务已保存，需要时请另行联系。");finish(c);return out;}
    @Transactional public ObjectNode list(long source,boolean member,String filter,String cursor){
        var c=actor(source,member,false);if(filter!=null && (member || !Set.of("CONTACT","ALL").contains(filter)))throw reject(400,"请核对通知筛选");
        long before=cursor==null?Long.MAX_VALUE:id(cursor);var args=new ArrayList<Object>(List.of(c.tenant()));String sql="SELECT * FROM business_notice WHERE tenant_id=?";
        if(member){sql+=" AND audience='MEMBER' AND recipient_identity_id=? AND patient_id=?";args.add(c.identity());args.add(c.patient());}
        else if("CONTACT".equals(filter))sql+=" AND needs_contact";
        sql+=" AND (? OR id<?) ORDER BY id DESC LIMIT 51";args.add(cursor==null);args.add(before);
        var rows=db.queryForList(sql,args.toArray());boolean more=rows.size()>50;var selected=rows.subList(0,Math.min(50,rows.size()));var out=json.createObjectNode();
        out.set("items",json.valueToTree(selected.stream().map(r->view(c,r,false)).toList()));out.put("hasMore",more).put("nextCursor",more?selected.get(49).get("id").toString():null).put("simulated",simulated);
        finish(c);return out;
    }
    @Transactional public ObjectNode detail(long source,boolean member,String target){var c=actor(source,member,false);var out=view(c,find(c,id(target),false),true).put("simulated",simulated);finish(c);return out;}
    @Transactional public JsonNode action(long source,String target,String action,JsonNode raw){
        if(raw==null || !raw.isObject())throw reject(400,"请核对填写内容");
        var keys=action.equals("CONTACT")?Set.of("operationId","expectedVersion","confirmedContact","note"):Set.of("operationId","expectedVersion","confirmedNotReceived","note");
        raw.fieldNames().forEachRemaining(k->{if(!keys.contains(k))throw reject(400,"包含不支持的字段");});
        var payload=((ObjectNode)raw).deepCopy();
        for(String k:List.of("operationId","note")){if(payload.has(k) && !payload.path(k).isTextual())throw reject(400,"请核对填写内容");payload.put(k,payload.path(k).asText().trim());}
        String op=payload.path("operationId").asText(),note=payload.path("note").asText();if(op.isEmpty() || op.length()>80 || note.length()>2000 || !payload.path("expectedVersion").isTextual())throw reject(400,"请核对提交编号、版本和备注");
        long expected=id(payload.path("expectedVersion").asText()),notice=id(target);payload.put("noticeId",target).put("action",action);
        var c=actor(source,false,true);
        var old=db.queryForList("SELECT payload,result FROM notice_action WHERE tenant_id=? AND actor_id=? AND operation_id=?",c.tenant(),c.identity(),op);
        if(!old.isEmpty()) {if(!parse(old.get(0).get("payload")).equals(payload))throw reject(409,"这次提交编号已用于其他内容");finish(c);return parse(old.get(0).get("result"));}
        boolean currentReminder=reminders.lockForNotice(notice);
        var row=find(c,notice,true);if(action.equals("RETRY") && !currentReminder)throw reject(409,"该提醒已停止或预约已变化，不能重新发送");if(number(row,"version")!=expected)throw reject(409,"通知情况已变化，请重新读取后核对");
        String state=row.get("state").toString();
        if(action.equals("CONTACT")){
            if(!raw.path("confirmedContact").isBoolean() || !raw.path("confirmedContact").asBoolean())throw reject(400,"请确认确已另行联系");
            if(!Set.of("FAILED","UNKNOWN","BLOCKED").contains(state))throw reject(409,"当前不需要另行联系");
            if(Boolean.TRUE.equals(row.get("needs_contact")))db.update("UPDATE business_notice SET needs_contact=false,version=version+1 WHERE id=?",notice);
            else throw reject(409,"已记录另行联系，请查看经过");
        }else{
            if(!simulated)throw reject(409,"消息通道尚未开启，请先另行联系");
            if(row.get("audience").equals("MEMBER")&&row.get("recipient_identity_id")==null)throw reject(409,"尚无可用接收身份，请另行联系");
            if(!Set.of("FAILED","UNKNOWN","BLOCKED").contains(state))throw reject(409,"当前不能重新发送");
            if(state.equals("UNKNOWN") && (!raw.path("confirmedNotReceived").isBoolean() || !raw.path("confirmedNotReceived").asBoolean() || note.isEmpty()))throw reject(400,"请先核实未收到并填写核实依据");
            db.update("UPDATE business_notice SET state='PENDING',block_reason=NULL,needs_contact=false,version=version+1 WHERE id=?",notice);
        }
        var result=view(c,find(c,notice,false),false);
        db.update("INSERT INTO notice_action(tenant_id,notice_id,actor_id,operation_id,action,payload,result) VALUES (?,?,?,?,?,?::jsonb,?::jsonb)",c.tenant(),notice,c.identity(),op,action,payload.toString(),result.toString());finish(c);return result;
    }
    @Scheduled(fixedDelayString="${loopbase.notifications.poll-ms:5000}") public void scheduledTick(){if(scheduled)tick();}
    public void tick(){
        expireSending();
        var ids=db.queryForList("SELECT id FROM business_notice WHERE state='PENDING' ORDER BY id LIMIT 20",Long.class);
        for(long id:ids)dispatch(id);
    }
    public void dispatch(long notice){
        if(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive())throw new IllegalStateException("Provider call must be outside a transaction");
        Delivery d=tx.execute(s->claim(notice));if(d==null)return;
        OutboundSender.Result result;
        try{result=sender.send(new OutboundSender.Message(d.attempt(),d.identity(),"LOCAL_SIMULATION",d.content()));if(result==null)result=new OutboundSender.Result(OutboundSender.Outcome.UNKNOWN,"NO_RESULT");}
        catch(RuntimeException e){result=new OutboundSender.Result(OutboundSender.Outcome.UNKNOWN,"NETWORK_UNKNOWN");}
        complete(d,result);
    }
    private Delivery claim(long target){
        grants.lockGrantDomain();
        var candidates=db.queryForList("SELECT * FROM business_notice WHERE id=?",target);if(candidates.isEmpty())return null;var n=candidates.get(0);
        long tenant=number(n,"tenant_id");boolean owner=n.get("audience").equals("OWNER");
        var recipients=owner?db.queryForList("SELECT identity_id FROM role WHERE tenant_id=? AND role_type='OWNER' AND status='ACTIVE'",Long.class,tenant):(n.get("recipient_identity_id")==null?List.<Long>of():List.of(number(n,"recipient_identity_id")));
        Long recipient=recipients.size()==1?recipients.get(0):null;
        boolean active=recipient!=null && "ACTIVE".equals(identities.lockStatusByIdNoKeyUpdate(recipient));
        db.queryForList("SELECT id FROM tenant WHERE id=? FOR NO KEY UPDATE",tenant);
        boolean currentReminder=reminders.lockForNotice(target);
        var row=db.queryForMap("SELECT * FROM business_notice WHERE id=? FOR UPDATE",target);if(!row.get("state").equals("PENDING"))return null;
        if(!currentReminder){db.update("UPDATE business_notice SET state='SUPERSEDED',needs_contact=false,version=version+1 WHERE id=?",target);return null;}
        boolean eligible=active && db.queryForObject("SELECT count(*) FROM tenant WHERE id=? AND status='ACTIVE'",Long.class,tenant)==1;
        if(!owner && eligible)eligible=db.queryForObject("SELECT count(*) FROM role WHERE tenant_id=? AND identity_id=? AND role_type='MEMBER' AND status='ACTIVE'",Long.class,tenant,recipient)==1;
        if(!owner && eligible)eligible=db.queryForObject("SELECT count(*) FROM member_authorization a JOIN member_patient_link l ON l.authorization_id=a.id JOIN wechat_credential c ON c.id=a.credential_id JOIN identity i ON i.id=a.identity_id "
                +"WHERE l.patient_id=? AND l.tenant_id=? AND l.identity_id=? AND a.status='VALID' AND a.verified_phone=i.phone AND c.status='ACTIVE' AND c.application='MINIAPP' AND c.identity_id=i.id AND (a.source='WECHAT' OR (a.source='FAKE' AND ?))",Long.class,row.get("patient_id"),tenant,recipient,members.allowFake())==1;
        if(!owner && eligible)eligible=proofs.selfRecipientEligible(tenant,number(row,"patient_id"),recipient);
        if(owner && eligible)eligible=db.queryForObject("SELECT count(*) FROM role WHERE tenant_id=? AND identity_id=? AND role_type='OWNER' AND status='ACTIVE'",Long.class,tenant,recipient)==1;
        if(!eligible || !simulated){db.update("UPDATE business_notice SET state='BLOCKED',block_reason=?,needs_contact=true,version=version+1 WHERE id=?",eligible?"CHANNEL_DISABLED":"RECIPIENT_NOT_ELIGIBLE",target);return null;}
        int seq=db.queryForObject("SELECT COALESCE(max(sequence),0)+1 FROM notice_attempt WHERE notice_id=?",Integer.class,target);
        long attempt=db.queryForObject("INSERT INTO notice_attempt(notice_id,tenant_id,sequence,recipient_identity_id,channel,account_key,state) VALUES (?,?,?,?,'FAKE','LOCAL_SIMULATION','SENDING') RETURNING id",Long.class,target,tenant,seq,recipient);
        long version=number(row,"version")+1;
        db.update("UPDATE business_notice SET state='SENDING',block_reason=NULL,current_attempt_id=?,version=?,needs_contact=false WHERE id=?",attempt,version,target);
        return new Delivery(target,attempt,version,recipient,row.get("content").toString());
    }
    private void complete(Delivery d,OutboundSender.Result result){
        // Only locally defined codes are public; never persist or expose provider error text.
        String state=switch(result.outcome()){case ACCEPTED->"ACCEPTED";case REJECTED->"FAILED";case UNKNOWN->"UNKNOWN";};
        String code=result.outcome()==OutboundSender.Outcome.ACCEPTED?"SIMULATED":result.outcome()==OutboundSender.Outcome.REJECTED?"REJECTED":"RESULT_UNKNOWN";
        tx.executeWithoutResult(s->{
            db.queryForList("SELECT id FROM business_notice WHERE id=? FOR UPDATE",d.notice());
            db.update("UPDATE notice_attempt SET state=?,result_code=?,finished_at=clock_timestamp() WHERE id=?",state,code,d.attempt());
            db.update("UPDATE business_notice SET state=?,needs_contact=(? AND (reminder_id IS NULL OR EXISTS(SELECT 1 FROM appointment_reminder r WHERE r.id=business_notice.reminder_id AND r.state='EMITTED'))),version=version+1 WHERE id=? AND current_attempt_id=? AND version=? AND state='SENDING'",state,!state.equals("ACCEPTED"),d.notice(),d.attempt(),d.version());
        });
    }
    public void expireSending(){
        var ids=db.queryForList("SELECT n.id FROM business_notice n JOIN notice_attempt a ON a.id=n.current_attempt_id WHERE n.state='SENDING' AND a.started_at<clock_timestamp()-interval '60 seconds' LIMIT 20",Long.class);
        for(long id:ids)tx.executeWithoutResult(s->{
            var rows=db.queryForList("SELECT n.id,n.current_attempt_id FROM business_notice n WHERE n.id=? AND n.state='SENDING' AND EXISTS(SELECT 1 FROM notice_attempt a WHERE a.id=n.current_attempt_id AND a.started_at<clock_timestamp()-interval '60 seconds') FOR UPDATE",id);
            if(rows.isEmpty())return;
            db.update("UPDATE notice_attempt SET state='UNKNOWN',result_code='INTERRUPTED',finished_at=clock_timestamp() WHERE id=?",rows.get(0).get("current_attempt_id"));
            db.update("UPDATE business_notice SET state='UNKNOWN',needs_contact=(reminder_id IS NULL OR EXISTS(SELECT 1 FROM appointment_reminder r WHERE r.id=business_notice.reminder_id AND r.state='EMITTED')),version=version+1 WHERE id=?",id);
        });
    }
}
