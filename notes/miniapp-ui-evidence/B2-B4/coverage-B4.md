# B4 覆盖清点：index / tenants / staff / profile

起始提交 d82d4a4（产品 72a11c1）。作者：Copilot 开发子代理（B4 批次）。只改 8 个文件：上述四页各自的 `.wxml`/`.wxss`。JS/JSON、app.wxss、app.json 均未改。四个 wxss 都没有被其他页面 `@import`，自身也没有 `@import`；app.wxss 只有 `.lb-*` 类选择器，没有元素选择器。因此本批唯一需要核对的“穿透”来源是本页旧 wxss 的元素规则和微信 `button`/`input`/`label` 的默认样式。

小程序端没有新增平台管理员入口。tenants 空态保留原注释“平台管理使用网页后台”，profile 的“联系平台处理”文案也逐字保留。

---

## 1. pages/index（前缀 `index__`）

### 1.1 视图 / 分支 / 可点项

| 分支（原条件） | 适用 | 内容 → 新类 |
|---|---|---|
| 根 `view` | 全部 | `lb-ui lb-page` |
| `wx:if="{{fakeIdentity}}"` 模拟身份面板（与下方状态链相互独立，可以同时出现） | 仅 FAKE 联调配置 | 面板 `lb-card`；标题“模拟身份（fake 联调）”改为 `lb-tag lb-tag-warn`（模拟标识）；`wx:for simIdentities` 身份项 `index__sim-item {{simIdentity === item ? 'index__sim-item-on' : ''}}`，三元条件逐字保留，`data-id`/`bindtap="onSelectIdentity"` 不变；当前身份说明用 `lb-hint` |
| `wx:if state === 'signed-out'` | 从 profile 退出后（`?loggedOut=1`） | `lb-card` + `lb-title`；“登录” `lb-btn lb-btn-primary index__btn`（bindtap=retry） |
| `wx:elif state === 'loading'` | 自动登录中；本人入口转接（reLaunch 到本人页）期间也是这个状态 | `lb-card` + `lb-empty`“登录中…” |
| `wx:elif state === 'unbound'` | 微信未绑定手机号 | `lb-title`；说明“…不验证持有权”属于边界声明，用 `lb-disclaimer`；手机号输入 `lb-input`（原无可见 label，不新增文字）；“绑定并登录/绑定中…” `lb-btn lb-btn-primary index__btn {{binding ? 'lb-btn-off' : ''}}`，与 `disabled="{{binding}}"` 配对；`wx:if errorMessage` 用 `lb-notice lb-notice-error index__feedback` |
| `wx:elif state === 'failed'` | 登录、绑定或本人入口转接失败（统一提示，防探测） | `lb-notice lb-notice-error`；“重试” `lb-btn lb-btn-primary index__btn` |
| `wx:elif state === 'bound'` | 已登录占位 | `lb-title` + `lb-hint`；商户列表容器 `index__merchants`；`wx:for merchants` 每项 `lb-row index__merchant`（`.lb-row + .lb-row` 自带分隔线）；`wx:if merchants.length === 0` 用 `lb-empty`；“退出登录” `lb-btn index__btn`（不是破坏性操作，没有用 danger） |

**主按钮数量**：signed-out 1、unbound 1、failed 1、loading 0、bound 0。模拟面板没有按钮。

### 1.2 穿透核对

