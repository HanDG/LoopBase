# B0 交接记录：共用样式基座 + 工作台 / 预约页试点

```text
批次 / 起始提交 / 当前冻结提交：B0 / ab33067 / 3ac8173
当前写入负责人 / 下一个接手方：Codex产品经理（独立PASS后的归档）/ Copilot（T-POINT，尚未开始）
执行工具 / 实际模型或人工：GitHub Copilot CLI / Claude Opus 5
```

依据：[UI 方案 v0.5](../../2026-11-01-miniapp-ui-ux-review.md) §6.1 样式边界、§6.2 首批文件、§6.4 验收项；
[交接规则](../../../docs/2026-11-01-miniapp-ui-copilot-dsh-handoff.md) §4.1 白名单、§4.2 review 清单、§7 记录模板。

---

## 1. Copilot 开发

### 1.1 实际变更文件（4 个，未超出 §4.1 白名单）

| 文件 | 操作 | 说明 |
|---|---|---|
| `miniapp/app.wxss` | 新增 | 共用样式基座，60 条选择器 |
| `miniapp/pages/workbench/workbench.wxml` | 改 | 迁移到 `lb-` 类 |
| `miniapp/pages/workbench/workbench.wxss` | 改 | 由 100 行缩为本页专有布局 |
| `miniapp/pages/appointments/appointments.wxml` | 改 | 迁移到 `lb-` 类 |

**`miniapp/pages/appointments/appointments.wxss` 实际改动 0 行**（白名单允许 2 行）。
该文件被 `visit-plans.wxss` 导入，不改动即可把下游回归风险降到零。

未触碰：任何 `.js`、`.json`（含 `app.json`）、后端、数据库、其他 13 个页面、`ai-summary` 组件、
`business-flow.prototype.html` 位置。`app.wxss` 由微信框架自动作为全局样式加载，无需注册，故 `app.json` 无改动。

### 1.2 `app.wxss` 的作用范围自证

- 60 条选择器**全部包含 `.lb-` 类**（脚本核对，0 例外；§2.5 修复后由 57 增至 60）。
- **无**任何全局 `page` / `button` / `text` / `input` / `textarea` / `label` / `view` 元素规则。
- `::after` 边框清除只出现在 `.lb-btn::after`、`.lb-tab::after`、`.lb-rowbtn::after` 三处，**没有全局 button 例外**。
- 未全局定义 `.card` / `.hint` / `.title` 等旧页面在用的类名。
- 设计令牌（CSS 变量）定义在 `.lb-ui` 上而非 `page` 上，由根节点向后代继承。
- 全仓 `grep 'lb-'` 命中文件仅 4 个，与上表一致；**未迁移页面不含任何 `lb-` 类名**，因此 `app.wxss` 对其在选择器层面不可能匹配。

令牌取自仓库已有的 `pages/workbench/business-flow.prototype.html`：
`--lb-ink:#223a36 / --lb-muted:#62756f / --lb-primary:#256957 / --lb-line:#dce6df / --lb-primary-soft:#eef5ef / --lb-danger:#a43c30`，
外加 6 级间距（8/16/24/32/48/64rpx）与 3 级圆角（12/24/32rpx）。

### 1.3 层级与提示权重的处理

把旧页混用的 `.hint` 按语义拆成三级，这是本批对「提示权重」的落实：

| 类 | 用途 | 表现 |
|---|---|---|
| `.lb-meta` | 时间戳、记录人、预计分钟 | 24rpx 弱灰 |
| `.lb-hint` | 普通说明、覆盖率说明 | 26rpx 弱灰 |
| `.lb-disclaimer` | 合规声明 | 26rpx 正文色 + 左侧 6rpx 主色条 + 浅主色底 |

归入 `.lb-disclaimer` 的原文共 4 处，文字一字未改：
「仅依据已登记事实，不代表已联系、已兑现或已到诊。」
「铃铛、简报与通知对应同一笔申请；阅读不表示处理。」
「模拟通道不代表公众号已发送；联系和核实重试由老板在通知管理处理。」
「原预约保留，请联系客户处理；此处不表示已联系。」

### 1.4 状态一律用「颜色 + 完整文字」，不用图标

本批**不含任何图标**（按 §6.5 推迟到 B5）。状态改用 `.lb-tag` 文字标签，去掉颜色后文字仍然完整可读：
`余额不足，原余量保留` / `时间已过，请诊所核对` / `预约时间已过，仍待诊所核对` / 24 小时提醒的 6 种 `noticeState` 文案 / `不开放` / `已取得客户同意`。

### 1.5 影响的消费者

- `appointments.wxss` **未改动** → `visit-plans` 的导入链（`visit-plans → appointments → notices → member-home → member`）行为不变。
- `visit-plans.wxml` 未引入 `lb-` 类 → 不受 `app.wxss` 影响。
- `workbench.wxss` 全仓**无任何下游导入者**（已核对），故可重构。

### 1.6 需复核方请注意的 3 处结构调整（均不改文字内容）

