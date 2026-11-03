# B1 交接记录：客户本人入口与首页

依据：[B1 执行单](../../../docs/2026-11-03-b1-copilot-handoff.md)；[UI 方案 §6](../../2026-11-01-miniapp-ui-ux-review.md)；[三方交接](../../../docs/2026-11-01-miniapp-ui-copilot-dsh-handoff.md) §7 模板。

```text
批次 / 起始提交 / 当前冻结提交：B1 / 7aa2d12（产品基线 3f89442）/ 本记录所在提交（见 git log -- notes/miniapp-ui-evidence/B1）
当前写入负责人 / 下一个接手方：Copilot（提交后停写）/ DSH UI 实操 → Codex 验证与非作者最终审核（与 T-POINT 合并安排、分别结论）
执行工具 / 实际模型或人工：GitHub Copilot CLI 1.0.103 / Claude Opus 5.5（claude-opus-5.5）；非作者 review 模型见 §4
```

接手时 HEAD `7aa2d12` 与 `origin/main` 一致，工作区干净。本批未修改 `app.wxss`、任何 JS/JSON、API、注册/路由、主进度、正式计划、dashboard、B0 或 T-POINT 证据；未启动 B2；未 push。

## 1. Copilot 开发

### 1.1 文件

| 文件 | 变化 |
|---|---|
| `miniapp/pages/member/member.wxml` | 全部改用 `lb-` 类 |
| `miniapp/pages/member/member.wxss` | 旧规则逐字保留；末尾追加 1 条 `member-entry__` 规则 |
| `miniapp/pages/member-home/member-home.wxml` | 全部改用 `lb-` 类 |
| `miniapp/pages/member-home/member-home.wxss` | 旧规则逐字保留；末尾追加 6 条 `member-home__` 规则 |
| `miniapp/pages/member-points/member-points.wxml` | 全部改用 `lb-` 类 |
| `miniapp/pages/member-points/member-points.wxss` | 旧规则逐字保留；末尾追加 5 条 `member-points__` 规则 |
| `notes/miniapp-ui-evidence/B1/structure-check.cjs` | 新增静态等价检查（§2） |
| `notes/miniapp-ui-evidence/B1/mutation-check.cjs` | 新增结构检查的变异回归（§2） |

`app.wxss` 不需要改：现有 `lb-` 类已覆盖三页全部需要；三页独有的布局放在本页 wxss 并加页面专属前缀。

### 1.2 各视图/状态与使用的共用类

根节点均由 `member-page` 改为 `lb-ui lb-page`（旧 `.member-page` 规则保留给未迁移的消费者）。

**member（客户本人入口）**

| 视图/状态 | 条件（未改） | 使用的类 |
|---|---|---|
| 页头 + FAKE 标识 | 常显；`simulated` | `lb-card` `lb-title` `lb-hint`；FAKE 用 `lb-tag lb-tag-warn` |
| 入口无效 | `!scene` | `lb-notice lb-notice-error` |
| 手机号授权不可用 | `!simulated && !phoneAvailable` | `lb-notice lb-notice-warn` |
| 错误 | `errorMessage` | `lb-notice lb-notice-error`（`aria-live="assertive"` 保留） |
| 入口 / 结果未知 | `state === 'entry' \|\| 'unknown'` | 模拟：`lb-picker`、`lb-btn lb-btn-primary`；真实：`lb-btn lb-btn-primary`（`wx:for phoneButtons` 原样）；`重新登录核对` 为 `lb-btn`；「不自动产生推荐、奖励或来诊安排」升为 `lb-disclaimer` |
| 我的诊所 | `clinics.length` | `lb-section` + 整行按钮 `lb-row lb-rowbtn lb-row-tap`，`›` 改为 `lb-chevron` |
| 补充姓名 | `state === 'name'` | `lb-section`、`lb-disclaimer`（「只建立基本资料，不等于预约成功」）、`lb-field` / `lb-field-label` / `lb-input`、`lb-btn-primary` |
| 关联中 / 读取中 | `working` / `reading` | `lb-card` + `lb-empty`（`aria-live="polite"` 保留） |
| 读取失败 / 重试 | `read-error` | `lb-btn` + `lb-hint` |
| 已关联 | `state === 'ready' && me` | `lb-section`、姓名 `lb-display`、尾号 `lb-meta`、诊所 `lb-hint`、FAKE `lb-tag-warn`、`lb-btn` |
| 取消 / 退出 / 员工入口 | 原条件 | `lb-actions` 内两个 `lb-btn`；员工入口 `lb-btn lb-btn-ghost`（文字含 `›` 保留） |

