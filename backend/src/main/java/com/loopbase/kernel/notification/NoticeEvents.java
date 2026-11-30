package com.loopbase.kernel.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Frozen projections of typed facts; never copy an internal operation's JSON into a customer notice. */
@Service
public class NoticeEvents {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    public NoticeEvents(JdbcTemplate db,ObjectMapper json){this.db=db;this.json=json;}
    @Transactional(propagation=Propagation.MANDATORY)
    public void reminder(long tenant,long reminder){
        var row=db.queryForMap("SELECT * FROM appointment_reminder WHERE tenant_id=? AND id=?",tenant,reminder);
        Object value=row.get("starts_at");var instant=value instanceof java.time.OffsetDateTime at?at.toInstant():((java.sql.Timestamp)value).toInstant();var start=instant.atZone(java.time.ZoneId.of("Asia/Shanghai"));
        var content=json.createObjectNode().put("title","来诊提醒").put("appointmentId",row.get("appointment_id").toString()).put("date",start.toLocalDate().toString()).put("time",start.toLocalTime().toString()).put("timeZone","Asia/Shanghai").put("appointmentState","BOOKED");
        content.put("durationMinutes",db.queryForObject("SELECT duration_minutes::text FROM clinic_appointment WHERE tenant_id=? AND id=?",String.class,tenant,row.get("appointment_id")));
        db.update("INSERT INTO business_notice(tenant_id,reminder_id,patient_id,recipient_identity_id,audience,notice_type,content,target_type,target_id,state,needs_contact,block_reason) VALUES (?,?,?,?,'MEMBER','APPOINTMENT_REMINDER',?::jsonb,'APPOINTMENT',?,CASE WHEN ? THEN 'BLOCKED' ELSE 'PENDING' END,?,CASE WHEN ? THEN 'NO_ELIGIBLE_RECIPIENT' END)",tenant,reminder,row.get("patient_id"),row.get("recipient_identity_id"),content.toString(),row.get("appointment_id"),row.get("recipient_identity_id")==null,row.get("recipient_identity_id")==null,row.get("recipient_identity_id")==null);

    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void appointment(long tenant,long operation) {
        var row=db.queryForMap("SELECT o.action,o.appointment_id,o.patient_id,o.recorded_at,o.before_data,a.identity_id,a.starts_at,a.duration_minutes,a.status FROM appointment_operation o JOIN clinic_appointment a ON a.id=o.appointment_id AND a.tenant_id=o.tenant_id WHERE o.id=? AND o.tenant_id=?",operation,tenant);
        String action=row.get("action").toString();
        String title=switch(action){case "BOOK"->"预约成功";case "RESCHEDULE"->"预约时间已更改";case "CANCEL"->"预约已取消";default->throw new IllegalStateException("Unsupported appointment notice");};
        var value=row.get("starts_at");var instant=value instanceof java.time.OffsetDateTime at?at.toInstant():((java.sql.Timestamp)value).toInstant();var start=instant.atZone(java.time.ZoneId.of("Asia/Shanghai"));
        var content=json.createObjectNode().put("title",title).put("appointmentId",row.get("appointment_id").toString()).put("date",start.toLocalDate().toString()).put("time",start.toLocalTime().toString()).put("durationMinutes",row.get("duration_minutes").toString()).put("timeZone","Asia/Shanghai").put("appointmentState",row.get("status").toString());
        if(action.equals("RESCHEDULE"))try{var before=json.readTree(row.get("before_data").toString());content.put("previousDate",before.path("date").asText()).put("previousTime",before.path("time").asText());}catch(Exception e){throw new IllegalStateException(e);}
        db.update("INSERT INTO business_notice(tenant_id,appointment_operation_id,patient_id,recipient_identity_id,audience,notice_type,content,target_type,target_id,recorded_at,state,needs_contact,block_reason) VALUES (?,?,?,?,'MEMBER',?,?::jsonb,'APPOINTMENT',?,?,CASE WHEN ? THEN 'BLOCKED' ELSE 'PENDING' END,?,CASE WHEN ? THEN 'NO_ELIGIBLE_RECIPIENT' END)",tenant,operation,row.get("patient_id"),row.get("identity_id"),"APPOINTMENT_"+action,content.toString(),row.get("appointment_id"),row.get("recorded_at"),row.get("identity_id")==null,row.get("identity_id")==null,row.get("identity_id")==null);

    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void record(long tenant,long operation) {
        var op=db.queryForMap("SELECT kind,exchange_patient_id,request_id,redemption_id FROM point_operation WHERE tenant_id=? AND id=?",tenant,operation);
        String kind=op.get("kind").toString();
        if(kind.equals("REQUEST") || kind.equals("CANCEL")) {
            long patient=((Number)op.get("exchange_patient_id")).longValue();
            var content=json.createObjectNode().put("title",kind.equals("REQUEST")?"收到兑换申请":"兑换申请已取消未兑现部分");
            content.put("balance",balance(tenant,patient));request(content,tenant,((Number)op.get("request_id")).longValue());
            create(tenant,operation,patient,kind.equals("REQUEST")?"OWNER":"MEMBER",kind,content,"REQUEST",op.get("request_id"));
            return;
        }
        var entries=db.queryForList("SELECT id,patient_id,delta,balance_after,level FROM point_entry WHERE tenant_id=? AND operation_id=? ORDER BY id",tenant,operation);
        for(var entry:entries) {
            long patient=((Number)entry.get("patient_id")).longValue();
            String title=switch(kind) {
                case "REWARD" -> "INDIRECT".equals(entry.get("level"))?"推荐带来的额外奖励":"推荐奖励";
                case "ADD" -> "补加积分";
                case "DEDUCT" -> "扣减积分";
                case "REDEEM" -> "已登记实际兑现";
                case "REDEEM_CORRECT" -> "兑现数量更正";
                default -> throw new IllegalStateException("Unsupported notice source");
            };
            var content=json.createObjectNode().put("title",title).put("delta",entry.get("delta").toString()).put("balance",entry.get("balance_after").toString());
            String target="ENTRY";Object id=entry.get("id");
            if(op.get("redemption_id")!=null) {
                target="REDEMPTION";id=op.get("redemption_id");
                content.put("actualPoints",db.queryForObject("SELECT actual_points::text FROM point_redemption WHERE tenant_id=? AND id=?",String.class,tenant,id));
            }
            if(op.get("request_id")!=null)request(content,tenant,((Number)op.get("request_id")).longValue());
            var active=db.queryForList("SELECT id,requested_points-redeemed_points AS pending FROM point_exchange_request WHERE tenant_id=? AND patient_id=? AND status='OPEN'",tenant,patient);
            if(!active.isEmpty())content.put("activeRequestId",active.get(0).get("id").toString()).put("activePending",active.get(0).get("pending").toString())
                    .put("insufficient",Long.parseLong(content.path("balance").asText())<((Number)active.get(0).get("pending")).longValue());
            create(tenant,operation,patient,"MEMBER",kind,content,target,id);
        }
    }
    private String balance(long tenant,long patient){return db.queryForObject("SELECT COALESCE((SELECT balance::text FROM point_account WHERE tenant_id=? AND patient_id=?),'0')",String.class,tenant,patient);}
    private void request(ObjectNode content,long tenant,long id) {
        var r=db.queryForMap("SELECT requested_points,redeemed_points,status,preferred_method,CASE WHEN status='OPEN' THEN requested_points-redeemed_points ELSE 0 END AS pending FROM point_exchange_request WHERE tenant_id=? AND id=?",tenant,id);
        content.put("requestId",Long.toString(id)).put("requested",r.get("requested_points").toString()).put("redeemed",r.get("redeemed_points").toString())
            .put("pending",r.get("pending").toString()).put("requestState",r.get("status").toString()).put("preferredMethod",r.get("preferred_method").toString());
    }
    private void create(long tenant,long op,long patient,String audience,String kind,ObjectNode content,String target,Object targetId) {
        db.update("INSERT INTO business_notice(tenant_id,operation_id,patient_id,recipient_identity_id,audience,notice_type,content,target_type,target_id,recorded_at,state,needs_contact,block_reason) "
                +"SELECT ?,?,?,CASE WHEN ?='MEMBER' THEN p.identity_id ELSE NULL END,?,?,?::jsonb,?,?,o.recorded_at,CASE WHEN ?='MEMBER' AND p.identity_id IS NULL THEN 'BLOCKED' ELSE 'PENDING' END,(?='MEMBER' AND p.identity_id IS NULL),CASE WHEN ?='MEMBER' AND p.identity_id IS NULL THEN 'NO_ELIGIBLE_RECIPIENT' END FROM clinic_patient p JOIN point_operation o ON o.id=? AND o.tenant_id=p.tenant_id WHERE p.tenant_id=? AND p.id=?",
                tenant,op,patient,audience,audience,kind,content.toString(),target,targetId,audience,audience,audience,op,tenant,patient);
    }
}
