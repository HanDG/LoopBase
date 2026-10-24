# WP5.2 作者实现与验收证据

2026-10-24；实现起点 `ffa42ca`，依据已通过的 [v0.2 子计划](../../docs/superpowers/plans/2026-10-24-dental-point-redemption.md)。根 Codex 是唯一作者/写入者，不是独立验收者。本文先记录作者执行事实，独立结论另行归档；不改计划 checkbox/dashboard，不放行 WP5.3、真实微信或生产。

## 交付范围

- V7 仅新增申请/实际兑现表并扩展原操作/条目约束，共21业务表；V1–V6原文件未修改。申请不冻结、不扣余额；唯一OPEN；取消只结束余量。
- OWNER人工记录关联/明确不关联兑现与数量更正；复用原账本追加；版本、原始数量、原关联、结束事实和逐次经过保留。结束后更正不重开，不改之后新申请。
- 本人新 GET/写接口从当前 session/proof/link 解析账户；最小DTO。员工查看沿既有开关，只读。原本人摘要2字段/明细8字段保留。
- 两端原生表单、四分区/历史/分页/返回、真实老板铃铛、确认及版本冲突；未知结果只重放原op/原载荷，当前精确scope核对后才恢复最小pending；当前401/403清视图。无新增自动timer。
- 必要的旧客户/Point ID响应、关联/游标和Page消费链改十进制字符串；保留旧数字载荷及历史结果同值重放，不改写数据库旧JSON。scope不使用旧/me已经舍入的数值ID。
- 不存消费/金额/兑换率，不付款、不代发公众号、不实现简报/预约，不改原鉴权准入白名单。

## 作者运行入口与结果

后端/数据库/Node都在 WSL Ubuntu-Hermes、`/mnt/d/Project/LoopBase`、Java17/Node22运行；`loopbase_test`串行。Windows仅官方DevTools及文件/证据审阅。

| 证据 | 实际含义 |
|---|---|
| `first-red.log` → `initial-current.log` | 首个真实HTTP授权申请期望200实际404；实现后2项通过。中间 `first-green.log` 是truncate fixture遗漏新表，已补，不称产品反例 |
| `core-current.log` → `core-rerun.log` | 原21项暴露全兑时先更新A触发OPEN检查，以及外人取消在查范围前先遇无账户409；已改一次SQL原子结束/范围先核对，21项通过 |
| `extended-current.log` / `boundaries-rerun.log` / `concurrency-rerun.log` / `lifecycle-current.log` / `migration-current.log` | 分别54/71/99/120/122次通过；计数是调用次数，**不等于54组计划全部完成**。原 `boundaries-current.log`、`concurrency-current.log` 的失败分别是测试fixture路径、Java测试声明编译错误，未伪称产品缺陷 |
| `final-boundaries.log` / `final-matrix.log` / `complete-matrix.log` | 后续142/151/233次定向通过，逐步增加真实PG交错、排队/末尾真实时钟、两端取消、旧读写/双领取/合并和精确字段白名单 |
| `backend-final-full.log` | 当前最终全量 **684/0失败/0错误/0跳过**，21个具体IT逐类防漏门禁通过；不使用早期501次 `backend-first-full.log` 代替当前结果 |
| `backend-full-before-wait-chain-fix.log` | 684次中零账户并发测试屏障1项失败：PG后一个waiter可排在前一个waiter后，不能要求两者都直接等holder。改为核对专用库两条实际等待链；不是业务修复，全量重跑见最终日志 |
| `backend-negatives.log` + `negative-{association,ended,scope,dto,open}.log` | 临时去关联汇总/结束保护/范围/安全DTO/OPEN检查及测试库唯一索引，对应既有断言均失败；源码按原始字节与SHA恢复，索引恢复后才全量。**`backend-negative-controls.py`会改源码，只供作者串行执行，禁止独立只读者运行** |
| `exchange-page-current.log` / `exchange-unsafe-negative.log` | 实际Page：80组同token POST旧回包、100组GET旧回包、弹窗代次、原op恢复/GET失败、存储失败、scope碰撞、版本冲突保输入、来源分页/铃铛；进程内去owns对照预期失败，不改源码 |
| `id-http.json` + `id-page-current.log` | 实际HTTP JSON相邻大ID：旧/me数值确实碰撞，新scope/客户搜索→资料→Point/条目及cursor逐字保真；不是仅手工造字符串 |
| `pages-compat-current.log` | 10份原 WP2.2/WP3.2/首流/WP5.1/T7/T10 harness；旧timer与旧同token反例仍实际运行。WP5.1两处期望改字符串，T10把新增铃铛请求单独收集，未篡改旧日志 |

