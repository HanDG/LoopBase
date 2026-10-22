# WP5.1 实施与验收证据（2026-10-22）

**当前证据：实现 `603357e`，Sol/high 第二路两轴独立复核通过，两项 P2 均关闭。** 作者全量244项（Point44）、Point页13组及新入口原生实操通过；独立者分别通过Point44和页面回归，见[第二路报告](../2026-10-22-wp5-1-sol-review.md)与本页末节。下文243/43/11、旧哈希和Astra结论为前轮历史证据，不代表当前计数或当前源码哈希。

基线 `41af202`；依据 [WP5.1 v0.2](../../docs/superpowers/plans/2026-10-22-dental-point-rewards.md) 和 [业务契约 v0.3](../../docs/superpowers/specs/2026-10-09-dental-business-contract.md)。根 Codex/GPT-6 是本批唯一实现、测试及取证作者，未兼任产品经理。本文件是实施证据，最终结论须由非实现者独立验收；主记录为 [implementation-progress](../implementation-progress.md)。提交号见 Git，未推送或发布。

## 交付范围与实际门禁

- 四张最小表、人工奖励/调整/冻结来源/同次幂等、老板设置牙医只读开关；Point 为整数字符串，存储为 BIGINT，不记录金额、比例或消费。两级同事务，补加扣减追加记录，旧奖不迁移。
- 原生小程序按消费者进入奖励，领取人区分 Point 明细与带来的奖励；补加/扣减/历史未兑现补录、原因与操作人时间、原奖互查、筛选、返回与未知提交恢复。患者原有接口调用序列未改，只增加入口。
- WSL `Ubuntu-Hermes`，Java 17、Node 22，既有 `loopbase-pg` 的专用 `loopbase_test`。最终 [full-gate-final.log](full-gate-final.log)：**243 项，0 失败/错误/跳过，17 个具体 IT 类实际执行**；含 `ClinicPointIT` 43 项、`ClinicPatientIT` 22 项、身份和架构墙。命令退出 0，完成时间 14:02:28 +08。本轮补齐了同一身份在两诊所分别获奖和双向来源拒读的组合断言。
- 前一批 [full-gate.log](full-gate.log) 也是 243 项通过，但尚未补上述组合断言；更早 241 项和 31 项仅为阶段日志，不能相加。首次送审 Page handler **10 组**通过，[page-check.log](page-check.log)；独立复审 P2 修复后新增来源列表实际领取人/数量断言，**11 组**通过 [source-list-green.log](source-list-green.log)，患者页 11 组、T10/T7 受影响回归见 `source-list-{patient,t10,t7}.log`。
- [native/compile.log](native/compile.log) 为官方 WXML/WXSS 独立语法编译成功，不能代替原生实操。[原生逐页记录](native/README.md) 单列老板/牙医、D01–D05、截图、工具响应和 SQL 回读。
- 实际重启隔离服务：旧 PID **15421** 已验证命令、数据库及监听端口后正常停止，新 PID **19052**，仍连接同一 `loopbase_wp51_20261022`。全新老板/牙医会话验证全部事实与快照相同、关闭权限仍生效，见 `runtime-stop.log`、`runtime-new-pid.log`、`runtime-before-restart.log`、`runtime-after-restart.log`、[runtime-verify.log](runtime-verify.log)。

## 可复核命令

以下均在 WSL 仓库 `/mnt/d/Project/LoopBase` 执行；全量脚本检查专用 PG、具体 IT 发现范围及报告，未把缺 PG 或漏跑当通过。

```bash
bash scripts/backend-pg-tests.sh
node notes/wp5-1-evidence/point-page-check.cjs
node notes/first-flow-evidence/patient-page-check.cjs
node notes/t10-evidence/t10-miniapp-page-state-check.js
node notes/t7-evidence/t7-miniapp-state-check.js
```

打包使用 `mvn -ntp -DskipTests package`，见 `package.log`，只证明打包，不另计测试。隔离服务使用本批 jar、端口 18911、fake 微信和空配置导入，数据库 `loopbase_wp51_20261022`；没迁移或重置开发库、旧首流演示库或其他项目。

