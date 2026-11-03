# B2 覆盖说明：patients / points / exchanges

- 基线：d82d4a4（产品 72a11c1）。作者：GitHub Copilot 子代理（B2 批次开发者）。本文为作者自查，不是非作者 review，不代表视觉 PASS。
- 改动文件（仅 6 个）：`miniapp/pages/patients/patients.wxml|wxss`、`miniapp/pages/points/points.wxml|wxss`、`miniapp/pages/exchanges/exchanges.wxml|wxss`。JS/JSON、app.wxss、briefing 及其他页面未改。
- 可见文字：逐字保留；唯一删除的是两处整行按钮行尾的 `›`（patients 客户列表“查看资料 ›”、points 记录列表“查看来源与经过 ›”），由 `lb-chevron` 代替。其余按钮里的 `›`/`‹`（如“积分 ›”“查看带来的奖励 ›”“查看这次调整 ›”“‹ 返回”）因不是整行按钮，保留原字符。
- 新增节点只有无行为属性的包裹 `view`（`lb-field`/`lb-actions`/`lb-row-body`）、`lb-chevron` 空 view、以及把 label 内原文字包成 `<text class="lb-field-label">`。未新增任何 aria-*/事件/条件属性（一处误加的 aria-live 已被结构检查拦下并撤销）。

---

## 1. patients（前缀 `patients__`）

### 1.1 视图/状态与分支清单

