# B2–B4 合并开发交接（冻结）

任务单：[docs/2026-11-03-b2-b4-copilot-handoff.md](../../../docs/2026-11-03-b2-b4-copilot-handoff.md)；注意点：[B0/B1注意点](../../../docs/2026-11-03-miniapp-ui-b0-b1-lessons.md)。

- 起始提交（冻结基线）：`d82d4a4`（产品基线 `72a11c1`）。冻结 head 为包含本文件的提交（见 git log）。
- 范围：B2（patients/points/exchanges）、B3（visit-plans/notices/briefing/components/ai-summary）、B4（index/tenants/staff/profile），共 10 页 1 组件 22 个 WXML/WXSS 文件。JS/JSON、app.wxss/app.json/app.js、其他页面、后端、历史脚本/夹具均未改。
- 性质：纯样式迁移到 `lb-` 基座。本文全部为静态/Node 核对，**未在微信开发者工具或真机渲染，不自签视觉 PASS**。

## 1. 身份与模型

| 角色 | 身份 | 模型 | 内容 |
|---|---|---|---|
| 主作者 | GitHub Copilot CLI 主代理 | claude-opus-5.5 | 通用结构检查、变异检查、booked-label 伴随检查、合并自查、运行全部命令、本交接 |
| 批次开发 | Copilot general-purpose 子代理 ×3（B2/B3/B4 各一） | 平台默认，未单独指定，未记录具体型号 | 各批次 WXML/WXSS 迁移及 `coverage-B2/B3/B4.md` |
| 非作者 review | Copilot code-review 子代理 | gpt-6.1-sol | 见 §6 |

## 2. 白名单与状态

| 批次 | 文件 | 开发 | 结构检查 | 作者自查 | 非作者 review | DSH/Codex |
|---|---|---|---|---|---|---|
| B2 | patients、points、exchanges 的 `.wxml/.wxss`（6） | 完成 | PASS | 完成 | PASS WITH NOTES（已修复） | 未开始 |
| B3 | visit-plans、notices、briefing、components/ai-summary 的 `.wxml/.wxss`（8） | 完成 | PASS | 完成 | PASS WITH NOTES（已修复） | 未开始 |
| B4 | index、tenants、staff、profile 的 `.wxml/.wxss`（8） | 完成 | PASS | 完成 | PASS WITH NOTES（已修复） | 未开始 |

逐页 view/state、条件分支、角色、表单/可点项、每屏主按钮数、导入链元素选择器逐属性核对、追加规则及理由，分别见：

- [coverage-B2.md](coverage-B2.md)：patients / points / exchanges
- [coverage-B3.md](coverage-B3.md)：visit-plans / notices / briefing / ai-summary
- [coverage-B4.md](coverage-B4.md)：index / tenants / staff / profile

这三份为批次作者清点，主作者已逐项合并复核，计数以 §4 结构检查输出为准。

## 3. 共享影响与消费者

| 被改文件 | 被谁导入/使用 | 处理 | 需回归 |
|---|---|---|---|
| `pages/patients/patients.wxss` | points、briefing（`@import`） | 旧内容逐字节保留为前缀，只在末尾追加 `patients__` 规则 | points、briefing（本任务内） |
| `pages/notices/notices.wxss` | appointments（B0，经 visit-plans 链）、visit-plans | 旧内容逐字节保留为前缀，只追加 `notices__` 规则 | appointments（B0 已验，同角色同数据对照） |
| `components/ai-summary/*` | workbench（B0 已验）、patients、briefing | 顶部加 `@import "../../app.wxss"`，根节点加 `lb-ui`，组件 JSON/JS 不改，保持默认样式隔离；组件内只用 `lb-`/`ai-summary__` 类 | **workbench**（B0）组件卡片对照 |
| visit-plans/exchanges/points/briefing 页内 | 导入 appointments→notices→member-home→member、member-home、patients 的元素选择器 | 新增规则全部以页前缀限定；不增改裸元素规则/全局 `button::after` | 本任务页 |
| index、tenants、staff、profile | 无其他页导入 | index 删除全部旧规则（含裸 `button{}`/`button.primary{}`，仅作用于本页） | 本任务页 |

`app.wxss` 未改，B0/B1 已验 5 页不受基座变化影响；只有上表 appointments、workbench 通过共享文件受影响。

## 4. 本任务新增检查（本目录）