`runtime-check.cjs` 的 `seed`、`prepare-d02` 均有一次性前置断言，已经执行，**不要对保留的演示库重复 seed**。`snapshot`、`verify` 为持久化比对，`dentist-write-check` 验证伪造写返回 403。脚本不归档 token。`stop-isolated-runtime.sh PID` 只允许经命令及端口核对的本批 fake JVM，不是通用进程清理器。

## H / C 逐项追踪

下表方法均位于 [ClinicPointIT](../../backend/src/test/java/com/loopbase/channel/clinic/ClinicPointIT.java)，除注明外最终结果都在 `full-gate-final.log`；名称是实际方法，不是另计的测试数量。参数化方法的各执行行合计为 43。

| 用例 | 实际方法或证据 | 主要断言 |
|---|---|---|
| H01 | `ownerRegistersBothRecipientsAsOneItemAndReadsPersistentBalances` | 一事项两条目，20/10，消费者 0，两入口同事项 |
| H02 / H05 | `optionalLevelsAndStrictIntegerInputDoNotCreateSkippedAccounts` | 可只填一级；跳过不开户；零、小数、负数、非数字、溢出、全空拒绝 |
| H03 / H04 / H10 | `sameOperationReplaysButExplicitNewRewardsAndCorrectedRelationsKeepSeparateFacts`；C01/C02 | 重放相同、换载荷/动作冲突、新奖独立、纠正链不迁移旧奖、另扣原人 |
| H06 / H07 | `correctionsAppendReasonsAndPreserveOriginalRewardAndNonnegativeBalance` | 20→30→25；余额不足/空原因零变化；原奖仍 20，调整互查，恰好扣完为 0 |
| H08 / H09 | `historicalAddAndOriginalRewardLinksKeepOnlyKnownFacts`；H14 | 历史未兑现 ADD 标记/原因，不要求原奖；跨人/非奖励/跨诊所关联拒绝 |
| H11 | `paginationPreservesEverySeparateRewardAndIntegerOverflowRollsBack`；H02 | 53 笔分页 50+3 无重漏；只读 0 不开户；最大余额精确，越界回滚 |
| H12 | `platformAndMemberScopesAndForgedContextsCannotUseClinicPoints`；C05 | 无会话、平台/管理员/MEMBER/受限和伪造上下文拒绝；自然过期不返回原结果 |
| H13 | `dentistViewSwitchNeverAllowsWritesOrLeaksItsAudit`；C06 | 默认拒读，开启只读，任何写/设置历史仍拒绝，关闭再拒读，设置经过保留 |
| H14 | `samePlatformIdentityInTwoClinicsHasIndependentBalancesAndNoCrossScopeDetails` | 同身份两患者，各自补加/获奖后 45/17；历史独立，双向事项来源和跨对象写拒绝 |
| H15 | `failureDuringTwoRecipientSaveRollsBackEveryAccountEntryAndOperation` | 第二级/来源/结果注入失败；新旧账户、条目及操作整体回滚，原操作可恢复成功 |
| H16 | `runtime-check.cjs snapshot/verify`，`native/db-readback.json` | 新 JVM/全新会话；余额=delta 和，来源/原因/原奖/设置全量深比较相同 |
| C01 | `realConcurrentRetriesHaveOneResultAndDistinctOperationsAreNotMerged` | 同 ID 同/异载荷真实等待；一事项或一成功一冲突 |
| C02 | `independentConcurrentAddsAndDeductionsReadLatestAccount`；`overlappingTwoLevelAccountsUseStableOrderAcrossDifferentSourceChains` | 首次账户独立奖 20+30；重叠二级账户稳定锁序，无丢更新/死锁 |
| C03 | 上述并发方法；`addAndDeductReadTheLatestBalanceInBothOrders` | 两扣只一成功；加扣两序按最新余额，守恒非负 |
| C04 | `referralCorrectionAndRewardHaveLegalCommitOrder` | 纠正先提交旧核对拒绝；奖励先提交旧奖保留，之后仍可原操作重放 |
| C05 | `ownerLifecycleAndRewardCommitInEitherLegalOrder`；`expiryWhileWaitingOnSourceSessionRejectsNewWritesAndSuccessfulReplays` | 转让/停诊/退出 × 两序 × 奖励/调整；等待会话锁时自然过期 × 新写/重放 × 奖励/调整，入口有效、锁等待及到期均实际确认 |
| C06 | `permissionCloseAndRevocationRetainFactsButRejectLaterReads`；`pointSettingAndOwnerTransferHaveEitherLegalCommitOrder` | 未提交关闭/撤权前读合法，提交后拒绝；设置/转让两序旧老板不能写 |
| C07 | `actorMayBeRecipientAndCurrentPhoneChangeDoesNotRewriteRewardSnapshot`；既有 `ClinicPatientIT` 合并保护及操作者 FK 交错；`MergeIT.conflictFreeMergeSucceeds` | 操作人兼领取人、换号快照不改、已有资料合并拒绝、无资料正例继续；相关既有类本轮全量运行 |