1. **工作台 4 行由单行 `·` 拼接改为分行/标签**：
   - `{{item.name}} · 原约定 {{item.contactDate}} ›` → 姓名（`.lb-body`）+ 原约定（`.lb-meta`）+ CSS 绘制的箭头
   - `… Point{{item.insufficient ? ' · 余额不足，原余量保留' : ''}}` → 文本 + `<text wx:if="{{item.insufficient}}" class="lb-tag lb-tag-danger">余额不足，原余量保留</text>`
   - 当天来诊两处 `时间 · 姓名 · 预计 N 分钟` → 时间姓名一行、预计分钟降为 `.lb-meta`
   - **词句全部保留**，仅分隔符 ` · ` 与字符 `›` 由排版/CSS 箭头承担。脚本比对：丢失可见文本 0、新增可见文本 0（扣除上述拆分）。
2. **工作台 4 个 `wx:if="{{isOwner}}"` 按钮合并为一个 `<view wx:if="{{isOwner}}">` 容器**。条件完全相同，**未新增任何标题文字**。
3. **预约页两处列表加了面板容器**：`items` 由 `wx:if/wx:else` 配对（空→空态卡，非空→`.lb-board`）；`patients` 外加 `wx:if="{{patients.length}}"`。两者渲染结果与原来等价（原来为空时 `wx:for` 本就不渲染）。

`🔔` emoji 按 §6.5「图标后置到 B5」原样保留，未删改。全角 `＋`（`＋ 登记客户`、`＋ 时段`）同样保留。

---

## 2. Copilot 代码 review

本批共做了三轮复核，**第一轮是作者自查，第二、三轮由不同模型的独立子代理执行**，必须分开记账：

| 轮次 | 审查人 | 模型 | 是否参与本批编码 | 结论 |
|---|---|---|---|---|
| 1 | 本批作者（同一会话） | Claude Opus 5 | 是 | 通过（**事后证明有漏项**） |
| 2 | 独立子代理（WXML 行为等价性） | gpt-6.1-sol | 否 | 通过，0 必须修复项 |
| 3 | 独立子代理（WXSS 层叠与作用域） | gemini-4-argon | 否 | **需修复，5 个必须修复项** |

第 2、3 轮由 Copilot CLI 调度，在独立上下文中执行，未参与本批代码编写，被明确要求「独立验证作者论证而非采信」。
但三轮**都属 Copilot 侧复核**，均不能代替 DSH 的 UI 确认与 Codex 的非作者最终审核。

### 2.1 第一轮：作者自查（已实际执行）


| # | 检查 | 方式 | 结果 |
|---|---|---|---|
| 1 | 文件白名单 | `git status --porcelain` | 4 文件，无越界 |
| 2 | 无 JS/JSON/后端改动 | `git diff --stat` 限定路径 | 0 |
| 3 | `app.wxss` 选择器全部带 `.lb-` | 解析脚本，57/57 | 通过 |
| 4 | 无全局元素选择器 / 无全局 `button::after` | 同上 | 通过 |
| 5 | 括号配平 | 字符计数 | `{` = `}` |
| 6 | 空白/行尾 | `git diff --check` | 干净 |
| 7 | 类「引用 vs 定义」 | 解析 `class=` 含三元字符串 | workbench、appointments 均 0 未定义类 |
| 8 | 可见文本保留 | 剥标签后逐串比对 | appointments 丢失 0 / 新增 0；workbench 差异仅 §1.6.1 的 4 行拆分 |
| 9 | 事件与 `data-*` 同节点 | 逐节点签名比对 | appointments 46 节点 0 差异；workbench 19 节点 0 差异 |
| 10 | 无「有 `data-*` 却无事件」的孤儿节点 | 同上 | 0 |
| 11 | `aria-label` / `disabled` 计数 | 文本计数 | appointments 33/14 不变；workbench 11/1 不变 |
| 12 | `wx:for` / `wx:key` 计数 | 文本计数 | 两页均不变（9 / 5） |
| 13 | `wx:if/elif/else` 链 | 人工逐链核对 + 计数差异溯源 | 差异可逐条解释（§1.6.2、§1.6.3），相邻关系未破坏 |
| 14 | `lb-` 泄漏到其他页面 | 全仓 `grep -l 'lb-'` | 仅 4 个在范围内的文件 |
| 15 | 既有回归脚本 | `node notes/wp7-1-real-entry-evidence/run-page-checks.cjs` | **13 个脚本全部通过，148 项组件归属/恢复检查 PASS** |

### 2.2 第一轮自查发现并修复的问题

1. `workbench.wxml` 的 `class="brief-section error"` 中，`.error` 在 `workbench.wxss` 与导入链中**均无定义**（工作台不导入 member 链），错误提示此前没有任何错误样式 → 改为 `.lb-notice.lb-notice-error`。
2. 预约列表行原有 `class="card appointment-row"`，`.appointment-row` 全仓无定义（死类名）→ 改为 `.lb-row.lb-row-tap`。
3. `notices.wxss` 的全局 `text{display:block}` 会把所有 `<text>` 变成块级，导致文字标签无法并排 → `.lb-tag` 显式写 `display:inline-block`（类特异性 0,1,0 高于元素 0,0,1，确定生效）。
4. 用 `<button>` 承载整行时会带微信原生 `::after` 边框与默认底色 → 新增 `.lb-rowbtn` 专门中和，**不使用全局 button 规则**。
5. `appointments.wxml` 根节点去掉 `member-page` 后，页面底色改由 `.lb-page` 提供。之所以必须去掉：`member.wxss` 经导入链属页面级样式，层叠顺序在 `app.wxss` 之后，同特异性下会压过 `.lb-page`。