| 来源选择器 | 属性 | 处理 |
|---|---|---|
| 本页旧 `button{}` | border-radius, font-size, margin-top, border, background, color | **整条删除**（没有修改，所以不需要再覆盖）。原因：WXML 已经没有任何旧类或裸按钮依赖它，删除后不会通过类特异性比较残留属性 |
| 本页旧 `button.primary{}` | background, color, border-radius, font-size, margin-top | **整条删除**，理由同上；主按钮样式由 `lb-btn-primary` 提供 |
| 微信 button 默认样式 | margin 自动居中、padding 14px、font-size 18px、line-height、背景、圆角、`::after` 边框 | `lb-btn` 已声明 margin/padding/min-height/line-height/font-size/font-weight/border-radius/background/border；`.lb-btn::after{border:none}`；`index__btn` 只把 margin-top 改为 s3 |
| 微信 input 默认样式 | height、min-height | `lb-input` 已声明 height:auto、min-height、padding、border、radius、font-size |
| 旧 `.page/.card/.title/.hint/.input/.error/.loading/.merchants/.merchant/.empty/.sim-*/.admin-badge` | — | 旧类名已不再使用，规则整条删除。`.admin-badge` 在基线中也没有被引用 |

### 1.3 WXSS 变化

整份旧规则删除。新增 7 条 `index__` 规则：`sim-row`（flex 换行）、`sim-item`/`sim-item.index__sim-item-on`（身份项，选中态用主色，并加 `overflow-wrap:anywhere` 防止长身份名溢出）、`btn`（按钮上间距）、`feedback`、`merchants`、`merchant`（`display:block`，覆盖 `.lb-row` 的 flex。原因是该行直接含文本节点，block 布局下长商户名可以正常折行）。

---

## 2. pages/tenants（前缀 `tenants__`）

### 2.1 视图 / 分支 / 可点项

| 分支 | 适用 | 内容 → 新类 |
|---|---|---|
| 根 | 全部 | `lb-ui lb-page` |
| `wx:if state === 'loading'`（aria-live=polite） | 加载商户，也包括选中后 select-tenant 请求中 | `lb-card` + `lb-title` + `lb-empty` |
| `wx:elif state === 'ready'` | 商户会话、多诊所 | `lb-title`、`lb-hint`；列表 `tenants__list`（aria-label 保留）；`wx:for merchants` 整行按钮 `lb-row lb-rowbtn tenants__merchant`，`bindtap=selectTenant`、`data-tenant-id`、**`hover-class="tenants-page__merchant--hover"` 原样保留**；内部 `lb-row-body` 下诊所名 `lb-body tenants__name`（可折行）；角色 `wx:if OWNER` 显示“老板”，`wx:elif FRONTDESK` 显示“牙医”，二者都用 `lb-tag lb-tag-neutral`；行尾 `text aria-hidden` 改为 `lb-chevron`，删去可见字符“›”（白名单允许）；“我的” `lb-btn`（bindtap=openProfile，个人入口） |
| `wx:elif state === 'empty'` | 没有可用商户 | `lb-title` + `lb-empty`；“我的” `lb-btn` |
| `wx:elif state === 'error'`（aria-live=assertive） | 加载或选择失败 | `lb-title`；`lb-notice lb-notice-error tenants__error`；“重试” `lb-btn lb-btn-primary` |

返回：本页没有自定义返回按钮，返回依赖原生导航栏，`wx.reLaunch` 等行为在 JS 中，未改。**主按钮数量**：ready 0（整行即操作）、empty 0、error 1、loading 0。

### 2.2 穿透核对

| 来源 | 属性 | 处理 |
|---|---|---|
| 微信 button 默认（整行按钮） | margin、padding 14px、line-height ≈2.56、font-size、背景、`::after` 边框、text-align:center、display | `lb-rowbtn` 负责 width/margin/background/radius/font-size/font-weight/text-align/white-space 和 `::after`；`lb-row` 负责 display:flex、padding、gap、分隔线；`tenants__merchant` 显式写 line-height:1.5、padding-left/right:0、color |
| 微信 button 默认（“我的”“重试”） | 同上 | `lb-btn` 全部覆盖 |
| `.tenants-page__merchant--hover{background;border-color}` | background | **逐字保留**（hover-class 是行为属性）。它与 `.lb-rowbtn{background:transparent}` 特异性相同，但页面 wxss 晚于 app.wxss 加载，所以按压时它会生效。`tenants__merchant` 有意不声明 background，避免盖掉按压反馈。border-color 在 lb-rowbtn 无 border 时不可见，这与原来一致：原 `.tenants-page__merchant` 有 border，现在没有，因此按压时只有底色反馈 |

