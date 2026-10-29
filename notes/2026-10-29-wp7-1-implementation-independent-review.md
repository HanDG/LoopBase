# WP7.1 独立实现验收：本地就绪子范围 PASS

**当前结论（2026-10-29定向复核）：冻结修复 `1b82483ef397d389c7410fa0cd530aa570f11324` 的 P2-1/P3-1及恢复诊断全部闭合，剩余实质P1/P2/P3为0；本地就绪子范围PASS。可进入用户已授权的隔离基础后台部署和目标验证，E01目标实际结果及E02/E03真实角色/现场条件仍须分别落实。不是完整WP7.1、试用或生产GO。** 见第6节；以下第1–5节保留首轮事实，不将首轮失败日志改写为通过。

日期：2026-10-29。审查对象：`300e7a3...08e4c063b2bc64faaca1af8eb5f0d6e96d6d0767`，主审 `/root/wp71_implementation_acceptance`，为本轮全新非实现作者。遵循 `AGENTS.md`、协作规划和已审 v0.3；作者冻结并停写后接手，开始时 HEAD 一致且 clean。独立者仅获本报告及 `notes/wp7-1-evidence/independent-*` 写权，没有修改产品、历史测试、计划、主记录或作者证据。

**结论：发现问题／待修复；已确认 P1=0、P2=1、P3=1。本轮不作本地就绪 PASS，不放行隔离部署、实际角色开放、完整 WP7.1、WP7.2 或生产。** 另有一项补充恢复审计的未闭合诊断，详见第 4 节；尚无足够证据把它判作产品缺陷。

## 1. Standards

### P2-1：未提交的 NPM 失败回退会覆盖并发管理员文件改动

位置：[`deploy/npm_route.py:47–49`](../deploy/npm_route.py)，关联第 39–40、58 行。违反本项目部署说明中“发现并发修改则停止，保留现场供核对”及只撤回本次精确增量的限制；已审计划 §2.1/H02/E01 要求不影响共享代理既有服务。

触发路径：已校验原文件摘要，写入本次 LoopBase 路由；在 `nginx('test')` 期间，另一个写入者把 `2.conf` 更新为管理员新版本，随后语法检查抛错。此时 `committed=false`，代码回滚 SQLite 后直接以旧 `original` 覆盖当前文件，又运行 test/reload。已提交分支有当前值保护，未提交分支没有。

独立隔离反例使用临时 SQLite/文件与注入的 nginx 回调，无真实 NPM、SSH或云操作：[脚本](wp7-1-evidence/independent-route-race-check.py)、[实跑日志](wp7-1-evidence/independent-route-race.log)。在冻结实现上退出 **1**：`concurrentAdministratorFilePreserved=false`、`overwrittenWithStaleOriginal=true`，回调序列 `test,test,reload`。这是能覆盖共享代理有效改动的实质问题，不是单纯缺少测试。

最小修法：未提交路径先回滚自己的 SQLite 事务，再核对当前文件仍精确等于本次 `changed`；相等时才恢复原文件并校验/重载，已有并发变化则保留该文件、报告人工核对，不重载旧副本。保持已有成功、摘要拒绝、语法失败和 reload 失败回退能力；用本反例验证修复前红、修复后绿。该修法不能声称消除了所有任意文件写入者的竞态；报告只要求修正本次确定路径。

### P3-1：发布检查接受批准 origin 之外的 HTTPS 端口

位置：[`scripts/loopbase-release-check.cjs:5`](../scripts/loopbase-release-check.cjs)。代码校验 protocol/hostname/path，但没有限制端口。批准的是 `https://techspacex.tech/loopbase/` 经既有 NPM 443 的单路由；`https://techspacex.tech:444/loopbase`、`:8443`、`:18090` 仍返回通过。

[独立反例](wp7-1-evidence/independent-release-origin-check.cjs)及[日志](wp7-1-evidence/independent-release-origin.log)在冻结实现上退出 **1**，三个未批准 origin 均被接受。定为 P3：它会对错误发布目标给出假通过，但当前没有已发布小程序或已使用该错误目标的证据。最小修法为限制完整批准 origin 或拒绝非默认 HTTPS 端口；显式 `:443` 经 URL 标准化可合法保留，并保留其他现有拒绝分支。

