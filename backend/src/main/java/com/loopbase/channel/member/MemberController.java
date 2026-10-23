package com.loopbase.channel.member;

import com.fasterxml.jackson.databind.JsonNode;
import com.loopbase.kernel.identity.service.MemberAccessException;
import com.loopbase.kernel.identity.service.MemberAuthorizationService;
import com.loopbase.kernel.memory.MemberEntryService;
import com.loopbase.channel.shared.AuthTokenFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class MemberController {
    private final MemberAuthorizationService authorizations;
    private final MemberEntryService members;
    public MemberController(MemberAuthorizationService authorizations,MemberEntryService members) { this.authorizations=authorizations;this.members=members; }
    private long source(HttpServletRequest r) { return (Long)r.getAttribute(AuthTokenFilter.ATTR_SESSION_ID); }
    @PostMapping("/api/member/authorize")
    public Object authorize(@RequestBody JsonNode form) {
        return authorizations.authorize(form);
    }
    @PostMapping("/api/member/enter-clinic") public Object enter(HttpServletRequest r,@RequestBody JsonNode form) { return members.enter(source(r),form); }
    @GetMapping("/api/member/clinics") public Object clinics(HttpServletRequest r) { return authorizations.clinics(source(r)); }
    @GetMapping("/api/member/me") public Object me(HttpServletRequest r) { return members.me(source(r)); }
    @GetMapping("/api/clinic/patients/{id}/member-access") public Object access(HttpServletRequest r,@PathVariable long id) { return members.access(source(r),id); }
    @PostMapping("/api/clinic/patients/{id}/member-access") public Object manage(HttpServletRequest r,@PathVariable long id,@RequestBody JsonNode form) { return members.manage(source(r),id,form); }
    @ExceptionHandler(MemberAccessException.class)
    public ResponseEntity<?> rejected(MemberAccessException e) {
        return ResponseEntity.status(e.status()).body(Map.of("error",e.code(),"message",e.getMessage()));
    }
}
