# B3 覆盖清点：visit-plans / notices / briefing / ai-summary

2026-11-03，作者：GitHub Copilot 开发子代理（B3 批次）。基线 d82d4a4（产品 72a11c1）。只改下列 8 个文件，JS/JSON/app.wxss/其他页面零改动：

- `miniapp/pages/visit-plans/visit-plans.wxml`、`.wxss`
- `miniapp/pages/notices/notices.wxml`、`.wxss`（被 appointments→visit-plans 导入：旧规则逐字节保留在前，只追加 `notices__`）
- `miniapp/pages/briefing/briefing.wxml`、`.wxss`
- `miniapp/components/ai-summary/ai-summary.wxml`、`.wxss`

以下全部为**静态核对**，未在微信开发者工具或真机渲染，不自签视觉通过。

通用约定（四个单位相同）：所有带行为属性的节点、顺序、条件/循环祖先、if/elif/else 相邻关系、Tab 三元条件逐字保留；每个带 `disabled` 的 button 配同表达式 `lb-btn-off`；可见文字只删除了行尾 `›`（由 `lb-chevron` 代替）。状态标签不用默认绿色 `lb-tag` 表达未知/失败/未就绪；状态语义不确定的动态文本一律 `lb-tag-neutral` 或无色正文。

---

## 1. visit-plans（前缀 `visit-plans__`）

### 1.1 view/state 与分支（角色：员工=老板/前台 `!member`；本人=`member`；模板模式 `templates` 仅员工）

