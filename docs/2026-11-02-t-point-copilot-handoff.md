# Copilot 执行单：T-POINT 可见术语统一

2026-11-03最终状态：本任务已完成联合补验、DSH确认与非作者本地限定PASS，见[联合归档](../notes/miniapp-ui-evidence/T-POINT-B1/README.md)及[最终报告](../notes/miniapp-ui-evidence/T-POINT-B1/final-independent-acceptance.md)。以下为原交接与实施要求，历史“未开始/待验”不是当前状态；真实能力未验，B2本轮未开始。

初始交接（2026-11-02，历史）：接手条件已满足，B0已获[非作者本地限定PASS](../notes/miniapp-ui-evidence/B0/final-independent-acceptance.md)，归档提交`5941276`。本执行单当时交Copilot开发及代码review，完成提交后停写；当时产品尚未修改。当前状态以下条更新为准。

2026-11-03状态更新：Copilot已于`3f89442`交付代码及[报告](../notes/miniapp-ui-evidence/T-POINT/handoff.md)，以下为原实施要求。用户已确认改为[T-POINT技术核验](../notes/miniapp-ui-evidence/T-POINT/technical-gate/README.md)通过后允许[B1开发](2026-11-03-b1-copilot-handoff.md)，两项UI及最终验收合并、分别结论；取代下方原先“本项最终PASS后才进入B1”的时点限制，其他范围/用例不变。

## 1. 接手与依据

1. 获取包含本文的最新远端提交，核对 `git status`、分支及实际起始 HEAD；确认 `5941276` 之后没有未交接的产品改动。工作区有未知改动时保留并交回，不覆盖。
2. 阅读 `AGENTS.md`、[协作规则](superpowers/plans/2026-09-07-agent-development-workflow.md)和[三方交接 §8](2026-11-01-miniapp-ui-copilot-dsh-handoff.md#8-t-point界面统一使用积分)。**范围、术语映射、PT-01～PT-05 用例以§8为权威**；发生冲突先定位，不另造规则。
3. 从[UI 方案 §6.5](../notes/2026-11-01-miniapp-ui-ux-review.md#65-全量批次与覆盖清单)确认顺序：B0 → T-POINT → B1–B4 → B5。本次只完成 T-POINT，保留现有样式及页面结构。

执行工具：GitHub Copilot；模型及推理等级由执行者按实际配置记录，当前未指定。开始时创建 `notes/miniapp-ui-evidence/T-POINT/handoff.md`，登记起始提交、写入负责人、实际工具/模型，以及作者自查和非作者 review 的身份区别。同一时点只有一个写入者。

## 2. 最小实施范围

目标：用户可见的 `Point` 使用“积分”，数量单位使用“分”；例如“积分余额：100 分；其中 60 分申请兑换中”。整数和精确字符串、余额内申请说明、兑现/取消/更正、权限及通知隐私含义保持原规则。

先用 `rg` 分类枚举，逐项修改可见文字，不做全仓机械替换：

| 分支 | 允许修改 | 必须保留 |
|---|---|---|
| 小程序展示 | 注册页/组件的 WXML 文字、无障碍标签；JSON 导航标题；JS 弹窗、错误及系统标签 | 路径、注册、事件、条件、dataset、字段、请求、timer 和异步所有权逻辑 |
| 服务端文字 | §8.2 列出的 ledger、notification、memory、briefing 展示来源 | API/错误码/SQL、载荷结构、计算、模型协议/事实键/哈希/提示词 |
| 旧系统记录 | 在已有展示入口对白名单旧系统标题作映射，新通知使用新文案 | 旧数据库载荷、记录和发送状态；姓名、备注、老板原因等用户原文 |
| 当前测试 | 更新可见字符串断言；为新增映射补最小行为测试 | 行为反例、权限/接口断言、所有历史日志/截图/验收证据 |

已知页面入口见§8.2，执行时同时核对 `app.json.pages` 与 `components/ai-summary`；对其他文件发现的可见残留给出处理归属。后台管理员网页、未注册旧页面、原型与历史规格保留；不扩大为 B1 样式迁移或旧缺陷修复。`D-G0-17` 等跨任务遗留仍单独跟踪。

旧标题映射至少验证：已知旧标题显示新术语、新标题保持正确、未知系统标题原样保留、含 `Point` 的用户原文不变。按实际展示字段识别系统标题，不替换整段接口文本，不改存储、不重发通知。复用已有入口，不建翻译框架。

## 3. 开发与代码 review 的完成条件

1. **枚举**：交付“文件/位置、旧文案→新文案、类别”的清单；残留逐项归入技术标识、用户原文、历史证据或范围外，不用全仓零命中作为目标。
2. **实现**：只提交当前术语及必要映射/测试；逐文件 diff 证明技术名称、数量表示和行为逻辑未改。新分支留最小行为检查；不增加依赖或新环境。
3. **复核**：检查 PT-01～PT-05 的代码侧条件，特别是系统标题与用户原文边界、大整数精度、直接/额外推荐奖励隐私、错误码不变。记录实际 reviewer/模型、是否参与编码、发现及修复；作者 review 明记自查。仅有静态推演时写静态，不代签 UI 或集成验收。
4. **交付**：commit 本任务代码、测试和交接记录，记录 base/head、文件清单、实际检查命令/结果与未执行项，随后停写。Copilot 不修改主进度、正式计划、dashboard 或 B0 证据，不启动 B1，不自行 push。

Copilot 当前没有微信开发者工具、Docker 和本地 WSL 验证环境；直接完成能做的开发、测试代码和代码 review，**不配置新环境**。不能运行的检查保留为待 Codex 执行，不把普通 `mvn test` 跳过 PG 用例当作集成通过。不得为了“通过”删除断言或调整业务语义。

## 4. 留给 DSH / Codex 的验收交接

交接记录按 PT-01～PT-05 逐项标注证据与状态，并给出可在现有 FAKE 环境执行的最短步骤：

- DSH：冻结版本的首页、积分明细/详情、调整和兑现、查看权限、标题/弹窗及新旧通知；320/390 宽正负数量和长数量，按亲测/看图分别记录。使用现有环境，不复制 B0 的旧截图冒充新术语。
- Codex：在既有 WSL 运行 `node notes/wp7-1-real-entry-evidence/run-page-checks.cjs` 和 `node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp7-1-r2-evidence/phone-errors-check.cjs`；按实际影响补积分、兑换、通知与简报 Page/PG 检查，使用现有隔离测试资源，不重置当前 UI 演示数据。
- 现有定向入口包括 `notes/wp5-1-evidence/point-page-check.cjs`、`notes/wp5-2-evidence/exchange-page-check.cjs`；服务端测试按§8.3及实际修改选择 `ClinicPointIT`、`MemberPointIT`、`PointExchangeIT`、`BriefingIT`、`AiSummaryIT` 和通知相关类。提供受影响类/断言及建议命令，Codex核验既有PG门控后执行，不无故重跑全套997项。

只有 DSH 确认和 Codex 非作者最终 PASS 后才关闭 T-POINT，再进入 B1。真实微信、手机号授权、产品真实 LLM、真机、上传、部署与 WP7.2 继续暂停；不读取私有凭据或真实客户数据。B0 已通过部分作为基线沿用，不重新验收整批。
