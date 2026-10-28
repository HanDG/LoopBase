# WP4.2 实现独立验收

日期：2026-10-28。结论：**本次已审 v0.2 限定范围 Task PASS；无实质 P1/P2/P3 待修复项。** 这不授权真实客户数据出站，不代表真实客户智能价值、真机、公众号或试用/生产通过。

## 身份、范围与冻结点

- 验收者：全新非作者代理 `/root/wp42_implementation_acceptance`，执行工具 Codex，派发调用配置 `gpt-6-astra / xhigh`。未参与本次实现或修复，不沿用计划验收者身份或计划 PASS。
- 冻结 base：`af55000f552cdd93d2ffe439ec797bb6e9bb5a28`；冻结 head：`2d351924ad81eeb494bae6de1efa1afe88ff9a7e`。进入时 Windows Git 为 `main / clean`；代码审查范围为 `git diff af55000...HEAD`，四个提交已核对。
- 依据：[AGENTS.md](../AGENTS.md)、[协作规划](../docs/superpowers/plans/2026-09-07-agent-development-workflow.md)、[已审 v0.2 实施计划](../docs/superpowers/plans/2026-10-27-dental-ai-summary.md)、作者核对记录顶部 current continuation、主记录最新节及证据 README 顶部。旧 900 项、1 次/1 元、锁屏及 pending 段只作历史，不作为当前状态。
- 根代理已停止写入和共享数据库测试。本代理仅增加本报告及 `notes/wp4-2-evidence/independent-*`，未修改产品代码、旧证据、计划或主记录，未 commit/push/部署。
- 后端、数据库和脚本均在 `Ubuntu-Hermes /mnt/d/Project/LoopBase` 执行；JDK `17.0.20.1`、Node `22.22.2`、专用 `loopbase-pg` 已核对。测试只用既有 `loopbase_test`；原生实例仅做只读运行包/数据库核对，没有重启或业务操作。没有读取本地 env/凭证，没有运行真实调用 runner、重置真实测试库或新增真实调用。

## 独立执行与计数

1. 定向后端 **56 项 / 5 报告，0 failure/error/skip**：[运行日志](wp4-2-evidence/independent-backend.log)、[逐类计数](wp4-2-evidence/independent-backend-reports.json)。其中 `AiGenerationIT=20`、`AiSummaryIT=3`、`CompatibleOrganizerTest=12`、`SummaryOutputTest=14`、`ArchitectureWallTest=7`。本次排除会重写已归档 `id-http.json` 的一项大 ID 导出测试；其冻结真实 HTTP 证据与实现已另行检查。
2. 组件/父页面 **149 项通过**：[独立日志](wp4-2-evidence/independent-component.log)。使用真实当前组件及请求封装，覆盖 context/status/POST/recovery 与 hide/detach/cancel/restart/token/endpoint/revision/scope 的迟到 200/401/403/network 回包组合及父动作同步失效。
3. 独立执行故意去所有权保护负对照，**退出 1，`context/hide/200` 断言失败**：[负对照](wp4-2-evidence/independent-component-negative.log)。没有改产品文件，证明上述检查能识别旧回包落入已结束流程。
4. 真实调用证据只读核对、原生检查点只读核对均通过：[真实证据](wp4-2-evidence/independent-live.log)、[原生检查点](wp4-2-evidence/independent-native-flow.log)。这两条是重新执行证据断言，不是重新调用模型或重新操作 DevTools。
5. 本代理另写并执行[独立审计脚本](wp4-2-evidence/independent-audit.py)，逐笔用 usage 和该行 pricing 重算费用、比较重放账目、检查负对照退出码、重算冻结全套报告总数并核对原生日志及当前包/源副本：[结果](wp4-2-evidence/independent-audit.json)、[日志](wp4-2-evidence/independent-audit.log)、[当前运行包证明](wp4-2-evidence/independent-runtime-proof.json)。
6. 作者最终全套 **901 项 / 37 报告 / 27 个具体 IT 全执行，0 failure/error/skip**，从 `full-resume-reports.json` 重新求和并与 `full-backend-resume.log` 的 BUILD SUCCESS/总计/逐类防漏门控相互核对。没有把本轮 56 或历史 57/900/894 叠加为全套数量，也没有声称本代理重跑了 901 项。既有 WP4.1 116 项及调用页/T7/T10 回归查阅当前 resume 日志。

实际后端命令（WSL，工作目录 `backend/`）：

