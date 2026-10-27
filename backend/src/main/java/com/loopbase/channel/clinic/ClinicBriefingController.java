package com.loopbase.channel.clinic;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.memory.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/clinic")
public class ClinicBriefingController {
    private final BriefingService service;
    public ClinicBriefingController(BriefingService service){this.service=service;}
    private long source(HttpServletRequest r,Set<String> query){for(var e:r.getParameterMap().entrySet())if(!query.contains(e.getKey())||e.getValue().length!=1)throw new BriefingException(400,"请核对查询条件");return (Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);}
    private int page(String raw){if(raw==null)return 0;if(!raw.matches("0|[1-9][0-9]{0,5}"))throw new BriefingException(400,"页码无效");return Integer.parseInt(raw);}
    @GetMapping("/briefing-context") public JsonNode context(HttpServletRequest r){return service.context(source(r,Set.of()));}
    @GetMapping("/briefing") public JsonNode briefing(HttpServletRequest r,@RequestParam(required=false) String section,@RequestParam(required=false) String page){return service.briefing(source(r,Set.of("section","page")),section,page(page));}
    @GetMapping("/referral-statistics") public JsonNode statistics(HttpServletRequest r,@RequestParam(required=false) String start,@RequestParam(required=false) String end,@RequestParam(defaultValue="direct") String level,@RequestParam(required=false) String cursor){return service.statistics(source(r,Set.of("start","end","level","cursor")),start,end,level,cursor,null);}
    @GetMapping("/referral-statistics/{id}/sources") public JsonNode sources(HttpServletRequest r,@PathVariable String id,@RequestParam(required=false) String start,@RequestParam(required=false) String end,@RequestParam(defaultValue="direct") String level,@RequestParam(required=false) String cursor){long source=source(r,Set.of("start","end","level","cursor"));if(!id.matches("[1-9][0-9]{0,18}"))throw new BriefingException(400,"客户编号无效");long target;try{target=Long.parseLong(id);}catch(NumberFormatException e){throw new BriefingException(400,"客户编号无效");}return service.statistics(source,start,end,level,cursor,target);}
    @GetMapping("/briefing-settings") public JsonNode settings(HttpServletRequest r){return service.settings(source(r,Set.of()));}
    @PutMapping("/briefing-settings") public JsonNode setting(HttpServletRequest r,@RequestBody JsonNode f){return service.changeSetting(source(r,Set.of()),f);}
    @GetMapping("/briefing-settings/history") public JsonNode history(HttpServletRequest r,@RequestParam(required=false) String page){return service.settingHistory(source(r,Set.of("page")),page(page));}
    @ExceptionHandler(BriefingException.class) public ResponseEntity<?> rejected(BriefingException e){return ResponseEntity.status(e.status()).body(Map.of("error","briefing_rejected","message",e.getMessage()));}
}