### 2.3 第二轮：WXML 行为等价性独立复审（gpt-6.1-sol，非本批作者）

**结论：通过，必须修复项 0。**

该轮实际读取了改动前后两版 WXML 与对应 `.js`，并模拟了事件处理：

- **核实了本批最大的一处风险**：所有读取 dataset 的处理器一律使用 `e.currentTarget.dataset`，**没有任何一处使用 `e.target.dataset`**。因此本批在可点击节点内部新增 `.lb-row-body` / `.lb-chevron` 子节点，不会出现「点中子节点导致 dataset 为空」的故障。该轮还模拟了 `target.dataset` 为空的点击，客户选择、预约打开、简报跳转、表单处理均正常。
- 9 条不变条件逐条核对无问题：无 JS/JSON/后端改动；事件与 `data-*` 同节点签名完全一致；工作台 4 条、预约页 4 条原有条件链相邻关系未破坏，新增的空列表 `wx:if/wx:else` 也相邻且未截断原链；循环属性与嵌套作用域不变；`disabled` 与权限条件原样保留；辅助属性保留；业务文案未删改；无新增功能/请求/tab/跳转/timer；表单绑定完全一致。
- 对 §1.6 的 3 处结构调整独立判定**均等价**。
- **纠正了作者的一处潜在误解**：微信官方文档未把 `picker` 列为 `<label>` 可绑定控件，因此原版「来诊日期」标签本就不能通过点标签打开 picker；本批把标签文字包进 `<text>` 没有改变这一点。checkbox 仍是其 label 内唯一可绑定控件，点文字仍可联动勾选。

该轮未执行真机或开发者工具交互测试，不含 WXSS 视觉审查。

### 2.4 第三轮：WXSS 层叠与作用域独立复审（gemini-4-argon，非本批作者）

**结论：需修复，必须修复项 5。作者已全部修复（见 §2.5）。**

该轮独立验证了作者的安全性论证，4 项前提**核实属实**：
`app.wxss` 确实无需在 `app.json` 注册；全仓（含 `.js` 动态拼接与 `{{ }}` 三元字符串）确实只有 4 个文件出现 `lb-`；`app.wxss` 确实无裸元素选择器、无全局 `button::after`、无通配符、无独立属性选择器；确实没有 `.lb-xxx view` 这类作用域内元素选择器。
另核实：根节点 `.member-page` 的 5 项属性已被 `.lb-ui` + `.lb-page` 完整等价替代（含 `box-sizing: border-box`，不会撑出横向滚动）；两页全部 50 个 `<button>`、4 个 `<input>`、1 个 `<textarea>`、6 个 `<picker>` 均已拿到对应 `lb-` 类，**无类名遗漏**；所有 `var(--lb-*)` 所在元素都在 `.lb-ui` 后代内，自定义属性可正常继承；`workbench.wxss` 删掉的 14 个旧类在模板中已全部替换、0 残留，且全仓 8 处 `@import` 均不引用它；两页死类名 0 个。

**但找出了 6 个作者自查漏掉的真实缺陷**，其中 5 个被判为阻塞：

| # | 缺陷 | 根因 | 可见后果 |
|---|---|---|---|
| 1 | `.lb-rowbtn { border: none }` 位于 `.lb-row` 之后，同特异性后者胜，`border` 简写把 `.lb-row` 的 `border-bottom` 一并清除 | CSS 简写重置四边 | 三处可点击列表（工作台「到期联系」、预约「选择客户」「受影响预约」）行间分隔线全部消失 |
| 2 | `.lb-rowbtn` 未写 `margin` / `width` | **特异性只在同属性冲突时生效**；`.lb-row`/`.lb-rowbtn` 都没声明 margin，于是 `member.wxss` 的 `button{margin-top:18rpx}` 照常命中 | 预约页每条可点击列表行顶部多出 18rpx 空白 |
| 3 | 开放时段行由 `.row` 改为 `.lb-row` 后，丢失 `appointments.wxss` 的 `.row picker{flex:1;min-width:0}` 与 `.row button{flex:none}` | 旧规则是后代元素选择器，依赖 `.row` 这个类名 | 两个时间选择器塌缩成内容宽度；「移除」按钮带 `.lb-btn` 的 16rpx 上边距，在 `align-items:center` 行中垂直错位 |
| 4 | `.lb-input` / `.lb-textarea` 未声明 `margin` | 被链上 `input{margin-top:10rpx}`、`textarea{margin:18rpx 0}` 穿透 | 同一表单中 `<input>` 与 `<view class="lb-picker">` 和标签的间距不一致 |
| 5 | `.lb-title` / `.lb-section` / `.lb-body` / `.lb-toolbar-title` / `.lb-meta` 未声明 `margin`（或只写了 `margin-top`） | 被 `notices.wxss` 的 `text{margin-bottom:10rpx}` 穿透 | 预约页顶部工具栏标题、时段行「至」字在居中 flex 行中向上偏移；两试点页同名类行距不一致 |
| 6 | 作者把 `workbench.wxss` 的媒体查询断点从原 `520px` 误改为 `340px` | 340px 在 375px / 390px 主流机型上根本不触发 | 工作台头部不再纵向堆叠，老板视角下商户名可用宽度仅剩约 282rpx（约 7 个汉字）即被截断 |

另提出一条非阻塞附注：`.lb-row:last-child{border-bottom:none}` 在「列表后面紧跟按钮」的 5 处结构中不会命中，最后一行会多出一条悬空分隔线。