可复跑只读Page命令：`node notes/wp5-2-evidence/exchange-page-check.cjs`、`node notes/wp5-2-evidence/id-page-check.cjs`、`bash notes/wp5-2-evidence/run-pages.sh`。后端定向：`cd backend && mvn -ntp test -Dloopbase.postgres.enabled=true -Dtest=PointExchangeIT`；全量：`bash scripts/backend-pg-tests.sh`。都会使用专用测试库，须串行。原生脚本含一次性业务写入，**不能整套无条件重跑**。

## 54组追踪索引

索引列出实际入口，不把一个测试等同整个组合空间。H/C主要是 `backend/src/test/java/com/loopbase/channel/member/PointExchangeIT.java`；原身份/账本由当前全量补充。`Held/ordered`用外层真实PG事务持锁、`pg_blocking_pids`确认后续已排队、再放行，两序各跑；最终自然过期等待数据库真实 `clock_timestamp`，并用完整业务行指纹证实回滚；6个真实SQL触发器失败点在finally删除。

| 组 | 证据入口与边界 |
|---|---|
| H01 | `nonMemberSourcesCannotUseAnyCustomerExchangeEndpoint`、unauthenticated、employeeVisibility；原 MemberAccess/Authorization 全量 |
| H02 | `everyExchangeEndpointRechecksCurrentQualification` 的13种变更×新读/取消；原生 stop/restore；C09/C10 |
| H03 | `anotherCustomerAndClinicCannotReadOrCancel`、非法selector查询、历史requestId过滤外人404；真实JSON scope/Page |
| H04 | `applicationDoesNotFreezeOrDeductBalance`、`zeroBalanceDoesNotOpenAccountAndStaleVersionIsRejected`、只读前后完整指纹 |
| H05 | malformedQuantities 7种、真实相邻大ID/旧数值兼容、原Point边界全量、大整数原生数量；不使用浮点运算 |
| H06 | duplicateOperations、simultaneousApplications、每患者OPEN约束；payload按kind/role/目标/完整有效form比较 |
| H07 | `partialThenFullAndBothHistoriesAgree`；D01/D02 |
| H08 | partialCancellation、ownerCancellation、双方取消并发；原生取消弹窗false/true及老板沟通确认 |
| H09 | partialCancellation旧op重试/新申请、唯一OPEN、已结束目标；D02 |
| H10 | directRedemptionRequiresUnlinkedConfirmationAndCurrentContext；D03默认关联/明确不关联 |
| H11 | zero/stale、failedCorrections/真实触发器失败、数据库跨账户FK、已结束和确认字段检查 |
| H12 | duplicateOperationsReplayButIndependentCashPaymentsDoNotMerge、simultaneousPayments；原op返回旧结果后GET当前 |
| H13 | correctionAddsDifferenceInsteadOfNewRewardOrRedemption、反向/净余额拒绝；D03 |
| H14 | endedRequestNeverReopensOrAltersNewRequest 两种结束、ownerCancellation开放更正至全兑、C06 |
| H15 | oldCorrectionAndNewApplicationOnlyShareBalance、adjustmentsAndUnlinkedCorrections；原生旧结束/新申请 |
| H16 | failedCorrections、same/two-record并发版本；原生缺原因/实际第二设备冲突；方法及关联无修改入口 |
| H17 | adjustmentsAndUnlinkedCorrectionsOnlyChangeInsufficiency；原生独立CASH/OFFSET后B30/P40 |
| H18 | employeeVisibility、closingDentistReadPermission、原生closed/open/read-only/closed及独立本人资格 |
| H19 | historyAndRequestRedemptionLists、endedApplicationLists、原MemberPoint/ClinicPoint全量及原生50+6/返回 |
| H20 | customerProjectionHasNoInternalReasonsOrThirdPartyFacts、customerDtosUseExactFieldWhitelists；各member DTO精确字段/8字段；原生B列表无A哨兵 |
| H21 | owner内部原因及实际前后/人时、request/record各history；取消/结束详情两端可回看 |
| H22 | failureAtEveryWriteStep、finalDatabaseClock、queuedSourceExpires、生命周期撤权；完整业务指纹，不把序列号空洞算半成功 |
| H23 | exact21表/7迁移inventory；databaseConstraints；真实有旧ADD余额/操作/数字JSON结果的V6→V7升级，原行及旧重放字节保留；原reward/setting在当前全量验证 |
| H24 | 摘要B/P持同tenant锁读取、no-store/error、普通GET不写；D06同隔离库重启16表全行哈希及Q/A/P相等 |
| C01 | simultaneousApplications同/异op、independentlyScopedClinics两序、simultaneousZeroAccount两请求真实等待且零开户 |
| C02 | cancellationAndRedemption + bothCancellationRolesAndFullPaymentEndOnlyOnce；MEMBER/OWNER、部分/全兑、两序、旧版本拒绝后明确重读 |
| C03 | simultaneousPayments同op/异op、部分余量/余额及expectedVersion；旧op不重复扣 |
| C04 | existingPointWritesAndNewApplications、oldAdjustmentsAndBothPaymentForms、twoRecipientRewardAndExchange 三种新写×双领取两序 |
| C05 | simultaneousCorrectionsUseBothRecordAndRequestVersions同记录/不同记录；C06 |
| C06 | correctionsAndRequestEndingHaveOnlyVersionedLegalOrders 取消/最后一次兑现×两序；结束后明确新更正仍不重开 |
| C07 | oldCorrectionAndNewApplicationOnlyShareBalance两序；结束后下调数/新申请单独HTTP及原生；余额只影响不足提示 |
| C08 | directPaymentCannotSilentlyIgnoreANewApplication两序；独立旧上下文409，原生显式核对 |
| C09 | memberWritesSerializeWithAccessAndSessionInvalidation 6类×两序；eachNewReadSerializesWithEachQualificationBoundary 6类×4新读×两序；ownerExchangeWrites生命周期3类×2写×两序 |
| C10 | queuedSourceExpires 8入口 + finalDatabaseClock 8入口真实到期；原生停止后401/重新合法进入；服务测试与HTTP过滤器续期分列 |
| C11 | existingMemberReadsAndNewWrites、allExistingMemberReadsSerializeWithPaymentsAndCorrections、adminEnableAudit、mergeAndMemberWrite两序；真实合并触达业务guard拒绝，资料不迁移，交易不半写 |
| C12 | closingDentistReadPermission 4读×两序；newReadViewsNeverObserveHalfOfARecordedPayment + eachNewViewReadsOneCommittedCorrection；原3GET分别兑/更正两序；分页范围非跨设备冻结快照 |
| U01 | Page validation/confirm；D01真实申请表 |
| U02 | actual workbench bell harness及D01/D02原生；读不结束待办 |
| U03 | Page modal/boundary/back；原生双方取消（false不写）/沟通确认 |
| U04 | Page关联上下文409保输入/必须再核对；D03现场默认及明确不关联 |
| U05 | Page净差额预览；D03缺原因/原结束及新申请/实际第二设备旧版本冲突 |
| U06 | Page未知500/已确认POST后GET失败/存储失败/恢复pending；D05模拟500恢复原10及显式核对；已保存丢响应由HTTP同op重放验证 |
| U07 | 80 POST/100 GET同token旧回包矩阵与晚弹窗；原harness返回/切身份/scene/timer；无新增自动timer |
| U08 | 真实JSONscope→Page成员/OWNER相邻大数隔离、无效scope不恢复；原生当前401/403清视图及A/B/乙隔离 |
| U09 | 真实HTTP ID链；原生四分区、50+6、详情返回/精确大数/不足、D只读；超长余额字号已按最终截图校准 |
| U10 | 当前10份原harness全部执行，T7/T10旧timer/旧回包反例未省略 |
| D01 | `native/walk-first.log`、01–03；原生O补加100、A申请60、bell1、阅读不处理、实际30/余额70 |
| D02 | walk-first/second-finish/permissions/access；原生客户取消余量/再申请/全兑、OWNER沟通取消、员工查看开关、同人独立员工/本人、A/B/乙 |
| D03 | walk-second/second-finish/third/conflict-final；原50→30、已结束40→20/新申请20、独立现金30/抵扣10、缺原因/实际版本冲突；初始second工具selector错误仅补最后导航，未重放已保存写 |
| D04 | walk-pagination，15–18/22截图；API先造B大整数/56记录夹具，原生正常B授权/50+6/逐项回看及原路返回。**不是56次原生填表**；390实测，320和有效scrollWidth尚缺 |
| D05 | walk-unknown/access；官方mock request500及showModal结果均finally恢复，无setData/callMethod/注入业务page/storage。原生500拦截未发首个HTTP，不冒称原生已保存丢包；旧网络交错只在Node/HTTP |
| D06 | restart.log、walk-after-restart.log、snapshot-before/after.json/log；新合法会话回读，16表全行哈希/行数/余额/所有Q/A/P逐字相等；当前jar161个编译类/迁移逐字对应；源码55+副本110哈希一致 |
| R01 | backend-final-full.log + 3份当前Page日志 + 新/旧保护反例；实际计数见本次日志末尾 |
| E01 | 真实微信手机号/同意/公众号材料/真机尚未执行；fake/官方DevTools不代表真实微信送达、诊所试用、身份M5或生产GO |

