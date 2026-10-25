package com.loopbase.channel.member;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.loopbase.kernel.identity.service.RoleService;
import com.loopbase.kernel.ledger.PointService;
import com.loopbase.kernel.notification.OutboundSender;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.http.HttpMethod;

class IndependentAppointmentIT extends AppointmentIT {
 @Autowired RoleService roles;
 @Autowired PointService ledger;
 void blocked(int pid) { try { waitForBlock(pid); } catch(Exception e) { throw new RuntimeException(e); } }
 void rejected(Future<?> task) throws Exception { try { task.get(15,TimeUnit.SECONDS);fail("write should reject"); } catch(ExecutionException e) { assertInstanceOf(PointService.Rejected.class,e.getCause());assertEquals(401,((PointService.Rejected)e.getCause()).status()); } }
 @Test void independentSameOperationConcurrentAndDistinctOperations() throws Exception {
  var a=customer();opening();var f=booking(day(),"10:00");var pool=Executors.newFixedThreadPool(2);var go=new CountDownLatch(1);
  try {var x=pool.submit(()->{go.await();return visits.book(a.source(),true,null,f);});var y=pool.submit(()->{go.await();return visits.book(a.source(),true,null,f);});go.countDown();assertEquals(x.get(15,TimeUnit.SECONDS),y.get(15,TimeUnit.SECONDS));assertEquals(1,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));
   var g=f.deepCopy().put("operationId",op());var h=f.deepCopy().put("operationId",op());x=pool.submit(()->visits.book(a.source(),true,null,g));y=pool.submit(()->visits.book(a.source(),true,null,h));assertNotEquals(x.get(15,TimeUnit.SECONDS).path("id"),y.get(15,TimeUnit.SECONDS).path("id"));assertEquals(3,db.queryForObject("SELECT count(*) FROM clinic_appointment",Integer.class));assertEquals(3,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));
  } finally {pool.shutdownNow();}
 }
 @ParameterizedTest @CsvSource({"RESCHEDULE,CANCEL","RESCHEDULE,ARRIVE","RESCHEDULE,NO_SHOW","CANCEL,ARRIVE","CANCEL,NO_SHOW","ARRIVE,NO_SHOW"})
 void independentDifferentActionsRace(String left,String right) throws Exception {
  var a=customer();opening();String id=book(a).path("id").asText();db.update("UPDATE clinic_appointment SET starts_at=clock_timestamp()-interval '1 hour' WHERE id=?",Long.parseLong(id));long source=sessions.validate(dentist).orElseThrow().sessionId();String future=day();String today=get("/api/clinic/appointment-context",owner).path("today").asText();
  var pool=Executors.newFixedThreadPool(2);var go=new CountDownLatch(1);try {var tasks=new ArrayList<Future<String>>();for(String action:List.of(left,right)){ObjectNode f= action.equals("RESCHEDULE")?booking(future,"11:00").put("expectedVersion","1").put("confirmedConsent",true):form("operationId",op(),"expectedVersion","1","confirmed",true);if(action.equals("ARRIVE"))f.put("actualDate",today);tasks.add(pool.submit(()->{go.await();try{visits.change(source,false,id,action,f);return action;}catch(PointService.Rejected e){assertEquals(409,e.status());return "REJECTED";}}));}go.countDown();var outcomes=List.of(tasks.get(0).get(15,TimeUnit.SECONDS),tasks.get(1).get(15,TimeUnit.SECONDS));assertEquals(1,outcomes.stream().filter("REJECTED"::equals).count());String winner=outcomes.stream().filter(s->!s.equals("REJECTED")).findFirst().orElseThrow();assertEquals(2,db.queryForObject("SELECT count(*) FROM appointment_operation WHERE appointment_id=?",Integer.class,Long.parseLong(id)));assertEquals(2L,db.queryForObject("SELECT version FROM clinic_appointment WHERE id=?",Long.class,Long.parseLong(id)));assertEquals(Set.of("RESCHEDULE","CANCEL").contains(winner)?2:1,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));}finally{pool.shutdownNow();}
 }
 @ParameterizedTest @CsvSource({"REVOKE,true,false","REVOKE,false,false","REVOKE,true,true","REVOKE,false,true","TRANSFER,true,false","TRANSFER,false,false","TRANSFER,true,true","TRANSFER,false,true"})
 void independentRoleChangeVersusAppointmentAndOpening(String mutation,boolean roleFirst,boolean openingWrite) throws Exception {
  var a=customer();opening();boolean transfer=mutation.equals("TRANSFER");long source=sessions.validate(transfer?owner:dentist).orElseThrow().sessionId();long role=db.queryForObject("SELECT id FROM role WHERE identity_id=2 AND role_type='FRONTDESK'",Long.class);
  if(transfer){exec("INSERT INTO platform_admin_grant(grantee_identity_id,grantor_kind,status) VALUES (1,'SYSTEM_BOOTSTRAP','ACTIVE')");exec("INSERT INTO wechat_credential(identity_id,application,openid,status) VALUES (2,'MINIAPP','independent-next-owner','ACTIVE')");}
  ObjectNode f=openingWrite?range(get("/api/clinic/opening",owner).path("version")):booking(day(),"10:00");Runnable write=()->{if(openingWrite)visits.saveOpening(source,f);else visits.book(source,false,a.patient(),f);};Runnable mutate=()->{if(transfer)roles.transferOwner(1L,"13800006109",1L);else roles.revokeFrontdeskByOwner(1L,role,1L);};var pool=Executors.newSingleThreadExecutor();var pending=new AtomicReference<Future<?>>();
  try {new TransactionTemplate(manager).executeWithoutResult(s->{if(roleFirst)mutate.run();else write.run();int pid=db.queryForObject("SELECT pg_backend_pid()",Integer.class);pending.set(pool.submit(roleFirst?write:mutate));blocked(pid);});if(roleFirst)rejected(pending.get());else pending.get().get(15,TimeUnit.SECONDS);assertEquals(roleFirst?1L:openingWrite?2L:1L,db.queryForObject("SELECT version FROM clinic_opening",Long.class));assertEquals(!roleFirst&&!openingWrite?1:0,db.queryForObject("SELECT count(*) FROM clinic_appointment",Integer.class));assertTrue(sessions.validateById(source).isEmpty());}finally{pool.shutdownNow();}
 }
 @ParameterizedTest @CsvSource({"EXPIRE","LOGOUT"})
 void independentFinalSourceWaitRollsBack(String mutation) throws Exception {
  var a=customer();opening();long source=sessions.validate(dentist).orElseThrow().sessionId();var f=booking(day(),"10:00");var pool=Executors.newSingleThreadExecutor();var pending=new AtomicReference<Future<?>>();
  try {new TransactionTemplate(manager).executeWithoutResult(s->{db.queryForList("SELECT id FROM session WHERE id=? FOR UPDATE",source);int pid=db.queryForObject("SELECT pg_backend_pid()",Integer.class);pending.set(pool.submit(()->visits.book(source,false,a.patient(),f)));blocked(pid);if(mutation.equals("EXPIRE"))db.update("UPDATE session SET expires_at=clock_timestamp()-interval '1 second' WHERE id=?",source);else sessions.revoke(source);});rejected(pending.get());assertEquals(0,db.queryForObject("SELECT count(*) FROM clinic_appointment",Integer.class));assertEquals(0,db.queryForObject("SELECT count(*) FROM appointment_operation WHERE action='BOOK'",Integer.class));assertEquals(0,db.queryForObject("SELECT count(*) FROM business_notice",Integer.class));verify(sender,never()).send(any());}finally{pool.shutdownNow();}
 }
 @Test void independentHistoryAndAffectedPagination() {
  var a=customer();opening();var staff=sessions.validate(owner).orElseThrow();String id=book(a).path("id").asText();String date=day();for(int i=0;i<53;i++)visits.change(staff.sessionId(),false,id,"RESCHEDULE",booking(date,i%2==0?"11:00":"10:00").put("expectedVersion",Integer.toString(i+1)).put("confirmedConsent",true));
  var p=detail(a,id);assertEquals(50,p.path("history").size());var q=get("/api/member/appointments/"+id+"?beforeId="+p.path("nextHistoryId").asText(),a.token());assertEquals(4,q.path("history").size());var ids=new HashSet<String>();p.path("history").forEach(h->assertTrue(ids.add(h.path("id").asText())));q.path("history").forEach(h->assertTrue(ids.add(h.path("id").asText())));assertEquals(54,ids.size());assertFalse(p.toString().contains("actorId"));
  var f=booking(date,"10:00");for(int i=0;i<53;i++)visits.book(a.source(),true,null,f.deepCopy().put("operationId",op()));var closed=range(get("/api/clinic/opening",owner).path("version"));closed.withArray("closedDates").add(date);visits.saveOpening(staff.sessionId(),closed);var affected=get("/api/clinic/appointments?affected=1",owner);assertEquals(50,affected.path("items").size());var more=get("/api/clinic/appointments?affected=1&cursor="+affected.path("nextCursor").asText(),owner);assertEquals(4,more.path("items").size());assertEquals(400,call(HttpMethod.GET,"/api/clinic/appointments?cursor="+affected.path("nextCursor").asText(),owner,null).getStatusCode().value());
 }
 @Test void independentMixedLockPressureCompletes() throws Exception {
  var a=customer();var b=customer("13800006102","clinic-a");opening();var actor=sessions.validate(owner).orElseThrow();String date=day();var go=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(4);var tasks=new ArrayList<Future<?>>();
  try {for(var c:List.of(a,b))tasks.add(pool.submit(()->{go.await();int saved=0;while(saved<4){var f=form("operationId",op(),"date",date,"time","10:00","expectedOpeningVersion",db.queryForObject("SELECT version::text FROM clinic_opening",String.class));try{visits.book(c.source(),true,null,f);saved++;}catch(PointService.Rejected e){assertEquals(409,e.status());}}return null;}));
   tasks.add(pool.submit(()->{go.await();for(int i=0;i<4;i++){visits.saveOpening(actor.sessionId(),range(json.getNodeFactory().textNode(db.queryForObject("SELECT version::text FROM clinic_opening",String.class))));ledger.adjust(new PointService.Context(actor.sessionId(),actor.identityId(),actor.tenantId()),Long.parseLong(a.patient()),form("operationId",op(),"direction","ADD","points","1","reason","independent mixed pressure"));}return null;}));
   tasks.add(pool.submit(()->{go.await();for(int i=0;i<15;i++){notices.tick();Thread.sleep(10);}return null;}));go.countDown();for(var task:tasks)task.get(25,TimeUnit.SECONDS);notices.tick();assertEquals(8,db.queryForObject("SELECT count(*) FROM clinic_appointment",Integer.class));assertEquals(12,db.queryForObject("SELECT count(*) FROM business_notice WHERE state='ACCEPTED'",Integer.class));assertEquals(12,db.queryForObject("SELECT count(*) FROM notice_attempt",Integer.class));assertEquals("4",db.queryForObject("SELECT balance::text FROM point_account WHERE patient_id=?",String.class,Long.parseLong(a.patient())));}finally{pool.shutdownNow();}
 }

 @Test void independentUnsafeVersionsRoundTripHttp() throws Exception {
  var a=customer();opening();String id=book(a).path("id").asText();db.update("UPDATE clinic_opening SET version=9007199254740993");db.update("UPDATE clinic_appointment SET version=9007199254740993 WHERE id=?",Long.parseLong(id));
  var o=get("/api/member/opening",a.token());var d=detail(a,id);assertTrue(o.path("version").isTextual());assertTrue(d.path("version").isTextual());assertEquals("9007199254740993",o.path("version").asText());assertEquals("9007199254740993",d.path("version").asText());
  var f=booking(day(),"11:00").put("expectedVersion",d.path("version").asText()).put("confirmedConsent",true);var changed=post("/api/clinic/appointments/"+id+"/reschedule",dentist,f);assertEquals("9007199254740994",changed.path("version").asText());assertEquals(409,call(HttpMethod.POST,"/api/clinic/appointments/"+id+"/reschedule",dentist,f.deepCopy().put("operationId",op())).getStatusCode().value());
  var newOpening=post("/api/clinic/opening",owner,range(o.path("version")));assertEquals("9007199254740994",newOpening.path("version").asText());java.nio.file.Files.writeString(java.nio.file.Path.of("/tmp/wp61-independent-20261025/unsafe-version-http.json"),form("opening",o,"detail",d,"changed",changed,"newOpening",newOpening).toPrettyString());
 }
}
