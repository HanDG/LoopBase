package com.loopbase.channel.member;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.memory.PatientAccessService;
import com.loopbase.kernel.identity.service.MemberAccessException;
import com.loopbase.kernel.ledger.PointService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class PatientSubjectController {
    private final PatientAccessService access;
    public PatientSubjectController(PatientAccessService access){this.access=access;}
    private long source(HttpServletRequest r){return (Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);}
    @GetMapping("/api/clinic/patients/{patient}/access-candidates") public JsonNode candidates(HttpServletRequest r,@PathVariable String patient,@RequestParam String contactId){return access.candidates(source(r),patient,contactId);}
    @GetMapping("/api/clinic/patients/{patient}/access-grants") public JsonNode grants(HttpServletRequest r,@PathVariable String patient){return access.list(source(r),patient);}
    @PostMapping("/api/clinic/patients/{patient}/access-grants") public JsonNode create(HttpServletRequest r,@PathVariable String patient,@RequestBody JsonNode f){return access.create(source(r),patient,f);}
    @PostMapping("/api/clinic/access-grants/{id}/revoke") public JsonNode revoke(HttpServletRequest r,@PathVariable String id,@RequestBody JsonNode f){return access.revoke(source(r),id,f);}
    @GetMapping("/api/member/subjects") public JsonNode subjects(HttpServletRequest r,@RequestParam(required=false) String scene){if(r.getParameterMap().keySet().stream().anyMatch(k->!k.equals("scene")))throw new MemberAccessException(400,"不支持的客户选择条件");return access.subjects(source(r),scene);}
    @PostMapping("/api/member/select-subject") public JsonNode select(HttpServletRequest r,@RequestBody JsonNode f){return access.select(source(r),f);}
    @ExceptionHandler(MemberAccessException.class) public ResponseEntity<?> rejected(MemberAccessException e){return ResponseEntity.status(e.status()).body(Map.of("error",e.code(),"message",e.getMessage()));}
    @ExceptionHandler(PointService.Rejected.class) public ResponseEntity<?> rejected(PointService.Rejected e){return ResponseEntity.status(e.status()).body(Map.of("error","access_rejected","message",e.getMessage()));}
}