| 分支（模板条件） | 适用角色 | 内容与采用的类 |
|---|---|---|
| 根 | 老板/牙医等员工 | `lb-ui lb-page` |
| 顶栏（常显） | 全部 | `lb-toolbar`；返回按钮 `lb-btn lb-btn-sm {{busy ? 'lb-btn-off' : ''}}`；诊所名 `lb-toolbar-title patients__tenant`（覆盖为可折行，长诊所名不截断） |
| `state === 'loading'` | 全部 | `lb-notice`（aria-live 保留） |
| `wx:elif state === 'error'` | 全部 | `lb-notice lb-notice-error`；错误文字 `lb-body`；“重新读取” `lb-btn` |
| `wx:else` → `legacyWarning` | 全部 | `lb-notice lb-notice-warn` + “核对旧版本提交” `lb-btn` |
| `successMessage` | 全部 | `lb-notice` |
| `errorMessage`（错误保留） | 全部 | `lb-notice lb-notice-error`；`existingId` 时“打开已有资料” `lb-btn`（重复手机号核对入口） |
| `view === 'list'` 查找卡 | 全部 | `lb-card`；标题 `lb-section`；说明 `lb-hint`；输入框包 `lb-field` + `lb-input`；按钮组 `lb-actions`：查找 `lb-btn lb-btn-primary` + off，登记客户 `lb-btn` + off |
| list 覆盖说明 | 全部 | `lb-hint patients__coverage` |
| list `!patients.length && !busy` 空态 | 全部 | `lb-card lb-empty` |
| list `wx:for patients` 客户行 | 全部 | `lb-rowbtn patients__entry`；`lb-row-body` 内：姓名 `lb-section`、手机号 `lb-body`、推荐人 `lb-meta`、“查看资料” `lb-meta`；`lb-chevron` |
| `wx:elif view === 'detail' && patient` 资料头 | 全部 | `lb-card`；姓名 `lb-title`；手机号 `lb-body` |
| detail 来诊安排 | 全部 | `lb-card`；`lb-section`/`lb-hint`；两按钮 `lb-btn` 于 `lb-actions patients__actions` |
| detail Tab | 概览/登记经过：全部；本人访问：`isOwner` | `lb-tabs`；`lb-tab {{tab === 'overview' ? 'lb-tab-on' : ''}}` 等 3 个原三元逐字保留；“积分 ›”跳页按钮 `lb-tab patients__tablink`（主色，表示跳转，不是选中态） |
| `tab === 'overview'` → ai-summary | 全部 | 组件标签与全部属性原样，无 class |
| overview 联系情况 | 全部 | `lb-card`；头部 `lb-section-head patients__head`（`lb-section` + 幽灵小按钮“记一句 / 改日期”）；原话 `lb-body patients__pre`（保留 pre-wrap 换行）；`note.length > 120` 时展开按钮 `lb-btn lb-btn-sm lb-btn-ghost`；联系日期 `lb-hint`；`contactDate` 时“处理这次联系约定” `lb-btn` |
| overview 推荐关系 | 全部 | `lb-card`；头部同上（“修改”幽灵小按钮，进入推荐纠正表单）；推荐人 `lb-body`；`referrerId` 时日期 `lb-hint`；“查看带来的奖励 ›” `lb-btn` |
| overview 登记依据 | 全部 | `lb-card`；`lb-section`；时间·角色 `lb-meta`；登记时手机号/说明 `lb-hint` |
| `wx:elif tab === 'access' && isOwner` → `memberAccess` | 老板 | `lb-card`；`lb-section`、状态 `lb-body`、边界说明 `lb-disclaimer`；`!accessEditing`：管理按钮 `lb-btn` + off；`wx:else`：原因 `label.lb-field` + `lb-field-label` + `lb-textarea patients__textarea`，按钮 `lb-actions`：保存 `lb-btn lb-btn-primary` + off，取消 `lb-btn` |
| access `wx:for memberAccess.history` | 老板 | 每条 `lb-card`：`lb-section`、`lb-meta`、原因 `lb-body patients__pre`、前后状态 `lb-hint` |
| `wx:else`（登记经过）`wx:for history` | 全部 | 每条 `lb-card`：`lb-section`、`lb-meta`；REGISTER：`lb-body patients__audit` 内 6 行 `patients__audit-field`（情况原话加 `patients__pre`）；CONTACT / CONTACT_PROCESS / REFERRAL / ACCESS_*：`lb-body patients__pre`（原模板内换行与 `\n` 文本逐字保留）；REGISTER 推荐人 `lb-hint` |
| `wx:elif view === 'form'` | 全部（推荐纠正按既有权限） | `lb-card`；标题 `lb-title`；说明 `lb-hint` |
| form 冲突核对按钮（`errorMessage && !unknown && contact/process`） | 全部 | `lb-btn` |
| form `contactReview` | 全部 | `lb-notice patients__review` + `lb-btn lb-btn-sm` |
| form `mode === 'create'` | 全部 | 姓名/手机号：`label.lb-field` + `lb-field-label` + `lb-input` |
| form `mode !== 'contact' && !== 'process'`（登记/推荐纠正） | 全部 | 推荐人查找 `lb-field`+`lb-input`；“查找推荐人” `lb-btn` + `{{busy || unknown ? 'lb-btn-off' : ''}}`；`picker.lb-field` > `view.lb-picker`；历史补录开关 `patients__switch`（文字 `lb-body`）；说明 `lb-hint`；推荐日期 `lb-field`；`mode === 'referral'` 补充说明 `lb-field` + `lb-textarea patients__textarea` |
| form `mode !== 'referral'`（登记/联系/处理） | 全部 | `mode === 'process'` 说明 `lb-notice patients__process`；情况/处理备注 `lb-field` + `lb-textarea patients__textarea`（label 文字为原三元表达式，包在 `lb-field-label`）；`mode !== 'process'` 下次联系日期 `lb-field` + `lb-input` |
| form 底部 | 全部 | `lb-actions patients__actions`：保存 `lb-btn lb-btn-primary` + off；取消/返回 `lb-btn` + off |

可点项合计（与基线一致）：69 个带行为节点；disabled 按钮 8 个，全部配同表达式 `lb-btn-off`；动态三元 3 个（Tab）。