其余 Standards 到达面未发现实质问题：静态 BeanFactoryPostProcessor 在普通 bean/数据源/Flyway 实例化前校验；缺 mode 不隐式 fake；Fake adapter 同时要求 local 与显式 fake；测试基类显式 local/fake；PC 共同 API 包装保留原 token 对迟到 401 的所有权；部署用私有数据库、独立资源及无特权应用用户；备份只建新恢复库，不 drop/覆盖已有库；SSH 固定目标、known_hosts 检查与密码 pipe 未暴露 argv。没有因紧凑排版或可增加抽象而提出阻塞项。

Standards 合计：2 项，最严重 P2。

## 2. Spec

本轮没有扩大后端业务服务、DDL或小程序产品源码。24组 H6/C4/B4/U3/R3/E4 与需求 §9 全部21行均有映射；本轮实跑、既有 R1–R9 复用及外部缺口总体分层诚实，没有把计划 PASS 当实现 PASS。H02 的合法目标与隔离回退受上述两项影响，尚未满足。

辅助 Spec 审查提出 C02 门限前证据不足：作者交接称现有 NotificationIT 覆盖“60秒前”，但现有相关测试主要先将 `started_at` 调至两分钟前再 tick。主审补充一个独立探针已闭合该行为证据：真实业务 API 生成事件，按既有 claim 领取；仅将隔离 `loopbase_test` 中该 attempt 年龄置为30秒，tick 后仍 SENDING；置为61秒后转 UNKNOWN/needsContact，连续 tick 保持一条 attempt、零 provider 调用。没有改系统时间、没有把本探针称为真实进程重启。

证据：[Java探针](wp7-1-evidence/independent-sending-threshold.java)、[最终日志](wp7-1-evidence/independent-sending-threshold.log)、[退出码](wp7-1-evidence/independent-check-results.json)。编译和最终执行均退出0。因此 C02 不保留为新增待修复项；后续归档应引用此独立证据，不能仍把“门限前实际已验”归给原46项。

Spec 合计：2项实现偏差，与 Standards 的 P2-1/P3-1 为同一问题，不重复计数；最严重 P2。没有另发现需新增产品功能的遗漏。独立补充恢复审计未完成，不作恢复全绿声明。

## 3. 24组足够性及复用边界

“足够”仅表示该组现有证据支持本地限定行为，不是本任务总体 PASS。作者记录为[送审表](2026-10-29-wp7-1-implementation-handoff.md)及[证据入口](wp7-1-evidence/README.md)；独立者没有重新操作 DevTools。