**member-home（客户首页）**

| 区块 | 使用的类 | 说明 |
|---|---|---|
| 页头：通知按钮 + 诊所名 + 问候 + FAKE | `lb-card member-home__head`、`lb-btn lb-btn-sm`、`lb-title`、`lb-body`、`lb-tag-warn` | 「通知」在 DOM 中仍为首个节点（读屏顺序不变），以 `flex-direction: row-reverse` 视觉置于右上；原先独立的 `notice-entry` 行并入页头卡片 |
| 下一次来诊 | `lb-section`；下一次时间升为 `lb-title`；无预约 `lb-hint`；过期预约 `lb-tag lb-tag-danger`；两个查看按钮并排 `lb-actions`；未来计划 `lb-row`；`预约一次来诊` 为本屏唯一 `lb-btn-primary` | 时间是本页最重要的信息，字号最大 |
| 剩余积分 | `lb-hint` + `lb-value`（长度 >12 切 `lb-value-long`，表达式未改）+ `lb-meta` + `lb-btn` | 原 `查看积分明细` 也是 primary，按「每屏至多一个主按钮」降为次级，入口保留 |
| 申请说明 | `lb-body`「其中 N 分申请中」、余额不足 `lb-tag-danger`、`lb-btn` | 卡片紧随余额卡 |
| 错误 / 重试 | `lb-card` + `lb-notice lb-notice-error` + `lb-btn` | |
| 刷新 / 更换诊所 / 退出 | `lb-actions` 三个 `lb-btn` | 原 `.actions button{color}` 不再命中 |

**member-points（积分明细/详情）**

| 区块 | 使用的类 |
|---|---|
| 页头 | `lb-title`、`lb-meta`（诊所 · 姓名）、`lb-tag-warn` |
| 奖励 / 全部变动 Tab | `lb-tabs` + `lb-tab`，选中由原表达式切换 `lb-tab-on` |
| 兑现记录 / 申请历史 | `lb-actions member-points__links` 内 `lb-btn lb-btn-sm`（是跳转而非 Tab，因此不再画成 Tab） |
| 空态 | `lb-card` + `lb-empty` |
| 记录行 | 整行按钮 `member-points__entry`（自带完整卡片样式与 `::after` 清除）：`lb-row-body` 内名称 `lb-body`、正负数量 `member-points__delta`、时间与「查看这笔记录」`lb-meta`，`›` 改为 `lb-chevron` |
| 加载更多 | `lb-btn`（`busy` 时 `lb-btn-off`） |
| 详情 | `lb-section`、`member-points__delta`、`lb-meta`；「本次登记前/后」放入带分隔线的 `lb-board-row`；「这里是当时余额，当前余额请返回首页查看」升为 `lb-disclaimer`（突出历史余额与当前余额的区别） |
| 读取中 / 错误 | `lb-empty`；`lb-notice-error` + `lb-btn` |
| 返回 / 本人首页 / 重新进入 | `lb-actions` 内 `lb-btn` |

没有为了「每屏一个操作」隐藏任何入口或提示。

### 1.3 层叠与作用域（按 B0 §2.4 教训逐项核对）

