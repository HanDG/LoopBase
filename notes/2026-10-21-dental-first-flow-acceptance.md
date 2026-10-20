# 首条诊所业务流：独立本地 Task 验收

日期：2026-10-21。最终送审提交：`192aa354e71d5bdb551981108535e526f34f0e3b`。

**结论：通过 WP1.1 当前首流消费部分，以及 WP2.1 / WP3.1 的本地 Task 验收。** 已发现的 PUT 幂等实现缺陷和跨诊所组合场景缺证均已闭合；本次审阅范围内没有未关闭的实现缺陷或必需验收证据缺口。这不是完整 WP1、身份 M5、真实微信/真机或生产 GO。

## 依据、角色与送审范围

- 业务依据：[首流子计划 v0.3](../docs/superpowers/plans/2026-10-09-dental-first-flow.md)及[一期补充契约 v0.3 §3–4.3](../docs/superpowers/specs/2026-10-09-dental-business-contract.md)。分工依据：[协作规划 §3.2 / §4.1](../docs/superpowers/plans/2026-09-07-agent-development-workflow.md)；唯一进度主记录为 [implementation-progress.md](implementation-progress.md)。
- 实现及主要验收执行者：根 Codex/GPT-6。前端独立复审者：`/root/first_flow_ui_review`，Codex `gpt-6-sol` / `high`。后端独立复审及本次最终本地验收者：`/root/first_flow_backend_review`，Codex `gpt-6-astra` / `xhigh`。两名复审者均未参与产品或测试实现；最终验收者没有兼任产品经理。
- 提交链：`e2919e5` 为核心实现与全量门禁，`6ba39ff` 为服务重启补证，`a112e18` 为原生实操与牙医称呼/按钮无障碍名称修订，`192aa35` 为跨诊所组合场景测试及输出。后三轮未修改后端生产源码；最后一轮未修改任何产品源码。
- 根在提交并停止全部写入后交接。验收者先只读审计；跨诊所缺证发现后停止验收并交回根补证；根提交 `192aa35`、工作区干净后，验收者重新接手唯一文档写入权，只落本报告、主记录及两份证据 README。没有改计划 checkbox、dashboard、产品、测试、数据库或运行服务。

## 逐项验收