### 1.2 每屏主按钮数
list 1（查找）；detail-overview 0；detail-access 非编辑 0、编辑 1（保存并确认/核对原提交）；detail-history 0；form 1（保存）；loading/error 0。

---

## 2. points（前缀 `points__`）

### 2.1 视图/状态与分支清单

| 分支 | 适用角色 | 内容与采用的类 |
|---|---|---|
| 根 | 老板（写）、牙医（开关开启时读） | `lb-ui lb-page` |
| 顶栏 | 全部 | `lb-toolbar`；返回 `lb-btn lb-btn-sm` + off；诊所名 `lb-toolbar-title points__tenant` |
| `state === 'loading'` / `wx:elif 'error'` | 全部 | `lb-notice` / `lb-notice lb-notice-error` + `lb-body` + `lb-btn` |
| `wx:else` → success / error 保留 / patient 头 | 全部 | `lb-notice` / `lb-notice lb-notice-error` / `lb-card`+`lb-title`+`lb-body` |
| `view === 'account'` Tab | 全部 | `lb-tabs`；`lb-tab {{tab === 'received' ? 'lb-tab-on' : ''}} {{busy ? 'lb-btn-off' : ''}}`、source 同 |
| account `tab === 'received'` 当前余额 | 全部 | `lb-card`；“当前剩余积分” `lb-hint`；余额 `lb-value points__balance`（64rpx，break-all，正负 18 位可折行）；“只记录积分数量，金额由老板线下决定。” `lb-disclaimer` |
| received `canWrite` 调整积分 | 老板 | `lb-card`；`lb-section`、`lb-hint`；补加/扣减 `lb-actions points__actions` 内 `lb-btn` + off；补录历史未兑现 `lb-btn` + off |
| received 兑现入口 | 记录：`canWrite`；查看：全部 | `lb-card` > `lb-actions`，两个 `lb-btn` |
| received 过滤 | 全部 | `lb-tabs points__filters`；3 个 `lb-tab {{filter === … ? 'lb-tab-on' : ''}}` 原条件保留 |
| account `wx:else`（source：带来的奖励） | 全部；新增按钮仅 `canWrite` | `lb-card`；`lb-section`；直接/二级推荐人 `lb-body`；“不代表消费记录…” `lb-disclaimer`；新增 `lb-btn lb-btn-primary {{busy || !context.direct ? 'lb-btn-off' : ''}}` |
| account 空态 `!items.length && !busy` | 全部 | `lb-card lb-empty` |
| account `wx:for items` 记录行 | 全部 | `lb-rowbtn points__entry {{busy ? 'lb-btn-off' : ''}}`；`lb-row-body`：标题 `lb-section`（含 `item.delta` 精确字符串），时间·记录人 `lb-meta`；`tab === 'source'` 时 `wx:for recordedRecipients` `lb-body points__recipient`；`wx:else` 历史余额“本次登记后余额” `lb-hint`；“查看来源与经过” `lb-meta`；`lb-chevron` |
| account `hasMore` / 尾注 | 全部 | `lb-btn` + off；“登记时间是保存时间，不代表消费时间。” `lb-disclaimer` |
| `wx:elif view === 'form'` | 老板 | `lb-card`；`lb-title` |
| form `formKind === 'REWARD'` | 老板 | 来源 `lb-hint`；`context.direct`/`context.indirect` 两个 `label.lb-field`（`lb-field-label` 含姓名·尾号）+ `lb-input`（type=digit, maxlength=19 原样）；说明 `lb-textarea points__textarea`；`relationChanged` 核对按钮 `lb-btn` + off |
| form `wx:else`（补加/扣减/历史补录/关联原奖） | 老板 | 当前余额 `lb-body points__current`（加粗，与历史余额区分）；历史补录说明 `lb-hint`；数量 `lb-field`+`lb-input`；预计余额 `lb-hint`；原因 `lb-textarea points__textarea` |
| form 底部 | 老板 | `lb-actions points__actions`：保存 `lb-btn lb-btn-primary {{busy || !canWrite ? 'lb-btn-off' : ''}}`；取消 `lb-btn` + off |
| `wx:elif view === 'result' && result` | 老板 | `lb-card`；`lb-title`、`lb-meta`；`wx:for entries` `points__saved`（顶部分隔）：`lb-body`、历史余额 `lb-hint`、`lb-btn lb-btn-sm`；底部 `lb-actions`：查看本次记录 `lb-btn-primary`，`REWARD` 时新增另一笔 `lb-btn` |
| `wx:elif view === 'reward' && detail` | 全部（可读者） | `lb-card`；`lb-title`、`lb-meta`、来源 `lb-body`、“之后修改关系不会转移这笔奖励” `lb-disclaimer`；`wx:for entries` `points__saved` 内 `lb-body`/`lb-hint`/两按钮 `lb-actions` + `lb-btn lb-btn-sm`；说明 `lb-body points__note`（pre-wrap） |
| `wx:elif view === 'entry' && detail` | 全部（可读者） | `lb-card`；标题 `lb-title`；`lb-meta`；“当时余额：A → B 分” `lb-body points__then`（历史余额） |
| entry `kind === 'REWARD'` | 全部；关联原奖操作仅 `canWrite` | 来源/当时推荐人 `lb-body`；说明 `lb-body points__note`；`canWrite` `lb-actions points__actions` 两个 `lb-btn` |
| entry `wx:else`（调整/兑现变动） | 全部 | 历史补录 `lb-tag lb-tag-neutral points__tagline`；原因 `lb-body points__note`；查看原奖/兑现 `lb-btn` |
| entry `wx:for adjustments` | 全部 | `points__saved`：`lb-body`、`lb-meta`、原因 `lb-body points__note`、`lb-btn lb-btn-sm` |
| `wx:elif view === 'settings'` | 老板 | `lb-card`；`lb-section`；权限边界说明 `lb-disclaimer`；开关行 `points__switch`；保存 `lb-btn lb-btn-primary` + off |
| settings 变更经过 | 老板 | 标题 `lb-section points__section-title`；`wx:for items` `lb-card`（`lb-body` + `lb-meta`）；`hasMore` `lb-btn` + off |

