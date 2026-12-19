package com.loopbase.kernel.memory;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Contact facts only. Neither linking nor editing a phone grants access to a patient. */
@Service
public class ContactService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final VisitAccess access;
    public ContactService(JdbcTemplate db,ObjectMapper json,VisitAccess access){this.db=db;this.json=json;this.access=access;}
    private PatientException reject(int status,String text){return new PatientException(status,text);}
    private JsonNode parse(Object value){try{return json.readTree(value.toString());}catch(Exception e){throw new IllegalStateException(e);}}
    private void fields(JsonNode f,Set<String> keys){if(f==null||!f.isObject())throw reject(400,"请填写联系人");f.fieldNames().forEachRemaining(k->{if(!keys.contains(k))throw reject(400,"不支持的联系人字段："+k);});}
    private String text(JsonNode f,String k,int max,boolean required){var n=f.path(k);if(!n.isMissingNode()&&!n.isNull()&&!n.isTextual())throw reject(400,"请核对"+k);String s=n.isNull()?"":n.asText("").trim();if(s.length()>max||(required&&s.isEmpty()))throw reject(400,"请核对"+k);return s;}
    private long id(JsonNode f,String key){String s=text(f,key,19,true);try{if(!s.matches("[1-9][0-9]{0,18}"))throw new NumberFormatException();return Long.parseLong(s);}catch(NumberFormatException e){throw reject(400,"请核对编号或版本");}}
    private boolean flag(JsonNode f,String key,boolean fallback){if(!f.has(key))return fallback;if(!f.path(key).isBoolean())throw reject(400,"请核对"+key);return f.path(key).asBoolean();}
    private String op(JsonNode f){String s=text(f,"operationId",80,true);if(!s.matches("[A-Za-z0-9_-]{12,80}"))throw reject(400,"提交编号无效");return s;}
    private String phone(JsonNode f,String key){String s=text(f,key,20,false);if(!s.isEmpty()&&!s.matches("[0-9]{6,20}"))throw reject(400,"请输入正确的联系手机号");return s;}
    private JsonNode replay(VisitAccess.Actor c,String operation,ObjectNode payload){var old=db.queryForList("SELECT payload,result FROM patient_operation WHERE tenant_id=? AND actor_id=? AND operation_id=?",c.tenant(),c.identity(),operation);if(old.isEmpty())return null;if(!parse(old.get(0).get("payload")).equals(payload))throw reject(409,"原提交编号已用于其他内容");access.finish(c);return parse(old.get(0).get("result"));}
    private JsonNode save(VisitAccess.Actor c,String operation,JsonNode payload,JsonNode result){db.update("INSERT INTO patient_operation(tenant_id,actor_id,operation_id,payload,result) VALUES (?,?,?,?::jsonb,?::jsonb)",c.tenant(),c.identity(),operation,payload.toString(),result.toString());access.finish(c);return result;}
    private void audit(long tenant,long patient,long actor,String role,String action,JsonNode form,JsonNode before,JsonNode after){db.update("INSERT INTO patient_history(tenant_id,patient_id,actor_id,actor_role,action,form,before_data,after_data) VALUES (?,?,?,?,?,?::jsonb,?::jsonb,?::jsonb)",tenant,patient,actor,role,action,form.toString(),before==null?null:before.toString(),after.toString());}
    public ArrayNode rows(long tenant,long patient){return json.valueToTree(db.query("SELECT c.*,p.relationship,p.is_primary,p.version AS link_version,(SELECT count(*) FROM patient_contact x WHERE x.contact_id=c.id AND x.active) AS linked_count FROM patient_contact p JOIN clinic_contact c ON c.id=p.contact_id AND c.tenant_id=p.tenant_id WHERE p.tenant_id=? AND p.patient_id=? AND p.active AND c.status='ACTIVE' ORDER BY p.is_primary DESC,c.id",(r,n)->json.createObjectNode().put("id",r.getString("id")).put("name",r.getString("name")).put("phone",r.getString("phone")).put("preference",r.getString("preference")).put("relationship",r.getString("relationship")).put("primary",r.getBoolean("is_primary")).put("version",r.getString("version")).put("linkVersion",r.getString("link_version")).put("linkedCount",r.getString("linked_count")),tenant,patient));}
    @Transactional public JsonNode list(long source,long patient){var c=access.actor(source,false,false,patient);var out=rows(c.tenant(),patient);access.finish(c);return out;}
    @Transactional public JsonNode search(long source,String query){var c=access.actor(source,false,false,null);if(query==null)query="";if(query.length()>80)throw reject(400,"查询不能超过80字");String like="%"+query.trim().replace("\\","\\\\").replace("%","\\%").replace("_","\\_")+"%";var out=json.valueToTree(db.query("SELECT c.*,(SELECT count(*) FROM patient_contact p WHERE p.contact_id=c.id AND p.active) AS linked_count FROM clinic_contact c WHERE c.tenant_id=? AND c.status='ACTIVE' AND (c.name ILIKE ? OR c.phone LIKE ?) ORDER BY c.id DESC LIMIT 50",(r,n)->json.createObjectNode().put("id",r.getString("id")).put("name",r.getString("name")).put("phone",r.getString("phone")).put("version",r.getString("version")).put("linkedCount",r.getString("linked_count")),c.tenant(),like,like));access.finish(c);return out;}
    /** Called inside registration's transaction and lock prefix; no duplicate operation is created. */
    void attachForRegistration(long tenant,long patient,long actor,String role,JsonNode f){
        boolean existing=f.hasNonNull("contactId");String name=text(f,"contactName",80,false),phone=phone(f,"contactPhone");
        if(!existing&&name.isEmpty()&&phone.isEmpty())return;
        if(existing&&(!name.isEmpty()||!phone.isEmpty()))throw reject(400,"请选择已有联系人或新建联系人");
        if(!existing&&name.isEmpty())throw reject(400,"请填写联系人称呼");
        String relation=text(f,"relationship",16,false);if(relation.isEmpty())relation="SELF";
        if(!Set.of("SELF","PARENT","FAMILY","OTHER").contains(relation))throw reject(400,"请选择联系关系");
        long contact;
        if(existing){contact=id(f,"contactId");if(db.queryForObject("SELECT count(*) FROM clinic_contact WHERE tenant_id=? AND id=? AND status='ACTIVE'",Long.class,tenant,contact)!=1)throw reject(404,"未找到本诊所联系人");}
        else contact=db.queryForObject("INSERT INTO clinic_contact(tenant_id,name,phone,created_by,source) VALUES (?,?,?,?,'STAFF') RETURNING id",Long.class,tenant,name,phone,actor);
        boolean primary=flag(f,"primary",true);
        var existingLinks=db.queryForList("SELECT active FROM patient_contact WHERE patient_id=? AND contact_id=?",patient,contact);
        if(!existingLinks.isEmpty()&&Boolean.TRUE.equals(existingLinks.get(0).get("active")))throw reject(409,"该联系人关系已存在，请重新核对");
        if(primary)db.update("UPDATE patient_contact SET is_primary=false,version=version+1 WHERE patient_id=? AND active AND is_primary",patient);
        if(existingLinks.isEmpty())db.update("INSERT INTO patient_contact(tenant_id,patient_id,contact_id,relationship,is_primary,created_by) VALUES (?,?,?,?,?,?)",tenant,patient,contact,relation,primary,actor);
        else db.update("UPDATE patient_contact SET relationship=?,active=true,is_primary=?,version=version+1 WHERE tenant_id=? AND patient_id=? AND contact_id=?",relation,primary,tenant,patient,contact);
        audit(tenant,patient,actor,role,"CONTACT_LINK",f,null,rows(tenant,patient));
    }
    @Transactional public JsonNode attach(long source,long patient,JsonNode f){fields(f,Set.of("operationId","contactId","contactName","contactPhone","relationship","primary"));String operation=op(f);var c=access.actor(source,false,true,patient);var p=json.createObjectNode().put("action","CONTACT_LINK").put("patientId",Long.toString(patient));p.set("form",f);var old=replay(c,operation,p);if(old!=null)return old;attachForRegistration(c.tenant(),patient,c.identity(),c.role().name(),f);return save(c,operation,p,rows(c.tenant(),patient));}
    @Transactional public JsonNode edit(long source,long contact,JsonNode f){
        fields(f,Set.of("operationId","expectedVersion","name","phone","preference","confirmedSharedChange"));String operation=op(f);var c=access.actor(source,false,true,null);var p=json.createObjectNode().put("action","CONTACT_EDIT").put("contactId",Long.toString(contact));p.set("form",f);var old=replay(c,operation,p);if(old!=null)return old;
        var records=db.queryForList("SELECT * FROM clinic_contact WHERE tenant_id=? AND id=? AND status='ACTIVE' FOR UPDATE",c.tenant(),contact);if(records.isEmpty())throw reject(404,"未找到本诊所联系人");var before=json.valueToTree(records.get(0));if(!records.get(0).get("version").toString().equals(Long.toString(id(f,"expectedVersion"))))throw reject(409,"联系人已变化，请保留草稿并重新核对");
        var patients=db.queryForList("SELECT patient_id FROM patient_contact WHERE tenant_id=? AND contact_id=? AND active ORDER BY patient_id",Long.class,c.tenant(),contact);
        if(patients.size()>1&&!flag(f,"confirmedSharedChange",false))throw reject(409,"该联系人关联多位客户，请确认共同修改");
        String name=text(f,"name",80,true),phone=phone(f,"phone"),preference=text(f,"preference",24,true);if(!Set.of("UNSPECIFIED","ALLOWED","DO_NOT_CONTACT").contains(preference))throw reject(400,"请选择联系偏好");
        for(long patient:patients)db.queryForList("SELECT id FROM clinic_patient WHERE tenant_id=? AND id=? FOR UPDATE",c.tenant(),patient);
        db.update("UPDATE clinic_contact SET name=?,phone=?,preference=?,version=version+1,updated_at=clock_timestamp() WHERE tenant_id=? AND id=?",name,phone,preference,c.tenant(),contact);
        var out=json.createObjectNode().put("id",Long.toString(contact)).put("version",Long.toString(id(f,"expectedVersion")+1)).put("name",name).put("phone",phone).put("preference",preference);out.set("affectedPatientIds",json.valueToTree(patients.stream().map(Object::toString).toList()));
        for(long patient:patients)audit(c.tenant(),patient,c.identity(),c.role().name(),"CONTACT_EDIT",f,before,out);
        return save(c,operation,p,out);
    }
    @Transactional public JsonNode unlink(long source,long patient,long contact,JsonNode f){fields(f,Set.of("operationId","expectedVersion"));String operation=op(f);var c=access.actor(source,false,true,patient);var p=json.createObjectNode().put("action","CONTACT_UNLINK").put("patientId",Long.toString(patient)).put("contactId",Long.toString(contact));p.set("form",f);var old=replay(c,operation,p);if(old!=null)return old;var before=rows(c.tenant(),patient);int changed=db.update("UPDATE patient_contact SET active=false,is_primary=false,version=version+1 WHERE tenant_id=? AND patient_id=? AND contact_id=? AND active AND version=?",c.tenant(),patient,contact,id(f,"expectedVersion"));if(changed!=1)throw reject(409,"联系人关系已变化，请重新核对");var out=rows(c.tenant(),patient);audit(c.tenant(),patient,c.identity(),c.role().name(),"CONTACT_UNLINK",f,before,out);return save(c,operation,p,out);}
}
