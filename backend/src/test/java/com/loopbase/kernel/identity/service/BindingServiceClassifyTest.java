package com.loopbase.kernel.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.loopbase.kernel.identity.domain.CredentialStatus;
import com.loopbase.kernel.identity.domain.WechatApplication;
import com.loopbase.kernel.identity.domain.WechatCredential;
import com.loopbase.kernel.identity.service.BindingService.BindingClass;
import com.loopbase.kernel.identity.service.BindingService.ClassificationInput;
import org.junit.jupiter.api.Test;

/**
 * classify 纯函数单测（计划 T5 / 规格 §5 D6 分类序）：无 PG 也跑——分类序的每一分支
 * 与优先级在这里覆盖；MERGED 防御（v1 手机号路径结构性不可达）由构造输入直接断言。
 */
class BindingServiceClassifyTest {

    private static WechatCredential credential(long identityId, String openid) {
        WechatCredential c = new WechatCredential();
        c.setIdentityId(identityId);
        c.setApplication(WechatApplication.MINIAPP);
        c.setOpenid(openid);
        c.setStatus(CredentialStatus.ACTIVE);
        return c;
    }

    private static ClassificationInput input(String identityStatus, long identityId, String openid,
                                             WechatCredential openidOwner,
                                             WechatCredential identityMiniapp,
                                             boolean hasOtherAppActive) {
        return new ClassificationInput(identityStatus, identityId, openid,
                openidOwner, identityMiniapp, hasOtherAppActive);
    }

    /** 全空：无任何凭证 → 首次绑定（含无凭证身份认领路径，§3a）。 */
    @Test
    void noCredentialsIsFirstBind() {
        assertEquals(BindingClass.FIRST_BIND,
                classify(input("ACTIVE", 1L, "o-1", null, null, false)));
    }

    /** 身份的 active MINIAPP 凭证 openid 相同 → 重登（凭证零变化）。 */
    @Test
    void sameOpenidIsNoChange() {
        assertEquals(BindingClass.NO_CHANGE,
                classify(input("ACTIVE", 1L, "o-1",
                        credential(1L, "o-1"), credential(1L, "o-1"), false)));
        // openid 属本身份（owner.identityId == identityId）时即使 owner 与 mine 查询时序错位，仍 NO_CHANGE
        assertEquals(BindingClass.NO_CHANGE,
                classify(input("ACTIVE", 1L, "o-1",
                        credential(1L, "o-1"), null, false)));
    }

    /** openid 已属其他身份 → OPENID_CONFLICT（优先于 REPLACE：本身份 miniapp 凭证也在场）。 */
    @Test
    void openidOwnedByOtherIdentityIsConflict() {
        assertEquals(BindingClass.OPENID_CONFLICT,
                classify(input("ACTIVE", 1L, "o-1",
                        credential(2L, "o-1"), credential(1L, "o-old"), false)));
    }

    /** openid 无人持有，但本身份已有不同 openid 的 MINIAPP 凭证 → REPLACE（v1 拒绝转裁决）。 */
    @Test
    void differentOpenidOnSameIdentityIsReplace() {
        assertEquals(BindingClass.REPLACE,
                classify(input("ACTIVE", 1L, "o-new",
                        null, credential(1L, "o-old"), false)));
    }

    /** 本身份无 MINIAPP 凭证但有 OFFICE_ACCOUNT active → ADD（多凭证 v2+）。 */
    @Test
    void otherAppActiveIsAdd() {
        assertEquals(BindingClass.ADD,
                classify(input("ACTIVE", 1L, "o-1", null, null, true)));
    }

    /** MERGED 优先于一切：即使 openid / 凭证形态同时满足其他分支，先判 MERGED（D6 防御序）。 */
    @Test
    void mergedIdentityTakesPrecedence() {
        assertEquals(BindingClass.MERGED_IDENTITY,
                classify(input("MERGED", 1L, "o-1",
                        credential(2L, "o-1"), credential(1L, "o-old"), true)));
        assertEquals(BindingClass.MERGED_IDENTITY,
                classify(input("MERGED", 1L, "o-1", null, null, false)));
        // 行不存在（合并删行语义 v3.1：lockStatusById 返回 null）同样拒绝
        assertEquals(BindingClass.MERGED_IDENTITY,
                classify(input(null, 1L, "o-1", null, null, false)));
    }

    private static BindingClass classify(ClassificationInput input) {
        return BindingService.classify(input);
    }
}
