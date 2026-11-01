# B0 交接记录：共用样式基座 + 工作台 / 预约页试点

```text
批次 / 起始提交 / 当前冻结提交：B0 / ab33067 / 见本文末「冻结提交」
当前写入负责人 / 下一个接手方：Copilot（开发完成后停写）/ DSH（UI 确认）
执行工具 / 实际模型或人工：GitHub Copilot CLI / Claude Opus 5
```

依据：[UI 方案 v0.4](../../2026-11-01-miniapp-ui-ux-review.md) §6.1 样式边界、§6.2 首批文件、§6.4 验收项；
[交接规则](../../../docs/2026-11-01-miniapp-ui-copilot-dsh-handoff.md) §4.1 白名单、§4.2 review 清单、§7 记录模板。

---

## 1. Copilot 开发

### 1.1 实际变更文件（4 个，未超出 §4.1 白名单）

| 文件 | 操作 | 说明 |
|---|---|---|
| `miniapp/app.wxss` | 新增 | 共用样式基座，57 条选择器 |
| `miniapp/pages/workbench/workbench.wxml` | 改 | 迁移到 `lb-` 类 |
| `miniapp/pages/workbench/workbench.wxss` | 改 | 由 100 行缩为本页专有布局 |
| `miniapp/pages/appointments/appointments.wxml` | 改 | 迁移到 `lb-` 类 |

**`miniapp/pages/appointments/appointments.wxss` 实际改动 0 行**（白名单允许 2 行）。
该文件被 `visit-plans.wxss` 导入，不改动即可把下游回归风险降到零。

未触碰：任何 `.js`、`.json`（含 `app.json`）、后端、数据库、其他 13 个页面、`ai-summary` 组件、
`business-flow.prototype.html` 位置。`app.wxss` 由微信框架自动作为全局样式加载，无需注册，故 `app.json` 无改动。

### 1.2 `app.wxss` 的作用范围自证

- 57 条选择器**全部包含 `.lb-` 类**（脚本核对，0 例外）。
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

**审查人即本批作者，属「作者代码复核」，不是独立验收。**

### 2.1 已实际执行的自查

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

### 2.2 发现并在本批修复的问题

1. `workbench.wxml` 的 `class="brief-section error"` 中，`.error` 在 `workbench.wxss` 与导入链中**均无定义**（工作台不导入 member 链），错误提示此前没有任何错误样式 → 改为 `.lb-notice.lb-notice-error`。
2. 预约列表行原有 `class="card appointment-row"`，`.appointment-row` 全仓无定义（死类名）→ 改为 `.lb-row.lb-row-tap`。
3. `notices.wxss` 的全局 `text{display:block}` 会把所有 `<text>` 变成块级，导致文字标签无法并排 → `.lb-tag` 显式写 `display:inline-block`（类特异性 0,1,0 高于元素 0,0,1，确定生效）。
4. 用 `<button>` 承载整行时会带微信原生 `::after` 边框与默认底色 → 新增 `.lb-rowbtn` 专门中和，**不使用全局 button 规则**。
5. `appointments.wxml` 根节点去掉 `member-page` 后，页面底色改由 `.lb-page` 提供。之所以必须去掉：`member.wxss` 经导入链属页面级样式，层叠顺序在 `app.wxss` 之后，同特异性下会压过 `.lb-page`。

### 2.3 静态核对（待 DSH / Codex 验证，不自签通过）

以下按 §6.4 UI-01~UI-07 逐项说明「本批做了什么」，**结论一律为静态核对，未在真实渲染环境确认**：

- **UI-01 配色一致**：两页改用同一套 `--lb-*` 令牌，主色统一为 `#256957`。工作台原 `#1e6fff` 蓝已移除。静态核对，待验证。
- **UI-02 层级/留白**：间距统一到 8 的倍数 6 级；预约列表由每条一张卡改为单面板内分隔行；工作台「当天来诊」用浅主色底强调。静态核对，待验证。
- **UI-03 提示权重**：见 §1.3。静态核对，待验证。
- **UI-04 状态可读**：见 §1.4，颜色仅辅助。静态核对，待验证。
- **UI-05 共用样式不影响未迁移页**：见 §1.5 与 §2.1 #14。**选择器层面可静态证明**，但实际渲染仍待验证，重点看 `visit-plans`。
- **UI-06 按钮层级**：每个卡片内至多一个 `.lb-btn-primary`；次级为 `.lb-btn`；「我的」降为 `.lb-btn-ghost`；危险操作用 `.lb-btn-danger` 文字色。静态核对，待验证。
- **UI-07 表单**：标签用 `.lb-field-label`，控件用 `.lb-input` / `.lb-picker` / `.lb-textarea`，`<label>` 仍包裹 `<checkbox>`（点标签可勾选未变）。静态核对，待验证。

### 2.4 未执行项（无条件，不代签）

- **未执行**：微信开发者工具编译、真机/模拟器实际渲染、截图。本机**无微信开发者工具、无 Docker、无 WSL**，按规则不安装新环境。
- **未执行**：窄屏（≤340px）、长文本、折行的实际观感确认。代码中已写 `@media (max-width: 340px)` 与 `overflow-wrap:anywhere`，但**未见实际画面**。
- **未执行**：加载 / 错误 / 空态 / 禁用 / 选中 Tab 五类状态的实际截图。分支在代码中均保留，但未实际触发。
- **未执行**：点击区域是否被 `.lb-chevron` 等装饰元素遮挡的实际触摸验证。`.lb-chevron` 为纯 CSS 边框三角、位于可点节点内部，静态上不扩大也不拦截点击区域，但**需实机确认**。
- **未执行**：R2 拒绝模拟与后端门控（纯样式/模板变更，按 §6.2 不重跑）。

---

## 3. DSH UI 确认

待 DSH 填写。本记录不代填，不推定通过。

```text
版本（冻结提交）：
方式（DevTools / 真机 / 截图来源）：
覆盖页面 / 状态 / 视口：
证据：
问题：
结论及日期：
```

---

## 4. Codex 验证

待 Codex 填写。

```text
版本：
WSL 脚本结果：
DevTools / 操作验证：
实际结果：
未执行项：
```

---

## 5. Codex 最终审核

待非实现作者填写。

```text
非作者身份 / 模型：
结论：
关闭的问题：
剩余边界：
```

---

## 6. 本批状态

- **Copilot 开发与作者代码复核：已完成并提交冻结。**
- **冻结提交**：见提交本文件的那次 commit（提交后由产品经理回填或以 `git log` 为准）。
- **下一批（B1）是否可以开始：否。** 须先取得 DSH UI 确认与 Codex 最终 PASS。
- 写入权在本次提交后交出，Copilot 停止写入本工作树。

## 7. 遗留（与本批无关，仅提示不要遗忘）

`D-G0-17`（P0，`miniapp/pages/member/member.js` 按钮归属校验与 `wx:key` 轮换时序）仍开放。R2 为纯后端实现，未涉及。本批按白名单未触碰该文件。
