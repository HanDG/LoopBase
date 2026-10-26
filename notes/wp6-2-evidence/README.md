# WP6.2 实现与验收证据

2026-10-26。起点`e50c523d4d6db944098b6a2ed75e970f9844e511`，根Codex为唯一实现/证据写入者，工具Codex，模型沿会话（具体ID未取得不补造）。按[已审v0.2计划](../../docs/superpowers/plans/2026-10-26-dental-visit-plans.md)实施。作者测试及官方DevTools实操后停写，全新非作者`/root/wp62_implementation_acceptance`（Codex/gpt-6-astra/xhigh）已完成**独立本地Task PASS，无未闭合实质问题**：[最终报告](../2026-10-26-wp6-2-independent-acceptance.md)。不表示真实送达或生产放行。

真实公众号发送按用户要求暂不验收，已注册未认证服务号的能力/模板/关联/送达单列外部未就绪。具体来诊内容须诊所认可，中性演练数据不作为临床规则；真机/试用/生产未放行。

## 改动与证据入口

- V10新增模板、个人计划、稳定步骤、操作经过、提醒任务5表，27→32表，旧V1–V9保持。个人快照独立、可删中间无史未完成步骤、实际完成与到诊分别记录，跨计划/单次预约并存，每计划最多一笔BOOKED。
- 到期任务和发送领取均核对当前资格/预约版本；取消、改约、到诊、未到诊停止旧任务及旧待发送消息。provider锁外调用，晚回包不复活联系待办；UNKNOWN不自动重试。无生产调时接口。
- 复用原预约和通知页面，新计划页面提供模板/个人计划、未来步骤、独立完成表单、折叠历史和原op恢复。所有标识及版本保持十进制字符串，诊所两角色和客户本人边界保留。

## WSL测试（计数互有包含，不能相加）

环境：Ubuntu-Hermes、JDK17、Node22、`loopbase-pg:55432/loopbase_test`，共享DB串行。正式全量命令`bash scripts/backend-pg-tests.sh`，最终[完整日志](backend-full.log)：**818 tests / 0 failures / 0 errors / 0 skipped**，24具体IT逐类防漏均实际执行；包括VisitPlanIT48、ReminderPolicyTest1、原预约/Point/兑换/通知/身份及ArchUnit。最后的界面文案修正不改后端，运行jar与最终编译产物仍逐项一致。

- 初始[真实红例](first-red.log)2/2失败（新路由404）；[首绿](first-green.log)2/0/0/0。
- 扩展[真实失败](expanded-rerun.log)16/1/0/0发现取消旧FAILED提醒后仍挂联系待办；修复失效及晚回包条件，[核心](core-green.log)62全过、[扩展](expanded-green.log)85全过；后续[并发/升级](concurrency-upgrade.log)49全过，均是最终818的前序子集。
- 中间编译缺throws/显式旧构造器，以及非法DISABLED身份夹具已纠正，保留对应first/expanded-full日志，区分测试夹具错误和产品问题；不伪称首次全绿。
- [Page最终复跑](pages-final.log)：`bash notes/wp6-2-evidence/run-pages.sh`，新旧Page/T7/T10全部通过；五种写表单×网络/500/本地清理失败、125个同token在途POST边界、旧GET、409草稿、当前WXML核对入口及真实HTTP大ID链。未知计划预约已在服务器提交时必须仍能恢复原op：[修前失败](plan-page-recovery-red.log)，prepareBook修复后通过。
- [领取负对照](reminder-claim-negative.log)：独立临时源码副本只去掉领取阶段预约核验，1/1失败/0错误，真实产生不应发生的provider调用；[独立结果核验](reminder-negative-verified.json)。包装脚本曾因shell变量引号导致退出检查错误，已直接核对JUnit真实失败，不能将包装错误当负例成功。共享源码未改。
- [流程所有权负对照](ownership-negative.log)：仅当前Node进程去owns后失败，源码未改。
- 截图复核发现已约当前步骤仍称“尚未预约”，[修前](booked-label-red.log)与[修后](booked-label-green.log)实际WXML表达式回归覆盖当前步/调整预览/原约属于旧步/无预约。最终Page复跑包含此项；原截图27保留，修后30–32。

## 官方开发者工具实操

官方`wechatide.cmd -c Codex`，实际tap/input/picker/checkbox/导航/getData/截图，详见[native/session.jsonl](native/session.jsonl)、各`walk-*.ps1/.log`和01–32截图。没有setData/callMethod/token注入；确认弹窗只用作用域受限showModal模拟确认并finally恢复。静态wx.request500拦截不发送原请求，不冒称原生已提交丢回包；后端同op和Node已提交恢复分别验证。

专用DB`loopbase_wp62_20261026`、端口18962，仅本轮两个自有临时项目，旧任务运行资源保持。初始化仅fake工作人员与真实API两份客户基本资料；模板/计划/开放范围/预约/状态/通知操作都由实际UI建立，第三份资料经本人授权及姓名表单建立。

