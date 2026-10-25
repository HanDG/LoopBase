package com.loopbase.channel.member;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.ledger.PointService;
import com.loopbase.kernel.notification.NoticeService;
import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class NoticeController {
    private final NoticeService notices;
    public NoticeController(NoticeService notices){this.notices=notices;}
    private boolean member(HttpServletRequest r){return r.getRequestURI().startsWith("/api/member/");}
    private long source(HttpServletRequest r,HttpServletResponse response,Set<String> keys){
        response.setHeader("Cache-Control","private, no-store");
        if(!keys.containsAll(r.getParameterMap().keySet()) || r.getParameterMap().values().stream().anyMatch(x->x.length!=1))throw new PointService.Rejected(400,"notice_rejected","包含不支持的查询条件");
        return (Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);
    }
    @GetMapping("/api/clinic/notice-context") public Object context(HttpServletRequest r,HttpServletResponse response){return notices.context(source(r,response,Set.of()));}
    @GetMapping({"/api/member/notices","/api/clinic/notices"}) public Object list(HttpServletRequest r,HttpServletResponse response,@RequestParam(required=false) String filter,@RequestParam(required=false) String cursor){return notices.list(source(r,response,Set.of("filter","cursor")),member(r),filter,cursor);}
    @GetMapping({"/api/member/notices/{id}","/api/clinic/notices/{id}"}) public Object detail(HttpServletRequest r,HttpServletResponse response,@PathVariable String id){return notices.detail(source(r,response,Set.of()),member(r),id);}
    @PostMapping("/api/clinic/notices/{id}/contact") public Object contact(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestBody JsonNode form){return notices.action(source(r,response,Set.of()),id,"CONTACT",form);}
    @PostMapping("/api/clinic/notices/{id}/retry") public Object retry(HttpServletRequest r,HttpServletResponse response,@PathVariable String id,@RequestBody JsonNode form){return notices.action(source(r,response,Set.of()),id,"RETRY",form);}
    @ExceptionHandler(PointService.Rejected.class) public ResponseEntity<?> rejected(PointService.Rejected e){return ResponseEntity.status(e.status()).header("Cache-Control","private, no-store").body(Map.of("error",e.code(),"message",e.getMessage()));}
    @ExceptionHandler(DataIntegrityViolationException.class) public ResponseEntity<?> conflict(DataIntegrityViolationException e){return ResponseEntity.status(409).header("Cache-Control","private, no-store").body(Map.of("error","notice_conflict","message","记录已变化，请重新核对"));}
}