### 2.3 WXSS 变化

除 `.tenants-page__merchant--hover` 外，旧 `tenants-page__*` 规则整条删除，因为 WXML 中已无引用。新增 4 条规则：`tenants__list`（上下分隔线）、`tenants__merchant`（收回按钮默认行高和左右内边距）、`tenants__name`（长诊所名用 `overflow-wrap:anywhere; word-break:break-all` 折行。原样式是单行省略，现改为完整可读）、`tenants__error`。布局调整：行尾“›”字符改为 CSS 绘制的 lb-chevron。

---

## 3. pages/staff（前缀 `staff__`）

### 3.1 视图 / 分支 / 可点项

| 分支 | 适用 | 内容 → 新类 |
|---|---|---|
| 根 | 老板（JS 中非老板会进入错误态，提示“仅老板可管理员工”） | `lb-ui lb-page` |
| 头部（无条件） | 全部 | `lb-card lb-toolbar staff__header`；标题 `lb-toolbar-title`；“返回工作台” `lb-btn lb-btn-sm`（bindtap=backToWorkbench，次要操作）。窄屏时使用 app.wxss 已有的 `.lb-toolbar` 340px 折行 |
| `wx:if state === 'loading'` | 全部 | `lb-card` + `lb-empty` |
| `wx:elif state === 'error'` | 加载失败或非老板 | `lb-notice lb-notice-error`；“重试” `lb-btn lb-btn-primary` |
| `wx:elif state === 'ready'`（无类包裹 view，保留原状） | 老板 | 三个 `lb-card`，标题均为 `lb-section` |
| ├ 当前员工 `wx:if staff.length` / `wx:else` | | 列表 `staff__list`；`wx:for staff` 每行 `lb-row`；手机号 `lb-row-body lb-body staff__phone`（可断行）；角色 `wx:if OWNER` 显示“老板”，`wx:elif FRONTDESK` 显示“牙医”，均为 `lb-tag lb-tag-neutral staff__role`；`wx:if FRONTDESK` 的“撤销权限”使用 `lb-btn lb-btn-sm lb-btn-danger staff__revoke {{submitting ? 'lb-btn-off' : ''}}`，`data-role-id`、`disabled="{{submitting}}"`、aria-label 原样保留；空态 `lb-empty` |
| ├ 待加入 `wx:if pendingInvitations.length` / `wx:else` | | `lb-hint` 说明；`wx:for` 行 `lb-row`、手机号与角色样式同上（`wx:if FRONTDESK` 显示“牙医”）；空态 `lb-empty` |
| └ 邀请员工 | | `form.staff__form`（bindsubmit=submitInvite）；新增无行为 `view.lb-field` 包裹 label（`lb-field-label`，`for="staff-phone"` 保留）和 input（`lb-input`，id/name/type/inputmode/maxlength/placeholder/value/bindinput 全部保留）；“发送邀请/提交中…” `lb-btn lb-btn-primary {{submitting ? 'lb-btn-off' : ''}}`（formType=submit）；`wx:if errorMessage` 用 `lb-notice lb-notice-error staff__feedback`；`wx:if successMessage` 用 `lb-notice staff__feedback` |

**主按钮数量**：ready 1（发送邀请）、error 1（重试）、loading 0。撤销权限是危险操作，使用 `lb-btn-danger`。原页面没有对应说明文字，本批不新增文字，说明仍由 JS 中原有确认流程承担，未改。

### 3.2 穿透核对