### 2.5 针对第三轮的修复（已完成）

| 对应缺陷 | 修复 |
|---|---|
| 1 + 附注 | 行分隔改为相邻兄弟选择器：`.lb-row + .lb-row{border-top}`、`.lb-board-row + .lb-board-row{border-top}`，删去 `border-bottom` 与 `:last-child`。特异性 0,2,0 高于 `.lb-rowbtn`，**同时**让分隔线与「后面跟不跟按钮」无关，一并消除附注问题 |
| 2 | `.lb-rowbtn` 补 `box-sizing:border-box; width:100%; margin:0;`，并移除不再需要的 `border:none`（原生按钮边框本就由 `.lb-rowbtn::after` 处理） |
| 3 | 新增 `.lb-inline`（横向控件组，不画分隔线）及 `.lb-inline .lb-picker{flex:1;min-width:0;margin:0}`、`.lb-inline .lb-btn{flex:none;margin-top:0}`；`appointments.wxml` 的时段行由 `.lb-row` 改为 `.lb-inline`。语义上它本就是控件组而非列表行 |
| 4 | `.lb-input,.lb-picker` 补 `height:auto; margin:0;`；`.lb-textarea` 补 `margin:0;`；`.lb-field-label` 改用 margin 简写 |
| 5 | `.lb-display/.lb-title/.lb-section/.lb-body/.lb-toolbar-title/.lb-empty/.lb-value` 补 `margin:0`；`.lb-meta` 改为简写 `margin: var(--lb-s1) 0 0`；`.lb-unit` 补 `display:inline-block` 与 margin 简写（为后续批次在导入 `notices.wxss` 的页面上预防同类穿透）；`.lb-card/.lb-board/.lb-notice` 统一改用 margin 简写 |
| 6 | `workbench.wxss` 断点改回 `@media (max-width: 520px)`，恢复改写前「手机视口一律纵向堆叠」的行为 |

修复后 `app.wxss` 选择器 57 → **60 条，仍全部包含 `.lb-` 类**，`::after` 仍只限 `.lb-btn` / `.lb-tab` / `.lb-rowbtn`。
修复后重跑 §2.1 全部自查项：类覆盖 0 未定义、可见文本丢失 0、事件与 `data-*` 逐节点签名 0 差异、辅助属性与循环计数不变、`git diff --check` 干净、13 个既有脚本与 148 项组件检查**仍全部通过**；`appointments.wxss` 与 `app.json` 改动行数仍为 **0**。

### 2.6 本轮复核机制本身的教训（供后续批次采用）

作者自查写了 15 项检查**全部通过**，却完全没发现上述 6 个缺陷。原因是自查项集中在「结构与行为是否等价」（文本比对、节点签名、计数），**对「样式实际层叠结果」几乎没有检查手段**——而这恰恰是一次纯样式迁移的主要风险面。
B1 起应把以下三类检查固化为必做项，并继续使用不同模型的独立复审：
1. 每个新类是否显式声明了 `margin` / `padding` / `height` 等**会被导入链上元素选择器穿透的属性**（特异性不保护未声明的属性）。
2. 使用 CSS **简写属性**（`border`、`margin`、`background`、`padding`）时，是否无意重置了同特异性下先声明的分量。
3. 把旧类名换成新类名时，是否连带失效了**依赖旧类名的后代选择器**（如 `.row picker`、`.toolbar .title`、`.tabs button`）。

### 2.7 静态核对（待 DSH / Codex 验证，不自签通过）

以下按 §6.4 UI-01~UI-07 逐项说明「本批做了什么」，**结论一律为静态核对，未在真实渲染环境确认**：

- **UI-01 配色一致**：两页改用同一套 `--lb-*` 令牌，主色统一为 `#256957`。工作台原 `#1e6fff` 蓝已移除。静态核对，待验证。
- **UI-02 层级/留白**：间距统一到 8 的倍数 6 级；预约列表由每条一张卡改为单面板内分隔行；工作台「当天来诊」用浅主色底强调。静态核对，待验证。
- **UI-03 提示权重**：见 §1.3。静态核对，待验证。
- **UI-04 状态可读**：见 §1.4，颜色仅辅助。静态核对，待验证。
- **UI-05 共用样式不影响未迁移页**：见 §1.5 与 §2.1 #14，并经 §2.4 独立复审以全仓扫描（含 .js 动态拼接）复核属实。**选择器层面可静态证明**，但实际渲染仍待验证，重点看 `visit-plans`。
- **UI-06 按钮层级**：每个卡片内至多一个 `.lb-btn-primary`；次级为 `.lb-btn`；「我的」降为 `.lb-btn-ghost`；危险操作用 `.lb-btn-danger` 文字色。静态核对，待验证。
- **UI-07 表单**：标签用 `.lb-field-label`，控件用 `.lb-input` / `.lb-picker` / `.lb-textarea`，`<label>` 仍包裹 `<checkbox>`（点标签可勾选未变）。静态核对，待验证。

### 2.8 未执行项（无条件，不代签）