| 文件 | 作用 |
|---|---|
| `structure-check.cjs` | 11 单位通用结构核验：行为标签多重集/顺序/祖先链、裸 else 与 elif/else 相邻、三元动态类条件及分支空值、可见文字（仅允许去 `›`）、类名只许 `lb-`/本单位前缀、根节点 `lb-ui lb-page`（组件 `lb-ui`）、`disabled`↔同表达式 `lb-btn-off` 双向配对、JS/JSON 不变、WXSS `@import` 不变（组件可加 app.wxss）、被导入文件旧内容为字节前缀、新选择器必须前缀限定（含 `@media`）、前缀不出现在其他页 WXML、app.json/app.js 不变；`hover-class` 视为行为属性 |
| `mutation-check.cjs` | 24 个针对性破坏（裸 else、elif 前插空节点、Tab 条件互换/取反、组件折叠条件、disabled 表达式、多余 lb-btn-off、事件名、data-*、hover-class、旧类、可见文字、根类、非三元动态类、按钮移出条件、被导入规则改动、裸元素选择器、跨前缀、@import、组件未限定类、保留旧 hover 规则改动、全局 button::after、JS 改动、他页使用前缀），每个必须被检出；结束在 `finally` 中恢复源码 |
| `booked-label-check.cjs` | 历史 `notes/wp6-2-evidence/booked-label-check.cjs` 的伴随版：同五条断言，只把锚点里的 class 属性泛化（预览锚固定到 `item.actualCompletedDate` 开头），对基线与工作区都执行。历史脚本本身不改 |

## 5. 命令与结果（macOS 26.6.2，Node v25.9.0；不是 WSL 正式证据）

基线结果在 `git worktree add --detach <tmp> d82d4a4` 的临时副本中同命令运行，结束后已删除副本。

| 命令 | 基线 d82d4a4 | 工作区 | 说明 |
|---|---|---|---|
| `node notes/miniapp-ui-evidence/B2-B4/structure-check.cjs` | — | 0 | 11 单位 PASS（计数见下） |
| `node notes/miniapp-ui-evidence/B2-B4/mutation-check.cjs` | — | 0 | `PASS 24/24 mutations caught; files restored.`；随后 `git status` 确认源码恢复 |
| `node notes/miniapp-ui-evidence/B2-B4/booked-label-check.cjs` | — | 0 | 基线与工作区同表达式，五条断言均成立 |
| `node notes/wp7-1-real-entry-evidence/run-page-checks.cjs` | 0 | 0 | |
| `node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp7-1-r2-evidence/phone-errors-check.cjs` | 0 | 0 | |
| `node notes/miniapp-ui-evidence/B1/structure-check.cjs` | 0 | 0 | B1 已验三页回归，不代表本任务 |
| `node notes/miniapp-ui-evidence/T-POINT/legacy-title-check.cjs` | 0 | 0 | |
| `node notes/t12-evidence/t12-miniapp-profile-state-check.js` | 0 | 0 | |
| `node notes/t16-evidence/t16-page-closeout-check.js` | 0 | 0 | |
| `node notes/t7-evidence/t7-miniapp-state-check.js` | 0 | 0 | |
| `node notes/wp4-1-evidence/page-check.cjs` | 0 | 0 | |
| `node notes/wp5-1-evidence/point-page-check.cjs` | 0 | 0 | |
| `node notes/wp5-3-evidence/notice-entry-check.cjs` | 0 | 0 | |
| `node notes/wp5-3-evidence/notice-page-check.cjs` | 0 | 0 | |
| `node notes/wp6-2-evidence/plan-page-check.cjs` | 0 | 0 | |
| `node notes/wp7-1-real-entry-evidence/build-check.cjs` | 0 | 0 | |
| `node notes/wp7-1-real-entry-evidence/component-check.cjs` | 0 | 0 | |
| `node notes/wp7-1-real-entry-evidence/entry-page-check.cjs` | 0 | 0 | |
| `node notes/wp7-1-real-entry-evidence/independent-findings-check.cjs` | 0 | 0 | |
| `node notes/wp7-1-real-entry-evidence/legacy-probes.cjs` | 0 | 0 | 运行会重写 `legacy-1/2/3.log`，运行后已 `git checkout` 还原，历史证据不改 |
| `node notes/first-flow-evidence/patient-page-check.cjs` | 1 | 1 | 基线失败，去除路径后输出逐字节相同 |
| `node notes/t10-evidence/t10-miniapp-page-state-check.js` | 1 | 1 | 同上 |
| `node notes/wp2-2-evidence/owner-access-page-check.cjs` | 1 | 1 | 同上 |
| `node notes/wp4-2-evidence/component-check.cjs` | 1 | 1 | 同上 |
| `node notes/wp5-2-evidence/exchange-page-check.cjs` | 1 | 1 | 同上；技术门槛已登记的基线失败 |
| `node notes/wp5-2-evidence/id-page-check.cjs` | 1 | 1 | 同上；技术门槛已登记的基线失败 |
| `node notes/wp5-2-evidence/independent/wp52-independent-page-probes-20261024.cjs` | 1 | 1 | 硬编码 `/mnt/d/...` WSL 路径，本机不可运行，留原 WSL 环境 |
| `node notes/wp6-2-evidence/booked-label-check.cjs` | 0 | **1** | 唯一新增差异：历史脚本锚点硬编码旧类 `section-title`/`preview`，样式迁移后锚点失配（`current step time expression reachable`）。逻辑不变由伴随检查在基线与工作区同时证明；按规则不改历史脚本，请 Codex 在 WSL 复核时按此登记 |
| `git diff --check d82d4a4` | — | 0 | |