合计：72 个带行为节点、11 个 elif/else 链、5 个动态三元、14 个 disabled 配对，与基线一致。

### 2.2 整数/精确长数与余额区别
- 数量全部仍是模板原样插值（`{{balance}}`、`{{item.delta}}`、`{{item.balanceAfter}}` 等），未经任何格式化；所有承载文字的类带 `overflow-wrap:anywhere`，余额/当前余额/历史余额/保存条目追加 `word-break:break-all`。
- 当前余额：`lb-value points__balance`（大号）与表单内 `points__current`（加粗）；历史余额（“本次登记后余额”“当时余额 A → B”）用 `lb-hint` 或 `points__then`，与当前余额视觉区分，原文字保持。

### 2.3 每屏主按钮数
account-received 0；account-source 1（仅 canWrite）；form 1；result 1；reward 0；entry 0；settings 1。

---

## 3. exchanges（前缀 `exchanges__`）

### 3.1 视图/状态与分支清单

| 分支 | 适用角色 | 内容与采用的类 |
|---|---|---|
| 根 | 员工（诊所处理）/ 客户本人 | `lb-ui lb-page` |
| 头卡（常显） | 全部 | `lb-card`；`lb-title`；`me` → `lb-meta`；`member && FAKE` → `lb-tag lb-tag-warn exchanges__tagline`；`patient` → `lb-body` |
| `member && view === 'list'` 本人 Tab | 本人 | `lb-tabs`；奖励明细/全部变动（原本无选中态，跳页）`lb-tab`；兑现记录/申请历史 `lb-tab {{kind === … ? 'lb-tab-on' : ''}}` |
| `balance !== null` 余额卡 | 全部 | `lb-card`；`lb-hint`；`lb-value exchanges__balance`；`activeRequest` → `lb-body`；`insufficient` → `lb-tag lb-tag-danger exchanges__tagline` |
| `view === 'list'` → `kind === 'requests'` 过滤 | 全部 | `lb-tabs`；待处理/已结束 `lb-tab {{filter === … ? 'lb-tab-on' : ''}}` |
| list `wx:for items` | 全部 | `lb-rowbtn exchanges__entry` > `lb-row-body`（客户名 `lb-body`、数量 `exchanges__quantity`、状态 `lb-hint`、余额不足 `lb-tag lb-tag-danger`、时间 `lb-meta`）+ `lb-chevron` |
| list 空态 `state === 'ready' && !items.length` | 全部 | `lb-card lb-empty` |
| list `hasMore` | 全部 | `lb-btn` + off |
| `view === 'request' && detail` 申请详情 | 全部 | `lb-card`；`lb-title`；原申请/期望方式/已兑现 `lb-body`；待处理 `lb-body exchanges__strong`；`endedAt` 已结束经过 `lb-disclaimer` |
| request 操作 | 记录兑现：`canWrite && OPEN`；取消余量：`(member || canWrite) && OPEN` | `lb-actions exchanges__actions`：记录 `lb-btn lb-btn-primary` + off；取消未兑现部分 `lb-btn lb-btn-danger` + off |
| request `wx:for redemptions.items`（部分兑现） | 全部 | `lb-row exchanges__row`：`lb-body`（flex:1）+ `lb-btn lb-btn-sm` |
| request `redemptions.hasMore` | 全部 | `lb-btn` |
| `view === 'redemption' && detail` | 全部；更正仅 `canWrite` | `lb-card`；`lb-title`；数量 `exchanges__quantity`；原登记/方式 `lb-body`；`lb-meta`；`lb-actions exchanges__actions` 内查看申请/更正 `lb-btn` |
| `(request || redemption) && detail` 处理经过 | 全部；原因仅员工 `!member`；变动入口仅本人 | `lb-card`；`lb-section`；`wx:for history` `lb-board-row`：`lb-body`、`lb-meta`、原因 `lb-body`、`lb-btn lb-btn-sm`；`history.hasMore` `lb-btn` + off |
| `view === 'form'` | 申请：本人；兑现/更正：员工 | `lb-card`；`lb-title` |
| form `!unknown` | 同上 | 数量 `label.lb-field` + `lb-input`；`formKind !== 'correct'` 方式 `picker.lb-field` > `lb-picker`；`redeem` 关联切换 `lb-btn exchanges__link` + off（长文字可折行）；关联提示 `lb-hint` ×2；`correct` 原因 `lb-field` + `lb-textarea`；`preview !== null` “申请不冻结，取消不退还” `lb-disclaimer`；保存 `lb-btn lb-btn-primary` + off |
| form `unknown` 原提交核对 | 同上 | `lb-disclaimer`（“只核对原操作，不另建一次”）；核对 `lb-btn lb-btn-primary` + off |
| form `!unknown && errorMessage` 核对最新 | 同上 | `lb-btn` + off |
| form 返回 | 同上 | `lb-btn` + off |
| `busy` | 全部 | `lb-notice` |
| `errorMessage`（错误保留） | 全部 | `lb-notice lb-notice-error`；`state === 'error'` 重读 `lb-btn` |
| 页脚 | 全部 | `lb-card` > `lb-actions`：返回/首页 `lb-btn` + off |