| 分支 | 条件 | 角色 | 内容与所用类 |
|---|---|---|---|
| 工具栏 | 恒显 | 全部 | `lb-toolbar`；返回/首页 `lb-btn lb-btn-sm`；标题 `lb-toolbar-title` |
| 读取中 | `busy` | 全部 | `lb-notice` |
| 错误 | `errorMessage` | 全部 | `lb-notice lb-notice-error`（aria-live 保留） |
| 成功 | `successMessage` | 全部 | `lb-notice` |
| 身份失效 | `state==='expired'` | 全部 | `lb-card` + `lb-btn`「重新进入」 |
| 读取失败 | `wx:elif state==='error'` | 全部 | `lb-card` + `lb-btn`「重新读取」 |
| ready › 待核对 | `unknown` | 全部 | `lb-card`；说明 `lb-notice lb-notice-error visit-plans__notice`；「核对原操作」`lb-btn lb-btn-primary`+off；「返回，保留待核对提交」`lb-btn` |
| ready › 列表 | `wx:elif view==='list'` | 全部 | 头部 `visit-plans__head`：`lb-tabs`（预约 `lb-tab` / 当前页 `lb-tab lb-tab-on` 静态选中）；边界说明「预计日期并非预约…」/「仅保存安排参考…」`lb-disclaimer`；新建 `lb-btn lb-btn-primary`+off（`!member && (templates‖patientScope)`） |
| 列表 › 空 | `!items.length` | 全部 | `lb-card lb-empty` |
| 列表 › 行 | `wx:for items` | 全部 | 容器 `visit-plans__list`；行 `lb-row lb-row-tap`（role=button、data-id、bindtap 保留）+ `lb-row-body` + `lb-chevron`；名称 `lb-section`；状态 `lb-tag lb-tag-neutral`（`!templates`）；当前步骤 `lb-body`；「预计…，尚未预约/日期待安排，尚未预约」`lb-tag lb-tag-neutral`；「已预约 日期 时间」`lb-tag`（已确认预约，与“计划”区分）；「N 个步骤 · 查看」`lb-meta`（删去 `›`） |
| 列表 › 更多 | `hasMore` | 全部 | `lb-btn`+off |
| ready › 详情 | `wx:elif view==='detail' && detail` | 全部 | 概要卡 `lb-card`：`lb-title`、状态 `lb-tag lb-tag-neutral`、`lb-hint`、「调整」`lb-btn`+off（`!member`） |
| 详情 › 已有预约 | `!templates && detail.bookedAppointment` | 全部 | `lb-section`、`lb-body`×2、「完成步骤不会自动结束预约」`lb-disclaimer`、「查看原预约」`lb-btn` |
| 详情 › 当前步骤 | `!templates && detail.current` | 全部 | `lb-section`、状态 `lb-body`；「选择时间预约这一步」`lb-btn lb-btn-primary`（`!detail.bookedAppointment`）；「确认本步骤实际完成」`lb-btn`（`!member`） |
| 详情 › 步骤 | `wx:for detail.steps` | 全部 | `lb-board-row`；`lb-body`、`lb-meta`；实际完成 `lb-tag`（if）／已预约 `lb-tag`（elif）／预计未预约 `lb-tag lb-tag-neutral`（elif） |
| 详情 › 经过 | 「查看/收起安排经过」`lb-btn`；`historyExpanded` | 全部（记录人仅 `!member`） | 行 `visit-plans__entry`：`lb-body`、`lb-meta`、实际完成/备注 `lb-body`；调整前/后（`!member` 且 PLAN_UPDATE/TEMPLATE_UPDATE）`lb-meta` + 步骤 `lb-body`；「更多经过」`lb-btn`；建立时快照 `visit-plans__entry` + `lb-body`/`lb-hint` |
| ready › 表单 | `wx:elif view==='form'` | 员工（完成/编辑）；模板 | 标题 `lb-title`；步骤名 `lb-body`；「仍有待来诊预约…」`lb-notice lb-notice-warn visit-plans__notice` |
| 表单 › 完成日期 | `formKind==='complete'` | 员工 | `lb-field` + `lb-field-label` + picker 内 `lb-picker` |
| 表单 › 编辑 | `wx:else` | 员工 | plan-create：模板 picker `lb-field`/`lb-picker`、「加载更多模板」`lb-btn lb-btn-sm`；名称/首步日期 `lb-field`+`lb-input`；`lb-hint` |
| 表单 › 步骤输入 | `formKind!=='complete'`，`wx:for form.steps` | 员工 | 每步 `lb-card`；标题 `lb-section`；3 个 `lb-input`（disabled 原样）；`lb-hint`；预览 `lb-body visit-plans__preview`；「移除这一步」`lb-btn lb-btn-sm lb-btn-danger` |
| 表单 › 增加/原因 | 同上 | 员工 | 「＋ 增加步骤」`lb-btn {{busy ‖ form.steps.length >= 50 ? 'lb-btn-off' : ''}}`；调整原因 `lb-field`+`lb-textarea`（plan-update） |
| 表单 › 提交 | 恒显 | 员工 | 「核对预览并保存/确认本步骤实际完成」`lb-btn lb-btn-primary`+off；「重新读取版本，保留草稿」`lb-btn`+off（`detail`）；「取消并返回」`lb-btn`+off |
| 刷新 | `!unknown` | 全部 | `lb-btn`+off |

每个互斥视图的主按钮：待核对 1、列表 1（新建，仅员工）、详情 1（预约当前步骤，仅未预约时）、表单 1（保存）。expired/error 无主按钮（与 B0 一致）。

### 1.2 导入链元素选择器逐属性核对（visit-plans → appointments → notices → member-home → member）

| 来源 | 选择器 → 属性 | 显式覆盖的类 |
|---|---|---|
| member | `button` margin-top, font-size | `lb-btn`（margin、font-size）、`lb-tab`（margin、font-size） |
| member | `input` padding, border, border-radius, margin-top, font-size, height | `lb-input`（全部声明，height:auto） |
| member | `.picker,input` | `.picker` 不再使用；picker 内为 `lb-picker` |
| notices | `textarea` box-sizing, width, min-height, background, border, border-radius, padding, margin | `lb-textarea`（全部声明） |
| notices | `text` display:block, overflow-wrap, margin-bottom | 所有 text 都带类：`lb-title/section/body/meta/hint/disclaimer/field-label/toolbar-title`（margin、display）；`lb-tag`（inline-block、margin）；text 上的 `lb-notice` 另加 `visit-plans__notice{display:block}` |
| appointments | `label` display, margin, font-size | `lb-field`（display、margin）；label 内文字已包入 `lb-field-label`（font-size 自声明），控件自声明 font-size |
| appointments | `input,.picker` box-sizing, width, min-height, padding, background, border, border-radius, margin-top | `lb-input`、`lb-picker` 全部声明 |
| appointments | `checkbox-group` | 本页不使用 |
| 本页旧规则 | `.tabs button`、`.step-inputs`、`.step-heading`、`.tag`、`.preview` | 类名已不再使用，规则保留不生效；所需布局由 `visit-plans__*` 补齐 |

