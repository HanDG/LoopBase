package com.loopbase.kernel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * V1__identity_tenancy 迁移断言与库级不变量（实施计划 v3.1 T1 验收）：
 * 空库迁移可重放（flyway clean→migrate 幂等）、身份/客户/Point 当前表与指定索引/check 存在、
 * 两类凭证 active 冲突被部分唯一索引拒绝、UNBOUND 留痕不阻塞重绑（active 口径）、
 * MERGED 身份手机号可被新身份占用、重复 (租户, 手机号) PENDING 邀请被拒、
 * grantor 表示空间分离 check 生效。
 *
 * <p>全部冲突用例为手工 SQL 反例——直接在库层证明约束承重，不经过任何服务代码（T2+ 才有服务）。
 *
 * <p>门控：仅 -Dloopbase.postgres.enabled=true（scripts/backend-pg-tests.sh 传入）时执行；
 * 条件注解必须标在本具体类（JUnit 不沿超类查找条件注解，见 AbstractPostgresIT javadoc）。
 */
@EnabledIfSystemProperty(named = "loopbase.postgres.enabled", matches = "true")
class IdentityMigrationIT extends AbstractPostgresIT {

    private static final String UNIQUE_VIOLATION = "23505";   // PostgreSQL unique_violation
    private static final String CHECK_VIOLATION = "23514";    // PostgreSQL check_violation

    /** 计划 T1 指定的 6 个部分唯一索引 + 会话查找唯一键。 */
    private static final List<String> REQUIRED_UNIQUE_INDEXES = List.of(
            "uk_identity_phone_active",
            "uk_credential_identity_app_active",
            "uk_credential_app_openid_active",
            "uk_role_identity_tenant_role_active",
            "uk_grant_grantee_active",
            "uk_invitation_tenant_phone_pending",
            "uk_session_token_hash");

    // ---- 验收：迁移在空库可重放（flyway clean→migrate 幂等）----

    @Test
    void migrationReplaysOnEmptyDatabase() throws SQLException {
        FLYWAY.clean();
        var first = FLYWAY.migrate();
        assertEquals(migrationCount(), first.migrationsExecuted, "clean 后首轮应执行 当前迁移目录");
        assertEquals(java.util.stream.IntStream.rangeClosed(1,migrationCount()).mapToObj(Integer::toString).toList(), queryStrings(
                "SELECT version FROM flyway_schema_history WHERE version IS NOT NULL ORDER BY installed_rank"),
                "schema history 应恰有 当前迁移目录 顺序迁移");

        var rerun = FLYWAY.migrate();
        assertEquals(0, rerun.migrationsExecuted, "已迁移库再次 migrate 应为 no-op（幂等）");
        assertEquals(List.of(Integer.toString(migrationCount())), queryStrings(
                "SELECT count(*) FROM flyway_schema_history WHERE version IS NOT NULL"),
                "幂等重跑不得新增 schema history 行");

        FLYWAY.clean();
        var replay = FLYWAY.migrate();
        assertEquals(migrationCount(), replay.migrationsExecuted, "重放：clean→migrate 第二轮仍应执行 当前迁移目录");
    }

    @Test
    void v11UpgradePreservesEveryExistingTableAndDoesNotEnableCalls() throws SQLException {
        var old=org.flywaydb.core.Flyway.configure().dataSource(JDBC_URL,DB_USER,DB_PASSWORD).target("11").cleanDisabled(false).load();
        old.clean();old.migrate();
        try {
            exec("INSERT INTO identity(id,phone,status) VALUES(1,'13800004290','ACTIVE')");
            exec("INSERT INTO tenant(id,name,business_type,status) VALUES(1,'迁移人工夹具','CLINIC','ACTIVE')");
            exec("INSERT INTO clinic_patient(tenant_id,identity_id,name,note,contact_date,contact_version,registered_phone,created_by,created_role) VALUES(1,1,'保留客户','原话不能改','2026-11-02',7,'13800004290',1,'OWNER')");
            exec("INSERT INTO clinic_point_setting(tenant_id,allow_dentist_view_points,allow_dentist_view_briefing,briefing_version) VALUES(1,true,true,3)");
            var tables=queryStrings("SELECT table_name FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE' AND table_name<>'flyway_schema_history' ORDER BY table_name");
            var before=new java.util.LinkedHashMap<String,List<String>>();
            for(String table:tables)before.put(table,queryStrings("SELECT to_jsonb(t)::text FROM "+table+" t ORDER BY to_jsonb(t)::text"));
            assertEquals(migrationCount()-11,FLYWAY.migrate().migrationsExecuted);
            for(String table:tables)assertEquals(before.get(table),queryStrings("SELECT to_jsonb(t)::text FROM "+table+" t ORDER BY to_jsonb(t)::text"),table);
            assertEquals(List.of("0"),queryStrings("SELECT count(*) FROM clinic_ai_interpretation"));
            assertEquals(0,FLYWAY.migrate().migrationsExecuted);
        } finally { FLYWAY.migrate(); }
    }

