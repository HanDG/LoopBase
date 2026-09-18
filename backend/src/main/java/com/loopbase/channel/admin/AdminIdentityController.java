package com.loopbase.channel.admin;

import com.loopbase.channel.shared.ApiError;
import com.loopbase.channel.shared.AuthTokenFilter;
import com.loopbase.kernel.identity.domain.AdminAuditOpCode;
import com.loopbase.kernel.identity.domain.AdminOperatorKind;
import com.loopbase.kernel.identity.domain.AuditScope;
import com.loopbase.kernel.identity.service.AdminAuditService;
import com.loopbase.kernel.identity.service.AdminGrantException;
import com.loopbase.kernel.identity.service.CredentialConflictMergeException;
import com.loopbase.kernel.identity.service.CredentialUnbindException;
import com.loopbase.kernel.identity.service.CredentialUnbindService;
import com.loopbase.kernel.identity.service.MergeException;
import com.loopbase.kernel.identity.service.MergeService;
import com.loopbase.kernel.identity.service.PlatformAdminGrantService;
import com.loopbase.kernel.identity.service.TenantOperationException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员授权端点（计划 T4）：bootstrap（D19 免会话白名单，一次性）、
 * grants（授予）、grants/{id}/revoke（停用）；T14 凭证解绑裁决：identities（按手机号
 * 查询身份及其凭证）、credentials/{id}/unbind（解绑裁决）；T15 身份合并：merge/precheck
 * （只读预检）、merge（单事务合并）。/api/admin/** 的形态与授权门由 AdminGuard 承载；
 * 服务拒绝统一翻译：AdminGrantException / CredentialUnbindException / MergeException
 * （凭证冲突子类 CredentialConflictMergeException 另补处置出口审计，回滚后写）→ 409，
 * TenantOperationException → 400。
 */
@RestController
public class AdminIdentityController {

    /** 授予请求体。 */
    record GrantPhoneRequest(String phone) {
    }

    /** 解绑裁决请求体（证据契约校验在服务层信任边界）。 */
    record UnbindRequest(String evidenceType, String description) {
    }

    /** 身份合并请求体（fromPhone 来源 / keepPhone 保留）。 */
    record MergeRequest(String fromPhone, String keepPhone) {
    }

    private final PlatformAdminGrantService grantService;
    private final CredentialUnbindService unbindService;
    private final MergeService mergeService;
    private final AdminAuditService auditService;

    public AdminIdentityController(PlatformAdminGrantService grantService,
                                   CredentialUnbindService unbindService,
                                   MergeService mergeService,
                                   AdminAuditService auditService) {
        this.grantService = grantService;
        this.unbindService = unbindService;
        this.mergeService = mergeService;
        this.auditService = auditService;
    }

    /** 空库 bootstrap 首位管理员（免会话；表非空永久拒绝）。 */
    @PostMapping("/api/admin/bootstrap")
    public ResponseEntity<?> bootstrap() {
        try {
            return ResponseEntity.ok(grantService.bootstrap());
        } catch (AdminGrantException e) {
            return conflict(e.getMessage());
        }
    }

