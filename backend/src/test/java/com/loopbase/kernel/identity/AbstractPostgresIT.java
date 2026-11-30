package com.loopbase.kernel.identity;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * PostgreSQL 集成测试基类（实施计划 v3.1 T1）。
 *
 * <p>门控：由<b>具体子类</b>自行标注 {@code @EnabledIfSystemProperty(named = "loopbase.postgres.enabled",
 * matches = "true")}——仅当 {@code -Dloopbase.postgres.enabled=true}（由 scripts/backend-pg-tests.sh 传入）
 * 时执行；不带属性时整体跳过，本地无 PG 的 {@code mvn test} 不失败、不静默漏跑。
 * 注意：JUnit 条件注解不沿超类查找（实测：标在本类上子类仍会执行），故必须逐具体类标注。
 *
 * <p>目标库：{@code loopbase_test}（与开发库 loopbase 隔离，由 docker/init/01-create-test-db.sql 创建，
 * compose 端口 55432）。{@link Flyway} 实例开启 clean 仅供测试库取证 clean→migrate 重放；
 * 开发库 loopbase 不经过本类。
 */
@org.springframework.test.context.ActiveProfiles("local")
// Legacy identity-contract regressions run explicitly in compatibility mode; current auth IT overrides to false.
@org.springframework.test.context.TestPropertySource(properties="loopbase.admin.miniapp-enabled=true")
public abstract class AbstractPostgresIT {
    // Cached test contexts must not dispatch another test's queue; notification IT drives tick explicitly.
    @DynamicPropertySource
    static void deterministicDispatch(DynamicPropertyRegistry properties) {
        properties.add("loopbase.wechat.mode", () -> "fake");
        properties.add("loopbase.notifications.scheduled", () -> false);
        // Several isolated DevTools servers remain running; cached contexts must not each reserve ten idle slots.
        properties.add("spring.datasource.hikari.minimum-idle", () -> 0);
        properties.add("spring.datasource.hikari.maximum-pool-size", () -> 6);
        properties.add("spring.datasource.hikari.idle-timeout", () -> 10000);
    }

    protected static final String JDBC_URL = "jdbc:postgresql://localhost:55432/loopbase_test";
    protected static final String DB_USER = "loopbase";
    protected static final String DB_PASSWORD = "loopbase";

    protected static final Flyway FLYWAY = Flyway.configure()
            .dataSource(JDBC_URL, DB_USER, DB_PASSWORD)
            .cleanDisabled(false)
            .load();

    /**
     * 每个用例前重置：migrate() 幂等（库为空 / 上个用例 clean 过 → 建齐；已迁移 → no-op 校验），
     * 随后按 FK 安全序清空全部业务表（RESTART IDENTITY 重置标识列）——用例间零数据残留。
     */
    @BeforeEach
    protected void resetDatabase() throws SQLException {
        FLYWAY.migrate();
        truncateAllInFkSafeOrder();
    }

    /** FK 安全序清库：子表在前；九表同属一条 TRUNCATE（引用表全部在内，无悬挂引用）。 */
    private void truncateAllInFkSafeOrder() throws SQLException {
        exec("TRUNCATE TABLE member_subject_session, patient_access_operation, patient_access_grant, clinic_followup_draft, clinic_followup_action, clinic_followup_task, patient_contact, clinic_contact, platform_admin_password, clinic_ai_interpretation, briefing_setting_operation, notice_action, notice_attempt, business_notice, appointment_reminder, appointment_operation, clinic_appointment, clinic_opening, visit_plan_operation, visit_plan_step, visit_plan, visit_template, member_patient_link, member_operation, member_authorization, point_entry, point_operation, point_redemption, point_exchange_request, point_account, clinic_point_setting, patient_operation, patient_history, clinic_patient, session, admin_audit, login_confirmation, platform_admin_grant, "
                + "invitation, role, wechat_credential, tenant, identity RESTART IDENTITY");
    }

    protected static int migrationCount(){try{return new org.springframework.core.io.support.PathMatchingResourcePatternResolver().getResources("classpath:db/migration/V*__*.sql").length;}catch(java.io.IOException e){throw new IllegalStateException(e);}}
    /** Historical-schema fixtures must not call a newer application against an old schema. */
    protected void legacyPointNotice(long patient,long identity) throws SQLException {
        exec("INSERT INTO point_account(tenant_id,patient_id,balance) VALUES (1,"+patient+",10)");
        exec("INSERT INTO point_operation(tenant_id,actor_id,actor_role,operation_id,kind,payload,source_snapshot) VALUES (1,1,'OWNER','historical-notice','ADD','{}','{}')");
        exec("INSERT INTO point_entry(tenant_id,patient_id,account_id,operation_id,kind,delta,balance_before,balance_after) SELECT 1,"+patient+",id,1,'ADD',10,0,10 FROM point_account WHERE patient_id="+patient);
        exec("INSERT INTO business_notice(tenant_id,operation_id,patient_id,recipient_identity_id,audience,notice_type,content,target_type,target_id) VALUES (1,1,"+patient+","+identity+",'MEMBER','ADD','{\"title\":\"历史人工夹具\"}','ENTRY',1)");
    }

    /** 执行单条 SQL（DDL/DML），返回受影响行数。 */
    protected int exec(String sql) throws SQLException {
        try (Connection conn = openConnection(); Statement st = conn.createStatement()) {
            return st.executeUpdate(sql);
        }
    }

    /** 同 {@link #exec(String)}，失败时把场景说明带进异常消息（定位反例用途）。 */
    protected int exec(String sql, String description) throws SQLException {
        try {
            return exec(sql);
        } catch (SQLException e) {
            throw new SQLException(description + " — " + e.getMessage(), e.getSQLState(), e);
        }
    }

    /** 单列字符串查询。 */
    protected List<String> queryStrings(String sql) throws SQLException {
        try (Connection conn = openConnection(); Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            List<String> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(rs.getString(1));
            }
            return rows;
        }
    }

    protected Connection openConnection() throws SQLException {
        return DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASSWORD);
    }
}