- **未执行**：微信开发者工具编译、真机/模拟器实际渲染、截图。本机**无微信开发者工具、无 Docker、无 WSL**，按规则不安装新环境。
- **未执行**：窄屏（≤340px）、长文本、折行的实际观感确认。代码中已写 `@media (max-width: 340px)` 与 `overflow-wrap:anywhere`，但**未见实际画面**。
- **未执行**：加载 / 错误 / 空态 / 禁用 / 选中 Tab 五类状态的实际截图。分支在代码中均保留，但未实际触发。
- **未执行**：点击区域是否被 `.lb-chevron` 等装饰元素遮挡的实际触摸验证。`.lb-chevron` 为纯 CSS 边框三角、位于可点节点内部，静态上不扩大也不拦截点击区域，但**需实机确认**。
- **未执行**：R2 拒绝模拟与后端门控（纯样式/模板变更，按 §6.2 不重跑）。

### 2.9 第四轮：微信小程序平台特殊性检索与逐条代码核实

前三轮复审用的都是通用 Web/CSS 经验。本轮专门检索「**小程序与标准 Web 不同、通用经验会误判**」的规则，再逐条回到本仓库代码核实。每条标注来源性质，本机无法验证的一律写明需真机确认，不自签。

#### 2.9.1 已确认并已修复（本批次代码改动）

| 编号 | 官方规则（一手原文核实） | 本仓库实际情况 | 处理 |
|---|---|---|---|
| W-1 | WXSS 文档原文：「WXSS 支持绝大多数 CSS 选择器，但有个别例外：**属性名选择器 `[...]` 不会生效**；不支持带参数的伪类和伪元素选择器。」<br>来源：<https://developers.weixin.qq.com/miniprogram/dev/framework/view/wxss.html>（官方文档明示） | 全仓扫描属性选择器，**只有一处，正是本批次我自己新增的 `.lb-btn[disabled]`** → 该禁用态样式是**死代码**，真机上永不生效 | **已修复**：删除 `.lb-btn[disabled]`，改为 `.lb-btn-off`，由模板用**与 `disabled` 完全相同的表达式**切换：`class="lb-btn ... {{busy ? 'lb-btn-off' : ''}}" disabled="{{busy}}"`。共 15 个按钮（appointments 14 个 `busy`、workbench 1 个 `returning`），**绑定数 15 = 切换点数 15**，已脚本核对 |

补充说明：改动前的五层 `@import` 链与 `workbench.wxss` 中**原本就没有任何 disabled 相关样式**（已用 `git show ab33067:<各 wxss>` 逐个核对，命中数均为 0）。也就是说「按钮禁用时外观与可用时完全相同」是**改造前就存在**的缺陷，不是 B0 引入的；本轮顺带修复。因为 `.lb-btn-primary` 等作者样式的优先级高于微信按钮自带的禁用态 UA 样式，若不显式加类，主色按钮在禁用时仍是实心绿色，用户无法从外观判断「正在提交中」。

#### 2.9.2 已检索并核实为「本仓库不受影响」（不改代码，留作长期 checklist）

| 编号 | 规则 | 核实结果 |
|---|---|---|
| W-2 | 相邻兄弟选择器 `+`：Skyline 渲染引擎下有版本门槛（8.0.49 起） | `app.json` 与 `project.config.json` **均无 `renderer`/`skyline` 配置**（已 grep），项目走默认 WebView；且 `+` **不在 WXSS 官方例外清单内**。故第三轮引入的 `.lb-row + .lb-row` 在本项目可用。**若将来任一页启用 Skyline，需重新评估** |
| W-3 | WXSS 只支持 `::before` / `::after`，`::placeholder`、`::selection`、`::marker` 及带参数伪类（`:nth-child()`、`:not()`）不生效 | 全仓 wxss grep：**0 命中**。`app.wxss` 的 `::after` 宿主仅 `.lb-btn` / `.lb-tab` / `.lb-rowbtn`，均为无参数伪元素 |
| W-4 | `<button>` 的 `hover-class` 是**属性值里的字符串类名**，批量改类名时工具的「查找替换 class」扫不到，极易留下失效引用 | 全仓 `hover-class` **仅 1 处**，在 `pages/tenants/tenants.wxml:19`，引用 `tenants-page__merchant--hover`，该类在 `tenants.wxss` 中**有定义**；且 tenants **不在 B0 范围内**。本批两页**未使用 `hover-class`** |
| W-5 | 小程序只允许白名单后缀文件上传，`.html` 不在白名单；且 `*.wxml`/`*.wxss` 仅对 `app.json` 中登记的页面编译上传<br>来源：<https://developers.weixin.qq.com/miniprogram/dev/framework/structure>（官方文档明示） | `pages/workbench/business-flow.prototype.html` 未登记在 `app.json` 的 `pages` 中，且后缀不在白名单 → **理论上不会被打进包**，此前记录中对其「会增大包体」的担忧属高估。建议仍在 `project.config.json` 的 `packOptions.ignore` 显式兜底一条，但该文件**不在 B0 白名单**，留作后续批次 |
| W-6 | `env(safe-area-inset-*)`：底部固定元素在手势条机型会被遮挡 | 全仓 wxss `position: fixed` **0 命中**，无底部固定操作栏 → 当前无实际风险。列为后续若新增吸底栏时的必查项 |
| W-7 | `background-image` 本地相对路径限制 | 全仓 wxss `background-image` / `url(` **0 命中** |
| W-8 | 独立分包**不继承 `app.wxss`**，`.lb-ui` 令牌体系在独立分包页面会整体失效<br>来源：<https://developers.weixin.qq.com/miniprogram/dev/framework/subpackages/independent.html>（官方文档明示） | `app.json` 无 `subPackages`，15 个页面全在主包 → 当前风险为 0。**属架构演进预警项**：若后续把会员/积分拆为独立分包，必须在分包内重新引入令牌定义 |