并发采用真实生产服务事务、闩锁和 `pg_blocking_pids` 观测。粗粒度 grant 锁形成的顺序如实保留；没有绕开生产锁追求并发数字。独立的数据库约束测试 `databaseRejectsRewardWithoutLevelAndRewardWithoutConsumer` 明确拦截 NULL 层级/缺消费者；迁移 inventory 精确更新为 V1–V5 / 16 表，未放宽旧检查。

## U / D 与失败反例

`point-page-check.cjs` 实际载入正式 Page 和 request 模块，控制真实 handler 回调边界，不把原型内存或自造业务函数当实现测试。

| 用例 | 实际证据 |
|---|---|
| U01 | 调整/原奖/来源返回、重复“新增另一笔”后可返回原患者；来源列表按实际条目显示单独一级/单独二级/两级领取人和精确数量；D01/D05 原生明细、筛选、底部保存取消截图 |
| U02 | 非法输入/必填原因不发请求、服务错误保留；H/C 推荐变化拒绝；D02 实际错误与取消零记录 |
| U03 | 保存防重、丢回包同 ID/原载荷、成功后详情失败只 GET、跨患者进入时恢复原患者、设置提交恢复 |
| U04 | 旧代次同 token 401、换身份迟到成功、返回/隐藏/新流程使旧回包无效；未提交调整恢复重新读余额并重算预览 |
| U05 | 牙医只读；恢复前台重新鉴权，拒绝后清余额/来源/条目/表单；D03 原生开关两次变更 |
| U06 | 新 Point 页没有 timer/retry 调度器；未虚造 timer 用例，既有 T7 的已排定 timer 所有权回归本轮通过 |
| D01–D05 | 见 [native/README.md](native/README.md)，与 HTTP/Node 证据分开，不将一次工具调用计为一项测试 |

有效缺保护反例：`negative-controls.py` 的四次真实断言失败分别去掉幂等、余额保护、奖励事务、推荐核对；见 `negative-controls.log` 和 `unsafe-{replay,insufficient,atomicity,relation}.log`。生产文件逐字节还原 SHA256 **732b55904074b734b082247da2b3a6efd6c5aefa746e6a72eb66422e899b884a**，之后最终门禁重新编译且通过。`POINT_UNSAFE_FLOW=1` 只在内存去掉 Page `_owns`，`unsafe-page.log` 在迟到 401 清当前 token 的断言失败，磁盘源码不修改。

先失败再修复还包括：`initial-red.log` 奖励 404、`adjustment-red.log` 调整 404；`schema-red.log` 缺层级约束；`page-red.log` 未知提交患者抬头错位；`page-navigation-red.log` 连续新奖返回困住；`page-resume-red.log` 未提交调整恢复没有读余额。对应修复均进入当前源码，首轮页面 10 组绿灯；P2 修复后最终为下述 11 组。

必须区分的校准：早期 `point-suite.log` / `point-suite-green.log` 为测试新老板缺凭证或错误凭证列名，`full-gate-inventory-red.log` 是旧迁移 inventory 未同步；不是业务反例。V5 尚未提交、未部署时补约束，仅对无其他连接的 `loopbase_test` 执行受保护 schema reset，见 `reset-test-schema.sql` / `test-schema-reset.log`；开发库和演示库均未重置。

独立首轮审查发现消费者奖励列表未展示实际领取人和数量，见计划第 29 行及原生旧截图 07。补充 `source-list-red.log` 后，现按事项 `entries` 生成实际领取人/数量，模板逐条显示，不将完整推荐链等同本次奖励。该回归同时覆盖只奖一级、只奖二级、两级和 64 位整数原值。首次映射误作用于调整结果被既有 handler 立即拦截（`source-list-fix-calibration.log`），已限定奖励事项后全部 11 组通过。未改后端/数据库，未重跑未变化的 243 项；独立验收续轮检查最终 UI 证据。

