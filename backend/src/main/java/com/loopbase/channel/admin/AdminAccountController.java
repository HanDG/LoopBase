package com.loopbase.channel.admin;

import com.loopbase.channel.shared.*;
import com.loopbase.kernel.identity.service.AdminAccountService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class AdminAccountController {
    record ChangePassword(String currentPassword,String newPassword) { }
    private final AdminAccountService accounts;
    public AdminAccountController(AdminAccountService accounts) { this.accounts=accounts; }
    private long identity(HttpServletRequest http) { return (Long)http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID); }
    private long session(HttpServletRequest http) { return (Long)http.getAttribute(AuthTokenFilter.ATTR_SESSION_ID); }

    @GetMapping("/api/admin/account")
    public ResponseEntity<?> info(HttpServletRequest http) {
        var info=accounts.info(identity(http),session(http));
        return info==null?response(401):ResponseEntity.ok().header("Cache-Control","no-store").body(info);
    }
    @PostMapping("/api/admin/account/password")
    public ResponseEntity<?> change(@RequestBody ChangePassword body,HttpServletRequest http) {
        return response(accounts.change(identity(http),session(http),body.currentPassword(),body.newPassword()));
    }
    @PostMapping("/api/admin/account/end-other-sessions")
    public ResponseEntity<?> endOthers(HttpServletRequest http) {
        return response(accounts.endOthers(identity(http),session(http)));
    }
    private ResponseEntity<?> response(int status) {
        Object body=status==200?Map.of("ok",true):new ApiError("account_rejected",switch(status) {
            case 400 -> "当前密码不正确，或新密码不符合要求（12–128 个字符，且须与当前密码不同）";
            case 429 -> "尝试过于频繁，请 15 分钟后再试";
            default -> "当前网页登录已失效，请重新登录";
        });
        return ResponseEntity.status(status).header("Cache-Control","no-store").body(body);
    }
}