### 1.3 WXSS 变更

只追加 5 条 `visit-plans__` 规则，旧规则与 @import 不动：`__head`（列表头底距）、`__list`（无边框白底面板，见下）、`__notice`（text 上的提示条 display:block）、`__entry`（经过行上分隔线，替代旧 `.history`）、`__preview`（替代旧 `.preview` 浅底框）。

必要布局调整：

- 列表原为每项一张卡，改为单面板内 `lb-row` 分隔行。列表没有 `wx:else`，不能新增条件节点，空列表时带边框的 `lb-board` 会留下一条空框线，所以容器用无边框白底 `visit-plans__list`；空列表时仅多出 24rpx 底距。
- 原列表顶部卡片内的 Tab/说明/新建按钮改为无卡片的 `visit-plans__head`，与 B0 appointments 列表 Tab 位置一致；未移动任何节点顺序。
- 列表行「N 个步骤 · 查看 ›」的 `›` 由 `lb-chevron` 替代。

---

## 2. notices（前缀 `notices__`）

### 2.1 view/state 与分支（员工=`!member`，本人=`member`；处理按钮仅 `detail.canManage`）

| 分支 | 条件 | 角色 | 内容与所用类 |
|---|---|---|---|
| 工具栏 | 恒显 | 全部 | `lb-toolbar`、`lb-btn lb-btn-sm`×2、`lb-toolbar-title` |
| 模拟标识 | `simulated` | 全部 | `lb-notice lb-notice-warn`「模拟通知 · 不代表公众号已发送」 |
| 筛选 Tab | `!member && !isDetail` | 员工 | `lb-tabs`；`lb-tab {{filter === 'CONTACT' ? 'lb-tab-on' : ''}}`、`lb-tab {{filter === 'ALL' ? 'lb-tab-on' : ''}}` |
| 读取中 / 错误 | `busy` / `errorMessage` | 全部 | `lb-notice` / `lb-notice lb-notice-error` |
| expired / error | if / elif | 全部 | `lb-card` + `lb-btn` |
| 列表 › 空 | `!isDetail`，`!items.length` | 全部 | `lb-card lb-empty` |
| 列表 › 行 | `wx:for items` | 全部 | 容器 `notices__list`；行 `lb-row lb-row-tap`+`lb-row-body`+`lb-chevron`；标题 `lb-section`；「客户 · 状态」`lb-body`（员工，无色，不把未知/失败画成成功）；时间 `lb-meta`；变动/申请/预约 `lb-body` |
| 列表 › 更多 | `hasMore` | 全部 | `lb-btn`+off |
| 详情 › 抬头 | `wx:elif detail` | 全部 | `lb-title`；「时间 · 历史登记消息」`lb-meta`；客户名 `lb-body`（员工） |
| 详情 › 原文 | 恒显 | 全部 | 变动/余额/预约/原安排/实际兑现/申请 `lb-body`；「这次预约已取消」`lb-tag lb-tag-neutral`；余额不足 `lb-notice lb-notice-error notices__notice`；「以上为登记时记录…」`lb-disclaimer`；「查看最新记录」`lb-btn`+off |
| 详情 › 发送情况 | `!member` | 员工 | `lb-section`；状态 `lb-tag lb-tag-neutral`；「需要另行联系」`lb-tag lb-tag-danger`；每次尝试 `notices__entry`（`lb-body`、`lb-meta`；“· 模拟”原文保留）；BLOCKED 无尝试 `lb-notice lb-notice-warn notices__notice`（未就绪）；处理按钮组 `lb-actions notices__actions`：「已另行联系」`lb-btn {{busy ‖ !detail.needsContact ? 'lb-btn-off' : ''}}`、「重新发送」`lb-btn`+off（`canManage && !formKind`） |
| 详情 › 表单 | `!member && formKind` | 员工 | `lb-section`；unknown：`lb-notice lb-notice-error notices__notice` + 「核对本次操作」`lb-btn lb-btn-primary`+off；else：`lb-hint`、`lb-textarea`（disabled 原样）、「确认…」`lb-btn lb-btn-primary`+off、「返回通知」`lb-btn`+off |
| 详情 › 处理经过 | `!member && detail.actions.length` | 员工 | `notices__entry`；`lb-body`（含原 note 原文）、`lb-meta` |
| 刷新 | ready 恒显 | 全部 | `lb-btn`+off |

