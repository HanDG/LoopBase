package com.loopbase.channel.clinic;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.kernel.briefing.AiSummaryService;
import com.loopbase.kernel.memory.BriefingException;
import com.loopbase.channel.shared.AuthTokenFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/clinic")
public class ClinicAiSummaryController {
    private final AiSummaryService service;
    public ClinicAiSummaryController(AiSummaryService service){this.service=service;}
    private long source(HttpServletRequest request){if(!request.getParameterMap().isEmpty())throw new BriefingException(400,"不支持的整理查询条件");return (Long)request.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);}
    private Long id(String raw){if(!raw.matches("[1-9][0-9]{0,18}"))throw new BriefingException(400,"客户编号无效");try{return Long.parseLong(raw);}catch(Exception e){throw new BriefingException(400,"客户编号无效");}}
    @GetMapping("/briefing/interpretation") public JsonNode briefing(HttpServletRequest r){return service.status(source(r),"BRIEFING",null);}
    @PostMapping("/briefing/interpretation") public JsonNode briefing(HttpServletRequest r,@RequestBody JsonNode f){return service.generate(source(r),"BRIEFING",null,f);}
    @GetMapping("/patients/{id}/summary") public JsonNode note(HttpServletRequest r,@PathVariable String id){return service.status(source(r),"PATIENT_NOTE",id(id));}
    @PostMapping("/patients/{id}/summary") public JsonNode note(HttpServletRequest r,@PathVariable String id,@RequestBody JsonNode f){return service.generate(source(r),"PATIENT_NOTE",id(id),f);}
    @GetMapping("/briefing/interpretation-operations/{operation}") public JsonNode operation(HttpServletRequest r,@PathVariable String operation){return service.operation(source(r),operation);}
    @ExceptionHandler(BriefingException.class) public ResponseEntity<?> rejected(BriefingException e){return ResponseEntity.status(e.status()).body(Map.of("error","summary_rejected","message",e.getMessage()));}
}
