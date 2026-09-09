package com.loopbase.kernel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.loopbase.kernel.identity.domain.Identity;
import com.loopbase.kernel.identity.domain.IdentityStatus;
import com.loopbase.kernel.identity.domain.WechatApplication;
import com.loopbase.kernel.identity.mapper.IdentityMapper;
import com.loopbase.kernel.identity.service.CredentialService;
import com.loopbase.kernel.identity.service.IdentityService;
import com.loopbase.platform.LoopBaseApplication;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 身份与凭证服务 IT（计划 T3 验收）：并发同号 locateOrCreateByPhone 归一、
 * MERGED 手机号定位为空且重新建档成功、凭证两条查询只返回 active 行。
 *
 * <p>门控：仅 -Dloopbase.postgres.enabled=true（scripts/backend-pg-tests.sh 传入）时执行；
 * 条件注解必须标在本具体类（JUnit 不沿超类查找条件注解，见 AbstractPostgresIT javadoc）。
 * 服务所在 kernel.identity 包向上搜不到 platform 的 @SpringBootApplication，组合根经
 * classes 显式指定；数据源与 AbstractPostgresIT 同库（注解值只能用常量字面量）。
 */
@EnabledIfSystemProperty(named = "loopbase.postgres.enabled", matches = "true")
@SpringBootTest(classes = LoopBaseApplication.class,
        properties = {
                "spring.datasource.url=jdbc:postgresql://localhost:55432/loopbase_test",
                "spring.datasource.username=loopbase",
                "spring.datasource.password=loopbase"})
class IdentityCredentialServiceIT extends AbstractPostgresIT {

    @Autowired
    private IdentityService identityService;

    @Autowired
    private CredentialService credentialService;

    @Autowired
    private IdentityMapper identityMapper;