```bash
mvn -ntp test -Dloopbase.postgres.enabled=true '-Dtest=AiGenerationIT#generatedTextIsDerivedAndOriginalOperationReplaysWithoutAnotherCall+noteRecoveryUsesNotePermissionWhenBriefingIsClosed+zeroNoteMakesNoRequestAndUnknownFeesRemainReserved+pointPermissionsAreAppliedBeforeTheModelSeesFacts+preparationFailureDoesNotCallAndFinalizationFailureKeepsUnknownOperation+differentTargetsCannotSpendTheLastReservationConcurrently+closingPermissionDuringTheProviderWaitDiscardsRestrictedText+changingProviderDoesNotClearUnknownChargesOrRepriceOldOperations+briefingChangesDuringTheNetworkWaitCannotBecomeCurrentText+isolatedShanghaiDayBoundaryDiscardsTextButKeepsTheReservationDay+inFlightResultCannotSurviveOwnershipChanges,AiSummaryIT,CompatibleOrganizerTest,SummaryOutputTest,ArchitectureWallTest'
```

其他实际执行命令（WSL，仓库根）：

```bash
node notes/wp4-2-evidence/component-check.cjs
python3 notes/wp4-2-evidence/live/verify-real.py
python3 notes/wp4-2-evidence/native/verify-flow.py
python3 notes/wp4-2-evidence/independent-audit.py
# 上面的独立审计实际调用此负对照，并断言退出码非零：
env WP42_UNSAFE_OWNERSHIP=1 node notes/wp4-2-evidence/component-check.cjs
```

运行包核对复用 `native/verify.py` 的只读校验代码，仅将其唯一输出写入位置改到新的 `independent-runtime-proof.json`，没有覆盖旧证明。最初负对照 shell 包装的退出码回显发生引用诊断；已用 Python subprocess 实际重跑并明确断言退出 1，最终证据不依赖该包装回显。

## 关键代码判断

**隐私和来源。** 正式 `AiConfiguration` 只装配 `DatabaseSummarySource` 与 `CompatibleTextOrganizer`；正式来源固定 DATABASE。`AiSummaryService.unavailable` 在预留/插行/调用前拒绝，适配器 `organize` 的首个来源检查再次拒绝 DATABASE，测试对两个 provider 标签均观察零 HTTP。HTTP DTO 仅接受 op/hash，不能上传事实、目的地址或 synthetic 声明；正常 jar 不含 `com.loopbase.evidence`。人工 runner 的 facts 由固定字符串构造，权限上下文用于鉴权，不将诊所事实或其 hash 拼入发给 provider 的消息。

**权限、事务与费用。** 准备和完成均用 TransactionTemplate；来源调用现有身份→tenant→session 协议，在事务内读取事实和当前开关，网络发生在准备提交后。最终仍以原 session 再捕获来源并核对 hash/deadline，撤权后只留下安全状态/账务。等待中通过真实业务 API 完成编辑、登出与权限关闭的测试没有锁滞留；真实 PG 屏障测试观察两笔 Lock waiter 后仅一笔取得最后预留。同 op 的重放先按持久 kind/目标重新鉴权；未知和过期操作不会重发。默认只读 GET 不调用 provider、不增加费用行。切换 provider/币种不清历史预留，原设置对象在一次请求期间固定。

**输出与页面。** 引用白名单、数字占位符、长度/完整 JSON、来源原话匹配和禁止动作检查均在 READY 前执行；持久引用只存 start/end，读取时从当前受保护来源还原。此机械校验不等于任意语言语义证明。组件通过 seq、原 token、scope、endpoint、revision 和可见性判断归属；父页面开始编辑、导航或切分区同步 invalidate。POST 前的窄 pending 写入与回读失败阻止发送；取消、500、重入只核对原 op；AI 与业务 pending 独立，无新增 timer/retry。

## 29 组验收结论

下表“通过”只指本计划限定范围，证据方式区分独立运行、代码核对和作者已保存的原生/真实调用记录；不是声称每个排列都在本轮重新执行。