**导入链与消费者**：`member.wxss` ← `member-home.wxss`、`member-points.wxss`；`member-home.wxss` ← `exchanges.wxss`、`notices.wxss`；`notices.wxss` ← `appointments.wxss`（B0 已迁移）← `visit-plans.wxss`。

- 三个 wxss 的旧规则逐字保留（检查 7 断言旧文件内容是新文件的前缀）。
- 追加的 12 个选择器全部以本页独有前缀开头，只允许 `前缀类`、`前缀类 .lb-x`、`前缀类::after` 三种形式，没有元素选择器、属性选择器或全局 `button::after`。
- grep 确认 `exchanges`、`notices`、`appointments`、`visit-plans` 的 WXML/JS 中没有这三个前缀，因此追加规则对四个消费者**零命中**；它们依赖的旧规则字节未变。

**被导入链元素选择器穿透的属性**（特异性只在同一属性冲突时生效）：三页实际加载的链中只有 `member.wxss` 有元素选择器：`button{margin-top;font-size}`、`.picker,input{padding;border;border-radius;margin-top;font-size}`、`input{height}`。没有 `text{}`、`label{}`、`view{}` 规则。

| 新元素 | 承载类 | 是否显式声明被穿透属性 |
|---|---|---|
| 所有 `<button>` | `lb-btn` / `lb-tab` / `lb-rowbtn` / `member-points__entry` | 四者都声明 `margin` 与 `font-size` |
| `<input>` | `lb-input` | 声明 `height:auto`、`padding`、`border`、`border-radius`、`margin`、`font-size` |
| `picker` 内 `view` | `lb-picker`（不再用 `.picker` 类） | 不受影响 |

**简写与同特异性覆盖**（页面 wxss 晚于 `app.wxss`，同特异性页面规则胜）：`.member-entry__name` 覆盖 `lb-display` 的 `margin:0`；`.member-home__next` 覆盖 `lb-title` 的 margin；`.member-home__head .lb-btn{margin:0}`（0,2,0）覆盖 `lb-btn` 的上边距；`.member-points__balances` 只加 `margin-top`、`border-top`，不与 `lb-board-row` 的 `padding` 冲突；`.member-points__entry` 单独使用，不与其他 lb 类叠加。

**禁用态**：沿用 B0 模式，每个 `disabled="{{X}}"` 按钮都带 `{{X ? 'lb-btn-off' : ''}}`，表达式逐字相同（检查 5 双向断言）；未使用属性选择器。

**窄屏**：长诊所名/姓名用 `lb-title` / `lb-body` 的 `overflow-wrap:anywhere`，已关联页姓名另加 `word-break:break-all`；余额用 `lb-value`（`break-all`，>12 位切 `lb-value-long`）；正负数量 `member-points__delta` 为 `break-all`；页头 `member-home__identity` 设 `min-width:0`；`lb-actions` 在 ≤340px 时每个按钮占满一行（`app.wxss` 既有媒体查询）。

## 2. 实际检查（本机 macOS，Node v25.9.0；无微信开发者工具、Docker、WSL）

