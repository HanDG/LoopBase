# WP5.3 实现、测试及开发者工具证据

2026-10-25。依据[已审子计划v0.2](../../docs/superpowers/plans/2026-10-25-dental-notifications.md)，起点`d39b726`。根Codex为唯一实现/证据写入者，工具Codex、模型沿会话（未取得具体ID不补造），非产品经理及独立放行者。**当前：独立非作者Astra/xhigh首审发现P2，修复`357d85d`后定向复核PASS，本地Task通过。** [最终独立报告](../2026-10-25-wp5-3-independent-acceptance.md)。以下保留各轮实际计数与证据边界。

用户明确真实公众号发送暂不验收，单独记外部未就绪：已注册、未认证服务号；模板、当前官方能力、收件关联及真机未核验。本期无真实适配器、真实发送、转账、认证支出、发布或部署。

## 交付与实际检查

- V8仅增加business_notice/notice_attempt/notice_action，V1–V7未改；同事务事件接入奖励、调整、申请、取消、实际兑现及数量更正。消息用安全typed facts冻结，不复制来源/自由备注；旧操作重放不补发，兑现合并一条。三表都有当前实际调用方。
- 内核OutboundSender端口、channel有限fake及platform装配；默认禁用真实通道，fake与真实微信配置禁止混用。领取持久化后才在锁外调用；失败不回滚业务，未知/领取后崩溃不自动重发；老板核实重试/另行联系均防重、保留经过。
- 客户通知/老板通知情况分区、受保护最新记录入口、OWNER联系/重试及未知结果可见恢复；本人/老板登录受限回跳。实际消费的诊所列表/select-tenant及OWNER通知→旧Point页精确scope，不做全站ID重构。铃铛仍只数真实OPEN申请。
- WSL `bash scripts/backend-pg-tests.sh`：作者完整 **720/0失败/0错误/0跳过，22具体IT防漏通过**，见[完整门禁](backend-accepted-full.log)。该次NotificationIT为34项；随后补充9项真实锁等待/老板转让两序/写账派发压力反例，单独运行当前NotificationIT **43/0/0/0**，见[扩展定向](notification-expanded.log)。两次数量有重叠，不能相加称763项，也不冒称已运行当前729项完整集合。
- [新旧Page/真实HTTP精度/登录回跳/T7/T10回归](pages-final.log)、[执行入口](run-pages.sh)通过；[移除owns负对照](notice-ownership-negative.log)按预期exit1，未改生产源码。新Page有40组同token POST边界及上下文GET旧回包检查，旧PC harness包含动作前已排timer、动作前在途及同token新流程反例。
- [冻结Java期限负对照](clock-negative-summary.log)在/tmp复制源码中由实际HTTP/状态断言失败，仓库登录业务源码不改。[定向诊断](clock-diagnosis.md)记录时钟用例夹具修正与证据边界。

### 首轮失败与修复边界

[首红](first-red.log)为新增本人通知HTTP入口缺失（2项失败）；[首绿](first-green.log)2项通过。扩展首跑[core-tests.log](core-tests.log)有4处新夹具路径/枚举/预期字段错误，修正后[core-rerun](core-rerun.log)28项通过。后续私有claim探针先误对Spring代理调用、再遇泛型反射重载误选，均为测试写法问题；改为明确Object类型的实际AOP target，[notification-final](notification-final.log)34项及扩展43项通过。

[首全量](backend-full-initial.log)遇缓存Spring上下文默认保留空闲连接、与三套保留DevTools服务共同耗尽PG连接；测试基类设置minIdle0/max6并禁测试自动派发，旧运行服务未停。[第二轮](backend-full-rerun.log)712项仅旧clock用例1失败、无连接错误；[中间全量](backend-final-full.log)716项仅私有反射探针1错误；最终720项完整门禁通过，不隐藏失败或当作已过证据。

旧clock用例使用固定Java睡眠却未证明数据库已过期，独立只读诊断者`/root/wp53_clock_diagnosis`给出定向建议，不担任最终验收。根只修夹具：原期限保持不变，真实锁等待后同连接确认DB已过期再放锁，30秒单调超时，每段状态/失败数立即断言，原HTTP/审计断言保留。两轮clock-and-notices日志中的不同失败没有混写；具体宿主时钟异常来源未确认。

新登录链harness暴露OWNER通知进入旧Point页时首个notice-context被旧guard挡住，已在窄首读接缝修复并验证；不是修改鉴权。Native脚本曾有未匹配selector、cmd的`&`参数引用、DevTools将null表示为`{}`的断言差异，均按实际返回修正并从已保存状态继续，不重复已完成业务，不把这些工具/夹具错误报成产品缺陷。

## 官方DevTools原生实操

仅本地隔离fake项目。官方`wechatide -c Codex` CLI的真实tap/input/navigation/getData/screenshot；不用setData/callMethod/注入token或伪造业务成功。确认弹窗mock确认后在finally恢复；可控500是mock阻断原HTTP，不伪称实际“已保存但回包丢失”，后者防重由真实HTTP原op重放验证。账号和材料均为本地合成，日志不读取登录token存储。