合计：55 个带行为节点、0 个 elif/else、4 个动态三元、11 个 disabled 配对，与基线一致。

### 3.2 每屏主按钮数
list 0；request ≤1（仅 canWrite && OPEN）；redemption 0；form：`!unknown` 1（核对并保存）、`unknown` 1（核对本次保存），二者互斥。

---

## 4. 导入链与元素选择器逐属性核对

### 4.1 patients / points（points 经 `@import "../patients/patients.wxss"` 吃到同一组规则）

| 被穿透选择器 → 属性 | 受影响的新元素 | 由谁显式覆盖 |
|---|---|---|
| `button{margin-top}` | lb-btn / lb-tab / lb-rowbtn | lb-btn `margin`；lb-tab `margin:0`；`patients__entry.lb-rowbtn`/`points__entry.lb-rowbtn` `margin:0 0 s2` |
| `button{font-size}` | 同上 | lb-btn / lb-btn-sm / lb-tab / lb-rowbtn 均声明；entry 再声明 30rpx |
| `button{background}` | 同上 | lb-btn / lb-tab / lb-rowbtn 声明；entry 声明 surface |
| `button{border}` | **lb-rowbtn 未声明** | entry 声明 `border:1rpx solid var(--lb-line)`；lb-btn/lb-tab 已声明 |
| `button{color}` | **lb-rowbtn 未声明** | entry 声明 `color:var(--lb-ink)`；lb-btn/lb-tab 已声明（`patients__tablink.lb-tab` 改主色） |
| `button{border-radius}` | 同上 | lb-btn / lb-tab / lb-rowbtn 声明；entry 再声明 r-lg |
| `button::after{border:none}` | 全部按钮 | 与 lb-btn::after / lb-tab::after / lb-rowbtn::after 一致；另加 `*__entry::after{border:none}` |
| `button.primary{…}` | 无（不再使用 `primary` 类） | — |
| 微信默认按钮 padding/line-height/display/text-align | 行按钮 | entry 声明 padding、line-height:1.6、display:flex、text-align:left、white-space:normal |
| `label{display;margin-top;font-size}` | `label.lb-field` | lb-field `display`、`margin`；font-size 28rpx 仅作用于 label 自身，label 内文字已包 `lb-field-label`(26rpx)，控件为 `lb-input`/`lb-textarea`(30rpx)，无裸文字受影响 |
| `input, textarea, .picker{box-sizing;width;margin-top;border;border-radius;padding;background;font-size}` | `lb-input` / `lb-textarea` / `view.lb-picker` | lb-input、lb-textarea、lb-picker 均声明全部 8 项（不再使用 `.picker` 类） |
| `input{height:92rpx}` | lb-input | lb-input `height:auto` |
| `textarea{height:200rpx}` | lb-textarea | lb-textarea 未声明 height → 用 `patients__textarea.lb-textarea` / `points__textarea.lb-textarea` 显式 `height:200rpx`（与原观感一致，属有意保留） |
| `.tabs button` / `.tabs .selected` / `.patient-row text` / `.back,.text-button` / points 的 `.tabs button`、`.actions button`、`.filters button`、`.record` 等后代/类规则 | 无 | 模板已不再使用这些类，旧规则不命中；对应 flex/min-width/边距由 lb-tabs/lb-tab/lb-actions 与前缀规则承担 |
| `.body{white-space:pre-wrap}`（原 patients/points 的 `.body` 依赖） | 原话/备注/原因/经过文本 | 换成 `lb-body` 后不再继承 pre-wrap，用 `patients__pre`、`points__note` 显式恢复，保证原话换行及模板内 `\n` 文本按原样显示 |