主按钮：列表 0；详情非表单态 0；表单态 1（unknown 与 else 互斥）。原模板中「查看最新记录」与表单「确认」同时带 primary，会在同屏出现两个主按钮，故「查看最新记录」降为 `lb-btn`（文字、事件、disabled 不变）。

### 2.2 导入链核对（notices → member-home → member）

| 来源 | 选择器 → 属性 | 覆盖 |
|---|---|---|
| member | `button` margin-top, font-size | `lb-btn`、`lb-tab` |
| member | `input`、`.picker` | 本页无 input/picker |
| notices 自身 | `textarea` 8 项属性 | `lb-textarea` 全部声明 |
| notices 自身 | `text` display, overflow-wrap, margin-bottom | 全部 text 带 lb- 类（margin 已声明）；text 上的 `lb-notice` 加 `notices__notice{display:block}` |
| notices 自身 | `.card`、`.tabs`、`.toolbar` 等类规则 | 类名已不使用，规则逐字节保留供 appointments（已迁移，不用这些类）及旧引用 |

### 2.3 WXSS 变更与消费者影响

在原文件末尾追加 4 条：`notices__list`（理由同 visit-plans 列表）、`notices__notice`、`notices__entry`（替代 `.history`）、`notices__actions`（按钮组上边距）。原内容为新文件的逐字节前缀（结构检查 §7 验证）。

消费者影响：appointments（B0 已验）与 visit-plans 经 @import 吃到 notices.wxss；新增选择器全部以 `.notices__` 开头，且结构检查 §8 证实其他 WXML 不含 `notices__`，所以对这两页**选择器层面零影响**。旧规则未改动。

---

## 3. briefing（前缀 `briefing__`）

### 3.1 view/state 与分支（老板 `me.role==='OWNER'`；前台/被授权牙医按 `me.allowBriefing`、`me.allowPoints`）