| 来源 | 属性 | 处理 |
|---|---|---|
| 旧 `.staff-page__button/::after/--primary/--secondary/--revoke` | — | 旧类名已不再使用，整条删除 |
| 微信 button 默认 | 同上 | `lb-btn`(+`lb-btn-sm`) 已覆盖；`.lb-toolbar .lb-btn` 和 `.staff__header .lb-btn` 设置 flex:none、margin:0；`staff__revoke` 在 flex 行内设置 flex:none、margin:0 |
| 微信 label 默认（inline） | display、margin | `lb-field-label` 设置 display:block 和 margin |
| 微信 input 默认 | height | `lb-input` 设置 height:auto 和 min-height |
| 微信 form | 无默认样式 | `staff__form{display:block}` |
| `.lb-tag` 自带 margin-bottom（会让行内角色标签偏移） | margin | `staff__role{margin:0;flex:none}` |
| 旧 `.staff-page__person:last-child{border-bottom:0}` | — | 不再需要；分隔线由 `.lb-row + .lb-row` 只画在行与行之间 |

### 3.3 WXSS 变化

旧规则整条删除。新增 7 条规则：`staff__header .lb-btn`、`list`、`phone`、`role`、`revoke`、`form`、`feedback`。原 340px 头部折行由 app.wxss 的 `.lb-toolbar` 媒体查询承担，因此本页没有重复书写。

---

## 4. pages/profile（前缀 `profile__`）

### 4.1 视图 / 分支 / 可点项

| 分支 | 适用 | 内容 → 新类 |
|---|---|---|
| 根 | 已登录的员工或老板（从 tenants 的“我的”进入） | `lb-ui lb-page` |
| 头部（无条件） | | `lb-card` + `lb-title`“我的” |
| `wx:if state === 'loading'` | | `lb-card` + `lb-empty` |
| `wx:elif state === 'error'` | 读取失败；登出失败时也可能从 loading 转入（JS 第 144 行） | `lb-notice lb-notice-error`；“重试” `lb-btn lb-btn-primary {{loggingOut ? 'lb-btn-off' : ''}}`，与 `disabled="{{loggingOut}}"` 配对 |
| `wx:elif state === 'ready'` | | 账号信息卡：`lb-section`；`lb-row` 内左侧“手机号”为 `lb-row-body lb-hint profile__key`，右侧 `****{{phoneTail}}` 为 `lb-body profile__phone`。修改手机号卡：`lb-section`；换号后果说明（邀请自动作废，以及“联系平台处理”）是危险说明，用 `lb-notice lb-notice-warn profile__warn`；`form.profile__form`（bindsubmit=submitChangePhone）；`lb-field` 包裹 `lb-field-label`（for 保留）和 `lb-input`（全部属性保留）；“更新手机号/提交中…” 用 **`lb-btn lb-btn-danger {{submitting \|\| loggingOut ? 'lb-btn-off' : ''}}`**，与 `disabled="{{submitting \|\| loggingOut}}"` 逐字配对；`wx:if errorMessage` 用 `lb-notice lb-notice-error profile__feedback`；`wx:if successMessage` 用 `lb-notice profile__feedback` |
| 退出卡（无条件，状态链外） | 所有状态 | `lb-card`；“退出登录/退出中…” `lb-btn {{loggingOut ? 'lb-btn-off' : ''}}`，aria-label 和 disabled 保留 |

“解绑/身份恢复”：当前源码中没有单独的解绑或身份切换分支。身份失效时（401 等），JS 会 reLaunch 到 index，因此恢复流程在 index 页面完成。本批没有新增这些功能。返回依赖原生导航栏。

**主按钮数量**：error 1（重试）、ready 0（更新手机号按危险操作处理为 danger，退出为普通按钮）、loading 0。“更新手机号”标为 danger 是本批的判断：换号会使原号码上的邀请自动作废，而且不可撤回，所以采用“lb-btn-danger + lb-notice-warn 说明”的组合。如果主代理希望它保留为 primary，只需把 `lb-btn-danger` 改为 `lb-btn-primary`，结构检查不受影响。

### 4.2 穿透核对