    /** 授予他人管理员 grant（操作人 = 当前管理员身份）。空 / 畸形请求体在进方法前被
     * GlobalExceptionHandler 翻译 400——这里只做语义校验（phone 非空）。 */
    @PostMapping("/api/admin/grants")
    public ResponseEntity<?> grant(@RequestBody GrantPhoneRequest request, HttpServletRequest http) {
        if (request.phone() == null || request.phone().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(new ApiError("bad_request", "phone 必填"));
        }
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            return ResponseEntity.ok(grantService.grant(request.phone(), operatorIdentityId));
        } catch (AdminGrantException e) {
            return conflict(e.getMessage());
        }
    }

    /** 停用 grant（至少一名在位 + 同事务撤会话）。 */
    @PostMapping("/api/admin/grants/{id}/revoke")
    public ResponseEntity<?> revoke(@PathVariable Long id, HttpServletRequest http) {
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            grantService.revoke(id, operatorIdentityId);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (AdminGrantException e) {
            return conflict(e.getMessage());
        }
    }

    /**
     * 按手机号查询身份及其凭证（T14 解绑裁决的显式 target 定位；只读，不落审计）。
     * 手机号缺失 / 无该手机号平台身份 → 400。
     */
    @GetMapping("/api/admin/identities")
    public ResponseEntity<?> viewByIdentity(@RequestParam(value = "phone", required = false) String phone) {
        try {
            return ResponseEntity.ok(unbindService.viewByPhone(phone));
        } catch (TenantOperationException e) {
            return badRequest(e);
        }
    }

    /**
     * 解绑裁决（T14）：凭证置 UNBOUND + 撤该身份 MINIAPP 会话 + 平台审计（证据类型与描述）。
     * 证据契约 → 400；凭证不存在 / 非 ACTIVE / 操作人授权失效 → 409。
     */
    @PostMapping("/api/admin/credentials/{id}/unbind")
    public ResponseEntity<?> unbind(@PathVariable Long id, @RequestBody UnbindRequest request,
                                    HttpServletRequest http) {
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            unbindService.unbind(id, request.evidenceType(), request.description(), operatorIdentityId);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (TenantOperationException e) {
            return badRequest(e);
        } catch (AdminGrantException e) {
            return conflict(e.getMessage());
        } catch (CredentialUnbindException e) {
            return conflict(e.getMessage());
        }
    }

    /**
     * 合并预检（T15，只读不落审计）：输入 fromPhone + keepPhone，返回双方身份、冲突清单
     * （keep 已合并 / from 已合并 / from 持授权 / 同应用双 ACTIVE 凭证）、mergeable 与
     * 受影响租户并集。缺失 / 相同 / 无平台身份 → 400。
     */
    @GetMapping("/api/admin/identities/merge/precheck")
    public ResponseEntity<?> mergePrecheck(@RequestParam(value = "fromPhone", required = false) String fromPhone,
                                           @RequestParam(value = "keepPhone", required = false) String keepPhone) {
        try {
            return ResponseEntity.ok(mergeService.precheck(fromPhone, keepPhone));
        } catch (TenantOperationException e) {
            return badRequest(e);
        }
    }

    /**
     * 身份合并（T15，单事务）：from 全部凭证迁 keep + from 置 MERGED + 角色去重 + from
     * 会话全撤 + from 号 PENDING 邀请失效 + 双身份审计；前置条件冲突（keep/from 已合并、
     * from 持授权、同应用双 ACTIVE 凭证）→ 409；同应用双 ACTIVE 的处置出口审计在本事务
     * 回滚（行锁已释放）后补写——REQUIRES_NEW 用独立连接，不得在合并仍持 keep 行锁时取
     * FK KEY SHARE（互等僵局）；参数缺失 / 相同 / 无平台身份 → 400。任一步失败整体回滚。
     */
    @PostMapping("/api/admin/identities/merge")
    public ResponseEntity<?> merge(@RequestBody MergeRequest request, HttpServletRequest http) {
        Long operatorIdentityId = (Long) http.getAttribute(AuthTokenFilter.ATTR_IDENTITY_ID);
        try {
            mergeService.merge(request.fromPhone(), request.keepPhone(), operatorIdentityId);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (TenantOperationException e) {
            return badRequest(e);
        } catch (CredentialConflictMergeException e) {
            // 处置出口：合并事务已回滚（行锁已释放），补写拒绝审计（页面据此提示先解绑再合并）
            auditService.recordRejected(AuditScope.PLATFORM, AdminAuditOpCode.IDENTITY_MERGE_REJECTED,
                    AdminOperatorKind.IDENTITY, e.operatorIdentityId(), e.keepId(),
                    e.affectedTenantIds(), e.auditParams());
            return conflict(e.getMessage());
        } catch (MergeException e) {
            return conflict(e.getMessage());
        }
    }

    private static ResponseEntity<ApiError> conflict(String message) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("conflict", message));
    }

    private static ResponseEntity<ApiError> badRequest(TenantOperationException e) {
        return ResponseEntity.badRequest().body(new ApiError("bad_request", e.getMessage()));
    }
}