| 分支 | 条件 | 角色 | 内容与所用类 |
|---|---|---|---|
| 工具栏 | 恒显 | 全部 | `lb-toolbar`、返回 `lb-btn lb-btn-sm`、标题 `lb-toolbar-title` |
| 读取中 | `state==='loading'` | 全部 | `lb-notice` |
| 身份失效 | `wx:elif expired` | 全部 | `lb-notice lb-notice-error` + 「重新核对身份」`lb-btn` |
| 主体 | `wx:else` | — | 一级 Tab `lb-tabs briefing__tabs`：4 个 `lb-tab {{tab === … ? 'lb-tab-on' : ''}} {{busy ? 'lb-btn-off' : ''}}`（积分概况 `me.allowPoints`，查看权限 OWNER） |
| 错误 | `errorMessage` | 全部 | `lb-notice lb-notice-error`；「重新读取」`lb-btn`+off（`!unknown`） |
| 成功 | `successMessage` | 全部 | `lb-notice` |
| 设置 | `tab==='settings' && settings` | 老板 | 卡1：`lb-section`；开关行 `briefing__switch`（文字 `lb-body briefing__switch-label`，switch 属性原样）；`lb-hint`；「保存简报权限/核对原提交」`lb-btn lb-btn-primary`+off；「取消并返回」`lb-btn`。卡2：`lb-section`、「已开放/未开放」`lb-tag lb-tag-neutral`、`lb-btn`。卡3：`lb-section`、空 `lb-hint`、经过行 `briefing__entry`（`lb-meta`、`lb-body`）、更多 `lb-btn`+off |
| 积分概况 | `wx:elif tab==='overview' && detail` | 开放积分查看者 | `lb-card`；`lb-section`；`allowPoints` 时 5 行 `lb-board-row lb-body briefing__fact`（长数可断行）；`wx:else`「老板尚未开放积分查看。」`lb-notice lb-notice-warn briefing__notice`；覆盖范围 `lb-hint`；「更新于…」`lb-meta` |
| 简报 | `wx:elif me.allowBriefing` | 老板/被授权 | — |
| › 推荐统计筛选 | `tab==='statistics'` | 同上 | `lb-card`；`lb-section`；`lb-hint`；起止日期 `lb-field`+`lb-field-label`+`lb-input`；「应用日期 / 刷新第一页」`lb-btn`+off；层级 Tab `lb-tabs briefing__level` 2 个 `lb-tab`+toggle+off |
| › 今日事项分区 | `wx:else` | 同上 | `lb-tabs briefing__tabs` 4 个 `lb-tab`+toggle+off（待处理申请 `me.allowPoints`） |
| › 数据 | `detail` | 同上 | `ai-summary`（`tab==='facts'`，属性/事件原样）；覆盖范围卡 `lb-card briefing__coverage`（弱权重）+ `lb-hint`×2；空 `lb-card lb-empty`；「展开/收起本页已结束预约」`lb-btn lb-btn-sm briefing__toggle` |
| › 条目 | `wx:for items` + 可见条件 | 同上 | `lb-card`；名称 `lb-section`；统计：`lb-body briefing__metric`、`lb-hint`、推荐日期 `lb-meta`（root）、按钮组 `lb-actions briefing__actions`（来源/客户记录 `lb-btn lb-btn-sm`）；联系：`lb-body`、`lb-hint`、`lb-btn lb-btn-sm`；预约：`lb-body`、`lb-btn lb-btn-sm`；变更：`lb-body`、`lb-btn lb-btn-sm`；申请：`lb-body briefing__fact`、「阅读不处理申请…」`lb-disclaimer`、「查看原申请」`lb-btn lb-btn-sm`（OWNER） |
| › 分页 | 恒显 | 同上 | 「共 N 条 · 每页最多 50 条」`lb-hint`；「下一页」`lb-btn`+off |

主按钮：只有设置卡「保存简报权限」1 个；其他视图为只读信息，无主按钮。

### 3.2 导入链核对（briefing → patients；patients.wxss 正由 B2 代理末尾追加 `patients__` 规则，旧规则不变）

| 来源 | 选择器 → 属性 | 覆盖 |
|---|---|---|
| patients | `button` margin-top, font-size, background, border, color, border-radius | `lb-btn`、`lb-tab` 全部声明 |
| patients | `button::after` border:none | 与 `lb-btn::after`/`lb-tab::after` 一致 |
| patients | `button.primary` | 不再使用 `primary` 类 |
| patients | `label` display, margin-top, font-size | `lb-field`（display、margin）；文字包入 `lb-field-label` |
| patients | `input, textarea, .picker` box-sizing, width, margin-top, border, border-radius, padding, background, font-size；`input{height:92rpx}` | `lb-input` 全部声明（height:auto）；本页无 textarea/picker |
| patients | `.tabs button`、`.tabs .selected`、`.card` 等类规则 | 类名已不使用 |
| briefing 自身 | `button{white-space:normal}` | 保留：普通按钮长文字可折行；Tab 由 `.briefing__tabs .lb-tab{white-space:nowrap}` 覆盖 |
| — | 无 `text` 元素规则 | text 默认行内：所用 `lb-body/hint/meta/disclaimer/field-label/toolbar-title` 均 display:block；text 上的 `lb-notice` 加 `briefing__notice{display:block}` |

### 3.3 WXSS 变更