    /** 计划 T3 验收 1：两个并发 locateOrCreateByPhone 同号 → 同一身份（部分唯一索引承载）。 */
    @Test
    void concurrentLocateOrCreateSamePhoneYieldsSingleIdentity() throws Exception {
        String phone = "13900001111";
        int threads = 2;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        List<Identity> results = new CopyOnWriteArrayList<>();
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                try {
                    barrier.await(5, TimeUnit.SECONDS);
                    results.add(identityService.locateOrCreateByPhone(phone));
                } catch (Throwable e) {
                    failures.add(e);
                }
            });
            t.start();
            workers.add(t);
        }
        for (Thread t : workers) {
            t.join(10_000);
        }
        assertTrue(failures.isEmpty(), "并发建档不得向调用方泄露冲突: " + failures);
        assertEquals(threads, results.size(), "两个线程都应拿到身份");
        assertEquals(results.get(0).getId(), results.get(1).getId(),
                "并发同号建档须返回同一身份");
        assertEquals(IdentityStatus.ACTIVE, results.get(0).getStatus());
        assertEquals(List.of("1"), queryStrings(
                "SELECT count(*) FROM identity WHERE phone = '" + phone + "' AND status = 'ACTIVE'"),
                "该手机号下只允许一条 ACTIVE 身份");
        assertEquals(results.get(0).getId(), Long.valueOf(identityService
                .locateActiveByPhone(phone).orElseThrow().getId()));
    }

    /** 计划 T3 验收 2：MERGED 手机号定位为空，重新建档成功且不触碰留痕行（§4a v16 手机号释放）。 */
    @Test
    void mergedPhoneNotLocatedAndRecreatedAsNewIdentity() throws SQLException {
        // 合并流本体是 T12；此处直插 MERGED 终态行验证定位/建档口径
        exec("INSERT INTO identity (phone, status) VALUES ('13900002222', 'MERGED')",
                "插入 MERGED 终态身份");
        long mergedId = Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '13900002222'").get(0));

        assertTrue(identityService.locateActiveByPhone("13900002222").isEmpty(),
                "已合并号码不得参与定位");
        Identity fresh = identityService.locateOrCreateByPhone("13900002222");
        assertNotEquals(mergedId, fresh.getId(), "已合并号码须新建身份，不并入终态行");
        assertEquals(IdentityStatus.ACTIVE, fresh.getStatus());
        assertEquals(fresh.getId(), Long.valueOf(identityService
                .locateActiveByPhone("13900002222").orElseThrow().getId()),
                "新建后该号可定位到新身份");
        assertEquals(List.of("MERGED", "ACTIVE"), queryStrings(
                "SELECT status FROM identity WHERE phone = '13900002222' ORDER BY id"),
                "MERGED 留痕行与新 ACTIVE 行并存，互不影响");
    }

    /**
     * 冲突路径的确定性证据（并发用例的补充）：同号已存在 ACTIVE 时，建档语句静默返回 0 行
     * 而非抛 23505——ON CONFLICT DO NOTHING 吞掉 uk_identity_phone_active 冲突，
     * 服务层「同事务重查并入」才可能不借助 savepoint 成立（计划 T3 事务边界）。
     */
    @Test
    void insertIgnoreConflictReturnsZeroRowsOnExistingActivePhone() {
        identityService.locateOrCreateByPhone("13900005555");
        assertEquals(0, identityMapper.insertActiveIgnoreConflict("13900005555"),
                "同号已存在 ACTIVE 时插入须静默 0 行");
    }

    /** 计划 T3 验收 3：两条凭证查询只返回 active 行（UNBOUND 留痕不命中；跨应用不命中）。 */
    @Test
    void credentialQueriesReturnOnlyActiveRows() throws SQLException {
        exec("INSERT INTO identity (phone, status) VALUES ('13900003333', 'ACTIVE')",
                "插入身份 3333");
        long i1 = Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '13900003333'").get(0));
        exec("INSERT INTO identity (phone, status) VALUES ('13900004444', 'ACTIVE')",
                "插入身份 4444");
        long i2 = Long.parseLong(queryStrings(
                "SELECT id FROM identity WHERE phone = '13900004444'").get(0));
        // i1：MINIAPP 有 UNBOUND 留痕（旧 openid）+ 新 ACTIVE；OFFICE_ACCOUNT 一条 ACTIVE
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) "
                + "VALUES (" + i1 + ", 'MINIAPP', 'o-old', 'UNBOUND')", "i1 旧 MINIAPP 留痕");
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) "
                + "VALUES (" + i1 + ", 'MINIAPP', 'o-m1', 'ACTIVE')", "i1 新 MINIAPP");
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) "
                + "VALUES (" + i1 + ", 'OFFICE_ACCOUNT', 'o-a1', 'ACTIVE')", "i1 服务号");
        // i2：MINIAPP 仅 UNBOUND（解绑后未重绑）
        exec("INSERT INTO wechat_credential (identity_id, application, openid, status) "
                + "VALUES (" + i2 + ", 'MINIAPP', 'o-m2', 'UNBOUND')", "i2 已解绑 MINIAPP");

        // 按（身份, 应用）：命中唯一 ACTIVE，跳过 UNBOUND
        assertEquals("o-m1", credentialService
                .findActiveByIdentityAndApp(i1, WechatApplication.MINIAPP).orElseThrow()
                .getOpenid(), "须命中新 ACTIVE 而非 UNBOUND 留痕");
        assertEquals("o-a1", credentialService
                .findActiveByIdentityAndApp(i1, WechatApplication.OFFICE_ACCOUNT).orElseThrow()
                .getOpenid());
        assertTrue(credentialService.findActiveByIdentityAndApp(i2, WechatApplication.MINIAPP)
                .isEmpty(), "只有 UNBOUND 留痕时不得命中");

        // 按（应用, openid）：UNBOUND 不命中；跨应用不命中
        assertEquals((Long) i1, credentialService
                .findActiveByAppAndOpenid(WechatApplication.MINIAPP, "o-m1").orElseThrow()
                .getIdentityId());
        assertTrue(credentialService.findActiveByAppAndOpenid(WechatApplication.MINIAPP, "o-old")
                .isEmpty(), "UNBOUND 留痕 openid 不得命中");
        assertTrue(credentialService.findActiveByAppAndOpenid(WechatApplication.MINIAPP, "o-m2")
                .isEmpty(), "已解绑 openid 不得命中");
        assertTrue(credentialService.findActiveByAppAndOpenid(WechatApplication.OFFICE_ACCOUNT, "o-m1")
                .isEmpty(), "MINIAPP openid 不得被服务号口径命中");
    }
}