| 命令 | 结果 |
|---|---|
| `node notes/miniapp-ui-evidence/B1/structure-check.cjs`（默认对比 `3f89442`） | PASS。member 25、member-home 25、member-points 18 个带行为属性的标签（不带值的 `wx:else` 也计入），名称、属性和顺序逐一相同；每个标签的条件/循环祖先链相同；`wx:elif`/`wx:else` 紧邻的前一个兄弟节点相同；`lb-btn-off` 以外的动态 class 条件和取值分支相同；可见文本只少了 `›`；只出现 `lb-` 与本页前缀类；`disabled` 与 `lb-btn-off` 双向配对；JS/JSON 未变；wxss 旧规则保持为前缀，追加选择器全部带本页前缀 |
| `node notes/miniapp-ui-evidence/B1/mutation-check.cjs` | PASS，13/13 个变异被拦截，源文件自动恢复。含最初 7 个（改禁用表达式、改事件、混入旧类、改文案、追加无前缀规则、改旧规则、`wx:else` 改为 `wx:if`），以及 §4 Sol 评审指出的漏检：删除不带值的 `wx:else`、在 if/elif 之间插入空 `view`、把积分列表移出 `!isDetail`（改顺序 / 保持顺序只提前结束条件块）、交换或取反 Tab 选中表达式 |
| `node notes/wp7-1-real-entry-evidence/run-page-checks.cjs` | PASS，13 个脚本 |
| `node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs <脚本>`：`phone-errors-check`、`member-page-check`、`phone-event-check`、`member-home-page-check`、`member-points-page-check`、`point-page-check`、`notice-page-check`、`appointment-page-check`、`plan-page-check`、`web-only-miniapp-check`；以及 `node notes/miniapp-ui-evidence/T-POINT/legacy-title-check.cjs` | 全部 PASS；基线 `3f89442` 结果相同 |
| `exchange-page-check.cjs`、`id-page-check.cjs` | 失败（`assert.ok(bell)` / `assert.ok(selected)`）；基线同样失败，为 T-POINT 技术核验已记录的既有缺口，未改断言或夹具 |
| `git diff --check` | 无空白错误 |

Node 检查只覆盖 Page 逻辑与 WXML 文本结构，**不能证明实际渲染**。

## 3. Copilot 代码 review

- **作者自查**（Claude Opus 5.5，作者）：§1.3 逐项核对、§2 结构检查及其变异测试、消费者前缀 grep。自查过程中结构检查发现作者最初把「通知」按钮移到诊所名之后（改变 DOM 与读屏顺序），已改为保持原顺序、用 `row-reverse` 实现视觉位置。
- **非作者独立 review**：见 §4。

## 4. 非作者独立 review

### 4.1 第一次：gemini-4-argon

- 审查人：Copilot CLI 的 code-review 子代理，模型 `gemini-4-argon`（作者为 `claude-opus-5.5`），未参与编码，只读审查。
- 结论：**PASS**；0 阻断 / 0 重要 / 0 建议，无需修复，§1、§2 无变更。
- 审查人自行运行了 `structure-check.cjs`、`run-page-checks.cjs`（13 个脚本）、`phone-event-check.cjs`，均与 §2 一致。
- 核验并证伪的 7 项：
  1. 行为等价：三页带行为属性的标签（25/23/18）与基线 `3f89442` 一致；`wx:if/elif/else` 相邻关系未被新容器打断；按钮内新增子节点后，JS 仍读 `currentTarget.dataset`，不丢参数；可见文本仅删除被 `lb-chevron` 替代的 `›`。
  2. 10 个 `disabled` 按钮都配有表达式逐字相同的 `lb-btn-off`，没有孤立的 `lb-btn-off`。
  3. 层叠：三页导入链不含 `notices.wxss`；`member.wxss` 的 `button`/`input` 元素选择器涉及的属性，新类均显式声明；同特异性追加类没有简写误重置。
  4. 下游 `exchanges`/`notices`/`appointments`/`visit-plans`：旧规则逐字节保留，新前缀 0 命中。
  5. 窄屏/长文本：`min-width:0`、断词、`lb-value-long` 切换、≤340px 按钮堆叠均在。
  6. 平台：无属性选择器；`::after` 仅 `.member-points__entry`；`label`/`picker` 包裹合规；`app.json` 无 `style:v2`。
  7. 层级：每个互斥状态最多 1 个主按钮；原入口全部保留；4 处 FAKE 标识可见。

### 4.2 第二次：gpt-6.1-sol（用户要求，审 `6478fc1`）