| 组 | 首轮独立判断 |
|---|---|
| H01 | 本地配置保护证据足够。独立 RuntimeSafety 13项通过，结合作者负启动/先红后绿记录；不把 profile 当真实地理检测。 |
| H02 | 待修复。P2-1/P3-1；其余镜像/Compose/配置静态及既有本地检查可用，真实目标健康与隔离前后比较尚未执行。 |
| H03 | 本地组合证据足够。补加100/原op防重为本轮，关系更正/同数另次/人数统计明确复用 R1/R4/R8 和915；未声称 Native新建推荐链。 |
| H04 | 足够。新增 day-flow 独立重跑1项，100→80→90、旧ENDED10/新OPEN30、账与通知不重复；与原生检查点相符。 |
| H05 | 本期增量及复用足够。原生31–37补三笔预约并存、同意改约、实际完成日、完成不关预约、双方取消；模板快照/下一步/未到诊/开放变更复用已通过 R7 和当前915。 |
| H06 | 足够。本轮联系处理/新日期/原话保留、两权限交叉与Point裁剪；旧版本/跨域/AI隐私沿 R8/R9及915，未见本轮破坏。 |
| C01 | 作者实际同库停启前后记录支撑 PENDING一次领取及事实不变；独立重跑事务提交前不可见/回滚无队列用例。未用SQL造业务成功替代。 |
| C02 | 足够。作者真正中断的取消通知为UNKNOWN证据，早先已ACCEPTED那次明确不算；独立重跑迟到attempt等6项，并补30s/61s探针。 |
| C03 | 本期增量及复用足够。WAITING→取消SUPERSEDED→同库重启不复活为本轮；到期/过期/改约/到诊时钟矩阵来自未改的 Reminder/VisitPlan/Appointment/Notification测试及R6/R7。没有推进真实墙钟到11月。 |
| C04 | 足够。本轮成功回包丢失与代理未转发PUT两个不同断点，保留原op、重进无自动提交、显式核对至多一次；已知成功只GET及所有权矩阵明确复用。 |
| B01 | 作者完整人工截点 dump、manifest/hash/私有路径记录可用。独立未新做 dump，不将只读摘要检查称备份重跑。 |
| B02 | 作者完整business3恢复证据可用；独立已核对源34表/Flyway/序列仍匹配备份摘要，但新增约束定义文本比较失败待核，暂不作独立完整恢复通过。见第4节。 |
| B03 | 作者5项拒绝实跑及脚本源库/已有库/目标服务器/path/hash保护静态相符；独立未再建恢复库或重跑拒绝矩阵。 |
| B04 | 作者出站关闭、恢复后会话失效、新登录和新id证据可用；补充独立审计在约束比较处中止，后面的会话/恢复库核对未执行，不能冒报独立复证。 |
| U01 | 原生O/D事件、截图与PG检查点支持。主审实际抽看20/32/41/45四张图，正常/结果/权限/提醒显示可辨；未声称重点击全部流程。 |
| U02 | 原生M申请60/新30、预约列表/取消与人工库相符；旧通知精确当前目标和第三方裁剪复用 R3/R6/R7。未把fake手机号授权称真实授权。 |
| U03 | 回包丢失、退出重进、显式核对以及同库重启重新登录分层明确；390×753/pixelRatio3，未测320/真机。 |
| R01 | 独立13配置、7架构墙、6通知、1组合共27项通过；作者915涵盖其余配置影响与旧功能。新local声明不改变真实部署guard。 |
| R02 | 独立PC prefix/root/迟到401共4项通过；作者component149、Page116、T7/T10等不与独立计数混加。无新增timer不重开无关矩阵。 |
| R03 | 独立重新求和作者最终915/38报告/27具体IT、0失败/错误/跳过；日志在PCprefix之后，后续业务源码未变。独立没有重跑整套915。 |
| E01 | 仍外部/目标待实施。已有云只读预检只作为作者记录；离机备份责任/频率/保留、实际部署/健康/持久路由及既有服务前后比较未齐。独立未接云。 |
| E02 | 外部未就绪：真实O入口/绑定/角色、M手机号及公众号发送未验；隔离后台不等于开放实际角色。 |
| E03 | 外部未就绪：真机、现场时段/模板认可、人工联系责任；真实客户及派生值LLM继续禁止。 |
| E04 | 24组及21行映射完整，但P6首轮为待修复；没有填写假两周结果，WP7.2未开始。 |

H05/C03不要求重复全部历史原生/时钟矩阵。主审核对 R7 两份最终独立报告及当前 VisitPlan/Appointment测试；与本轮实际多预约、完成日和取消重启增量结合，满足当前未改业务的复用边界。后续只应围绕确定缺陷或具体证据差异复核，不扩成新一轮业务开发。

需求21行已逐行对照作者表；19项业务包含上述已有/本期/外部状态，最后两项“使用效果观察口径、持续使用效果”仍属于未开始的WP7.2。该映射完整不等于21项都具备真实微信或现场证据。

## 4. 独立执行、计数与未闭合诊断

所有后端/DB/scripts在 WSL Ubuntu-Hermes、`/mnt/d/Project/LoopBase`、JDK17.0.20.1、Node22.22.2、专用PG55432执行；共享测试库仅由本主审串行使用。未打开真实env或指定SSH密码来源，Spring探针显式将config import指向不存在的独立路径，AI关闭；未发真实微信/LLM调用。