| 计划组 | 实际原生证据及结果 |
|---|---|
| D01/D02 | [walk-first-rerun](native/walk-first-rerun.log)：A/B授权→老板表单双级奖励→各见本人正文→旧链接看明细→A申请60→老板同request1通知→实际30→客户一条合并消息，余额70/余量30。01–04截图 |
| D03 | [walk-changes](native/walk-changes.log)完成取消；[resume](native/walk-changes-resume.log)完成30→20；[finish](native/walk-changes-finish.log)完成无申请10、新申请60、旧更正20→40。旧申请不重开，客户分清旧request1与新request2不足；05–07截图 |
| D04 | [unknown](native/walk-unknown.log)：真实fake-provider UNKNOWN、不自动重试、核实依据、retry500当前页原op核对、联系后仍UNKNOWN；[failed](native/walk-failed.log)：真实fake REJECTED、contact500原op核对、联系后仍FAILED；[blocked](native/walk-blocked.log)：禁用通道0尝试、联系后仍BLOCKED。08–13截图 |
| D05 | [access前半](native/walk-access.log)及[续走](native/walk-access-resume.log)：最终源码OWNER通知→Point明细、客户注销→通知深链→授权回原消息、错人/跨诊所拒绝、D拒绝、双方空栈返回；14–17截图。[pagination](native/walk-pagination.log)：真实50+3分页及返回恢复，B准确大整数、A独立9条；18–21截图 |
| D06 | [walk-restarted](native/walk-restarted.log)：同库同jar重启、新登录、旧正文保持100而当前53、联系/申请不变；22–23截图。[静态配对快照](native/snapshot-verified.log)12业务表全行SHA/数量及余额逐字一致 |
| 额外待发重启证明 | 调度暂停后经真实OWNER API显式重试既有FAILED通知11，持久PENDING；重启启用派发只增加1次fake attempt，保留原FAILED尝试，不增加业务/通知，原账/申请/兑现hash不变。[before](native/pending-before.log)/[after](native/pending-after.log)/[摘要](native/pending-after.json)；这是静态快照之后的明确通知管理操作，未改写原快照 |

分页52笔是[实际HTTP准备](native-pagination.log)，不是52次原生表单。包含一笔`9007199254740993`，B最终`9007199254741144`，A53/申请60不变。最终64条notice，额外待发重启后65条attempt/5条action；之前静态重启时为64/64/4，数量变化来源明确。61笔账分录/63笔业务操作/2笔兑现/2笔申请，旧已结束1、新OPEN1。

### 运行资源与源码校准

- 独立数据库`loopbase_wp53_20261025`、端口18953；当前进程PID由`/tmp/loopbase-wp53-native.pid`核实，只重启commandline匹配本任务jar/properties的进程。WP3.2/18932及WP5.2/18952的进程和库保留，WP2.2资源未操作。
- jar `/tmp/loopbase-wp53-build-20261025/target/loopbase-backend-0.0.1-SNAPSHOT.jar`；[比对](native/jar-verified.log)174编译类/迁移逐字匹配，SHA256 `b95c96c4024dd7744fa7bb74d3a45ffa56d5958948bac0c3c12b0b3e6665f181`。
- 两项目绝对路径见[projects](native/projects.json)，均从当前miniapp独立复制，config仅在副本内启用fake/隔离地址。最终[manifest](native/source-manifest.json)/[核对](native/source-verified.log)：60源码+120副本匹配。最后同步只涉及notices/points，之后D05/D06验证最终版本；初始准备manifest不是最终运行证明。
- 已实际查看01/07/08/14/19/23原生截图，未逐像素检查全部截图；08中的恢复入口位于首屏下方，可达性由实际点击及WXML检查证明，不冒称首屏可见。当前官方CLI viewport动作不提供设备resize；390逻辑视口可见检查，**320原生/有效scrollWidth与真机未验证**，U10保留此边界，不将Node/静态WXML当真机，不虚报全设备PASS。

## 55组追踪（测试名集合不是JUnit数量）

