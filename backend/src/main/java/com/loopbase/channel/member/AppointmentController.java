package com.loopbase.channel.member;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.ledger.PointService;
import com.loopbase.kernel.memory.AppointmentService;
import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class AppointmentController {
    private final AppointmentService visits;
    public AppointmentController(AppointmentService visits){this.visits=visits;}
    private boolean member(HttpServletRequest r){return r.getRequestURI().startsWith("/api/member/");}
    private long source(HttpServletRequest r,HttpServletResponse response,Set<String> allowed){response.setHeader("Cache-Control","private, no-store");if(!allowed.containsAll(r.getParameterMap().keySet()) || r.getParameterMap().values().stream().anyMatch(v->v.length!=1))throw new PointService.Rejected(400,"appointment_rejected","包含不支持的查询条件");return (Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);}
    @GetMapping({"/api/member/appointment-context","/api/clinic/appointment-context"}) public Object context(HttpServletRequest r,HttpServletResponse response){return visits.context(source(r,response,Set.of()),member(r));}
    @GetMapping({"/api/member/appointment-summary","/api/clinic/appointment-summary"}) public Object summary(HttpServletRequest r,HttpServletResponse response){return visits.summary(source(r,response,Set.of()),member(r));}
    @GetMapping({"/api/member/opening","/api/clinic/opening"}) public Object opening(HttpServletRequest r,HttpServletResponse response){return visits.opening(source(r,response,Set.of()),member(r));}
    @PostMapping("/api/clinic/opening") public Object saveOpening(HttpServletRequest r,HttpServletResponse response,@RequestBody JsonNode form){return visits.saveOpening(source(r,response,Set.of()),form);}
    @GetMapping({"/api/member/appointments","/api/clinic/appointments"}) public Object list(HttpServletRequest r,HttpServletResponse response,@RequestParam(required=false) String date,@RequestParam(required=false) String filter,@RequestParam(required=false) String patientId,@RequestParam(required=false) String cursor,@RequestParam(required=false) String affected){if(affected!=null && !affected.equals("1"))throw new PointService.Rejected(400,"appointment_rejected","请核对影响列表条件");return visits.list(source(r,response,Set.of("date","filter","patientId","cursor","affected")),member(r),date,filter,patientId,cursor,affected!=null);}
    @GetMapping({"/api/member/appointments/{id}","/api/clinic/appointments/{id}"}) public Object detail(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestParam(required=false) String beforeId){return visits.detail(source(r,response,Set.of("beforeId")),member(r),id,beforeId);}
    @PostMapping("/api/member/appointments") public Object book(HttpServletRequest r,HttpServletResponse response,@RequestBody JsonNode form){return visits.book(source(r,response,Set.of()),true,null,form);}
    @PostMapping("/api/clinic/patients/{patient}/appointments") public Object bookForPatient(HttpServletRequest r,HttpServletResponse response,@PathVariable String patient,@RequestBody JsonNode form){return visits.book(source(r,response,Set.of()),false,patient,form);}
    @PostMapping({"/api/member/appointments/{id}/cancel","/api/clinic/appointments/{id}/cancel","/api/clinic/appointments/{id}/reschedule","/api/clinic/appointments/{id}/arrive","/api/clinic/appointments/{id}/no-show"})
    public Object change(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestBody JsonNode form){String suffix=r.getRequestURI().substring(r.getRequestURI().lastIndexOf('/')+1);return visits.change(source(r,response,Set.of()),member(r),id,switch(suffix){case "reschedule"->"RESCHEDULE";case "arrive"->"ARRIVE";case "no-show"->"NO_SHOW";default->"CANCEL";},form);}
    @ExceptionHandler(PointService.Rejected.class) public ResponseEntity<?> rejected(PointService.Rejected e){return ResponseEntity.status(e.status()).header("Cache-Control","private, no-store").body(Map.of("error",e.code(),"message",e.getMessage()));}
    @ExceptionHandler(DataIntegrityViolationException.class) public ResponseEntity<?> conflict(DataIntegrityViolationException e){return ResponseEntity.status(409).header("Cache-Control","private, no-store").body(Map.of("error","appointment_conflict","message","记录已变化，本次未保存，请重新核对"));}
}
