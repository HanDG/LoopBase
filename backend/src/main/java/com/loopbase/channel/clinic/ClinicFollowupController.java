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
@RequestMapping("/api/clinic/followups")
public class ClinicFollowupController {
    private final FollowupService followups;
    public ClinicFollowupController(FollowupService followups){this.followups=followups;}
    private long source(HttpServletRequest r){return (Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);}
    @GetMapping public JsonNode list(HttpServletRequest r,@RequestParam(defaultValue="DUE") String filter,@RequestParam(required=false) String patientId,@RequestParam(required=false) String cursor){return followups.list(source(r),filter,patientId,cursor);}
    @GetMapping("/summary") public JsonNode summary(HttpServletRequest r){return followups.summary(source(r));}
    @GetMapping("/{id}") public JsonNode get(HttpServletRequest r,@PathVariable String id){return followups.get(source(r),id);}
    @PostMapping public JsonNode create(HttpServletRequest r,@RequestBody JsonNode f){return followups.create(source(r),f);}
    @PostMapping("/{id}/actions") public JsonNode act(HttpServletRequest r,@PathVariable String id,@RequestBody JsonNode f){return followups.act(source(r),id,f);}
    @ExceptionHandler(PatientException.class) public ResponseEntity<?> rejected(PatientException e){return ResponseEntity.status(e.status()).body(Map.of("error","followup_rejected","message",e.getMessage()));}
    @ExceptionHandler(PointService.Rejected.class) public ResponseEntity<?> rejected(PointService.Rejected e){return ResponseEntity.status(e.status()).body(Map.of("error","followup_rejected","message",e.getMessage()));}
}