追加 12 条 `briefing__` 规则，旧规则与 @import 不动：`__tabs`+`__tabs .lb-tab`（替代失效的 `.tabs{flex-wrap}` / `.tabs button{min-width:120rpx}`：按内容宽度、整行换行，避免 320px 时「待处理申请」在 80rpx 行高 Tab 中折成两行）、`__level`、`__switch`/`__switch-label`（替代旧 `.switch`）、`__notice`、`__fact`（18 位长数断行）、`__entry`（替代 `.facts-row` 分隔）、`__coverage`（覆盖范围弱权重）、`__metric`（替代 `.metric`）、`__toggle`、`__actions`。

布局调整：统计条目两个按钮包入无行为属性的 `lb-actions` 容器（在 `block wx:if` 内部，祖先链不变）。

---

## 4. ai-summary 组件（前缀 `ai-summary__`）

### 4.1 状态与分支（使用方：workbench（B0 已验）、patients（B2）、briefing（本批））

| 分支 | 条件 | 内容与所用类 |
|---|---|---|
| 根节点 | `status ‖ error ‖ busy`（wx:if 保留） | `lb-ui lb-card ai-summary__card`（lb-ui 提供令牌） |
| 标题 | 恒显 | `lb-section ai-summary__heading`；模拟标识 `lb-tag lb-tag-warn ai-summary__badge`（`status.simulated`） |
| 状态行 | 恒显：`error ‖ status.message ‖ 读取中` | `lb-body ai-summary__status`（中性灰底，aria-live 保留）。同一节点承载 未整理/运行中/可用/过期/不可用/未知/错误 的文字，无法新增按状态的条件类，统一中性色，不画成成功也不一律画成失败 |
| 可用 READY | `status.state==='READY' && status.result` | 摘要 `lb-body {{expanded ? '' : 'ai-summary__collapsed'}}`（条件与空分支位置不变）；条目 `lb-board-row`（`lb-body`、建议 `lb-hint`）；「更新于」`lb-meta`；展开依据 `lb-btn lb-btn-sm` |
| 依据展开 | `expanded` | 容器 `ai-summary__evidence`；原话 `lb-body ai-summary__quote`；来源（两组 wx:for）`lb-row lb-rowbtn lb-row-tap ai-summary__source` + `lb-row-body`/`lb-body` + `lb-chevron`（删去 `›`），data-url/bindtap 原样 |
| 核对 | `unknown ‖ RUNNING` | 「核对原整理操作」`lb-btn`+off（非作者 review 后由主按钮降级：组件嵌入 workbench/patients/briefing 时不与页面主按钮叠加） |
| 整理 | `wx:elif status.canGenerate` | 「整理已有记录/重新整理当前记录」`lb-btn`+off（非作者 review 后由主按钮降级：组件嵌入 workbench/patients/briefing 时不与页面主按钮叠加）（与核对互斥） |
| 放弃核对 | `unknown && status && !busy` | `lb-btn` |
| 停止等待 | `busy` | `lb-btn` |

主按钮：核对/整理为 if/elif 互斥，任一时刻至多 1 个。

### 4.2 样式隔离与可加载类

- 组件 JSON 仍为 `{"component":true}`（默认 isolated），JS 未改。`ai-summary.wxss` 顶部新增唯一 `@import "../../app.wxss";`，组件内因此可用全部 `lb-` 类；app.wxss 只有类选择器（含 `+`、`::after`、`:active`、@media），无标签/ID/属性选择器，符合组件 WXSS 限制。根节点 `lb-ui` 定义 `--lb-*`，所有 `var()` 都在其后代。
- 本组件 WXSS 新增 8 条规则全部为 `.ai-summary__*` 类选择器；旧规则逐字保留（不再命中）。
- 页面标签选择器仍会穿透组件（微信文档：页面/app 的标签选择器影响全部组件）：patients/briefing 链的 `button{margin-top;font-size;background;border;color;border-radius}`、`button::after`、briefing `button{white-space:normal}`。`lb-btn` 全部声明；来源行 `lb-rowbtn` 未声明 border/color/line-height，由 `.ai-summary__source{border:none;color;line-height}` 补齐（`.lb-row + .lb-row` 特异性 0,2,0 高于它，分隔线保留）。workbench.wxss 无标签选择器与 @import。

### 4.3 对使用方的影响（需回归）

