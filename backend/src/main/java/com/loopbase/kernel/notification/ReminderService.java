package com.loopbase.kernel.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.service.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ReminderService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final ReminderClock clock;
    private final NoticeEvents events;
    private final IdentityMapper identities;
    private final PlatformAdminGrantService grants;
    private final MemberSettings members;
    private final TransactionTemplate tx;
    private final boolean scheduled;
    public ReminderService(JdbcTemplate db,ObjectMapper json,ReminderClock clock,NoticeEvents events,IdentityMapper identities,PlatformAdminGrantService grants,MemberSettings members,PlatformTransactionManager manager,@Value("${loopbase.notifications.scheduled:true}") boolean scheduled){this.db=db;this.json=json;this.clock=clock;this.events=events;this.identities=identities;this.grants=grants;this.members=members;this.tx=new TransactionTemplate(manager);this.scheduled=scheduled;}
    private long number(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
    private Instant instant(Object value){return value instanceof OffsetDateTime at?at.toInstant():((java.sql.Timestamp)value).toInstant();}
    static boolean eligibleAt(Instant startsAt,Instant savedAt){return !startsAt.minus(Duration.ofHours(24)).isBefore(savedAt);}
    @Transactional(propagation=Propagation.MANDATORY)
    public void changed(long tenant,long appointment){
        var a=db.queryForMap("SELECT * FROM clinic_appointment WHERE tenant_id=? AND id=?",tenant,appointment);
        var tasks=db.queryForList("SELECT * FROM appointment_reminder WHERE tenant_id=? AND appointment_id=? ORDER BY id FOR UPDATE",tenant,appointment);
        for(var task:tasks){if(a.get("status").equals("BOOKED") && task.get("appointment_version").equals(a.get("version")))continue;if(Set.of("WAITING","EMITTED").contains(task.get("state")))db.update("UPDATE appointment_reminder SET state='SUPERSEDED' WHERE id=?",task.get("id"));
            db.update("UPDATE business_notice SET state='SUPERSEDED',needs_contact=false,version=version+1 WHERE reminder_id=? AND (state='PENDING' OR (state='BLOCKED' AND current_attempt_id IS NULL))",task.get("id"));
            db.update("UPDATE business_notice SET needs_contact=false,version=version+1 WHERE reminder_id=? AND needs_contact AND state IN ('FAILED','UNKNOWN','BLOCKED')",task.get("id"));}
        // Eligibility is fixed at the actual save, never at the scheduler's test clock.
        Instant savedAt=db.queryForObject("SELECT clock_timestamp()",OffsetDateTime.class).toInstant();
        if(a.get("status").equals("BOOKED") && eligibleAt(instant(a.get("starts_at")),savedAt))db.update("INSERT INTO appointment_reminder(appointment_id,tenant_id,patient_id,recipient_identity_id,appointment_version,starts_at,due_at) VALUES (?,?,?,?,?,?,?) ON CONFLICT(appointment_id,appointment_version) DO NOTHING",appointment,tenant,a.get("patient_id"),a.get("identity_id"),a.get("version"),a.get("starts_at"),OffsetDateTime.ofInstant(instant(a.get("starts_at")).minus(Duration.ofHours(24)),ZoneOffset.UTC));
    }
    @Scheduled(fixedDelayString="${loopbase.notifications.poll-ms:5000}") public void scheduledTick(){if(scheduled)tick();}
    public void tick(){var ids=db.queryForList("SELECT id FROM appointment_reminder WHERE state='WAITING' AND due_at<=? ORDER BY due_at,id LIMIT 20",Long.class,OffsetDateTime.ofInstant(clock.now(),ZoneOffset.UTC));for(long id:ids)tx.executeWithoutResult(s->emit(id));}
    private boolean eligible(long identity,long tenant,long patient){return db.queryForObject("SELECT count(*) FROM tenant t JOIN role r ON r.tenant_id=t.id JOIN identity i ON i.id=r.identity_id JOIN member_authorization a ON a.identity_id=i.id AND a.tenant_id=t.id JOIN member_patient_link l ON l.authorization_id=a.id JOIN wechat_credential c ON c.id=a.credential_id WHERE t.id=? AND t.status='ACTIVE' AND r.identity_id=? AND r.role_type='MEMBER' AND r.status='ACTIVE' AND i.status='ACTIVE' AND a.status='VALID' AND a.application='MINIAPP' AND a.verified_phone=i.phone AND c.status='ACTIVE' AND c.application='MINIAPP' AND c.identity_id=i.id AND l.patient_id=? AND l.identity_id=i.id AND l.tenant_id=t.id AND (a.source='WECHAT' OR (a.source='FAKE' AND ?))",Long.class,tenant,identity,patient,members.allowFake())==1;}
    private void emit(long id){var first=db.queryForList("SELECT * FROM appointment_reminder WHERE id=?",id);if(first.isEmpty())return;var prior=first.get(0);grants.lockGrantDomain();boolean active=prior.get("recipient_identity_id")!=null && "ACTIVE".equals(identities.lockStatusByIdNoKeyUpdate(number(prior,"recipient_identity_id")));db.queryForList("SELECT id FROM tenant WHERE id=? FOR NO KEY UPDATE",prior.get("tenant_id"));var a=db.queryForMap("SELECT * FROM clinic_appointment WHERE id=? FOR UPDATE",prior.get("appointment_id"));var task=db.queryForMap("SELECT * FROM appointment_reminder WHERE id=? FOR UPDATE",id);if(!task.get("state").equals("WAITING"))return;Instant now=clock.now();if(!matches(a,task)){db.update("UPDATE appointment_reminder SET state='SUPERSEDED' WHERE id=?",id);return;}if(!now.isBefore(instant(task.get("starts_at")))){db.update("UPDATE appointment_reminder SET state='SKIPPED' WHERE id=?",id);return;}if(now.isBefore(instant(task.get("due_at"))))return;events.reminder(number(task,"tenant_id"),id);db.update("UPDATE appointment_reminder SET state='EMITTED' WHERE id=?",id);if(!active || !eligible(number(task,"recipient_identity_id"),number(task,"tenant_id"),number(task,"patient_id")))db.update("UPDATE business_notice SET state='BLOCKED',needs_contact=true,version=version+1 WHERE reminder_id=?",id);}
    private boolean matches(Map<String,Object> appointment,Map<String,Object> task){return appointment.get("status").equals("BOOKED") && appointment.get("version").equals(task.get("appointment_version")) && instant(appointment.get("starts_at")).equals(instant(task.get("starts_at")));}
    /** Caller already holds the identity/tenant prefix. Lock the visit before its task and notice. */
    @Transactional(propagation=Propagation.MANDATORY)
    public boolean lockForNotice(long notice){var initial=db.queryForList("SELECT r.* FROM appointment_reminder r JOIN business_notice n ON n.reminder_id=r.id WHERE n.id=?",notice);if(initial.isEmpty())return true;var first=initial.get(0);var a=db.queryForMap("SELECT * FROM clinic_appointment WHERE tenant_id=? AND id=? FOR UPDATE",first.get("tenant_id"),first.get("appointment_id"));var task=db.queryForMap("SELECT * FROM appointment_reminder WHERE id=? FOR UPDATE",first.get("id"));Instant now=clock.now();return task.get("state").equals("EMITTED") && matches(a,task) && !now.isBefore(instant(task.get("due_at"))) && now.isBefore(instant(task.get("starts_at")));}
    public ObjectNode status(long tenant,long appointment){var rows=db.queryForList("SELECT r.*,n.state AS notice_state FROM appointment_reminder r LEFT JOIN business_notice n ON n.reminder_id=r.id WHERE r.tenant_id=? AND r.appointment_id=? ORDER BY r.id DESC LIMIT 1",tenant,appointment);var out=json.createObjectNode();if(rows.isEmpty())return out.put("state","NOT_SCHEDULED");var row=rows.get(0);return out.put("state",row.get("state").toString()).put("appointmentVersion",row.get("appointment_version").toString()).put("dueAt",instant(row.get("due_at")).toString()).put("noticeState",row.get("notice_state")==null?null:row.get("notice_state").toString());}
}