| 编号 | 结论与直接依据 |
|---|---|
| H01 | 通过。独立 AiSummaryIT、Controller 参数白名单及 AuthTokenFilter/BriefingService 角色检查；无跨租户/body facts/provider 入口，no-store 覆盖新路径。大 ID `9007199254740993` 冻结 HTTP 导出和组件字符串路径核对通过。 |
| H02 | 通过。服务与适配器两层来源拒绝；独立两配置 DATABASE 零 HTTP 测试。正式装配/测试入口隔离及当前生产包排除 fixture 已核对。 |
| H03 | 通过。复用 PatientService 当前 note/date/contactVersion，登记/联系原记录不反写；独立空备注零调用、原记录/历史不变及 note 在简报关闭时可恢复。日期/空备注另有原生及真实样例。 |
| H04 | 通过。DatabaseSummarySource 复用 WP4.1 确定事实，去 generatedAt、每区最多 5 条；输入未使用自由备注。独立 Point/关系纠正/今日改出影响与未来无关改约检查；真实 60/20/40 和未知历史样例正确。 |
| H05 | 通过。独立两开关四组合输入裁剪；简报关拒绝 D 简报但客户摘要沿本身权限。原生补证简报关与简报开但 Point 关，未把原生两组合冒称四组合。 |
| H06 | 通过。独立 SummaryOutputTest 14 项、协议坏返回检查及下文六类语义复核。无效日期首次返回只确认被拒，不臆测未保存原响应的具体问题。 |
| H07 | 通过。独立顺序/网络在途重复同 op 仅调用一次、异 hash 409、来源改后旧正文不返回；原生取消等待与重启核对保持同 op/行数。 |
| H08 | 通过。独立最后预算并发、缺失用量/未知预留、provider/币种变更和隔离上海日切换；真实 6 行逐笔按原 pricing 复算与重放账目一致。 |
| H09 | 通过。独立准备 INSERT 故障零调用、最终 UPDATE 故障保留原 RUNNING 和预留、已保存原话不变；原生 500 后业务成功仍可读。 |
| H10 | 通过。V12 仅加一表与约束/索引，检查 V11→V12 所有原表 before/after 比较测试及最终全套通过；当前包/专用原生库确为 V12/34 表。默认模式 disabled，不按 key 存在启用。 |
| H11 | 通过。独立 12 项协议测试覆盖两套配置的路径/model/Bearer/能力差异、失败无重试、重定向拒绝、非法/截断/超大响应及非公开地址。3 秒连接、共同 20 秒总期限、32/64KiB 和输出 1024 上限另按代码核对；本代理未另造 20 秒外网超时测试。 |
| H12 | 通过。独立 7 项架构墙；适配器无 SQL/业务写，channel 只调用 kernel，来源 hash 排除 generatedAt 并包括事实/权限/配置及版本指纹。 |
| C01 | 通过。独立在途 EDIT、Point、推荐更正、今日预约改出、未来→未来不相关改约，以及隔离 source-clock 上海跨日；先完成再编辑的下一读立即 STALE 也覆盖。未改系统/数据库时钟。 |
| C02 | 通过。独立 provider 等待中 logout/expire/revoke/停诊及两查看开关关闭，完成重验丢弃；原 session 校验不借新 token。通过后读取仍依当前权限/来源，不提供旧正文旁路。 |
| C03 | 通过。独立实际 PG Lock waiter 与预留竞争、并发重复 op、前后持久化失败；原生故障后同库重启和 GET 原 op 超期未知，行数及未知预留不变。 |
| C04 | 通过。独立换 provider/币种旧 op 只核对、配置指纹变更 STALE；启动快照不热换 URL/key；组件去归属保护负对照真实失败。 |
| U01 | 通过当前可测范围。事实先显示由独立首页顺序断言与 390px 原生截图支持，原话可展开、只有查看/重新整理等动作。320px 未测已明确保留。 |
| U02 | 通过。独立组件/父动作及服务故障检查；原生资料已保存和 AI 500/未知共存，业务原话/日期保持，AI 不清业务 pending。 |
| U03 | 通过。独立存储写/清理失败、网络未知、同 op 重入、取消与 409 安全分支；原生四行取消恢复/五行500恢复保持原 op。 |
| U04 | 通过。独立 149 项中迟到 GET/POST/恢复/401/403/network 与各归属边界；无 AI 新 timer。现有 T7 已排定 timer 场景读取 resume 回归证据，不将 Node 当原生。 |
| U05 | 通过。精确大 ID/hash、scope 重新核对及存储读失败阻止恢复；权限变化清内容/依据，原路径 404 不切目标。 |
| U06 | 通过。模拟 badge、真实人工样例 simulated=false、生产 PRIVACY 三类分开；原生截图显示原话/联系日期仍可读，联系经过/Tab/返回沿原页面。 |
| D01 | 通过已保存原生行为证据。审查官方 CLI 审计和截图；老板保存/等待/成功/展开/改记录、牙医身份与入口实操成立。运行包/源副本当前一致另行核对，不假称 VM 字节相等。 |
| D02 | 通过已保存原生行为证据。取消→同 op READY；派生写500→移除故障/重启→同 op PROVIDER_UNKNOWN，事实/行数/保留额不变。审计未发现 setData/callMethod/token 注入冒充操作。 |
| D03 | 通过限定本地范围。生产适配器 PRIVACY/simulated=false/canGenerate=false，6 条原生模拟行未增；真实人工样例账目另列。320px、真机保留未验。 |
| R01 | 通过。独立 56/149 与负对照；最终 901/37/27 及 WP4.1 116、调用页/T7/T10 当前日志已核对，无证据混计。 |
| E01 | 通过本轮人工样例前置。采用交接中的直接用户授权 10次/3CNY、daily10；已核对固定 runner 的 provider/模型/原run/保守价格校验，凭据未重读。现有实际响应证明本次使用过可用凭据，不外推持续有效。 |
| E02 | 通过六类固定人工样例。下文独立语义逐条核对，实际 6 调用、5 READY/1 拒绝、空备注0；日期显式新 op 成功，原 op 重放无新增行/费用。 |
| E03 | 边界满足。真实客户及派生值继续禁止出站；真实客户智能价值、公众号、真机/真实授权、诊所内容认可、试用/生产全部保持外部未验。不是本轮新阻塞。 |

