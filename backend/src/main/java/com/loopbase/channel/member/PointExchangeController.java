package com.loopbase.channel.member;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.ledger.PointExchangeService;
import com.loopbase.kernel.ledger.PointService;
import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class PointExchangeController {
    private final PointExchangeService exchanges;
    public PointExchangeController(PointExchangeService exchanges){this.exchanges=exchanges;}
    private boolean member(HttpServletRequest r){return r.getRequestURI().startsWith("/api/member/");}
    private long source(HttpServletRequest r,HttpServletResponse response,Set<String> keys) {
        response.setHeader("Cache-Control","private, no-store");
        if(!keys.containsAll(r.getParameterMap().keySet()) || r.getParameterMap().values().stream().anyMatch(x->x.length!=1))
            throw new PointService.Rejected(400,"exchange_rejected","包含不支持的查询条件");
        return (Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);
    }
    @GetMapping({"/api/member/exchange-summary","/api/clinic/exchange-context","/api/clinic/patients/{patient}/exchange-context"})
    public Object summary(HttpServletRequest r,HttpServletResponse response,@PathVariable(required=false) String patient){return exchanges.summary(source(r,response,Set.of()),member(r),patient);}
    @GetMapping({"/api/member/exchange-requests","/api/member/redemptions","/api/clinic/exchange-requests","/api/clinic/patients/{patient}/redemptions"})
    public Object list(HttpServletRequest r,HttpServletResponse response,@PathVariable(required=false) String patient,@RequestParam(required=false) String state,@RequestParam(required=false) String beforeId,@RequestParam(required=false) String requestId){
        return exchanges.list(source(r,response,Set.of("state","beforeId","requestId")),member(r),r.getRequestURI().contains("exchange-requests"),patient,state,beforeId,requestId);
    }
    @GetMapping({"/api/member/exchange-requests/{id}","/api/member/redemptions/{id}","/api/clinic/exchange-requests/{id}","/api/clinic/redemptions/{id}"})
    public Object detail(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestParam(required=false) String beforeId){
        return exchanges.detail(source(r,response,Set.of("beforeId")),member(r),r.getRequestURI().contains("exchange-requests"),id,beforeId);
    }
    @PostMapping("/api/member/exchange-requests") public Object apply(HttpServletRequest r,HttpServletResponse response,@RequestBody JsonNode form){return exchanges.apply(source(r,response,Set.of()),form);}
    @PostMapping({"/api/member/exchange-requests/{id}/cancel","/api/clinic/exchange-requests/{id}/cancel"})
    public Object cancel(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestBody JsonNode form){return exchanges.cancel(source(r,response,Set.of()),member(r),id,form);}
    @PostMapping("/api/clinic/patients/{patient}/redemptions") public Object redeem(HttpServletRequest r,HttpServletResponse response,@PathVariable String patient,@RequestBody JsonNode form){return exchanges.redeem(source(r,response,Set.of()),patient,form);}
    @PostMapping("/api/clinic/redemptions/{id}/corrections") public Object correct(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestBody JsonNode form){return exchanges.correct(source(r,response,Set.of()),id,form);}
    @ExceptionHandler(PointService.Rejected.class) public ResponseEntity<?> rejected(PointService.Rejected e){return ResponseEntity.status(e.status()).header("Cache-Control","private, no-store").body(Map.of("error",e.code(),"message",e.getMessage()));}
    @ExceptionHandler(DataIntegrityViolationException.class) public ResponseEntity<?> conflict(DataIntegrityViolationException e){return ResponseEntity.status(409).header("Cache-Control","private, no-store").body(Map.of("error","exchange_conflict","message","记录或数量已变化，本次未保存，请重新核对"));}
}