| 实际运行 | 结果及证据 |
|---|---|
| 下列定向 Maven | **27项/4报告，失败0/错误0/跳过0，exit0**：[日志](wp7-1-evidence/independent-backend.log)。RuntimeSafety13＋Architecture7＋Point day-flow1＋Notification6。 |
| `python3 notes/wp7-1-evidence/independent-run-checks.py` | 最终exit0；记录两个预期红反例各exit1，原release11项/PC4项/原route含5SQLite场景及隔离nginx语法均exit0；C02独立编译与执行exit0。[结果](wp7-1-evidence/independent-check-results.json)。 |
| `python3 notes/wp7-1-evidence/independent-evidence-audit.py` | **最后exit1，未完成**：[日志](wp7-1-evidence/independent-evidence-audit.log)。截至失败处，作者915计数、独立27、76副本文件、Jar/195class、源34表/Flyway/序列与最终备份摘要均已逐条通过。 |
| Windows静态审阅/Git/截图 | 冻结提交/变更到达面、24/21表、日志、四张上述截图；没有GUI输入或DevTools重跑。 |

定向 Maven 的精确命令（cwd为`backend`）：

```bash
mvn -ntp test -Dloopbase.postgres.enabled=true \
  -Dspring.config.import=optional:file:/tmp/loopbase-wp71-independent-absent.properties \
  -Dloopbase.ai.mode=disabled \
  '-Dtest=RuntimeSafetyTest,ArchitectureWallTest,PointExchangeIT#dayFlowKeepsEndedCorrectionSeparateFromNewRequestAndNotifications,NotificationIT#twoWorkersInvokeSenderOnceAndCannotResendSendingTask+interruptedAttemptDoesNotAutoResendAndLateResultCannotOverwriteNewAttempt+pendingEventIsInvisibleBeforeCommitAndRollbackLeavesNoQueue+crashAfterClaimButBeforeInvocationIsUnknownAndNeverAutomaticallyResent+acceptedProviderResultCommitFailureLeavesBusinessAndClaimForUnknownRecovery+configuredDisabledChannelBlocksEvenAnOtherwiseValidLocalRecipient'
```

**未闭合的恢复诊断**：新增只读脚本对 source `loopbase_wp71_20261029` 与 restore `loopbase_wp71_restore_business3` 的 `contype/relation/pg_get_constraintdef` 排序文本做全等比较，断言失败。目前未保存差异详情，尚未排除表达式格式/排序/真实约束差异，故不报第三项已证产品缺陷，也不称该审计通过。按根最新“先完成首轮报告交回”指令停止进一步诊断。后续先做有界只读差异检查；只有确认约束语义缺失再判缺陷，不先重跑整套恢复。失败后第66行以后的提醒/恢复会话/第二客户断言和最终JSON写入均未执行；没有 `independent-evidence-audit.json` 成功文件。

报告完成时根回传只读诊断：两库均261条约束，已抽到的差异为`varchar[]`整体转`text[]`与元素逐一转`text`的deparse形式变化。此信息尚未经本独立者复核，不据此新增产品缺陷；后续宜分别比较非CHECK约束及核对CHECK语义，不继续把原始文本全等作为唯一验收条件。

**计数校准**：`native/final-audit.json.nativeSourceFiles` 实际 **76** 项，均与仓库和DevTools副本逐项hash一致；作者README/交接的“75”应改为76。不是少验文件或产品缺陷。应用Jar SHA256 `1ef450f7f6a2285483906bb3d3b01af01e08c1f2d4c8f50b6fa985ea2f23fec2` 与Native包一致，195个生产class逐字匹配，未打包evidence fixture/env，PC api.js为当前版本。

独立探针自身失败透明记录：C02首次行为断言已通过，但先关闭Spring context再调用afterTestClass触发清理错误；只修独立探针清理顺序后重跑exit0，初次日志[保留](wp7-1-evidence/independent-sending-threshold-initial.log)。只读审计先因照抄75误计而停止，后因`contype`的PG char拼接需显式cast而停止；仅修本独立脚本，初次日志分别[保留](wp7-1-evidence/independent-evidence-audit-initial.log)/[保留](wp7-1-evidence/independent-evidence-audit-sql-initial.log)。这两次工具错误不冒作产品反例；最后约束比较差异仍待核。

## 5. 交回与后续最小范围