| 来源 | 属性 | 处理 |
|---|---|---|
| 旧 `profile-page__*`（含 `.profile-page__row .profile-page__label`、`.profile-page__form .profile-page__label` 后代规则） | — | 旧类名已不再使用，整条删除；后代规则同时失效，由 `lb-field-label` 和 `profile__key` 显式提供 margin |
| 微信 button / label / input / form 默认 | 同 staff | `lb-btn`、`lb-field-label`、`lb-input` 已覆盖；`profile__form{display:block}` |
| `.lb-hint` 的 margin（行内会撑高） | margin | `profile__key{margin:0}`（页面 wxss 后加载，因此在同特异性下生效） |

### 4.3 WXSS 变化

旧规则整条删除。新增 5 条规则：`key`、`phone`（flex:none、max-width:60%、右对齐、可断行）、`warn`、`form`、`feedback`。

---

## 5. 命令与结果（macOS 26.6.2，Node v25.9.0，非 WSL）

| 命令 | 退出码 | 结果 |
|---|---|---|
| `node notes/miniapp-ui-evidence/B2-B4/structure-check.cjs index tenants staff profile` | 0 | 4 个单位均 PASS：index 15 个行为标签、4 条 elif/else、1 个动态切换、1 组 disabled 配对，新增 7 条规则；tenants 12/4/0/0，新增 4 条；staff 21/5/0/2，新增 7 条；profile 11/2/0/3，新增 5 条 |
| `git diff --check` | 0 | 无空白错误 |
| `git status --short` | — | 只有本批 8 个文件加上 `notes/miniapp-ui-evidence/B2-B4/`（目录内容由各批共享） |
| `node notes/wp7-1-real-entry-evidence/run-page-checks.cjs` | 0 | PASS 13 Node scripts |
| `node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp7-1-real-entry-evidence/entry-page-check.cjs` | 0 | PASS |
| 同上 `build-check.cjs` | 0 | PASS |
| 同上 `independent-findings-check.cjs` | 0 | PASS |
| 同上 `notes/wp5-3-evidence/notice-entry-check.cjs` | 0 | PASS |
| 同上 `notes/first-flow-evidence/patient-page-check.cjs` | 1 | `TypeError: Cannot read properties of undefined (reading 'success')`（第 24 行）。**基线 d82d4a4 同样失败于同一位置**，与本批无关 |
| 同上 `notes/t10-evidence/t10-miniapp-page-state-check.js`（唯一读取 tenants.wxml 的脚本） | 1 | `assert(requests[1].url.endsWith('/api/session/back-to-platform'))` 失败。**基线同样失败于同一断言**。注意：该脚本后续对 tenants.wxml 的正则（要求出现 `goLoginConfirm`）在基线源码中本来就不能满足，而且本次执行没有走到这一步 |

基线对比方法：使用 `git archive d82d4a4 miniapp notes`，把基线解压到会话目录（不在仓库内，也不在 /tmp），然后在该目录下运行同一命令；对比完成后删除该目录。工作区文件全程没有被还原或改动。

## 6. 未做 / 无法静态证明

- 没有进行真实渲染，也没有使用 DevTools 或真机；320/390 宽度下的长诊所名、长手机号、身份项折行观感，tenants 按压底色（#f4f7ff 旧色值和 lb- 配色是否协调）都需要 DSH/Codex 在 FAKE 环境实际查看。**不声称视觉通过。**
- 微信旧版（非 style v2）button 在 flex 行内的实际宽度（staff 的撤销按钮、tenants 整行按钮）只按 B0 已验收写法推断，需要实际渲染确认。
- profile “更新手机号”使用 danger 而非 primary 属于设计取舍，待主代理或验收方确认。
- staff 的撤销权限没有页面内危险说明。原页面没有这段文字，本批不新增，原有确认流程在 JS 中，未改。
- 本批没有执行非作者 review 和变异验证，由主代理统一安排。
