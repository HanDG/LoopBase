package com.loopbase.channel.clinic;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.memory.*;
import com.loopbase.kernel.ledger.PointService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class ClinicFollowupDraftController {
    private final FollowupDraftService drafts;
    public ClinicFollowupDraftController(FollowupDraftService drafts){this.drafts=drafts;}
    private long source(HttpServletRequest r){return (Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);}
    @GetMapping("/api/clinic/patients/{patient}/followup-drafts/context") public JsonNode context(HttpServletRequest r,@PathVariable String patient){return drafts.context(source(r),patient);}
    @PostMapping("/api/clinic/patients/{patient}/followup-drafts") public JsonNode generate(HttpServletRequest r,@PathVariable String patient,@RequestBody JsonNode f){return drafts.generate(source(r),patient,f);}
    @GetMapping("/api/clinic/followup-drafts/{id}") public JsonNode get(HttpServletRequest r,@PathVariable String id){return drafts.get(source(r),id);}
    @PostMapping("/api/clinic/followup-drafts/{id}/confirm") public JsonNode confirm(HttpServletRequest r,@PathVariable String id,@RequestBody JsonNode f){return drafts.confirm(source(r),id,f);}
    @ExceptionHandler(PatientException.class) public ResponseEntity<?> rejected(PatientException e){return ResponseEntity.status(e.status()).body(Map.of("error","draft_rejected","message",e.getMessage()));}
    @ExceptionHandler(PointService.Rejected.class) public ResponseEntity<?> rejected(PointService.Rejected e){return ResponseEntity.status(e.status()).body(Map.of("error","draft_rejected","message",e.getMessage()));}
}