## 结论边界

实施作者依据上述结果申请独立本地 Task 验收，不自批 PASS、不更新计划 checkbox/dashboard。原生关系变更冲突、网络丢回包恢复没有在 SDK 实际注入，使用明确标出的 HTTP/PG/Node 证据。没有真实微信患者授权、真机、公众号通知或生产验收；不把 fake 登录等同真实授权。WP2.2、WP5.2/5.3、预约、消费同步和通用 CRM 未实施。

## 独立最终验收（2026-10-22）

非实现者 `/root/wp51_acceptance`（Codex/Astra，xhigh，非产品经理）对 `41af202 → c741174` 完成完整复审，对 `c741174 → 2d36556` 定向复核，**本地 Task 验收通过，唯一 P2 已关闭**。正式结论见[验收报告](../2026-10-22-wp5-1-acceptance.md)。

验收者实际 WSL 重跑 Point 整类 43 项，失败/错误/跳过均 0；独立内存缺保护迟到 401 反例实际失败，正式版本通过；最终重新跑 Point 11 组、患者 11 组、T10/T7 均通过。后端自首轮未改，243 项全量引用作者原最终日志，不声称重跑或累加。初轮和最终的 `independent-*` 日志分别保留；最终源码、副本 38 个运行文件、804 个原始响应和只读数据库回读核对见 [independent-final-artifact-audit.json](independent-final-artifact-audit.json)。

验收者未操作 UI、重启服务或改演示数据；原生实操由作者完成，验收者检查原始响应、实际截图和独立 SQL 回读。计划 checkbox/dashboard、真实微信/真机/M5/生产状态不因本报告自动改变。

## Sol/high 第二路复审闭合（2026-10-22）

- 当前修复提交 `603357eff21ae249e3168c25aed0532fd1292669`。SOL-S1/P2 有效字段幂等比较及 SOL-F1/P2 精确原奖导航，均有真实修复前失败与修复后通过日志：`sol-review-idempotency-{red,green}.log`、`sol-review-ui-{red,green}.log`。
- 作者 WSL 全量 [sol-review-full-gate.log](sol-review-full-gate.log)：**244项/17个具体IT，0失败/错误/跳过，Point44**；页面13组、患者11组/T10/T7见 `sol-review-ui-green.log`、`sol-review-{patient,t10,t7}.log`。`sol-review-package.log` 只证明打包；`sol-review-pg-unavailable.log` 是初次PG未运行的环境错误，非业务反例。内存去掉归属守卫的迟到401实际失败见 `sol-review-unsafe-page.log`。
- 非实现者 Standards 独立 [Point44](sol-independent-standards-point.log) 通过、SOL-S1关闭；Spec 独立 [Point页13组](sol-independent-spec-point.log)、[患者页11组](sol-independent-spec-patient.log)、[T10](sol-independent-spec-t10.log)、[T7](sol-independent-spec-t7.log) 通过、SOL-F1关闭，并核对原生截图33/34/35。两轴均为 `gpt-6-sol/high`，完整范围和方法见第二路报告。独立44与作者244不累加；独立者未重复全量或操作DevTools。
- 当前 PointService SHA256：`F7A9805635BF68282E006686387DBB4A0453534867909969A295DCCC945DB77C`；旧732b哈希仅属于前轮。当前fake JVM启动记录为PID2829、原18911/原演示库；[sol-review-runtime-verify.log](sol-review-runtime-verify.log) 新会话深比较旧快照一致，无新增账目。PID仅表示当次启动证据，不保证之后仍存活。
- 当前原生源/副本对照为 [native/sol-review-manifest.json](native/sol-review-manifest.json)，独立67个成功官方响应见 `native/sol-review-session.jsonl`，非67项测试；旧804与旧manifest保持历史原样。最新走查见[原生说明](native/README.md)，未重做整个D01–D05或真机测试。

两位独立审查者结束后由根同步本轮归档，不自称Astra再审，不修改计划checkbox/dashboard或生产状态。