| 使用方 | 变化 |
|---|---|
| workbench（B0 已验） | 组件外观由旧 `.ai-card` 白卡改为 `lb-card`（圆角 32rpx、内边距 32rpx、上下外边距 24rpx）、按钮改 lb-btn、主按钮实色。需在 B0 同角色同数据下回归工作台 |
| patients（B2 并行） | 同上；组件位于概览 Tab 顶部 |
| briefing | 同上；位于「今日事项」 |

---

## 5. 运行过的命令（macOS，Node v25.9.0；非 WSL 正式证据）

| 命令 | 退出码 | 结果 |
|---|---|---|
| `node notes/miniapp-ui-evidence/B2-B4/structure-check.cjs visit-plans notices briefing ai-summary` | 0 | 4×PASS：visit-plans 73 行为节点/7 elif-else/9 disabled 对/5 新规则；notices 50/3/2 toggle/8/4 追加于逐字前缀之后；briefing 54/10/10 toggle/15/12；ai-summary 16/1/1 toggle/2/8 |
| 类定义自查（脚本内联：WXML 中每个 lb-/前缀类都在 app.wxss 或本单位 wxss 中有定义） | 0 | 0 未定义 |
| `git diff --check` | 0 | 无空白错误 |
| `node notes/wp7-1-real-entry-evidence/run-page-checks.cjs` | 0 | PASS 13 Node scripts |
| `node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/miniapp-ui-evidence/B1/structure-check.cjs` | 0 | PASS（B1 三页未受影响） |
| 同上 `T-POINT/legacy-title-check.cjs` | 0 | PASS |
| 同上 `admin-password-evidence/web-only-miniapp-check.cjs`、`wp4-1-evidence/page-check.cjs`、`wp5-3-evidence/notice-entry-check.cjs`、`wp5-3-evidence/notice-page-check.cjs`、`wp6-2-evidence/plan-page-check.cjs`、`wp7-1-real-entry-evidence/component-check.cjs` | 0 | 均 PASS |
| 同上 `wp4-2-evidence/component-check.cjs` | 1 | `TypeError: page[action] is not a function`。把 8 个文件还原为 d82d4a4 后重跑**同样失败**，为既有基线失败，与本批无关 |
| 同上 `wp6-2-evidence/booked-label-check.cjs` | 1 | `current step time expression reachable`：该脚本用硬编码正则匹配旧类名 `class="section-title"` / `class="preview"`。基线 d82d4a4 下 PASS，属本批类名迁移引起的**脚本锚点失配**，非行为回归。未改脚本；另用内联 node 读取原脚本、只把两条正则中的类名替换为新类名（`lb-section`+`lb-body`、`lb-body visit-plans__preview`）后执行其余断言原样，结果 PASS（三元表达式与优先级未变）。需主代理决定是否在交接中登记或另行更新该历史脚本 |

基线对比方法：8 个文件备份到会话目录（非 /tmp）、`git show d82d4a4:<path>` 还原跑一次、再拷回；`cmp` 确认 8 个文件与备份逐字节一致，结构检查重跑 PASS。

未运行 `notes/miniapp-ui-evidence/B2-B4/mutation-check.cjs`：它会在工作区逐个改写全部 11 个单位的源码，B2/B4 代理正并行编辑其他单位，运行有覆盖他人工作的风险，留给主代理在合并后统一执行。

## 6. 未做 / 无法静态证明

- 真实渲染：微信开发者工具、真机、320/390 宽实际观感、长姓名/长原因/正负 18 位数量换行效果均未实测。
- 组件内 `@import "../../app.wxss"` 在开发者工具与真机基础库中实际生效、令牌继承、页面 `button` 标签规则穿透组件的实际结果，需 DevTools 确认。
- `visit-plans__list` / `notices__list` 无边框面板在空列表时只余 24rpx 底距，未看图确认。
- `text` 上使用 `lb-notice`（visit-plans/notices/briefing）依赖 `__notice{display:block}`；text 组件 block 化渲染未实测。
- workbench（B0）与 patients 中 ai-summary 外观变化需同角色同数据回归。
- 禁用 `input`（步骤锁定）无专门视觉，沿用原生禁用表现。