#### 2.9.3 订正前几轮记录中的说法

- **`aria-label` / `aria-live` 是真实生效的，不是摆设。** 官方《无障碍访问》文档列出自基础库 **2.7.1** 起支持的 ARIA 属性清单，`aria-label` 与 `aria-live` 均在其中；本项目 `project.config.json` 的 `libVersion: 3.5.0` 远高于门槛。来源：<https://developers.weixin.qq.com/miniprogram/dev/component/aria-component.html>（官方文档明示）。
  - **但有限定**：官方原文写的是「对于**非原生组件**」。`input`（focus 态）、`textarea` 等原生组件上的 `aria-*` 是否真被读屏朗读，官方未覆盖，**需真机开启 iOS 旁白实测**，不能只看代码写了就算数。
  - 本批次已核对：两页的 `aria-label` / `aria-live` 数量在改造前后**完全一致**（节点签名比对 0 差异）。
- **窄屏断点现状**（订正 §2.8 中仅提 340px 的不完整表述）：`app.wxss` 用 `@media (max-width: 340px)`，针对 320px 宽的旧机型（如 iPhone SE 一代）；`workbench.wxss` 用 `@media (max-width: 520px)`（第三轮已从误改的 340px 改回）。两者**断点不同是刻意的**，前者是超窄屏兜底，后者是 workbench 本页布局的折行阈值，主流 375/390px 机型**只会触发后者**。

#### 2.9.4 必须真机验证、本机无条件确认的项（移交 DSH / Codex）

1. **禁用态**：点开 appointments 提交类按钮触发 `busy`，确认按钮确实变为半透明（验证 `.lb-btn-off` 切换生效、且 W-1 的修复方向正确）。
2. **原生组件**：官方明示原生组件（`input` focus 态、`textarea`）**无法应用 CSS 动画、无法 `position: fixed`、父级 `overflow: hidden` 不能裁剪**，且「在工具上原生组件是用 web 组件模拟的，很多情况并不能很好地还原真机表现」。来源：<https://developers.weixin.qq.com/miniprogram/dev/component/native-component.html>（官方文档明示）。
   → **结论：本批次涉及 `input`/`textarea` 的样式验收，只看开发者工具截图可能是假阳性，必须真机。**
3. **`<label>` 可绑定控件白名单**：官方 `label` 文档的可绑定控件仅 `button / checkbox / radio / switch / input`，**不含 `picker` 和 `textarea`**。来源：<https://developers.weixin.qq.com/miniprogram/dev/component/label.html>（官方文档明示）。本批次未改变任何 label 与控件的包裹关系（改造前后一致），**但需确认原有「点标签打开 picker」的交互本就不存在**，以免误记为 B0 引入的回归。
4. **CSS 变量兼容性**：WebView 渲染下 CSS 自定义属性的支持取决于**用户手机系统 WebView 版本**，官方未给出「最低基础库版本」数字。极旧安卓机型上 `.lb-ui` 令牌可能整体不生效（表现为颜色/间距全部回落到无样式）。**属产品兼容性阈值决策**，需在目标机型上抽验。
5. **`<view>` 与 `<button>` 的按压节奏不同**：`<button>` 默认 `hover-start-time` 20ms / `hover-stay-time` 70ms，`<view>` 为 50ms / 400ms。本批次用 `<button>` 承载列表行（`.lb-rowbtn`），与用 `<view>` 的可点区域按压反馈节奏**天然不一致**，需真机观感确认是否可接受。

#### 2.9.5 检索未能取得官方一手来源、明确标注为不确定的项

以下三项**不作为结论采信**，仅登记：

- `background-image` 的「40KB 体积阈值」说法未找到官方出处（本仓库亦无该用法，无实际影响）。
- `wx:key` 使用 index 或重复 key 的具体渲染后果，未找到官方逐字说明（本批次未改动任何列表渲染逻辑与 `wx:key` 取值，已脚本核对计数不变）。
- **医疗类目专属的内容审核规则**（如是否禁止暗示诊疗效果、是否限制用图标表达诊疗状态）**未能在公开文档站定位到条款**。此类规则通常在 `mp.weixin.qq.com` 后台「设置 - 基本设置 - 服务类目」选择医疗相关类目后才可见。**这会直接影响 B5「图标规范」批次的设计边界**（例如能否用图标表示就诊状态），建议在进入 B5 前由有后台权限的人先行查明，不要等到提审被驳回。

#### 2.9.6 本轮复核机制的教训（补充 §2.6）

前三轮（作者自查 + 两个不同模型的独立复审）**全部没有发现 `.lb-btn[disabled]` 失效**，因为三轮用的都是标准 CSS 语义，而这是**平台方对 CSS 的裁剪**，不读官方文档就无法从代码本身推出。
→ **后续批次的 review 清单必须单列「平台特殊性」一节**，至少覆盖：属性选择器 / 伪类伪元素限制 / 原生组件限制 / `hover-class` 字符串引用 / `label` 绑定白名单 / 独立分包不继承 `app.wxss` / Skyline 差异。

---

## 3. DSH UI 确认