结构检查计数（行为标签 / elif-else / 动态 Tab 条件 / disabled 配对 / 追加或新规则）：patients 69/7/3/8/16，points 72/11/5/14/17，exchanges 55/0/4/11/10，visit-plans 73/7/0/9/5，notices 50/3/2/8/4，briefing 54/10/10/15/12，ai-summary 16/1/1/2/8，index 15/4/1/1/7，tenants 12/4/0/0/4，staff 21/5/0/2/7，profile 11/2/0/3/5。

未运行：后端全量（无后端变更）、DevTools/真机/截图（本机无环境，不安装）、WSL 正式证据。

## 6. 作者自查与非作者 review

**作者自查（claude-opus-5.5）**：

- 逐单位核对注意点 §1：页面根类、前缀、禁用配对、元素选择器穿透、被导入文件字节前缀、组件隔离。
- `lb-btn-primary` 逐分支核对，每个可达状态最多一个（多处出现位于互斥分支）。
- `app.wxss` 无标签选择器，组件 `@import` 不引入组件 WXSS 不允许的选择器。
- 危险操作使用 `lb-btn-danger`。
- 状态标签不以绿色 `lb-tag` 表示未知/失败。

**非作者 review（2026-11-03）**

- **身份**：Copilot code-review 子代理（只读，非作者）。
- **模型**：调度指定为 gpt-6.1-sol，推理强度用平台默认。子代理自述无法看到确切模型标识。
- **范围**：三个角度：行为结构、WXSS 层叠与消费者、微信平台差异。不改文件，不运行会改写文件的 mutation-check 和 legacy-probes。
- **审查做了什么**：
  - 对 11 个模板按顺序比对非 class 属性。
  - 抽查事件目标、新增容器、表单/label、条件链和选中 Tab。
  - 核对 patients/notices 的字节前缀，以及 JS/JSON/app.* 不变。
  - 追踪导入链、选择器特异性、text 显示、button 边框、组件隔离与 import、disabled 配对、状态色。
- **审查运行的命令（均退出 0）**：
  - `git diff --check`，以及独立 Python 探针。
  - B2-B4 的 `structure-check`、`booked-label-check`。
  - wp7-1 `build-check`、`entry-page-check`、`component-check`。
  - wp4-1 `page-check`、wp5-1 `point-page-check`、wp5-3 `notice-page-check`、wp6-2 `plan-page-check`。
  - `phone-errors-check`、B1 `structure-check`、T-POINT `legacy-title-check`。
- **结论**：`PASS WITH NOTES`。无行为、层叠或平台阻断项。原生 disabled 色、组件 import 和窄屏渲染未经 DevTools/真机验证，不构成视觉验收。
- **发现 1（note）**：`components/ai-summary/ai-summary.wxml` 第 15–16 行，「核对原整理操作」和「整理已有记录/重新整理当前记录」是新加的 `lb-btn-primary`。嵌入 workbench ready 态后，同屏主按钮从 2 个变成 3 个。
  - **已修复**：两处降为 `lb-btn`（保留同表达式 `lb-btn-off`）。
  - **复核受影响范围**：`structure-check d82d4a4 ai-summary` PASS（16/1/1/2/8）；wp7-1 `component-check` 退出 0（148 项）；`run-page-checks` 退出 0；`mutation-check` 24/24，源码已恢复。
  - **另行登记**：workbench 自身原有两个主按钮属于 B0 范围，本任务不改，交 DSH/Codex 判断。

## 7. 需产品/DSH 确认的样式决定

