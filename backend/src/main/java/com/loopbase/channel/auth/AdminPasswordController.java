package com.loopbase.channel.auth;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.kernel.identity.service.AdminPasswordService;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class AdminPasswordController {
    record Login(String username, String password) { }
    record InitialPassword(String username, String currentPassword, String newPassword) { }
    private final AdminPasswordService passwords;

    public AdminPasswordController(AdminPasswordService passwords) { this.passwords=passwords; }

    @PostMapping("/api/auth/admin/login")
    public ResponseEntity<?> login(@RequestBody Login request) {
        return response(passwords.authenticate(request.username(),request.password(),null,false));
    }

    @PostMapping("/api/auth/admin/initial-password")
    public ResponseEntity<?> initial(@RequestBody InitialPassword request) {
        return response(passwords.authenticate(request.username(),request.currentPassword(),request.newPassword(),true));
    }

    private ResponseEntity<?> response(AdminPasswordService.Result result) {
        Object body;
        if (result.status()==200) {
            body=result.requiresPasswordChange() ? Map.of("requiresPasswordChange",true)
                    : Map.of("requiresPasswordChange",false,"token",result.session().token(),"expiresAt",result.session().expiresAt());
        } else {
            body=switch(result.status()) {
                case 400 -> new ApiError("invalid_input","请检查输入；新密码需为 12–128 个字符");
                case 429 -> new ApiError("rate_limited","尝试过于频繁，请 15 分钟后再试");
                case 409 -> new ApiError("password_already_changed","首次改密已完成，请返回使用新密码登录");
                default -> new ApiError("login_failed","用户名或密码不正确，或账号暂不可用");
            };
        }
        return ResponseEntity.status(result.status()).header("Cache-Control","no-store").body(body);
    }
}