无 `text{}` 元素规则进入该链。lb-section-head 在卡内的上边距由 `patients__head.lb-section-head` 归零。

### 4.2 exchanges（`exchanges → member-home → member`）

| 被穿透选择器 → 属性 | 受影响的新元素 | 由谁显式覆盖 |
|---|---|---|
| member `button{margin-top:18rpx}` | lb-btn / lb-tab / lb-rowbtn | lb-btn、lb-tab 声明 margin；`exchanges__entry.lb-rowbtn` 声明 `margin:0 0 s2`；`exchanges__row .lb-btn{margin:0}` |
| member `button{font-size}` | 同上 | 均声明 |
| 微信默认按钮 border(::after)/padding/line-height/color/background | 行按钮 | `exchanges__entry.lb-rowbtn` 声明 border、padding、line-height、color、background；`::after{border:none}` |
| member `.picker,input{padding;border;border-radius;margin-top;font-size}` | lb-input | lb-input 全部声明（不再使用 `.picker` 类，改 `lb-picker`） |
| member `input{height:54rpx}` | lb-input | `height:auto` + min-height 84rpx |
| exchanges `label{display;margin}` | `label.lb-field` | lb-field 声明 display、margin |
| exchanges `input, textarea, .picker{border;border-radius;padding;margin-top}` | lb-input / lb-textarea | 均声明 |
| member-home `.actions button{color}`、`.card>.title`、member `.card/.title/.hint/.simulation/.primary/.error` 等类规则 | 无 | 模板不再使用 |
| 旧 exchanges `.tabs button{flex;min-width}` / `.selected` / `.entry` / `.quantity` / `.row` | 无 | 由 lb-tabs/lb-tab（flex:1,min-width:0）、`exchanges__entry`、`exchanges__quantity`、`lb-row exchanges__row` 替代 |