1. notices 详情「查看最新记录」由主按钮降为普通按钮，避免同屏两个主按钮。
2. profile「更新手机号」用 `lb-btn-danger` + `lb-notice-warn`，profile ready 态无主按钮。
3. staff「撤销权限」用 `lb-btn-danger`，未加说明文字（JS 确认弹窗已说明后果）。
4. tenants 保留 `hover-class="tenants-page__merchant--hover"` 及其旧规则（按压色 #f4f7ff 为旧色值）。
5. busy/disabled 时微信默认 `button[disabled]` 样式可能覆盖行内按钮底色/文字色（与 B0/B1 写法一致），需实际渲染确认。
6. ai-summary 组件内 `@import "../../app.wxss"` 在开发者工具/真机基础库的实际生效，以及 workbench 中组件外观，需实际渲染确认。
7. `text` 上用 `lb-notice` 依赖前缀规则 `display:block`，需实际渲染确认。

## 8. DSH/Codex 剩余项（不自签）

参考用的逐项实操场景单（入口、角色、样本、触发方式、看什么）见 [dsh-scenario-sheet.md](dsh-scenario-sheet.md)，以 Codex 执行单为准。

- 按任务单 §5 场景组表，B2/B3/B4 三栏分别实操：11 单位正常/空/加载/错误/禁用/未知分支，320/390 宽，长姓名/诊所/原因/时间，正负 18 位数量，Tab/分页/详情返回/重复操作。
- B0 回归：workbench（ai-summary）、appointments（notices.wxss 追加规则）同角色同数据对照。
- §7 各项实际渲染确认。
- WSL 原环境复跑 §5 命令，并登记 wp6-2 booked-label 历史锚点失配。
- 新的非作者独立验收者分别给 B2/B3/B4 结论后，才交 B5。本任务不开始 B5、不 push、不改主进度/方案/dashboard/历史证据。

## 9. 补充非作者 review：B0/B1 注意点 §1 逐条（2026-11-03）

首轮 review 没有逐条回应[注意点§1](../../../docs/2026-11-03-miniapp-ui-b0-b1-lessons.md)，尤其缺简写重置、旧后代规则失效、视觉/读屏顺序、文字与精度四项。因此请同一非作者 code-review 子代理（调度指定 gpt-6.1-sol，只读）对 `d82d4a4..ba6e98c` 补审。

**结论：`PASS`（静态，不是视觉验收）。无新发现；首轮 ai-summary 主按钮问题已关闭。**

| §1 注意点 | 结论 | 主要依据 |
|---|---|---|
| 导入链是实际影响面 | PASS | patients/notices 旧内容分别为 2009/728 字节前缀；workbench、appointments、member、member-home、member-points 文件逐字节未改，只经 notices 的不匹配前缀规则及 ai-summary 组件受影响 |
| 类特异性不保护未声明属性 | PASS | 逐属性核对 app.wxss 中 button/tab/表单的 margin/padding/border/尺寸；导入的 input 高度由 `.lb-input` 覆盖；text display/margin 由文本类覆盖 |
| CSS 简写重置分量 | PASS | `.ai-summary__source{border:none}`（0,1,0）不清除 `.lb-row + .lb-row` 分隔（0,2,0）；全边框规则只作用于非 `lb-row` 的卡片按钮；无前缀规则重置 `.lb-field` margin；无 `font:` 简写 |
| 换类名使旧后代规则失效 | PASS | 逐单位核对旧 `.tabs button`、`.patient-row text`、`.toolbar`、min-width 等，均由 lb- 类或前缀规则补齐（briefing Tab 折行显式恢复）；11 个单位旧样式无 media query；workbench 520px 断点未改 |
| WXSS 按本平台审 | PASS（静态） | disabled/off 同表达式；无新属性选择器；tenants hover 保留；无新增 `:has()/:not()`；原生 disabled 色与组件 import 实效仍需真机 |
| WXML 看结构 | PASS | 独立比对 11 单位交互/文本顺序流及全部非 class 表达式 |
| 视觉顺序和读屏顺序 | PASS | 无交互或文本节点重排；变更规则无 `order`/反向 flex/绝对定位 |
| 组件不等于页面 | PASS（静态） | 组件默认隔离、JS/属性/事件不变；import 的基座无标签/ID/属性选择器 |
| 保持文字与精度 | PASS（静态） | 非 class 表达式全同，无数值格式化；长余额/数量有显式断行，原因保留 pre-wrap；除原有 ai-summary 三行折叠外无新截断。长内容实际渲染未测 |

补审命令（均退出 0）：git diff/show/`--check`；Python 探针（旧后代与 media 清单、新简写清单、交互/文本/表达式比对、字节前缀/页面不变/导入使用方、前缀独占）；B2-B4 `structure-check`、`booked-label-check`；B1 `structure-check`；带夹具预载的 wp5-1 `point-page-check`、wp7-1 `component-check`。未改文件，未运行 mutation-check/legacy-probes。
