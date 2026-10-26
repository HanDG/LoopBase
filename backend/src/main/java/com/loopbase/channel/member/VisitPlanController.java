package com.loopbase.channel.member;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.ledger.PointService;
import com.loopbase.kernel.memory.VisitPlanService;
import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class VisitPlanController {
    private final VisitPlanService plans;
    public VisitPlanController(VisitPlanService plans){this.plans=plans;}
    private boolean member(HttpServletRequest r){return r.getRequestURI().startsWith("/api/member/");}
    private long source(HttpServletRequest r,HttpServletResponse response,Set<String> allowed){response.setHeader("Cache-Control","private, no-store");if(!allowed.containsAll(r.getParameterMap().keySet()) || r.getParameterMap().values().stream().anyMatch(v->v.length!=1))throw new PointService.Rejected(400,"plan_rejected","包含不支持的查询条件");return (Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);}
    @GetMapping("/api/clinic/visit-templates") public Object templates(HttpServletRequest r,HttpServletResponse response,@RequestParam(required=false) String cursor){return plans.list(source(r,response,Set.of("cursor")),false,true,null,null,cursor);}
    @GetMapping("/api/clinic/visit-templates/{id}") public Object template(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestParam(required=false) String beforeId){return plans.templateDetail(source(r,response,Set.of("beforeId")),id,beforeId);}
    @PostMapping("/api/clinic/visit-templates") public Object createTemplate(HttpServletRequest r,HttpServletResponse response,@RequestBody JsonNode form){return plans.saveTemplate(source(r,response,Set.of()),null,form);}
    @PostMapping("/api/clinic/visit-templates/{id}") public Object updateTemplate(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestBody JsonNode form){return plans.saveTemplate(source(r,response,Set.of()),id,form);}
    @GetMapping({"/api/member/plans","/api/clinic/plans"}) public Object list(HttpServletRequest r,HttpServletResponse response,@RequestParam(required=false) String patientId,@RequestParam(required=false) String filter,@RequestParam(required=false) String cursor){return plans.list(source(r,response,member(r)?Set.of("filter","cursor"):Set.of("patientId","filter","cursor")),member(r),false,patientId,filter,cursor);}
    @GetMapping({"/api/member/plans/{id}","/api/clinic/plans/{id}"}) public Object detail(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestParam(required=false) String beforeId){return plans.detail(source(r,response,Set.of("beforeId")),member(r),id,beforeId);}
    @PostMapping("/api/clinic/patients/{patient}/plans") public Object create(HttpServletRequest r,HttpServletResponse response,@PathVariable String patient,@RequestBody JsonNode form){return plans.create(source(r,response,Set.of()),patient,form);}
    @PostMapping("/api/clinic/plans/{id}") public Object update(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestBody JsonNode form){return plans.update(source(r,response,Set.of()),id,form);}
    @PostMapping("/api/clinic/plans/{id}/complete-current") public Object complete(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestBody JsonNode form){return plans.complete(source(r,response,Set.of()),id,form);}
    @ExceptionHandler(PointService.Rejected.class) public ResponseEntity<?> rejected(PointService.Rejected e){return ResponseEntity.status(e.status()).header("Cache-Control","private, no-store").body(Map.of("error",e.code(),"message",e.getMessage()));}
    @ExceptionHandler(DataIntegrityViolationException.class) public ResponseEntity<?> conflict(DataIntegrityViolationException e){return ResponseEntity.status(409).header("Cache-Control","private, no-store").body(Map.of("error","plan_conflict","message","计划已变化，本次未保存，请重新核对"));}
}
