# WP5.3 独立实现验收与修复复核

验收者：`/root/wp53_implementation_acceptance`，Codex / gpt-6-astra / xhigh，全新非实现、修复、计划及诊断作者。依据已审[子计划 v0.2](../docs/superpowers/plans/2026-10-25-dental-notifications.md)及所引规格。用户明确真实公众号发送暂不验收；不作真实微信、真机、诊所试用、M5 或生产放行。

## 首轮独立结论：待修复

范围 `d39b726..e994f920eded002def317b4970e0143e72d42ee6`。验收者只读源文件、证据及 Git，在 WSL 串行测试，未写产品代码。曾因用量限制中断，恢复后才完成反例与以下结论。

P2：老板停止客户本人访问后，待发通知仍可领取并调用发送器。经真实 authorize / enter-clinic 建立 MEMBER，补加 100 Point 生成待发事件，再经 `POST /api/clinic/patients/{id}/member-access` REVOKE 成功。原客户 GET 已返回 401、ACTIVE MEMBER 数量为 0，派发仍生成一次 attempt 并成为 ACCEPTED。独立[反例日志](wp5-3-evidence/independent/role-revoked-red.log)：1 项、1 失败、0 错误、0 跳过，`expected BLOCKED but was ACCEPTED`。仅本地 fake，无真实外发。

根因：`NoticeService.claim` 检查身份、诊所、proof、link 及 credential，却遗漏当前 MEMBER 角色；实际 `MemberEntryService.manage(REVOKE)` 停角色、撤 session，保留 proof/link。违反 C08 角色停用资格重验，影响 H13/H14。

最小修法：在已有 grant 域 → identity → tenant → notice 锁前缀内检查同 identity/tenant 的 ACTIVE MEMBER；实际 REVOKE/RESTORE 采用相同 grant 域前缀，无需在 notice 后另取 role、account 或 request 锁。要求真实撤权先行、已领取先行两序，以及恢复后仍须显式重试的回归。

| 首轮独立实际检查 | 结果 |
|---|---|
| [完整后端门禁](wp5-3-evidence/independent/backend-full.log) | 729/0失败/0错误/0跳过；22 具体 IT 全部执行 |
| [新旧 Page、Point/兑换、精度、回跳及 T7/T10](wp5-3-evidence/independent/pages.log) | 通过 |
| [移除 owns 负对照](wp5-3-evidence/independent/ownership-negative.log) | 按预期失败 |
| 源码、副本、jar 与重启证据 | 独立核对 60 源码/120 副本、174 编译类/迁移；快照一致，查看 01/08/19 截图及原生日志 |

独立者未重做 DevTools 原生点击，D01–D06 为作者官方工具证据。U10 的 320 原生/有效宽度与真机未验证；E01/E02 按用户授权外部未就绪，不凭此新增本地阻塞。旧 729 门禁不能替代新增角色反例。

## 作者修复与待复核

根接回写入/测试权，增加一处领取资格查询，保留原锁序、业务事务及发送状态。新增真实 REVOKE → BLOCKED/零 attempt、RESTORE 不自动发送 → 显式重试一次受理、旧 token 不复活，以及实际撤权/领取两种先后顺序、真实 PG 等待和锁外调用边界。当前[NotificationIT 46 项](wp5-3-evidence/role-fix-green.log)零失败/错误/跳过。

修复后[官方 DevTools 复走](wp5-3-evidence/native/walk-role-fix.log)验证停用 BLOCKED/零 attempt、停用时显式重试仍阻止、恢复不自动发送、恢复后手动重试仅一次模拟受理。API 明确准备 +1 和撤权/恢复，原生真实点击核对详情及重试；截图24/25由根实际查看。[最终 jar](wp5-3-evidence/native/role-fix-jar-verified.log)174 编译类/迁移匹配。业务演示数据 A53→54/申请60，追加快照另存，没有覆盖原快照。

独立定向复核尚未返回前，本报告保持待修复复核，不自报 PASS。固定修复提交见进度，独立结论返回后在本节追加。