| 计划用例 | 实际路径与证据 |
|---|---|
| D01 | `walk-template`、`walk-personal-plans`：公共模板四步、个人v1/空白双计划、公共改v2，牙医关闭Point仍可看旧个人快照。01–03 |
| D02 | `walk-bookings`：本人首页两个未约预览、完整未来计划，两计划和单次同一时间并存，计划时长60/30分钟。04–06 |
| D03 | `walk-progress`：预约事实到诊实际10/25、独立完成再推进；另一计划不变；仍BOOKED时明确提示原约占用。07–09 |
| D04 | `walk-progress`、`walk-recovery-and-rebook`：删C保留D稳定ID，原已完成/快照不变；个人时长55、旧约60；临近预约不建24h任务、时间过不自动未到诊，人工记录后重约；500原op恢复。10–14 |
| D05 | `walk-reminders`、`walk-unknown`、`walk-owner-and-privacy`：单次到期一次受理；取消停止、改约旧due不发/新due一次受理；安全通知最新链接；UNKNOWN业务保留、老板核实一次重试及联系保留经过，D无老板管理权限，错人/跨诊所404。15–25 |
| D06 | `walk-restart-read`：同库同jar重启，新登录读个人实际完成/原v1四步快照/旧消息最新链接/UNKNOWN两次尝试和两项处理；`walk-booked-label`修后复核。26–32；20表前后快照及运行包/副本manifest见下 |

提醒时间演练使用外置[ClockLauncher.java](native/ClockLauncher.java)，强制检查专用fake DB及两fake模式，只替换ReminderClock的扫描/领取now，测试时间文件`/tmp/loopbase-wp62-reminder-time`。预约保存时间、授权/session最终屏障、真实系统时钟保持数据库实际值；无SQL修改预约事实、无生产调时入口，launcher不在应用jar。正好24h的保存策略由policy±1ns及PG任务测试另证，原生假时不代替真实DB边界。

开发者工具两次`simulator_open_page`后automator超时，未授权/未写业务；当前页读取初始化后用已有`automation_navigate`恢复。同副本热编译修文案后需重新登录，保留expired-first日志。失败不当通过，后续完整walk-unknown和label复核通过。最终主项目为`c443d16d`，初始实操副本`f66ecae3`；两者68个最终源码文件逐字匹配，保留初始manifest作历史证据。

最终[snapshot-before](native/snapshot-before.json)/[snapshot-after](native/snapshot-after.json)：20业务表数量及逐行SHA完全一致，含1模板、2计划、5步、8计划操作、7预约、7提醒任务、13通知、14尝试、2处理，Point/兑换均0；迁移10。登录/授权会话不列入业务快照。重启不重建任务/消息、不重试UNKNOWN。[runtime-verification](native/runtime-verification.json)：184生产class/迁移条目与最终编译产物一致，68源码×2副本匹配、launcher在jar外。[snapshot-compare](native/snapshot-compare.log)。

根实际查看01/04/06/08/10/16/18及19/23/27/30–32等关键截图，非宣称全部像素或全部设备验收；390原生展示与滚动可达，320原生有效宽度测量/真机未验。

## 63组计划覆盖追踪

不是63项JUnit之和；以下是需求分组与实际证据的映射，E组明确未验。详细断言以VisitPlanIT命名方法、Page harness及原始日志为准；独立代理还须检查覆盖真实性与遗漏。