两位只读辅助代理的原结论归档于[辅助报告](wp7-1-evidence/independent-auxiliary-reviews.md)。主审亲自运行并裁定上述反例，C02补证和恢复诊断以本报告为准；辅助意见不替代主审验收。

下一步由根接回唯一写权，修P2-1/P3-1、校准76及C02证据归属，并核明恢复约束诊断。已有独立反例保留作红绿验证，再交同一非作者定向复核；无需重复全部已过业务矩阵。独立报告/证据提交后，本代理停止所有写入和测试，不push。没有云端变更或部署动作需要撤回。

提交检查保留原始Maven/Spring日志中的ANSI和尾空格；全量`git diff --cached --check`仅报这些原日志格式，未为“全绿”重写原始输出。报告/脚本/JSON的定向diff检查单独执行。

未重跑915全套、dump/restore或DevTools；未验真实微信、真机、诊所认可、离机备份和云部署。当前共享代理回退缺陷须先修，恢复约束差异须先判明，不能以本报告作为任何GO。

## 6. 定向复核完成：本地就绪子范围 PASS（2026-10-29）

复核对象为根冻结的 `1b82483ef397d389c7410fa0cd530aa570f11324`，开始时HEAD一致且clean。仍由首轮同一非作者主审；根停写停测后交回相同报告/independent证据写权。仅审本轮两项最小修复、76与C02证据归属校准，以及恢复诊断和原审计剩余断言；没有重新开展全仓、915或GUI审查。生产差异仅涉及 `deploy/npm_route.py` 与 `scripts/loopbase-release-check.cjs`，Java、业务DDL、PC与小程序产品源均未变化。

### 两项发现闭合

- **P2-1闭合**：未commit失败路径先rollback自身SQLite事务；当前文件不再是本次`changed`时立即抛出人工核对错误，保留管理员文件，不执行恢复/test/reload。主审对当前修复重跑原独立反例，exit0，见[最终反例日志](wp7-1-evidence/independent-final-route-race.log)：`concurrentAdministratorFilePreserved=true`、`managementTransactionRolledBack=true`、`overwrittenWithStaleOriginal=false`，回调仅`test`。复核wrapper另外断言该完整序列和人工核对提示；首轮红例仍原样保留。既有5个SQLite持久化/摘要拒绝/语法失败/reload失败场景及实际隔离nginx语法再次通过。结论限于本次确定的并发回退路径，不作任意文件写入竞态的全面保证。
- **P3-1闭合**：发布检查改为精确匹配规范化`url.origin`，原独立反例中的444/8443/18090均拒绝，exit0，见[最终origin日志](wp7-1-evidence/independent-final-release-origin.log)。既有发布检查及新增显式`:443`共12项通过，[日志](wp7-1-evidence/independent-final-existing-release.log)；批准路径、无凭据、fake/夹具关闭、域名校验等原检查保留。

Standards定向结论：原P2/P3全部闭合，剩余0；Spec定向结论：H02本地修复完成，未增加新范围，剩余0。两轴重复指向的发现仍只计同一组问题。

### 恢复诊断闭合及补完原审计

独立者先审阅根的`fix-constraint-audit.py`及结果，再将自己的[独立审计脚本](wp7-1-evidence/independent-evidence-audit.py)改为按关系/约束名称比较元数据和非CHECK定义，并在隔离恢复库中将源CHECK交由同一PostgreSQL解析。每个CHECK使用空TEMP表承载相同列类型，全部在单一事务中执行并ROLLBACK；不修改源库或恢复库持久对象/数据，不启动源fixture，不读取真实env。

本次实际执行全部通过：[最终审计JSON](wp7-1-evidence/independent-final-evidence-audit.json)、[日志](wp7-1-evidence/independent-final-evidence-audit.log)。