该链无 `text{}`/`textarea{height}` 元素规则（notices.wxss 不在 exchanges 链上）。

### 4.3 消费者影响
- `patients.wxss` 被 points、briefing 导入：旧规则逐字节为前缀（结构检查第 7 项验证），只追加 `patients__` 选择器；结构检查第 8 项确认除 patients.wxml 外没有任何 WXML 使用 `patients__`，因此对 points、briefing 零影响。
- points.wxss、exchanges.wxss 无导入者；旧规则全部保留未删（留待 B5），只追加前缀规则。
- member-home / member 未改动；B1 structure-check 仍 PASS。

---

## 5. 追加的 WXSS 规则与布局调整理由

- patients.wxss 追加 16 条：`patients__tenant.lb-toolbar-title`（长诊所名折行而非省略）、`patients__coverage`、`patients__entry.lb-rowbtn` + `::after` + `.lb-body`（卡片式整行按钮，补齐 border/color/padding/line-height/margin 等）、`patients__tablink.lb-tab`（跳页 Tab 用主色区分）、`patients__head.lb-section-head` + `.lb-section` + `.lb-btn`（卡内标题与“修改/记一句”同行，标题可收缩换行）、`patients__pre`、`patients__audit`、`patients__audit-field`、`patients__textarea.lb-textarea`、`patients__switch` + `.lb-body`、`patients__actions`。
- points.wxss 追加 17 条：`points__tenant`、`points__balance.lb-value`（64rpx + break-all）、`points__actions`、`points__filters`、`points__entry.lb-rowbtn` + `::after`、`points__recipient`、`points__textarea.lb-textarea`、`points__current`、`points__saved` + `.lb-body`（替代原 `.saved-entry` 分隔）、`points__then`、`points__note`（pre-wrap）、`points__tagline`、`points__switch` + `.lb-body`、`points__section-title`。
- exchanges.wxss 追加 10 条：`exchanges__tagline`、`exchanges__balance.lb-value`、`exchanges__entry.lb-rowbtn` + `::after`、`exchanges__quantity`（36rpx，替代原 `.quantity`）、`exchanges__strong`、`exchanges__actions`、`exchanges__row .lb-body`/`.lb-btn`（部分兑现行：文字 flex:1 min-width:0、按钮不收缩）、`exchanges__link.lb-btn`（长按钮文字折行）。
- 无删除规则；无 @media（原三文件无断点；320px 下 `lb-actions` 的 340px 断点由 app.wxss 提供）。
- 布局调整：按钮组包 `lb-actions`；表单 label 内文字包 `lb-field-label`；客户/记录/申请列表改为卡片式整行按钮 + `lb-chevron`；picker 自身加 `lb-field` 作为间距容器（不新增包裹以免改变 `wx:if` 所在节点）；兑现详情的“查看对应申请/更正兑现数量”与申请详情的“记录/取消”包入 `lb-actions`。全部为无行为包裹，带行为节点顺序与作用域不变。