| 组 | 主要证据 |
|---|---|
| H01–H05 | VisitPlanIT模板空/建立/权限/参数/改版/中间删步及个人快照，D01/D04；表单U02–U04 |
| H06–H10 | actualCompletionDrivesOnlyThisPlan、completedStepActualDateOverridesExpectedAndCannotSkip、explicitFirstDateAndLeapDayAreEstimatesOnly、completionRequiresConfirmationAndChronologyButDoesNotStartNewCycle、completingWithBookedDoesNotFinishOrRebindAppointment；D03 |
| H11–H16 | perPlanSingleBookedAndUnplannedVisitsRemainIndependent、modifyingBookedStepReferenceDoesNotChangeSnapshotOrReminder、memberAndCrossClinicCannotReadOrModifyOthersPlan、sameOperationConcurrentReplayCreatesOnePlan，原AppointmentIT37；D02/D04/错人404及Page表单 |
| H17–H24 | ReminderPolicyTest、shortNewBookingHasResultButNoReminder、dueScanGeneratesOneSafeNoticeThenClaimSendsOnce、reminderClaimRechecksStartAfterEventWasAlreadyQueued、taskAfterAppointmentStartsIsSkippedWithoutMessage、rescheduleReplacesTaskAndNeverAltersPlanProgress、independentTasksAndNoticeSourcesHaveRealConstraints、reminderDispatchRequiresEveryCurrentQualification、failedOldReminderCannotBeRetriedOrKeepContactTodoAfterCancel；D05 |
| H25–H28 | planOperationFailureRollsBackAllPersonalRows、failedReminderEventLeavesWaitingTaskForAnotherScan、finalSessionLockWaitThenExpiryRollsBackPlanAndAudit、v9UpgradeOnlyBackfillsEligibleFutureTasksWithoutMessages、planHistoryAndListPageAcrossFiftyAreStableAndPrivate、unsafeIdsAndVersionsAreStringsInActualHttp、unknownFieldsAndEmptyOrOverflowDatesAreRejected；迁移IT9/全量/大IDPage |
| C01–C04 | templateCopyAndEditUseOneVersionInBothOrders、deletionAndBookingAreSerializedInBothOrders、sameOperationConcurrentReplayCreatesOnePlan、concurrentDifferentOperationsCannotCreateSecondPlanBooking，原AppointmentIT两序；预约与完成/修改关联断言 |
| C05–C08 | dueScanGeneratesOneSafeNoticeThenClaimSendsOnce、failedReminderEventLeavesWaitingTaskForAnotherScan、pendingReminderIsStoppedOnCancellation、oldUnknownResultCannotRestoreContactTodoAfterAppointmentChanged、ownerRetryAndCancelUseAppointmentBeforeNoticeInBothOrders，原NotificationIT46及领取负对照；D05/D06 |
| C09–C11 | finalSessionLockWaitThenExpiryRollsBackPlanAndAudit实际等待后过期、7资格参数化、既有身份/PatientMergeGuard/预约撤权与转让两序全量；新流程共用VisitAccess前缀 |
| C12–C14 | mixedPlanAppointmentPointAndDispatchPressureHasNoLockInversion（4 worker）、时间边界/回滚/去领取核验负对照；D06持久恢复 |
| U01–U06 | 预约/未来计划Tab、实际UI 01–14/26–32，五表单/中间删步/取消/409/计划时长Node断言 |
| U07–U10 | plan-page-check、appointment-page-check、home-visit-ownership、T7/T10、新旧通知/身份Page，大ID真实HTTP；无新增页面timer，沿现有timer反例 |
| U11–U12 | 原生15–32 safe/UNKNOWN/权限及滚动；390已演练，320有效测量/真机明确未验 |
| D01–D06/R01 | 上述原生六路径、20表重启快照、184jar条目/68×2副本、最终818及Page/负例 |
| E01–E02 | 外部未就绪/未验：诊所中性模板内容认可，真实公众号认证/模板/关联/送达、真机/试用及320有效测量；本轮无收费/生产放行 |

旧HTTP夹具因本轮真实API测试再生成，已把当前副本放到本目录appointment-id-http/appointment-scope-http，新harness仅引用本期fixture；旧历史证据还原，不覆盖过去验收记录。共享DB测试在交接前全部停止；独立验收可用隔离Maven输出及本轮独立证据目录，避免再生成旧历史文件。

## 独立实现最终验收（非作者）

- 固定原范围`e50c523..08521a2`；续作当前产品提交`abd7fe68686ddb2228d661a430e75c54b9cea879`。外部历史调整后独立git diff确认仅根README多1行，本期产品/测试/计划/证据相同，结论适用于当前产品树。未知未跟踪方向文档未读作授权、未修改或提交。
- 独立完整复跑**818/0/0/0，一次全绿**，24具体IT防漏；完整原始Surefire保留。Page19个正向调用+1流程负例，以及本轮新HTTP大ID fixture再跑计划页通过。
- 独立补充首跑24/1失败/0错误/0跳过：夹具把HTTP认证阶段tenant等待误判为业务已先行。保留原源码/XML/日志，改到clinic_opening业务暂停点，并新增实测认证锁探针；修正后**25/0/0/0**。产品未改，不能把夹具失败当产品缺陷，也不能抹去首跑。
- 补充覆盖计划修改/完成/预约、6种预约变更/领取交错、双扫描、同op、52项模板分页、同计划终态与重约、开放设置及真实MEMBER撤权两序。隔离去NoticeService领取核验负例1/1预期失败，原XML明确不应发生的outboundSender.send；首版结果解析器匹配名称有误，修解析不重跑、不冒作产品失败。
- 独立未重新点击DevTools，审核官方日志及亲看08/10/18/19/23/30/31/32，识别18/27为历史。独立184条jar/编译、68源码×2副本、20表当前只读与重启归档均一致。所有测试进程已停，共享loopbase_test其他连接0，已交回归档。
- [独立原始证据及复跑说明](independent/REPRODUCE.md)。根只接回原报告/原始证据、同步本期状态和本地commit，未再改产品或重跑已通过测试。真实公众号与诊所模板认可、320有效测量/真机/试用边界维持。
- 最终归档包264433字节/108条目，SHA256 `fe02deb9125a648226c97a0c8d45c40613aed3a594d59b3c583a439c557537e8`，来源见[archive-source](independent/archive-source.json)。[最终只读审计](independent/final-audit.json)实际通过：208产品文件内容一致、184编译/迁移条目、68×2原生副本及20表一致。外部历史调整将Windows工作树部分文件换成CRLF；副本按历史原始SHA核对，固定Git blob及当前内容按CRLF规范化比对，不能声称当前工作树原始字节均未变。早期审计断言/空输出保留并在[工具说明](independent/tooling-notes.md)解释，不冒作产品失败；最终归档过程未再跑Maven/Node。