- source/restore均261条约束；类型、列号、引用目标、级联规则、可延迟/验证等元数据一致。
- 155条非CHECK定义完全相同；106条源CHECK重新解析后全部与恢复定义相同。48个原始字符串差异均被该解析核对消解。因此首轮失败是严格原文比较不适合dump/restore后表达式形式变化，**不是恢复丢失约束的产品缺陷**。
- 源34业务表、Flyway和序列仍与作者最终备份截点摘要一致；不存在通过改作者摘要来消除差异。
- 先前未执行的断言现已完成：旧提醒仍SUPERSEDED、没有reminder通知；恢复库备份内原34个session全部revoked，恢复后存在合法第二客户，SENDING attempt为0；源fixture仍停止。
- 76份源/配置文件与DevTools副本hash、Native/Jar一致及195个生产class匹配再次通过；重启前后业务digest及14个模拟调用一致。文档已将75校正为76，C02门限前证据明确归于独立30s/61s探针。

因此B02/B04的首轮独立待核诊断闭合。此处是对既有完整dump/restore结果的独立补证，**没有重新执行dump/restore**，也不能证明备份截点之后不丢数据。

### 本次实际命令与边界

在WSL仓库根运行：

```bash
python3 notes/wp7-1-evidence/independent-final-checks.py
```

[精确子命令和退出码](wp7-1-evidence/independent-final-check-results.json)：原route-race反例、原release-origin反例、原route-check、当前release-check、完成后的独立audit共5个子进程全部exit0。route-check仍为5场景与隔离nginx语法，release-check为12项；这些计数不与Java27/915混加。没有执行旧`independent-run-checks.py`，该脚本保留首轮基线预期红退出码，属于历史复现入口。

首轮独立27项/4报告及C02独立probe仍有效；作者最终915/38报告/27具体IT重新求和相符，Java/产品UI未变，因此本次没有重跑Maven、重做原生或重开已通过H05/C03矩阵。当前24组本地足够性沿第3节，更新H02、B02、B04、E04/P6为本地已闭合，其余复用/外部状态不变。

### 分层结论与交回

**本地就绪子范围PASS，剩余实质P1/P2/P3为0。** 据此可以执行用户已明确授权的**隔离基础后台部署与目标验证**，不需要重新索取一般部署许可。部署执行者须在操作时重新核对命名/路径/端口/资源及已批准单条路由，维持私有PG、受限备份、通知/调度/AI关闭，实际核对健康/Flyway、原路由和其他容器身份/启动时间前后结果；本报告不是这些云端检查已完成的证据。不得扩为共享代理其他变更、删卷/覆写真实库或引入付费资源。

E01实际云部署/目标健康/备份运行及离机责任仍按现场真实结果记录；E02真实O/M入口、手机号授权/公众号和E03真机/诊所认可/联系责任继续外部未齐。隔离基础后台部署不等于开放真实角色、接入真实客户资料、开始WP7.2或生产。完整WP7.1仍未收口。

本次仅提交独立报告、自己的audit修订及新`independent-final-*`，保留所有首轮失败日志和作者证据。提交后主审停止写入及测试，写权交回根；未push、未连接云或发LLM请求。

## 7. 云执行证据有界独立复核（2026-10-29）

**最新分层结论：本地PASS＋已授权隔离基础后台目标证据通过；本次未发现实质P1/P2/P3。** 云执行证据冻结为 `84c821c0888021dbf2a3ec3b65bb6bd1da521446`，开始时HEAD一致且clean。该结论更新第6节中“部署尚待执行”的历史状态；不改变E02/E03及备份运行责任仍未齐的边界，不代表完整WP7.1、真实角色开放、试用或生产GO。

主审只读取[云部署记录](2026-10-29-wp7-1-cloud-deployment.md)及cloud summary/before/after/health/backup/route-applied/deployed-sources/upload/startup等证据，并独立运行[有界审计脚本](wp7-1-evidence/independent-cloud-check.py)。没有SSH、POST、登录、真实授权、云配置写入、数据库操作、Maven、GUI或dump；没有读取真实env/密码或下载云备份。容器/运行配置/数据库/备份/路由持久化的SSH核验来自作者实际执行记录，**没有伪称由独立者重新执行SSH检查**。

### 冻结证据交叉核对