## 原生隔离资源与可复核事实

- 按 [官方 wechatide-skill v0.3.11](C:/Program%20Files%20(x86)/Tencent/微信web开发者工具/resources/app.asar.unpacked/wechatide-skill/SKILL.md) 的 initializer/automator 执行；本会话门禁 `equal`、登录未过期、CLI不要求令牌。个人开发者登录信息不归档；全部患者/诊所/手机号为隔离虚构材料。
- 新库 `loopbase_wp52_20261024`、18952、独立 `/tmp/loopbase-wp52-build-20261024` jar。启动PID36093；只核实该路径/属性后重启为40759。旧WP3.2 PID28767/18932/库原样保留，未动旧WP2.2资源。
- `native/projects.json` 是当前两个独立临时项目；`projects-at-first.json` 等保留旧轮次；stage1排版连行截图只是发现过程，最终 `source-manifest.json`、`source-verified.log`、22为修正后源码/截图。大数截图15的一位换行已修正为长数字小字号22；不把旧截图冒称最终视觉。
- 最终A：余额40、当前申请6的Q10/A0/P10；旧申请4已结束、原兑现记录3原50/实际20及完整更正历史。B：余额9007199254741038、申请7 Q60/A55/P5，56条实际兑现记录。独立乙资料为0且无申请。老板bell2，D查看开关false。
- 官方systemInfo `windowWidth=390`、元素size `width=390,height=753`；scrollWidth返回null，工具不提供resize。已目视检查02/03/04/08/10/15/18/22等截图；**不宣称320适配或已测无横向溢出**。该外部限制与前期原生验证一致。
- `walk-conflict*.log`早期两次是index自动登录链导致SDK导航超时/窗口复用后runtime未就绪；没有提交业务写。改走产品signed-out登录入口并等编译ready后，`walk-conflict-final.log`完整通过。仅此轮拥有的窗口做close/open/compile，不退出整个工具。