状态：**已完成（覆盖范围内通过）**，2026-11-01。本节由 DSH 写入后停写；等待非作者 Codex 复核，DSH 确认不代替最终审核。

执行者：DSH Desktop（DeepSeek Harness）/ 模型 deepseek-flash（会话配置）；全程代理操作，无人工点击。
写入边界：只填本节与同批 [`dsh-evidence/`](dsh-evidence/README.md)；未改产品代码、未运行仓库脚本或后端、未提交 Git。

```text
版本（冻结提交）：3ac8173
  （写入时 HEAD 为 b602f87，仅 T-POINT 文档；git diff 3ac8173..HEAD -- miniapp 为空，工作区干净）
方式（DevTools / 真机 / 截图来源）：微信开发者工具 liteMode 模拟器 + MCP 实控截图；
  看图确认 + 部分亲自操作；数据来自本地 Node fixture（合成数据，非 FAKE 后端、非真实客户资料）；非真机
覆盖页面 / 状态 / 视口：
  工作台：老板正常态（首屏/中部/底部/管理区）、牙医（简报关闭、无管理入口）、接口失败、
          超长商户名、长联系人名
  预约：列表（含逾期标签、计划关联）、详情（提醒/通知/处理经过折叠与展开）、
        登记表单+开放范围、开放范围设置、选择客户、空列表、结果未知、busy 禁用态
  visit-plans：打开确认仍为旧样式（仅错误态，有数据状态未覆盖）
  视口：430×932（iPhone 14/15 Pro Max）、390×844（iPhone 12/13 Pro）、
        327×327（HUAWEI Pura X 外屏，可用窗口 327×279）；320 未单独上机
证据：notes/miniapp-ui-evidence/B0/dsh-evidence/
  README.md（来源/复现/边界）、measurements.txt、SHA256SUMS.txt、
  430/ 18 张、390/ 13 张、327/ 6 张、fixture/（fixture-server.cjs、scenario.json、scenario-owner.json、requests.log）
  几何实测（327）：.lb-page 宽 327.00、.lb-card 宽 307.00，无横向溢出
问题：
  P3-1 对比度：--lb-muted #62756f 在 #eef5ef 上 4.41:1、在 .lb-tag-neutral 的 #eef0ef 上 4.27:1，
       低于普通文字 4.5:1（24–26rpx 在 390 宽约 12.5–13.5px）；建议改 #5b6b64（5.08 / 4.92）
  P3-2 触控高度：.lb-btn-sm 64rpx ≈ 33–37px（390/430），低于 44pt；
       用于返回/首页/移除/＋时段；建议 72–80rpx 或加大命中内边距
  既有、非 B0 引入：错误态无“重试”（文案却写“请重试”）；详情页自定义「‹ 返回」与原生返回箭头并存；
       🔔 emoji 按计划 B5 前保留
  口径：B0 新增 .lb-disclaimer 为第四类，方案 §4 仅列 .lb-meta/.lb-hint/.lb-notice；
       视觉区分合理，建议 B1 起统一文档命名
结论及日期：UI 确认通过（覆盖范围内），2026-11-01
  边界：仅模拟器与合成数据；登记/改约/取消/保存开放范围、401、分页均未执行；
  320 未上机——327 已触发 ≤340 断点，建议按替代证据记录，或由 Codex 补 320×568 后定向复核
```

按 UI-01～UI-07 的对应结论：

| 项 | DSH 结论 |
|---|---|
| UI-01 工作台角色及层级 | 通过（老板/牙医分别截图；管理区、铃铛、简报按权限隐藏） |
| UI-02 预约视图 | 通过（列表/详情/表单/开放范围/选择客户 + 空/多条/长文本） |
| UI-03 操作与关键结果 | 部分通过（加载/禁用/错误/未知可辨；保存成功态未实跑） |
| UI-04 小屏与阅读 | 390、327 通过；320 未上机 |
| UI-05 未迁移页面 | 静态证明（`appointments.wxss` 0 行改动、`lb-` 只出现在 4 个文件）+ visit-plans 打开确认旧样式；有数据状态未测 |
| UI-06 回归与作用范围 | 未执行，归 Codex（13 脚本 + R2 拒绝模拟） |
| UI-07 证据及独立结论 | 证据见 `dsh-evidence/`；本批最终结论归非作者 Codex |

**下一步（交 Codex）**：核对本节证据与冻结版本；补 320×568 或书面采纳 327 替代；用真实 FAKE 后端重跑同一批页面；执行 13 脚本与 R2 拒绝模拟；真机复核 §2.9.4 列出的输入控件与禁用态。

---

## 4. Codex 验证

**最新结果（2026-11-02）：必要本地补验已闭合，最终结论见§5。** 下方代码块为初审时点历史，不是当前未验清单；原始截图、报告及 SHA 均保留。