| 项目 | 独立核对结果及限制 |
|---|---|
| 原资源前后 | 按name逐项比较完整记录，26个既有容器的ID、startedAt、status、project均相同，其中8个SAP前缀容器；after恰好28个，新增仅`loopbase-backend-1`/`loopbase-postgres-1`，均属loopbase且running。原先已exited的SAP容器仍exited，没有误写成全服务都running。 |
| 原入口 | `/`200、`/shopcove`302、`/suiteshift`200、`/visionflow`301，before与after四项相同。此证据支持所记录状态及容器未重启，不等于独立重跑其他服务全部业务流程。 |
| 版本与传输 | upload的tag/image ID、summary与构建manifest一致；本地当前Jar SHA与上述记录完全一致。health里实际运行应用image ID相符，PG image ID与before既有镜像相符；2个服务ID/startedAt与after一致。传输包大小/hash为作者传输记录，独立者没有再上传或访问云包。 |
| 已审部署脚本 | cloud-deployed-sources所列compose/npm_route/nginx_route/loopbase-backup四个SHA逐项等于当前已审文件的原始字节hash。冻结本地PASS之后产品/部署脚本未新增变化，仅部署说明及证据新增。 |
| 网络与运行模式 | health记录只绑定`172.17.0.1:18090`，PG无公开端口、仅自身网络；deployment/real，通知/调度/AI均disabled；10001用户/只读rootfs/env0600。与已审部署配置及summary相符；独立者未获取远端完整env。 |
| 初始化与数据 | health/summary记录bootstrap仅一次、activePlatformAdminGrants=1、customerRecordsCreated=0；与不导入人工客户、未建立真实诊所OWNER验收的边界相符。未把平台管理员等同于诊所角色。 |
| 备份 | backup指向本项目PG的实际container ID与独立`/var/backups/loopbase`目录，155991字节与summary相符，目录0700/dump及manifest0600，未定时/未离机的标记一致。云dump未下载，备份权限及实际hash核对仍是作者SSH执行证据。 |
| 目标单路由 | before配置/advanced_config摘要与preparation相同；route-applied从该before摘要变为新摘要，仅proxyId2/domain/path，persistent及语法reload成功，与after“只加一块/管理数据持久化核验”相符。独立者核对记录和已审脚本，没有访问NPM原始数据库或配置。 |
| 历史状态 | `release-manifest.deployed=false`是构建截点；upload的`servicesStarted=false`是上传阶段、startup的`frontendOrRouteOpened=false`是路由前阶段。它们与后续health/route/after/summary不冲突，未把历史布尔值覆盖为当前云状态。 |

### 独立公开只读验证

WSL仓库根实际命令：

```bash
python3 notes/wp7-1-evidence/independent-cloud-check.py
```

脚本退出 **0**，新结果见[JSON](wp7-1-evidence/independent-cloud-check.json)／[日志](wp7-1-evidence/independent-cloud-check.log)。独立请求时间 `2026-10-29T09:36:46Z`，使用系统信任根的TLS证书及主机名验证，无忽略证书参数。只发送3次无Authorization的GET，没有登录或授权请求：

| 请求 | 实际结果 |
|---|---|
| `https://techspacex.tech/loopbase/login.html` | 200，1880字节，原始字节与当前已审login.html相同，SHA256 `122224aecbee06da0c1f7a1cb0de731f0cad09799f33e981dfe86978f79bd73d`。 |
| `https://techspacex.tech/loopbase/api/me` | 401，55字节，明确`unauthorized`，未取得会话或业务数据。 |
| `https://techspacex.tech/loopbase/api.js` | 200，2037字节，原始字节与当前已审api.js相同，并匹配after记录SHA256 `1de257d05fd7436b5e07c01bd2197e1368c09c33448f3f36bcf1f27c07bd4e7f`。 |

E01中本次隔离后台的部署、目标健康、已批准HTTPS路由及一次受限备份证据可确认；**定时备份、离机副本、频率/保留/负责人仍未确认或配置**，不称主机级灾难恢复就绪。E02真实O/M入口、手机号授权、公众号送达，E03真机、诊所时段/模板认可及人工联系责任仍外部未齐。无真实客户资料接入或真实LLM调用，WP7.2两周试用未开始。

本次只追加本报告及`independent-cloud-*`，未改作者证据、产品或云状态。提交后主审停止全部写入和检查，交回根；不push。后续不能把“本地PASS＋隔离基础后台目标证据通过”改称完整WP7.1或生产通过。