| 首流要求 | 已核对的实际证据与静态判断 | 结论 |
|---|---|---|
| WP1.1 当前消费的术语、安全与日期表达 | 正式页面使用“牙医”，后端仍沿用 OWNER/FRONTDESK；推荐人尾号、本诊所查找范围、历史未知日期、空选填和原始登记来源均可见。只验收本流使用部分，没有据此扩大为完整业务包或通用模型冻结 | 通过 |
| 老板及牙医真实页面录入、保存回读 | 原生 N1–N7 / N10–N13：两身份经正常登录与选诊所，保存姓名/手机号；牙医空推荐、空情况正常。截图 05/06/08、页面 data 与 PG 回读的姓名、关系、日期、原话和角色相符；两者退出重登后可回看 | 通过 |
| 既有身份复用、跨诊所独立资料、同号核对 | 新增 `existingIdentityIsReusedAcrossClinicsWhileProfilesAndHistoryStayIndependent`：先有身份、两诊所分别 HTTP 建档，身份总数不增、两份资料共用原 identity、患者 ID 不同；改甲后乙的详情及历史深比较不变，双方详情/历史越权均 404。既有 PG 与原生 N8/N9 另证同号同名复用、异名拒绝且原资料不变 | 通过 |
| 原子失败、并发唯一与幂等 | PG 历史写入失败注入后身份/角色/资料/历史/操作均无残留；真实等待交错保证同号只一份。POST 和两种 PUT 原载荷重放不增历史，变载荷拒绝，换号后旧已成功 POST 不建多余身份。原生 N11 两次保存点击处于同一在途区间，最终只有一份资料、一条 REGISTER、一笔登记操作 | 通过 |
| 推荐边界及历史来源 | PG A→B/B→A 两序交错不成环，跨诊所引用拒绝；源码在诊所载体锁后重读链。原生 N5/N6 证未来日期拒绝、历史未知保留 null、原表单和修改前后内容可回看；普通关系默认业务日期及纠正日期保留逻辑经定向源码/运行期证据核对 | 通过 |
| 权限、身份生命周期与锁序 | 既有 PG 覆盖无会话/平台/MEMBER/管理员错误 scope、伪造上下文，保存与撤权/转让/停诊/退出八种顺序、建档/合并两序及无资料合并正例。静态确认服务端上下文、MyBatis 新鲜读和 source-session 重验；grant → 身份升序（actor-only NOKU / target UPDATE，同 id 去重）→ tenant NOKU → patient → session；禁用 MEMBER 不复活，建档不签发患者授权依据 | 通过 |
| 页面所有权、未知结果重试 | 最终患者页 11 组、T10、T7 输出通过；复核实际 Page handler 与流程代次/token/scope 保护。未知网络结果使用原 operation/载荷，重新核对身份/诊所后重试；成功写入后 GET 失败只重读；隐藏/退出/切换后迟到回包无副作用。新页无 timer/自动 retry；既有 T7 覆盖动作前排定、动作后触发 timer 的失效边界 | 通过 |
| 完整产品路径、错误/取消/返回/重复操作 | 原生 N1–N15 及 session 原始响应覆盖工作台→查找→新建/复用→概览/登记经过→编辑推荐/记一句→回看→工作台；错误保留输入、取消不写历史、空结果、双方退出重登与重复点击均有结果。截图 13 的真实滚动使保存/取消可见；没有依赖原型侧栏或内存演示数据 | 通过 |
| 刷新、重登及服务重启持久化 | 原生 N4/N13 证重开项目、双方重登后回读；另有打包服务旧 PID 74060 关闭、新 PID 74224 启动，同一隔离库下 OWNER/FRONTDESK 全新 HTTP 登录，三位原患者及全部历史与重启前快照 `assert.deepEqual` 一致。两类证据分别成立 | 通过 |

核心输入为 [ClinicPatientIT](../backend/src/test/java/com/loopbase/channel/clinic/ClinicPatientIT.java)、[PatientService](../backend/src/main/java/com/loopbase/kernel/memory/PatientService.java)、既有身份/会话接缝及正式小程序患者页。后端生产源码相对 `e2919e5` 无差异；当前 `PatientService.java` SHA-256 仍为 `D2B360DDFDFFB8090601637A7D3CF1D0344DF8D3013E439821EBD6FC7AB2A17B`。

## 执行证据与缺陷闭合

| 执行批次 | 范围与结果 | 原始证据 |
|---|---|---|
| 既有 WSL 全量门禁 | `bash scripts/backend-pg-tests.sh`：199 项，失败/错误/跳过均 0；16 个具体 IT 类全部执行，含当时首流 21 项、ArchUnit 与身份回归 | [full-gate.log](first-flow-evidence/full-gate.log) |
| 本轮 WSL 首流整类 | `cd backend && mvn -ntp test -Dloopbase.postgres.enabled=true -Dtest=ClinicPatientIT`：22 项，失败/错误/跳过均 0；日志有测试源码重新编译、真实 PostgreSQL `loopbase_test` 连接及 BUILD SUCCESS | [cross-clinic-pg.log](first-flow-evidence/cross-clinic-pg.log) |
| 最终前端自检 | 患者页 11 组、T10、T7 均通过，属于 Node 行为证据 | [11 组](first-flow-evidence/native/page-check.log)、[T10](first-flow-evidence/native/t10-check.log)、[T7](first-flow-evidence/native/t7-check.log) |
| 原生页面与事实回读 | 官方工具在真实模拟器页面执行 tap/input；picker/switch 使用组件 change。182 个调用响应中 177 成功、5 个校准失败，不是 177 项业务测试。最终库有五位虚构患者，本轮两位对应四条历史，延迟函数/触发器残留均 0 | [原生矩阵](first-flow-evidence/native/README.md)、[session.jsonl](first-flow-evidence/native/session.jsonl)、[db-readback.json](first-flow-evidence/native/db-readback.json) |
| 打包服务重启 | 独立库 `loopbase_first_flow_20261020`；停止旧服务后启动新服务，两角色全新登录，快照深比较通过 | [seed](first-flow-evidence/runtime-seed.log)、[首次服务](first-flow-evidence/runtime.log)、[重启服务](first-flow-evidence/runtime-restart.log)、[verify](first-flow-evidence/runtime-verify.log)、[快照](first-flow-evidence/runtime-snapshot.json) |