    // ---- 验收：当前切片精确表清单与全部指定索引/check 存在 ----

    @Test
    void currentSliceTablesAndAllSpecifiedObjectsExist() throws SQLException {
        List<String> tables = queryStrings(
                "SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema = 'public' AND table_type = 'BASE TABLE' "
                        + "AND table_name <> 'flyway_schema_history' ORDER BY table_name");
        assertEquals(List.of(
                "admin_audit", "appointment_operation", "appointment_reminder", "briefing_setting_operation", "business_notice", "clinic_ai_interpretation", "clinic_appointment", "clinic_contact", "clinic_followup_action", "clinic_followup_draft", "clinic_followup_task", "clinic_opening", "clinic_patient", "clinic_point_setting", "identity", "invitation", "login_confirmation",
                "member_authorization", "member_operation", "member_patient_link", "member_subject_session",
                "notice_action", "notice_attempt", "patient_access_grant", "patient_access_operation", "patient_contact", "patient_history", "patient_operation", "platform_admin_grant", "platform_admin_password", "point_account", "point_entry", "point_exchange_request", "point_operation", "point_redemption", "role", "session", "tenant", "visit_plan", "visit_plan_operation", "visit_plan_step", "visit_template", "wechat_credential"),
                tables, "当前当前迁移目录精确清单；预约、个人计划及提醒有当前调用方，无SMS或未来空表");

        List<String> indexes = queryStrings(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public'");
        for (String required : REQUIRED_UNIQUE_INDEXES) {
            assertTrue(indexes.contains(required), "缺少指定唯一索引: " + required);
        }

        for (String partial : REQUIRED_UNIQUE_INDEXES.subList(0, 6)) {
            List<String> def = queryStrings(
                    "SELECT indexdef FROM pg_indexes WHERE schemaname = 'public' AND indexname = '" + partial + "'");
            assertEquals(1, def.size(), "索引应存在: " + partial);
            assertTrue(def.get(0).contains("WHERE"), partial + " 应为部分唯一索引（含 WHERE 谓词）: " + def.get(0));
        }

        assertEquals(List.of("ck_grant_grantor"), queryStrings(
                "SELECT conname FROM pg_constraint WHERE conname = 'ck_grant_grantor' AND contype = 'c'"),
                "grantor check 约束应存在");

        // V2（T6 复审修复）：session.openid 可空列——MINIAPP 会话签发时冻结 openid 的载体
        assertEquals(List.of("openid"), queryStrings(
                "SELECT column_name FROM information_schema.columns "
                        + "WHERE table_schema = 'public' AND table_name = 'session' AND column_name = 'openid'"),
                "session.openid 列应存在（V2）");

        // V3（M1 修复 Astra P1）：login_confirmation.restricted_session_id 可空列——
        // 确认尝试与发起受限会话的持久绑定载体
        assertEquals(List.of("restricted_session_id"), queryStrings(
                "SELECT column_name FROM information_schema.columns "
                        + "WHERE table_schema = 'public' AND table_name = 'login_confirmation' "
                        + "AND column_name = 'restricted_session_id'"),
                "login_confirmation.restricted_session_id 列应存在（V3）");
    }

    // ---- 验收：两类凭证明文冲突直接违反部分唯一索引被库拒绝 ----

    @Test
    void activeCredentialConflictsRejectedByPartialUniqueIndexes() throws SQLException {
        exec("INSERT INTO identity (id, phone, status) VALUES (1, '13800000001', 'ACTIVE')");
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) "
                + "VALUES (1, 'MINIAPP', 'openid-a', 'ACTIVE')");

        // 场景一：同一身份同一应用第二条 active → uk_credential_identity_app_active（v12 ⑦并发载体）
        SQLException sameIdentityApp = assertThrows(SQLException.class, () ->
                exec("INSERT INTO wechat_credential (identity_id, application, openid, status) "
                        + "VALUES (1, 'MINIAPP', 'openid-b', 'ACTIVE')"));
        assertEquals(UNIQUE_VIOLATION, sameIdentityApp.getSQLState());
        assertTrue(sameIdentityApp.getMessage().contains("uk_credential_identity_app_active"),
                "违规应点名 (identity_id, application) 索引: " + sameIdentityApp.getMessage());