- [首次补验](supplement-evidence/README.md)：有效会话取消返回、开放范围保存、错误保留、预约与改约、客户取消及历史；有实际 GUI 和库读回，原过夜取消现象的具体根因仍未证明，不据此改业务代码。
- [最终补验](final-supplement-evidence/README.md)：320 长姓名/20 位号码/极限分钟，重复提交只出现一个确认框；确认一次仅新增预约 id 3 与 BOOK 操作 id 6。日期选择器由用户选定，其他提交为代理实际点击。该目录“进行中/尚待”是停写前历史，剩余项由下条 DSH 收尾关闭。
- DSH Desktop / DeepSeek-V4.1-Flash / High：[390实操与320看图确认](dsh-supplement-confirmation/README.md)；[收尾确认](dsh-completion/README.md)补客户本人320长余额、同OWNER同当前库的资料和有数据通知前后对照，并看图确认重复提交结果。两版CSS视口均320×500（设备320×568含导航），基础库分别3.17.5/3.17.6，截图缩放不同，不作像素相等承诺。权限疑点按已审计划允许OWNER/FRONTDESK维护开放范围关闭。
- 归档只读校验：六包146项SHA全部匹配；baseline79项、final80项源码哈希均匹配Git原字节。运行副本仅final的允许覆盖项`project.config.json`发生已记录漂移，见[来源附录](final-supplement-evidence/source-appendix.md)，不冒称全部运行文件仍与旧清单一致。产品冻结后无源码变化，沿用四组正式WSL日志，不无故重跑997项后端测试。
- 原报告勘误：DSH收尾首段交接链接少一级`../`，正确入口为[收尾交接](../../../docs/2026-11-02-b0-dsh-completion-handoff.md)。人工长姓名实际29字，DSH原报称26字，不影响按截图核对换行；均保留原文及哈希。

2026-11-01至2026-11-02由Codex补验，产品冻结`3ac8173`，未改产品代码。[运行来源、截图与操作边界](codex-evidence/README.md)；[正式回归结果](codex-evidence/validation-results.json)。

```text
版本：3ac8173；当前HEAD b602f87无后续小程序差异。
WSL 脚本结果：13脚本（含148组件）+R2拒绝模拟通过；预约Page与计划Page补充自检通过。
  2026-11-02归档四份完整日志及命令/退出码；属于Node/Page模拟，非原生写入验收。
DevTools / 操作验证：2.02.2609231 RC / SDK3.17.5，独立冻结副本79文件manifest；
  78文件原字节一致，config仅本地FAKE覆盖；真实能力关闭。
  实际FAKE老板→选诊所→工作台→预约空列表→选人工客户→表单；
  390工作台及320x568工作台/预约列表/选择/表单截图已归档。
实际结果：可编译渲染；正常文本及主操作在已看320页面无明显溢出；
  现有开放范围未配置，未提交预约。2026-11-02恢复后UIA树不可用，
  取消点击未观察到跳转，不能记成功，原因未定位，保留待复核。
未执行项：客户预约完整视图、成功写入与完整错误/取消/返回/重复操作、
  320长姓名/长数字、旧页同FAKE数据改造前后对照、补充画面DSH确认；真机按既定暂停。
```

---

## 5. Codex 最终审核

**最新独立结论：B0本地限定PASS，UI-01至UI-07闭合。** 全新非作者`/root/b0_final_acceptance_after_dsh`（Codex / gpt-6.1-terra / high）在DSH停写后完成定向复核，未参与实现、修复或补验，亦非产品经理；[最终验收报告](final-independent-acceptance.md)。报告区分亲自查看图片/记录与引用执行者测试，不代签真实微信、真机、全量UI或生产GO。

以下为初审历史，原[双轴审核及门禁](codex-evidence/review.md)保持原文，不把后续PASS追写为原Astra或旧Terra已通过。

```text
非作者身份 / 模型：
  /root/b0_standards_review，gpt-6.1-sol / high：Standards静态通过。
  /root/b0_spec_acceptance_review，gpt-6-astra / high：Spec首轮待补证；
    补证复核遇到usage limit中断，不能记为已复核新增证据。
  /root/b0_final_evidence_review，gpt-6.1-terra / high：接续证据审核，最终待补证。
结论：未发现需退修的具体产品违例；验收证据未闭合，B0暂不最终PASS，不放行T-POINT/B1。
关闭的问题：root正式WSL回归日志与新运行副本来源已补；320基本页面有证据。
剩余边界：§4未验项及补充来源画面的DSH确认；对比度/触控尺寸为改善建议，非已证实阻断。
```

---

## 6. 本批状态

- **Copilot 开发与代码复核：已完成并提交冻结。** 共四轮：作者自查 → gpt-6.1-sol（WXML 行为等价性）→ gemini-4-argon（WXSS 层叠与作用域）→ 平台特殊性检索与核实（§2.9）。后两轮各发现 6 处与 1 处本应阻断的缺陷，均已修复。
- **产品冻结提交**：`3ac8173`；后续审核材料提交不能当作新的产品版本。
- **DSH UI确认**：原确认、390补充与320收尾均已交付并停写；必要新增画面已确认，原材料/哈希保留。
- **Codex审核**：Standards静态和正式脚本通过；非作者最终验收为**B0本地限定PASS**，见§5。
- **下一项：T-POINT可以接手，尚未开始。** B1仍须T-POINT单独通过后进入；B1–B5未开发，不以B0通过替代全量UI验收。
- 产品代码未因本轮补验更改；各执行者/审核者均停写，产品经理只同步验收与归档。真实微信、手机号授权、产品真实LLM、真机、上传及部署仍暂停。

## 7. 遗留（与本批无关，仅提示不要遗忘）

`D-G0-17`（P0，`miniapp/pages/member/member.js` 按钮归属校验与 `wx:key` 轮换时序）仍开放。R2 为纯后端实现，未涉及。本批按白名单未触碰该文件。