199 项与 22 项是不同时间、互有重叠的执行批次，不能相加或把本轮写成新的全量门禁。最后一轮只有测试新增且生产代码未变，没有具体新疑点，未重复运行 199 项。

此前独立审阅发现的唯一实现 P1 是 PUT 重放时 JSON 数字节点宽度不同导致相同载荷 409。根在两端点取得真实失败后，统一将请求载荷 JSON 往返解析再比较；修复后原载荷返回原结果、变化载荷仍 409、历史数不增，见 [PUT 红灯](first-flow-evidence/put-retry-red.log)及[原 21 项绿灯](first-flow-evidence/green-all.log)。actor 一律 UPDATE 的临时缺保护对照两序中实际出现 `DeadlockLoserDataAccessException`，见 [unsafe-actor.log](first-flow-evidence/unsafe-actor.log)；原字节恢复并核对哈希后才运行全量门禁。编译失败与锁观察器失误没有当作有效业务反例。

本次最终验收在 `a112e18` 发现的唯一新增缺口是“既有身份在两诊所分别建档”的组合场景没有实测，当时未放行且未写验收 PASS。`192aa35` 新用例通过真实 HTTP/PG 把身份复用、资料与历史独立、双向跨诊所拒读放在同一场景中验证，定向复核确认闭合。没有因静态代码看起来正确而省略这项计划要求。

## 原生真实性及独立检查边界

验收者实际逐项重算当前源文件与隔离副本的 33 项 SHA-256，均与[清单](first-flow-evidence/native/source-manifest.json)一致；测试专用 config 差异单列。后续 `192aa35` 只新增测试与证据，未改变这批小程序文件。实际查看了截图 [05](first-flow-evidence/native/05-owner-overview.png)、[06](first-flow-evidence/native/06-dentist-workbench.png)、[08](first-flow-evidence/native/08-dentist-history.png)、[13](first-flow-evidence/native/13-form-bottom.png)，并逐条核对 session、原生 README、SQL 回读和前端日志。牙医工作台没有员工管理入口；来源角色、尾号、未知日期、原话和真实时间与保存事实相符。

原生五次工具失败已保留：一次宽选择器后的查找失败及四次 SDK 超时。早期宽选择器误点保存形成合法空推荐建档，随后从详情补记，没有冒称最初已查找成功；switch tap 未触发 change 后采用工具支持的组件事件；重编译后 SDK 超时经关闭重开隔离项目恢复。八秒延迟只用于保证重复点击处于在途状态，不代表性能数据，已清理。这些事实没有被成功响应计数掩盖。

验收者亲自执行的是只读 Git/源码/规格/日志/JSON 检查、文件哈希及归档截图查看；没有自行重跑后端、PG、seed、运行服务或 DevTools 操作。运行证据来自根的实际执行及前端独立代理的自检；验收者独立审阅其原始结果与断言后作结论。文档写入权交接后只新增/更新四份指定验收文档，并检查差异、链接与提交范围。

## 未执行项与交接

此次允许 fake 身份和虚构患者的本地业务验收，官方工具登录不等于真实患者微信授权。真实微信、真机、用户现场体验、完整 WP1、患者本人入口、Point、预约、公众号、诊所试用及生产均没有在此获验收或启动。服务重启 HTTP、Node 自检、DevTools 原生实操各自有证据，互不替代。

2026-10-20 的工具未连接/最终未就绪记录保留为历史；本报告更新当前本地 Task 结论。计划 checkbox/dashboard 留给产品经理在独立验收提交后按职责处理；本验收者不兼任调度、不启动后续业务包。本次仅提交明确归属的四份文档到本地，不 push；提交后停止写入并交回根。