- 审查人：Copilot CLI 的 code-review 子代理，模型 `gpt-6.1-sol`，未参与编码，只读审查。
- 结论：**PASS with notes**；0 阻断 / 0 重要 / 1 建议。审查人自行运行了 §2/§6 全部命令，结果一致；另做了独立的标签树比对（含不带值的 `wx:else`、祖先作用域、兄弟相邻），三页通过；下游四个消费者文件未变、新前缀 0 命中。
- 建议（已处理）：`structure-check.cjs` 有漏检。属性解析遗漏不带值的 `wx:else`，比较时不看父子关系，也不核对动态 class 的条件。审查人在内存中做的 4 个变异（删 `wx:else`、if/elif 之间插空 `view`、列表移出 `!isDetail`、反转 Tab 选中表达式）原脚本均为 PASS。三页本身没有这些问题。
- 处理：`structure-check.cjs` 改为按树解析，计入不带值属性，并新增 2a 祖先链、2b 条件链前邻、2c 动态 class 条件三项断言；新增 `mutation-check.cjs` 固化 13 个变异。三页 WXML/WXSS 未改动。

## 5. 交给 DSH 的实操要点（现有 FAKE 环境，B1 冻结版本）

按 UI-03～UI-07 检查，T-POINT 的 PT-01～PT-05 按 [T-POINT 交接](../T-POINT/handoff.md) §6 另行检查并分别给结论。

1. **member**：无效入口（无 scene）、手机号授权不可用、模拟授权选择 → 授权 → 补充姓名（空名错误后输入保留）→ 关联中 → 已关联；取消并返回、退出、重新进入；「我的诊所」多诊所列表点选。忙碌时按钮置灰且点击无效。
2. **member-home**：有/无下一次预约、过期预约提示、未来计划列表；余额 100 分、其中 60 分申请中；余额不足提示；长余额（>12 位）切小字号；读取错误后重新读取；通知按钮在右上且忙碌时置灰。
3. **member-points**：奖励/全部变动 Tab 切换、空态、正负数量、加载更多、详情（含「查看关联原奖励」）与返回、兑现记录/申请历史跳转、登录过期后「重新进入」。
4. **320 与 390 宽**：长诊所名、长姓名、长余额、长数量、`lb-actions` 换行、页头通知按钮不挤压诊所名。
5. **导入消费者前后对照**（同角色同数据，对比 `3f89442`）：`exchanges`、`notices`、`appointments`、`visit-plans` 应无任何视觉变化；`app.wxss` 未改，B0 工作台与预约无需因本批额外回归，可顺带确认。
6. 无法自然触发的状态（如 `unknown`、`read-error`）请记录设置方式，不以直接调用 handler 冒充点击。

## 6. 交给 Codex 的命令（既有 WSL）

```bash
node notes/miniapp-ui-evidence/B1/structure-check.cjs
node notes/miniapp-ui-evidence/B1/mutation-check.cjs
node notes/wp7-1-real-entry-evidence/run-page-checks.cjs
node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp7-1-r2-evidence/phone-errors-check.cjs
for s in wp2-2-evidence/member-page-check wp2-2-evidence/phone-event-check wp3-2-evidence/member-home-page-check wp3-2-evidence/member-points-page-check wp5-3-evidence/notice-page-check wp6-1-evidence/appointment-page-check wp6-2-evidence/plan-page-check; do node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/$s.cjs; done
node notes/miniapp-ui-evidence/T-POINT/legacy-title-check.cjs
```

本批纯 WXML/WXSS，不涉及服务端，T-POINT 的 484 项服务端证据可按执行单 §5 沿用。

## 7. 未执行项

- 微信开发者工具编译/警告、FAKE 实操、320/390 截图、消费者前后对照渲染（无环境，交 DSH / Codex）。
- 真实微信、手机号授权、真机、上传、部署：按约束不开展。

## 8. 本批状态

Copilot 开发与代码 review 完成后提交停写；等待 T-POINT + B1 联合 DSH UI 实操和 Codex 非作者最终验收，两项分别给结论，均 PASS 后才进入 B2。