| 计划组 | 主要证据定位 |
|---|---|
| H01/H02/H10 | NotificationIT dualRewards/savedAdjustment/secondRecipientNoticeFailure/finalSourceExpiry；原PointExchangeIT旧操作重放/迁移；首红及定向/全量日志 |
| H03/H04/H05 | NotificationIT savedAdjustment/ownerApplication/cancelOnlyRemainder；原ClinicPointIT历史补加；D01–04 |
| H06/H07/H08/H09 | NotificationIT partialFullUnlinked/correction/delayedHistory；PointExchangeIT结束/新旧申请边界；D02/D03/D06 |
| H11/H12/H13/H14/H15/H16 | NotificationIT providerRunsOnlyAfterCommit/lostQualification/configuredDisabled/unknownNeedsExplicitVerification/contactEndsFollowup；D04真实fake三态 |
| H17/H18/H19 | NotificationIT customerCannotRead/strictFieldsPrivateCaching/paginationAndLargeIds；notice-entry-check实际HTTP JSON；D01/D05及大整数截图 |
| H20/H21 | NotificationIT pagination/strictFields；notice-page/entry harness；原生50+3及保护入口 |
| H22/H23/H24 | V7→V8历史零补发/精确表清单，NotificationConfigTest及ArchUnit，原设置/登记/关系纠正回归；注册本身不产通知 |
| C01/C03/C04/C05 | NotificationIT twoWorkers/crashAfterClaim/acceptedProviderResultCommitFailure/interruptedAttempt；额外PENDING进程重启证据 |
| C02/C06/C10 | NotificationIT pendingEventIsInvisible/concurrentContactVersionConflict/finalContactSourceExpiry；同op回放与版本冲突；原事务最终屏障 |
| C07 | NotificationIT actualOwnerTransferAndDispatchBothOrders：实际RoleService转让、PG真实等待与已领取外部调用两序，冻结收件对象 |
| C08/C09/C12 | NotificationIT qualificationChangeAfterCandidateReadBlocksClaim/lostQualification（身份/手机/凭证/proof/link/tenant）；当前私有scope/跨人跨租户GET；原PointExchangeIT/ClinicPointIT PatientMergeGuard合并拒绝仍有效，不为测试放开合并 |
| C11 | NotificationIT concurrentLedgerWritesAndDispatch及两worker/转让/资格变化配对交错；源服务原有Point并发回归 |
| U01/U02/U03/U04 | notice-page-check及WXML祖先可见核对；D01–05实际按钮/取消/原op恢复/返回 |
| U05/U06 | 新Page40同token POST边界、旧GET回包、去owns负例；T7/T10已排timer及在途反例；新通知页无timer |
| U07/U08/U09 | notice-entry-check实际HTTP诊所JSON（自动/手选/select-tenant）、MEMBER授权回跳、OWNER→Point规范scope；D05 |
| U10 | 当前390截图、分区及长整数观察；320原生/真机未执行，明确保留 |
| D01–D06/R01 | 上表原生日志、快照/源码/jar；完整后端门禁及新旧Page检查，无独立结论前不自报Task PASS |
| E01/E02 | 用户明确本期不验收真实发送，外部未就绪；不调用真实公众号、不做收费认证/真机替代证明 |

独立验收时以实际固定提交和源文件为准；作者全量720与后续43定向分别核对，不把计划PASS、模拟受理或静态审查说成真实公众号送达/诊所试用/身份M5/生产GO。

## 独立发现后的角色资格修复

独立非作者`/root/wp53_implementation_acceptance`（Astra/xhigh）在`e994f92`实际重跑[完整729项/22IT](independent/backend-full.log)、[页面回归](independent/pages.log)通过，但[新增真实撤权反例](independent/role-revoked-red.log)证明：MEMBER已停用、旧GET401，待发通知仍受理。首轮判待修复，不能以原有绿测代替该反例。[独立报告](../2026-10-25-wp5-3-independent-acceptance.md)。

根仅在claim已有锁前缀增加当前ACTIVE MEMBER检查；不改业务账及状态机。新增真实REVOKE/RESTORE、显式重试、旧token不复活、实际撤权与领取两序/真实锁等待、已领取外部调用不可撤回边界。[作者NotificationIT46项](role-fix-green.log)零失败/错误/跳过，不冒称已跑当前732项全量。

修复后重新打包并只重启本任务服务。[当前jar比对](native/role-fix-jar-verified.log)174编译类/迁移匹配，SHA256 `be0dcbfe4a42fbe5fc9e23f1720178105509cdc56b16aa4b3930581dbd3ad4a7`；前述旧jar校准仍为首轮历史证据。小程序代码未变，60/120副本manifest继续适用。[原生复走](native/walk-role-fix.log)：API明确准备A补加1及REVOKE，原生老板详情BLOCKED/零attempt，仍停用时显式重试保持BLOCKED/零attempt，API RESTORE不自动发送，再原生显式重试只有一次模拟受理。已查看24/25截图，累计归档25张。

追加实操是原静态快照之后的明确业务操作：A53→54、申请60不变，B余额不变；notice65/attempt66/action7（两次显式重试，一次被阻止、一次受理）。[新增快照](native/snapshot-role-fix.json)独立命名，不覆盖先前重启配对材料。真实公众号及320原生/真机边界不变。

原独立者随后对固定修复提交定向复核：[独立46项](independent/role-fix-notification.log)全过，[首审原反例＋当前源码](independent/role-original-probe-green.log)1项通过、BLOCKED/零attempt；[临时副本仅移除检查](independent/role-fix-negative.log)4项预期3失败、领取先行仍通过。独立核对新jar并查看24/25截图，确认P2关闭、结合首审本地Task PASS；未重做原生点击或重复完整729门禁，外部边界保留。
