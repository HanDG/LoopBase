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

## 最终独立结论：本地 Task PASS，P2 已关闭

同一非作者验收者对 `e994f92..357d85d4eb344c9a57e131a815770008993b3d23` 做定向复核，未重新全面审查或改写产品源码。角色检查仍在原 grant → identity → tenant → notice 锁前缀内，和实际停止/恢复操作串行一致，无新增逆向锁。

| 修复后独立实际检查 | 结果 |
|---|---|
| [当前 NotificationIT](wp5-3-evidence/independent/role-fix-notification.log) | **46/0失败/0错误/0跳过** |
| [保留的首审独立 HTTP 反例＋当前生产源码](wp5-3-evidence/independent/role-original-probe-green.log) | **1/0/0/0**，`BLOCKED, attempts=0` |
| [仅在 /tmp 源码副本移除角色检查](wp5-3-evidence/independent/role-fix-negative.log) | **4项，预期3失败/0错误/0跳过**；三个撤权先行情形重现错误 ACCEPTED，领取先行仍通过 |

独立命令在 WSL 串行运行：仓库 `backend/` 执行 `mvn -ntp test -Dloopbase.postgres.enabled=true -Dtest=NotificationIT`；源码逐字匹配副本 `/tmp/wp53-independent-role-recheck-bm6w3b02` 执行同命令并筛选 `NotificationIT#revokedMemberMustBlockPreviouslyPendingNotification`；负对照副本 `/tmp/wp53-independent-role-negative-4i59ufi4` 筛选 `NotificationIT#revokedMemberMustBlockPreviouslyPendingNotification+revokedMemberBlocksPendingUntilRestoredAndExplicitlyRetried+actualMemberRevocationAndDispatchBothOrders`。负对照没有改共享源文件。

独立确认真实 REVOKE 先完成时阻止发送、领取先完成的合法外部调用边界、RESTORE 不自动发、显式重试一次受理、旧 token 不复活。首审反例在当前源码通过、恢复旧逻辑后失败，缺陷闭环成立。已再次独立核对新 jar 174 项匹配及 SHA256 `be0dcbfe4a42fbe5fc9e23f1720178105509cdc56b16aa4b3930581dbd3ad4a7`，实际查看24/25截图及作者原生操作/HTTP fixture 边界。

**结合首审，WP5.3 本地 Task 通过。** 独立者没有重做原生点击、没有重复首审729项全量；完整729＋修复后46项定向分别留证，不冒称当前732项完整门禁已跑。所有测试停止后根接回文档写入，恢复测试自动重写但值不变的旧 `id-http.json` 键顺序，归档本报告/日志并提交，未改旧计划勾选或 dashboard。

真实公众号 E01/E02 继续外部未就绪；320原生宽度/有效测量及真机未验。本地 PASS 不等于真实发送、诊所试用、M5 或生产放行；没有 push、发布或部署。
