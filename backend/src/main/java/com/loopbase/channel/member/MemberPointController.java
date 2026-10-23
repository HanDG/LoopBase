package com.loopbase.channel.member;

import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.service.MemberAccessException;
import com.loopbase.kernel.ledger.MemberPointService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.Set;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class MemberPointController {
    private final MemberPointService points;
    public MemberPointController(MemberPointService points){this.points=points;}
    private long source(HttpServletRequest r,HttpServletResponse response,Set<String> allowed) {
        response.setHeader("Cache-Control","private, no-store");
        if(!allowed.containsAll(r.getParameterMap().keySet()) || r.getParameterMap().values().stream().anyMatch(v->v.length!=1))
            throw new MemberAccessException(400,"请核对查询条件");
        return (Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID);
    }
    @GetMapping("/api/member/point") public Object summary(HttpServletRequest r,HttpServletResponse response){return points.summary(source(r,response,Set.of()));}
    @GetMapping("/api/member/point-entries") public Object entries(HttpServletRequest r,HttpServletResponse response,@RequestParam(required=false) String beforeId,@RequestParam(required=false) String kind){
        return points.entries(source(r,response,Set.of("beforeId","kind")),beforeId,kind);
    }
    @GetMapping("/api/member/point-entries/{id}") public Object detail(HttpServletRequest r,HttpServletResponse response,@PathVariable String id){return points.detail(source(r,response,Set.of()),id);}
    @ExceptionHandler(MemberAccessException.class) public ResponseEntity<?> rejected(MemberAccessException e){
        return ResponseEntity.status(e.status()).header("Cache-Control","private, no-store").body(Map.of("error",e.code(),"message",e.getMessage()));
    }
}
