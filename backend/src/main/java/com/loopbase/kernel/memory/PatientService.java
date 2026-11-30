package com.loopbase.kernel.memory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.RoleType;
import com.loopbase.kernel.identity.domain.SessionKind;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.service.IdentityService;
import com.loopbase.kernel.identity.service.PlatformAdminGrantService;
import com.loopbase.kernel.identity.service.RoleService;
import com.loopbase.kernel.identity.service.SessionService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PatientService {
    /** Constructed only from authenticated server request attributes. */
    public record Context(long sessionId, long actorId, long tenantId) { }
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final IdentityService identities;
    private final IdentityMapper identityMapper;
    private final PlatformAdminGrantService grants;
    private final RoleService roles;
    private final SessionService sessions;
    private final ContactService contacts;
    private final FollowupService followups;

    public PatientService(JdbcTemplate db, ObjectMapper json, IdentityService identities,
                          IdentityMapper identityMapper, PlatformAdminGrantService grants,
                          RoleService roles, SessionService sessions, ContactService contacts, FollowupService followups) {
        this.db = db; this.json = json; this.identities = identities;
        this.identityMapper = identityMapper; this.grants = grants; this.roles = roles; this.sessions = sessions; this.contacts=contacts; this.followups=followups;
    }

    private RoleType authorize(Context c) {
        var s = sessions.validateById(c.sessionId()).orElseThrow(() -> new PatientException(401, "会话已失效，请重新登录"));
        if (s.kind() != SessionKind.TENANT || s.restricted() || s.identityId() != c.actorId()
                || s.tenantId() == null || s.tenantId() != c.tenantId()
                || (s.roleType() != RoleType.OWNER && s.roleType() != RoleType.FRONTDESK)) {
            throw new PatientException(403, "仅诊所老板或工作人员可操作客户资料");
        }
        return s.roleType();
    }

    private static final String VIEW = "SELECT p.*, COALESCE((SELECT c.phone FROM patient_contact pc JOIN clinic_contact c ON c.id=pc.contact_id AND c.tenant_id=pc.tenant_id WHERE pc.patient_id=p.id AND pc.active AND pc.is_primary AND c.status='ACTIVE'),i.phone,'') AS phone, r.name AS referrer_name, ri.phone AS referrer_phone "
            + "FROM clinic_patient p LEFT JOIN identity i ON i.id=p.identity_id "
            + "LEFT JOIN clinic_patient r ON r.id=p.referrer_id AND r.tenant_id=p.tenant_id "
            + "LEFT JOIN identity ri ON ri.id=r.identity_id WHERE p.tenant_id=? ";

    private ObjectNode view(ResultSet r, int n) throws SQLException {
        ObjectNode out = json.createObjectNode();
        for (String field : List.of("id", "identity_id")) out.put(field.equals("identity_id") ? "identityId" : field, r.getString(field));
        out.put("name", r.getString("name")).put("phone", r.getString("phone")).put("note", r.getString("note"));
        out.put("createdAt", r.getString("created_at")).put("createdBy", r.getString("created_by"));
        out.put("createdRole", r.getString("created_role")).put("registeredPhone", r.getString("registered_phone"));
        out.put("contactDate", r.getString("contact_date")).put("referralDate", r.getString("referral_date"));
        out.put("contactVersion", r.getString("contact_version"));
        out.put("historical", r.getBoolean("historical"));
        Long ref = r.getObject("referrer_id", Long.class);
        if (ref == null) out.putNull("referrerId"); else out.put("referrerId", Long.toString(ref));
        out.put("referrerName", r.getString("referrer_name"));
        String phone = r.getString("referrer_phone");
        out.put("referrerPhoneTail", phone == null ? null : phone.substring(Math.max(0, phone.length() - 4)));
        return out;
    }

    public JsonNode search(Context c, String query) {
        authorize(c);
        String q = query == null ? "" : query.trim();
        if (q.length() > 80) throw new PatientException(400, "查找内容不能超过 80 字");
        String like = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        var found = db.query(VIEW + "AND (p.name ILIKE ? OR i.phone LIKE ? OR EXISTS(SELECT 1 FROM patient_contact pc JOIN clinic_contact cc ON cc.id=pc.contact_id AND cc.tenant_id=pc.tenant_id WHERE pc.patient_id=p.id AND pc.tenant_id=p.tenant_id AND pc.active AND cc.status='ACTIVE' AND (cc.phone LIKE ? OR cc.name ILIKE ?))) ORDER BY p.id DESC LIMIT 51", this::view, c.tenantId(), like, like, like, like);
        ObjectNode result = json.createObjectNode();
        result.set("patients", json.valueToTree(found.subList(0, Math.min(50, found.size()))));
        return result.put("hasMore", found.size() > 50).put("coverageText", "仅查找本诊所已登记资料；最多显示 50 位，可输入姓名或手机号缩小范围。");
    }

    public ObjectNode get(Context c, long id) { authorize(c); return read(c.tenantId(), id); }
    private ObjectNode read(long tenant, long id) {
        var rows = db.query(VIEW + "AND p.id=?", this::view, tenant, id);
        if (rows.isEmpty()) throw new PatientException(404, "未找到本诊所客户资料");
        var result=rows.get(0); result.set("contacts",contacts.rows(tenant,id)); return result;
    }

    public JsonNode history(Context c, long id) {
        get(c, id);
        return json.valueToTree(db.query("SELECT h.*, i.phone AS actor_phone FROM patient_history h "
                        + "JOIN identity i ON i.id=h.actor_id WHERE h.tenant_id=? AND h.patient_id=? ORDER BY h.id DESC",
                (r, n) -> {
                    ObjectNode row = json.createObjectNode();
                    row.put("id", r.getString("id")).put("action", r.getString("action"))
                            .put("actorId", r.getString("actor_id")).put("actorRole", r.getString("actor_role"))
                            .put("actorPhone", r.getString("actor_phone")).put("recordedAt", r.getString("recorded_at"));
                    row.set("form", parse(r.getString("form")));
                    row.set("before", parse(r.getString("before_data")));
                    row.set("after", parse(r.getString("after_data")));
                    return row;
                }, c.tenantId(), id));
    }

    @Transactional
    public JsonNode create(Context c, JsonNode form) {
        authorize(c);
        fields(form, Set.of("operationId", "name", "phone", "referrerId", "referralDate", "historical", "note", "contactDate", "recordOnly", "contactId", "contactName", "contactPhone", "relationship"));
        if(form.has("recordOnly")&&!form.path("recordOnly").isBoolean())throw new PatientException(400,"请核对建档方式");
        if(form.path("recordOnly").asBoolean())return createRecord(c,form);
        for(String key:List.of("contactId","contactName","contactPhone","relationship"))if(form.has(key))throw new PatientException(400,"请使用无账号建档方式登记联系人");
        String name = text(form, "name", 80, true), phone = text(form, "phone", 20, true);
        if (!phone.matches("[0-9]{6,20}")) throw new PatientException(400, "请输入正确的手机号");
        String op = operation(form);
        grants.lockGrantDomain();
        JsonNode payload = payload("REGISTER", null, form);
        JsonNode replay = replay(c, op, payload);
        if (replay != null) { lock(c, null, null); finish(c,authorize(c)); return replay; }
        Identity target = identities.locateOrCreateByPhone(phone);
        lock(c, target.getId(), null);
        Identity current = identityMapper.selectById(target.getId());
        if (!phone.equals(current.getPhone())) throw new PatientException(409, "手机号已变化，请重新查找后重试");
        RoleType actorRole = authorize(c);
        var existing = db.queryForList("SELECT id,name FROM clinic_patient WHERE tenant_id=? AND identity_id=?", c.tenantId(), target.getId());
        ObjectNode saved;
        if (!existing.isEmpty()) {
            long id = ((Number) existing.get(0).get("id")).longValue();
            if (!name.equals(existing.get(0).get("name"))) throw new PatientException(409, "该手机号已有不同姓名的资料，请打开已有资料核对；未覆盖原记录。", id);
            saved = read(c.tenantId(), id);
            saved.put("reused", true);
        } else {
            // A disabled MEMBER is history, never an invitation to reactivate it.
            if (db.queryForObject("SELECT count(*) FROM role WHERE tenant_id=? AND identity_id=? AND role_type='MEMBER'", Long.class, c.tenantId(), target.getId()) == 0) {
                roles.materializeActive(target.getId(), c.tenantId(), RoleType.MEMBER);
            }
            long id = db.queryForObject("INSERT INTO clinic_patient(tenant_id,identity_id,name,registered_phone,created_by,created_role) VALUES (?,?,?,?,?,?) RETURNING id",
                    Long.class, c.tenantId(), target.getId(), name, phone, c.actorId(), actorRole.name());
            setReferral(c, id, form, null);
            db.update("UPDATE clinic_patient SET note=?,contact_date=? WHERE tenant_id=? AND id=?",
                    text(form, "note", 2000, false), date(form, "contactDate", false), c.tenantId(), id);
            followups.syncLegacy(c.sessionId(),id,form);
            saved = read(c.tenantId(), id);
            record(c, id, actorRole, "REGISTER", form, null, saved);
        }
        remember(c, op, payload, saved);
        finish(c,actorRole);
        return saved;
    }

    private JsonNode createRecord(Context c,JsonNode form){
        if(form.has("phone"))throw new PatientException(400,"请在联系人中填写电话");
        String name=text(form,"name",80,true),op=operation(form);
        grants.lockGrantDomain();JsonNode payload=payload("REGISTER",null,form),old=replay(c,op,payload);
        lock(c,null,null);RoleType role=authorize(c);if(old!=null){finish(c,role);return old;}
        long id=db.queryForObject("INSERT INTO clinic_patient(tenant_id,identity_id,name,registered_phone,created_by,created_role) VALUES (?,NULL,?,'',?,?) RETURNING id",Long.class,c.tenantId(),name,c.actorId(),role.name());
        contacts.attachForRegistration(c.tenantId(),id,c.actorId(),role.name(),form);
        setReferral(c,id,form,null);
        db.update("UPDATE clinic_patient SET note=?,contact_date=? WHERE tenant_id=? AND id=?",text(form,"note",2000,false),date(form,"contactDate",false),c.tenantId(),id);
        followups.syncLegacy(c.sessionId(),id,form);
        var saved=read(c.tenantId(),id);record(c,id,role,"REGISTER",form,null,saved);remember(c,op,payload,saved);finish(c,role);return saved;
    }

    @Transactional
    public JsonNode update(Context c, long id, String action, JsonNode form) {
        authorize(c);
        fields(form, action.equals("REFERRAL")
                ? Set.of("operationId", "referrerId", "referralDate", "historical", "reason")
                : action.equals("CONTACT_PROCESS") ? Set.of("operationId","expectedContactVersion","expectedContactDate","confirmed","note")
                : Set.of("operationId", "note", "contactDate","expectedContactVersion"));
        if (action.equals("REFERRAL")) text(form, "reason", 2000, false);
        String op = operation(form);
        grants.lockGrantDomain();
        ObjectNode located = read(c.tenantId(), id);
        lock(c, located.hasNonNull("identityId")?located.path("identityId").asLong():null, id);
        RoleType role = authorize(c);
        JsonNode payload = payload(action, id, form);
        JsonNode replay = replay(c, op, payload);
        if (replay != null) { finish(c,role); return replay; }
        ObjectNode before = read(c.tenantId(), id);
        if (action.equals("REFERRAL")) setReferral(c, id, form, before);
        else {
            String version=text(form,"expectedContactVersion",19,true);
            if(!version.matches("[1-9][0-9]{0,18}"))throw new PatientException(400,"请重新读取联系记录，核对版本后保存");
            if(!version.equals(before.path("contactVersion").asText()))throw new PatientException(409,"联系约定已变化，请保留草稿并重新核对");
            if(action.equals("CONTACT_PROCESS")){
                if(!form.path("confirmed").isBoolean()||!form.path("confirmed").asBoolean())throw new PatientException(400,"请确认处理这次联系约定");
                String expected=text(form,"expectedContactDate",10,true);date(form,"expectedContactDate",false);text(form,"note",2000,false);
                if(!before.hasNonNull("contactDate")||!expected.equals(before.path("contactDate").asText()))throw new PatientException(409,"当前联系约定已变化或已处理，请重新核对");
                db.update("UPDATE clinic_patient SET contact_date=NULL,contact_version=contact_version+1 WHERE tenant_id=? AND id=?",c.tenantId(),id);
            }else db.update("UPDATE clinic_patient SET note=?,contact_date=?,contact_version=contact_version+1 WHERE tenant_id=? AND id=?",text(form,"note",2000,false),date(form,"contactDate",false),c.tenantId(),id);
        }
        if(!action.equals("REFERRAL"))followups.syncLegacy(c.sessionId(),id,form);
        ObjectNode saved = read(c.tenantId(), id);
        record(c, id, role, action, form, before, saved);
        remember(c, op, payload, saved);
        finish(c,role);
        return saved;
    }

    private void lock(Context c, Long targetIdentity, Long patientId) {
        var ids = new TreeSet<Long>(); ids.add(c.actorId()); if (targetIdentity != null) ids.add(targetIdentity);
        for (long id : ids) {
            String status = targetIdentity != null && id == targetIdentity
                    ? identityMapper.lockStatusById(id) : identityMapper.lockStatusByIdNoKeyUpdate(id);
            if (!"ACTIVE".equals(status)) throw new PatientException(409, "身份已变化，请重新查找后重试");
        }
        db.queryForList("SELECT id FROM tenant WHERE id=? FOR NO KEY UPDATE", c.tenantId());
        if (patientId != null) db.queryForList("SELECT id FROM clinic_patient WHERE tenant_id=? AND id=? FOR UPDATE", c.tenantId(), patientId);
    }

    private void finish(Context c,RoleType role){
        db.queryForList("SELECT id FROM session WHERE id=? FOR UPDATE",c.sessionId());
        if(authorize(c)!=role||db.queryForObject("SELECT count(*) FROM session WHERE id=? AND NOT revoked AND expires_at>clock_timestamp()",Long.class,c.sessionId())!=1)throw new PatientException(401,"访问已失效，本次未保存");
    }

    /** Only proves a committed original operation; absence never authorizes another submission. */
    @Transactional public JsonNode recover(Context c,JsonNode f){
        RoleType role=authorize(c);fields(f,Set.of("mode","patientId","payload"));String mode=text(f,"mode",20,true);
        if(!Set.of("create","referral","contact","access").contains(mode))throw new PatientException(400,"无法核对原提交");
        JsonNode form=f.path("payload");String op=operation(form);lock(c,null,null);if(authorize(c)!=role)throw new PatientException(403,"当前角色已变化");
        var stored=db.queryForList("SELECT payload::text,result::text FROM patient_operation WHERE tenant_id=? AND actor_id=? AND operation_id=?",c.tenantId(),c.actorId(),op);
        boolean matched=false;String id=null;
        if(!stored.isEmpty()){
            JsonNode old=parse(stored.get(0).get("payload").toString());
            if(mode.equals("access")){
                if(role!=RoleType.OWNER)throw new PatientException(403,"只有老板可以核对访问管理");
                long target=recoveryId(f.path("patientId"));
                var expected=json.createObjectNode().put("patientId",target).put("action",form.path("action").asText()).put("reason",form.path("reason").asText());
                id=Long.toString(target);matched=effective(old).equals(effective(expected))&&db.queryForObject("SELECT count(*) FROM patient_history WHERE tenant_id=? AND actor_id=? AND actor_role='OWNER' AND patient_id=? AND action=? AND form=?::jsonb",Long.class,c.tenantId(),c.actorId(),target,"ACCESS_"+form.path("action").asText(),old.toString())>0;
            }else{
                String action=mode.equals("create")?"REGISTER":mode.equals("contact")?"CONTACT":"REFERRAL";
                Long target=mode.equals("create")?null:recoveryId(f.path("patientId"));
                id=parse(stored.get(0).get("result").toString()).path("id").asText();
                matched=effective(old).equals(effective(payload(action,target,form)))&&db.queryForObject("SELECT count(*) FROM patient_history WHERE tenant_id=? AND actor_id=? AND actor_role=? AND patient_id=? AND action=? AND form->>'operationId'=?",Long.class,c.tenantId(),c.actorId(),role.name(),Long.parseLong(id),action,op)>0;
            }
        }
        finish(c,role);var result=json.createObjectNode().put("matched",matched);
        if(matched)result.put("patientId",id).put("mode",mode);return result;
    }
    private long recoveryId(JsonNode value){if(!value.isTextual()||!value.asText().matches("[1-9][0-9]{0,18}"))throw new PatientException(400,"无法核对原客户编号");try{return Long.parseLong(value.asText());}catch(NumberFormatException e){throw new PatientException(400,"无法核对原客户编号");}}

    private JsonNode payload(String action, Long id, JsonNode form) {
        ObjectNode payload = json.createObjectNode().put("action", action);
        if (id != null) payload.put("patientId", id);
        payload.set("form", form);
        return payload;
    }

    private void setReferral(Context c, long id, JsonNode form, JsonNode before) {
        JsonNode refValue = form.get("referrerId");
        Long ref = null;
        if (refValue != null && !refValue.isNull()) {
            if ((!refValue.isIntegralNumber() && !refValue.isTextual()) || !refValue.asText().matches("[1-9][0-9]{0,18}")) throw new PatientException(400, "请从本诊所资料选择推荐人");
            try {ref=Long.parseLong(refValue.asText());} catch(NumberFormatException e){throw new PatientException(400,"请从本诊所资料选择推荐人");}
            if (ref == id) throw new PatientException(400, "不能推荐自己");
            read(c.tenantId(), ref);
            Long cycle = db.queryForObject("WITH RECURSIVE chain AS (SELECT id,referrer_id FROM clinic_patient WHERE tenant_id=? AND id=? "
                            + "UNION SELECT p.id,p.referrer_id FROM clinic_patient p JOIN chain c ON p.id=c.referrer_id WHERE p.tenant_id=?) SELECT count(*) FROM chain WHERE id=?",
                    Long.class, c.tenantId(), ref, c.tenantId(), id);
            if (cycle > 0) throw new PatientException(400, "这次修改会形成循环推荐，请核对关系");
        }
        boolean historical = before != null && before.path("historical").asBoolean();
        if (form.has("historical")) {
            if (!form.path("historical").isBoolean()) throw new PatientException(400, "请核对历史补录选项");
            historical = form.path("historical").asBoolean();
        }
        LocalDate date = null;
        if (ref != null) {
            if (form.has("referralDate")) date = date(form, "referralDate", true);
            else if (before != null && !before.path("referrerId").isNull()) date = date(before, "referralDate", true);
            else if (!historical) date = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        } else if (date(form, "referralDate", true) != null) throw new PatientException(400, "未选择推荐人，不能填写推荐日期");
        db.update("UPDATE clinic_patient SET referrer_id=?,referral_date=?,historical=? WHERE tenant_id=? AND id=?", ref, date, historical, c.tenantId(), id);
    }

    private LocalDate date(JsonNode form, String key, boolean noFuture) {
        String raw = text(form, key, 10, false);
        if (raw.isEmpty()) return null;
        try {
            LocalDate d = LocalDate.parse(raw);
            if (noFuture && d.isAfter(LocalDate.now(ZoneId.of("Asia/Shanghai")))) throw new PatientException(400, "实际推荐日期不能是未来日期");
            return d;
        } catch (java.time.format.DateTimeParseException e) { throw new PatientException(400, "请填写有效日期（年-月-日）"); }
    }

    private JsonNode replay(Context c, String op, JsonNode payload) {
        var rows = db.queryForList("SELECT payload::text,result::text FROM patient_operation WHERE tenant_id=? AND actor_id=? AND operation_id=?", c.tenantId(), c.actorId(), op);
        if (rows.isEmpty()) return null;
        // JSONB round trips choose numeric node widths; compare both sides in that same representation.
        if (!effective(parse((String) rows.get(0).get("payload"))).equals(effective(parse(payload.toString())))) throw new PatientException(409, "提交编号已用于其他内容，请重新提交");
        var result=(ObjectNode)parse((String)rows.get(0).get("result"));
        for(String key:List.of("id","identityId","referrerId"))if(result.hasNonNull(key))result.put(key,result.path(key).asText());
        return result;
    }
    private JsonNode effective(JsonNode raw) {
        var copy=raw.deepCopy();
        if(copy instanceof ObjectNode node && node.hasNonNull("patientId"))node.put("patientId",node.path("patientId").asText());
        if(copy.path("form") instanceof ObjectNode f && f.hasNonNull("referrerId"))f.put("referrerId",f.path("referrerId").asText());
        return copy;
    }
    private void remember(Context c, String op, JsonNode payload, JsonNode result) {
        db.update("INSERT INTO patient_operation(tenant_id,actor_id,operation_id,payload,result) VALUES (?,?,?,?::jsonb,?::jsonb)", c.tenantId(), c.actorId(), op, payload.toString(), result.toString());
    }
    private void record(Context c, long id, RoleType role, String action, JsonNode form, JsonNode before, JsonNode after) {
        db.update("INSERT INTO patient_history(tenant_id,patient_id,actor_id,actor_role,action,form,before_data,after_data) VALUES (?,?,?,?,?,?::jsonb,?::jsonb,?::jsonb)",
                c.tenantId(), id, c.actorId(), role.name(), action, form.toString(), before == null ? null : before.toString(), after.toString());
    }
    private JsonNode parse(String value) {
        try { return value == null ? json.nullNode() : json.readTree(value); }
        catch (JsonProcessingException e) { throw new IllegalStateException("保存的资料格式不可读取", e); }
    }
    private void fields(JsonNode form, Set<String> allowed) {
        if (form == null || !form.isObject()) throw new PatientException(400, "请填写表单");
        form.fieldNames().forEachRemaining(key -> { if (!allowed.contains(key)) throw new PatientException(400, "不支持的表单字段：" + key); });
    }
    private String text(JsonNode form, String key, int max, boolean required) {
        JsonNode value = form.get(key);
        if (value != null && !value.isNull() && !value.isTextual()) throw new PatientException(400, "表单文字格式错误：" + key);
        String s = value == null || value.isNull() ? "" : value.asText().trim();
        if ((required && s.isEmpty()) || s.length() > max) throw new PatientException(400, "请核对" + key + "，最多 " + max + " 字");
        return s;
    }
    private String operation(JsonNode form) {
        String op = text(form, "operationId", 80, true);
        if (!op.matches("[A-Za-z0-9_-]{12,80}")) throw new PatientException(400, "提交编号无效，请重新打开表单");
        return op;
    }
}