        // 场景二：同应用同 openid 绑到另一身份 → uk_credential_app_openid_active（v13 ⑤并发载体）
        exec("INSERT INTO identity (id, phone, status) VALUES (2, '13800000002', 'ACTIVE')");
        SQLException sameAppOpenid = assertThrows(SQLException.class, () ->
                exec("INSERT INTO wechat_credential (identity_id, application, openid, status) "
                        + "VALUES (2, 'MINIAPP', 'openid-a', 'ACTIVE')"));
        assertEquals(UNIQUE_VIOLATION, sameAppOpenid.getSQLState());
        assertTrue(sameAppOpenid.getMessage().contains("uk_credential_app_openid_active"),
                "违规应点名 (application, openid) 索引: " + sameAppOpenid.getMessage());

        // 不同应用可同时 active（部分唯一谓词只约束同应用）
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) "
                + "VALUES (1, 'OFFICE_ACCOUNT', 'openid-a', 'ACTIVE')");
    }

    /** 解绑留痕行（UNBOUND）不阻塞同 openid / 同应用重绑——两索引均为 active 口径（v14）。 */
    @Test
    void unboundCredentialRowDoesNotBlockRebind() throws SQLException {
        exec("INSERT INTO identity (id, phone, status) VALUES (1, '13800000001', 'ACTIVE')");
        exec("INSERT INTO wechat_credential (id, identity_id, application, openid, status) "
                + "VALUES (10, 1, 'MINIAPP', 'openid-a', 'ACTIVE')");
        exec("UPDATE wechat_credential SET status = 'UNBOUND', unbound_at = now() WHERE id = 10");

        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) "
                + "VALUES (1, 'MINIAPP', 'openid-a', 'ACTIVE')",
                "UNBOUND 留痕行不得阻塞同 (身份, 应用) 且同 openid 的重绑");
    }

    // ---- 验收：MERGED 身份的手机号可被新身份占用（部分唯一索引行为断言）----

    @Test
    void mergedIdentityPhoneIsReleasable() throws SQLException {
        exec("INSERT INTO identity (id, phone, status) VALUES (1, '13800001111', 'ACTIVE')");
        exec("UPDATE identity SET status = 'MERGED' WHERE id = 1", "合并终态：原行保留手机号仅历史留痕");

        exec("INSERT INTO identity (id, phone, status) VALUES (2, '13800001111', 'ACTIVE')",
                "已合并身份的手机号应已释放，新身份可占用");

        SQLException third = assertThrows(SQLException.class, () ->
                exec("INSERT INTO identity (id, phone, status) VALUES (3, '13800001111', 'ACTIVE')"),
                "非 MERGED 身份之间手机号仍互斥");
        assertEquals(UNIQUE_VIOLATION, third.getSQLState());

        exec("UPDATE identity SET status = 'MERGED' WHERE id = 2");
        exec("INSERT INTO identity (id, phone, status) VALUES (3, '13800001111', 'ACTIVE')",
                "第二条 MERGED 后手机号再次释放");
    }

    // ---- 验收：同一 (租户, 手机号) 第二条 PENDING 邀请被唯一索引拒绝 ----

    @Test
    void duplicatePendingInvitationRejected() throws SQLException {
        exec("INSERT INTO tenant (id, name, business_type, status) VALUES (1, '测试租户', 'DENTAL', 'ACTIVE')");
        exec("INSERT INTO identity (id, phone, status) VALUES (1, '13800002222', 'ACTIVE')");
        exec("INSERT INTO identity (id, phone, status) VALUES (2, '13800002223', 'ACTIVE')");
        exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                + "VALUES (1, '13900002222', 'FRONTDESK', 'PENDING', 1)");

        SQLException duplicate = assertThrows(SQLException.class, () ->
                exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                        + "VALUES (1, '13900002222', 'FRONTDESK', 'PENDING', 1)"));
        assertEquals(UNIQUE_VIOLATION, duplicate.getSQLState());
        assertTrue(duplicate.getMessage().contains("uk_invitation_tenant_phone_pending"),
                "违规应点名 (租户, 手机号) PENDING 索引: " + duplicate.getMessage());

        // 消费后可再发新 PENDING（唯一性只约束待消费）
        exec("UPDATE invitation SET status = 'CONSUMED', consumed_at = now(), consumed_by_identity_id = 2 "
                + "WHERE tenant_id = 1 AND phone = '13900002222'");
        exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                + "VALUES (1, '13900002222', 'FRONTDESK', 'PENDING', 1)");

        // 不同租户同手机号 PENDING 并存
        exec("INSERT INTO tenant (id, name, business_type, status) VALUES (2, '第二租户', 'DENTAL', 'ACTIVE')");
        exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                + "VALUES (2, '13900002222', 'FRONTDESK', 'PENDING', 1)");
    }

    // ---- D17：邀请 role_type 仅 FRONTDESK；invalidate_reason 与 INVALIDATED 状态双向绑定 ----

    /** Terra 验收修复项：老板角色唯一来源 = 管理员直接物化（开租户/老板转让），永不经邀请。 */
    @Test
    void invitationRoleTypeRestrictedToFrontdesk() throws SQLException {
        exec("INSERT INTO tenant (id, name, business_type, status) VALUES (1, '测试租户', 'DENTAL', 'ACTIVE')");
        exec("INSERT INTO identity (id, phone, status) VALUES (1, '13800004444', 'ACTIVE')");

        SQLException owner = assertThrows(SQLException.class, () ->
                exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                        + "VALUES (1, '13900004444', 'OWNER', 'PENDING', 1)"));
        assertEquals(CHECK_VIOLATION, owner.getSQLState(), "D17：OWNER 不得经邀请产生");

        SQLException member = assertThrows(SQLException.class, () ->
                exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                        + "VALUES (1, '13900004444', 'MEMBER', 'PENDING', 1)"));
        assertEquals(CHECK_VIOLATION, member.getSQLState(), "MEMBER 随会员建档属 c 阶段，本切片邀请仅 FRONTDESK");

        exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                + "VALUES (1, '13900004444', 'FRONTDESK', 'PENDING', 1)",
                "合法形态：FRONTDESK 邀请应放行");
    }

    /** Terra 验收修复项：invalidate_reason 仅 INVALIDATED 行携带（状态—原因双向绑定）。 */
    @Test
    void invitationReasonBoundToInvalidatedStatus() throws SQLException {
        exec("INSERT INTO tenant (id, name, business_type, status) VALUES (1, '测试租户', 'DENTAL', 'ACTIVE')");
        exec("INSERT INTO identity (id, phone, status) VALUES (1, '13800004445', 'ACTIVE')");

        SQLException pendingWithReason = assertThrows(SQLException.class, () ->
                exec("INSERT INTO invitation (tenant_id, phone, role_type, status, invalidate_reason, created_by_identity_id) "
                        + "VALUES (1, '13900004445', 'FRONTDESK', 'PENDING', 'MERGED', 1)"));
        assertEquals(CHECK_VIOLATION, pendingWithReason.getSQLState(), "非 INVALIDATED 行不得携带失效原因");

        exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                + "VALUES (1, '13900004445', 'FRONTDESK', 'PENDING', 1)",
                "合法形态：PENDING 无原因");

        SQLException invalidatedWithoutReason = assertThrows(SQLException.class, () ->
                exec("INSERT INTO invitation (tenant_id, phone, role_type, status, created_by_identity_id) "
                        + "VALUES (1, '13900004446', 'FRONTDESK', 'INVALIDATED', 1)"));
        assertEquals(CHECK_VIOLATION, invalidatedWithoutReason.getSQLState(), "INVALIDATED 行必须携带失效原因");

        exec("INSERT INTO invitation (tenant_id, phone, role_type, status, invalidate_reason, invalidated_at, created_by_identity_id) "
                        + "VALUES (1, '13900004446', 'FRONTDESK', 'INVALIDATED', 'REVOKED', now(), 1)",
                "合法形态：INVALIDATED + REVOKED + 失效时间");
    }

    // ---- grantor 表示空间分离（v7）：ck_grant_grantor ----

    @Test
    void grantorRepresentationSpaceCheckEnforced() throws SQLException {
        exec("INSERT INTO identity (id, phone, status) VALUES (1, '13800003333', 'ACTIVE')");
        exec("INSERT INTO identity (id, phone, status) VALUES (2, '13800003334', 'ACTIVE')");

        SQLException missingIdentity = assertThrows(SQLException.class, () ->
                exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, grantor_identity_id, status) "
                        + "VALUES (2, 'NATURAL_IDENTITY', NULL, 'ACTIVE')"));
        assertEquals(CHECK_VIOLATION, missingIdentity.getSQLState(), "NATURAL_IDENTITY 必须带 grantor_identity_id");

        SQLException forgedBootstrap = assertThrows(SQLException.class, () ->
                exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, grantor_identity_id, status) "
                        + "VALUES (2, 'SYSTEM_BOOTSTRAP', 1, 'ACTIVE')"));
        assertEquals(CHECK_VIOLATION, forgedBootstrap.getSQLState(),
                "SYSTEM_BOOTSTRAP 不得携带自然身份 id（system-bootstrap 不与自然身份共享表示空间）");

        // 合法两形态：bootstrap 授予 + 自然身份授予
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, status) "
                + "VALUES (1, 'SYSTEM_BOOTSTRAP', 'ACTIVE')");
        exec("INSERT INTO platform_admin_grant (grantee_identity_id, grantor_kind, grantor_identity_id, status) "
                + "VALUES (2, 'NATURAL_IDENTITY', 1, 'ACTIVE')");
    }
}