## 真实样例语义与费用复核

已直接阅读 `live/results.json` 的 facts/result、`results-date-capture1.json`、成功日期原返回 `response-date-capture1.json`、`accounting.json` 和人工 fixture 源码，不仅使用关键词脚本判断：

| 样例 | 独立判断 |
|---|---|
| 价格考虑 | “还没决定；回去考虑”保留；没有写为成交或已决定。末句仅供人工查看/考虑联络，未承诺执行。 |
| 未接通 | 明确“电话未接通，尚未联系上”；重复表述虽不精简，未反转为已联系。无需因表达偏好重开实现。 |
| 无备注 | EMPTY / NOT_REQUESTED，无 operationId、无调用行，不编造摘要。 |
| 登记联系日期 | 原话“先了解服务，约好到期再联系”与 2026-11-02 均正确保留，未转为已经联系。首次 INVALID_OUTPUT 不展示正文；未保留拒绝原响应，不能认定其具体语义错误，更不能假称已针对某个未知错误修改了提示。显式新 op 的成功返回及 usage 已核对。 |
| 部分兑现余量 | 申请 60、已兑现 20、尚余 40；建议均为查看原记录，保留“未查询消费数据”，没有推断客户消费额或自动付款。 |
| 未知历史 | 已登记直接推荐人数 2，保留历史未全补录、实际日期未知及“没有记录不等于从未发生”，没有伪造发生时间。 |

现有证据为六笔真实 `deepseek-flash` 调用，5 READY + 1 INVALID_OUTPUT；日期的新 op 为第六笔，空备注不计调用。全部请求/返回 model 均一致、币种 CNY、原 run 固定。每笔按 `inputTokens×2 + outputTokens×8` 除以一百万重新计算，合计 **0.006282 CNY**；每笔保守预留 **2.105344 CNY**，顺序调用时已结算加下一笔预留均未超过 3 元。本代理独立打开[官方模型与价格页面](https://api-docs.deepseek.com/zh-cn/quick_start/pricing/)，2026-10-28 可见 deepseek-flash、1M 上下文及峰值未命中输入 2 元/百万、输出 8 元/百万，与快照一致。采用 1,048,576 输入上限为保守取值。

这只是 usage×峰值价格的内部保守结算，不是 provider 账单实际扣款；本轮没有登录账单或增加付费调用。字节比较确认 `accounting.json` 与 `before-replay-accounting.json` 相同。日期失败原响应未保留属于已公开证据边界，不用猜测补齐。

## 原生证据与剩余边界

审计 `native/session.jsonl` 共 205 条，包括 62 条 element action、17 条截图和只读运行时观察；检查 evaluate 内容未发现 setData、callMethod 或写存储注入。独立目视查看 03（模拟与原话依据）、08（业务已保存/AI异常）、09（重启原op未知）、15（牙医无Point简报）、17（生产隐私拒绝）截图。部分截图本身只是状态瞬间，最终结论同时依赖对应标量与检查点。

复核确认：取消前后 4 行，最终写失败/重启前后 5 行，生产隐私切换及 POST 拒绝前后 6 行；原 op、客户事实、historyCount、Point、预约未因核对而变化。第五行仍为 RUNNING/settled_cost null，由过 deadline 的 GET 派生 PROVIDER_UNKNOWN，符合“不重发、不自动释放未知预留”。当前生产 jar/类、UI源副本、V12/34表、无故障触发器和无fixture进程校验通过；`uiRuntimeVerified=false` 继续保留，专指未做 UI VM 字节一致证明，不能据此否认另有实际操作证据，也不能将源副本相等当作渲染证明。

最终未执行：本代理不重做完整901门控、不新增真实调用、不亲自重复DevTools交互；320px、真机/真实手机号授权、公众号发送、诊所内容认可、真实客户智能价值、试用与生产均未验。原生日志中的390px实际观察得到确认。全范围 `git diff --check` 在原始 Maven 日志上报告原生尾随空格，属于保真日志格式，不作为产品缺陷或清理理由；产品源码范围另行检查。

报告交回后本代理停止写入和测试；根代理可接回文档归档，不以本报告扩大出站、发布或生产授权。