## 独立交接

作者实现/测试/证据提交后停止所有源码、文档和共享测试库写入，由全新非作者Codex/Astra/xhigh按固定提交只读验收。可执行正常测试/进程内Page反例，不能执行作者临时改源mutant脚本、重置原生库或整套一次性原生写脚本。独立结论与后续修订另落盘；本文不能作为独立PASS。

## 独立验收首轮及P2修订（20:17后）

- [独立报告](../2026-10-24-wp5-2-independent-acceptance.md)：e7b3203首轮**待修订，2项P2**。独立全量684/0/0/0、21具体IT，全部旧Page和进程内保护负例通过；另补的实际WXML可达性/空栈探针暴露7处失败。原作者U03/U06通过不能替代这两个缺失反例；原生首轮也未覆盖取消未知结果当前页按钮及OWNER空栈。
- 根接回后只修改 `exchanges.js`，统一用原pending呈现当前页核对区域，并让goHome按角色选择，正常有栈仍navigateBack。未改后端/DDL/鉴权。新增Page断言及原独立探针修后全通过，分别见 `exchange-page-after-p2.log`、`p2-probes-green.log`；10份旧Page、实际ID链和去owns反例分别见 `pages-compat-after-p2.log`、`id-page-after-p2.log`、`p2-ownership-negative.log`。后端沿本轮独立全量，不重复跑未改代码。
- 官方原生 `native/walk-p2-fixes.log`：MEMBER/OWNER从真实申请详情取消，受控request500后当前页核对按钮可见且实际点击成功，沿原操作结束余量，无需退出重进；两身份空栈返回分别到本人首页/工作台，23/24/25为实际截图，根已目视23/25。mock均finally恢复。
- 这次在隔离库正常取消了申请7（MEMBER）和6（OWNER），是原D06证明**之后的业务操作**。`native/p2-saved-facts.log`确认恰好新增2条取消操作、完整account/entry/redemption行均未改、bell0；A/B余额仍40/9007199254741038，现均无在途申请。原D06前后16表快照原样保留，不能拿它声明这些后续操作没有发生。
- e7b3203源码manifest保留为 `native/source-before-p2.json`；当前 `source-manifest.json` 和 `source-verified-after-p2.log`核对55源码+110副本逐字匹配。原jar未改。修订提交后停写交原独立者定向复核，收到实际结论前仍不自行放行。

最终：原非作者Astra/xhigh已对固定06e2f8e定向复核，**两项P2均闭合，WP5.2本地Task PASS，无剩余实质阻塞**。原独立探针0失败，增强Page/ID/10旧harness/owns负例通过；独立只读核验两次正常取消/账行不变、55+110哈希，并看23/24/25及实操脚本。后端无修改，沿用独立684/0/0/0、21具体IT。定向日志归档 `independent/wp52-p2-independent-*`，完整结论见[独立报告](../2026-10-24-wp5-2-independent-acceptance.md#最终独立定向复核pass)。根在独立者停止后只归档，不改代码；外部未验证边界仍保留。
