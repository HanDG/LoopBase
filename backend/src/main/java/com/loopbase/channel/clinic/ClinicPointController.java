package com.loopbase.channel.clinic;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.ledger.PointService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/clinic")
public class ClinicPointController {
    private final PointService points;
    public ClinicPointController(PointService points){this.points=points;}
    private PointService.Context context(HttpServletRequest r) {
        if(!"TENANT".equals(r.getAttribute(AuthTokenFilter.ATTR_KIND)))throw new PointService.Rejected(403,"point_forbidden","请从诊所工作台进入");
        return new PointService.Context((Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID),
                (Long)r.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID),(Long)r.getAttribute(AuthTokenFilter.ATTR_TENANT_ID));
    }
    @GetMapping("/patients/{id}/reward-context")
    public JsonNode source(HttpServletRequest r,@PathVariable long id){return points.rewardContext(context(r),id);}
    @PostMapping("/rewards")
    public JsonNode reward(HttpServletRequest r,@RequestBody JsonNode f){return points.reward(context(r),f);}
    @GetMapping("/patients/{id}/point")
    public JsonNode summary(HttpServletRequest r,@PathVariable long id){return points.summary(context(r),id);}
    @GetMapping("/patients/{id}/rewards")
    public JsonNode rewards(HttpServletRequest r,@PathVariable long id,@RequestParam(required=false) Long beforeId){return points.rewards(context(r),id,beforeId);}
    @GetMapping("/rewards/{id}")
    public JsonNode detail(HttpServletRequest r,@PathVariable long id){return points.rewardDetail(context(r),id);}
    @PostMapping("/patients/{id}/point-adjustments")
    public JsonNode adjust(HttpServletRequest r,@PathVariable long id,@RequestBody JsonNode f){return points.adjust(context(r),id,f);}
    @GetMapping("/patients/{id}/point-entries")
    public JsonNode entries(HttpServletRequest r,@PathVariable long id,@RequestParam(required=false) Long beforeId,@RequestParam(required=false) String kind){return points.entries(context(r),id,beforeId,kind);}
    @GetMapping("/point-entries/{id}")
    public JsonNode entry(HttpServletRequest r,@PathVariable long id){return points.entryDetail(context(r),id);}
    @GetMapping("/point-settings")
    public JsonNode settings(HttpServletRequest r,@RequestParam(defaultValue="false") boolean includeHistory,@RequestParam(required=false) Long beforeId){return points.settings(context(r),includeHistory,beforeId);}
    @PutMapping("/point-settings")
    public JsonNode setting(HttpServletRequest r,@RequestBody JsonNode f){return points.changeSetting(context(r),f);}
    @ExceptionHandler(PointService.Rejected.class)
    public ResponseEntity<?> rejected(PointService.Rejected e){return ResponseEntity.status(e.status()).body(Map.of("error",e.code(),"message",e.getMessage()));}
}