---

## 6. 运行的命令（macOS，Node v25.9.0；非 WSL 正式证据）

| 命令 | 退出码 | 结果 |
|---|---|---|
| `node notes/miniapp-ui-evidence/B2-B4/structure-check.cjs patients points exchanges` | 0 | 3 × PASS（69/72/55 行为节点；7/11/0 链；3/5/4 三元；8/14/11 disabled 配对；16/17/10 前缀规则） |
| `node notes/wp7-1-real-entry-evidence/run-page-checks.cjs` | 0 | PASS 13 Node scripts |
| `node notes/miniapp-ui-evidence/B1/structure-check.cjs` | 0 | member/member-home/member-points PASS |
| `git diff --check -- miniapp/pages/patients miniapp/pages/points miniapp/pages/exchanges` | 0 | 无空白错误 |
| `node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs` + wp7-1 component-check / entry-page-check / wp4-1 page-check / wp5-1 point-page-check / wp5-3 notice-entry-check | 0 | 均 PASS |
| 同上 + first-flow patient-page-check | 1 | `TypeError … reading 'success'` @ :24 —— 基线同样失败 |
| 同上 + wp4-2 component-check | 1 | `TypeError: page[action] is not a function` @ :97 —— 基线同样失败 |
| 同上 + wp2-2 owner-access-page-check | 1 | `TypeError … reading 'createdRoleLabel'` @ :14 —— 基线同样失败 |
| 同上 + wp5-2 id-page-check | 1 | `AssertionError` @ :24（已知 assert.ok(selected)）—— 基线同样失败 |
| 同上 + wp5-2 exchange-page-check | 1 | `AssertionError` @ :136（已知 assert.ok(bell)）—— 基线同样失败 |

基线对比方法：将本人 6 个文件备份到项目内 `notes/miniapp-ui-evidence/B2-B4/.b2-tmp/`（按要求不使用 /tmp），用 `git show d82d4a4:<path>` 还原基线后重跑上述 5 个失败脚本，错误类型与位置逐一相同；随后恢复本人版本、删除备份目录，并重跑 structure-check 确认恢复为本人版本（PASS）。上述 3 个 TypeError 脚本可能需要不同的启动方式（未加载夹具配置），但与本任务改动无关。

`git status --short`：本批只涉及上述 6 个文件与本覆盖文件；工作区中其他页面（briefing、notices、visit-plans、index、tenants、staff、profile）的改动属于其他并行代理，非本批。

---

## 7. 未做/无法静态证明的项

- 未在微信开发者工具或真机渲染；320/390 宽度实际观感、长姓名/长原因/正负 18 位数量折行、Tab 与卡片间距均未看图，不声称视觉通过。
- 微信 UA `button[disabled]` 规则（特异性高于前缀复合类）在 busy 时会改变整行按钮的底色/文字色，叠加 `lb-btn-off` 透明度；与 B0/B1 已验 lb-btn 的处理一致，需实际渲染确认。
- `lb-btn` 未声明 width，新版按钮默认宽度行为沿用 B0/B1 已验结论，未单独复核。
- `switch` 原生控件与 `picker.lb-field` 的实际间距、label 点击聚焦行为属平台差异，留给 DSH/Codex FAKE 环境核对。
- 非作者、不同模型的定向 review 尚未执行（由主代理安排）。
- 未运行 `notes/miniapp-ui-evidence/B2-B4/mutation-check.cjs`（非本批文件，且会改源码，避免与并行代理冲突）。
