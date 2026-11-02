# T-POINT 交接记录：界面统一使用「积分」

依据：[T-POINT 执行单](../../../docs/2026-11-02-t-point-copilot-handoff.md)；术语规则与 PT-01～PT-05 以[三方交接 §8](../../../docs/2026-11-01-miniapp-ui-copilot-dsh-handoff.md) 为准。

```text
批次 / 起始提交 / 当前冻结提交：T-POINT / f34b703 / 本记录所在提交（见 git log -- notes/miniapp-ui-evidence/T-POINT）
当前写入负责人 / 下一个接手方：Copilot（提交后停写）/ DSH UI 确认 → Codex 验证与最终审核
执行工具 / 实际模型或人工：GitHub Copilot CLI 1.0.103 / Claude Opus 5.5（claude-opus-5.5）；非作者 review：code-review 子代理，模型见 §5
```

本记录未修改 `notes/implementation-progress.md`、正式计划、dashboard 和 B0 证据；未启动 B1；未 push。

## 1. Copilot 开发

### 1.1 术语规则

- 名词 Point → 「积分」（如「积分概况」「我的积分兑换」「补加积分」）。
- 数字后的数量单位 Point → 「分」（如 `{{balance}} 分`、`60 分申请中`），不出现「积分分」。
- 数量输入框标签、无障碍标签、占位与校验提示 → 「积分数量」（如「积分数量 · 必填」「请填写正整数积分数量」）。
- 不改：标识符（`points`、`actualPoints`、`allowPoints` 等 64 处驼峰名）、API 路径、JSON 字段、错误码、HTTP 状态、SQL/迁移、载荷结构、`data-*`、事件、模型提示词及模型事实键。

### 1.2 文件清单（23 个）

| 范围 | 文件 | 变化 |
|---|---|---|
| 小程序 | `pages/briefing/briefing.js`、`.wxml` | 积分概况、查看权限、余额单位、弹窗 |
| 小程序 | `pages/exchanges/exchanges.js`、`.json`、`.wxml` | 导航标题、余额/申请/兑现单位、确认弹窗、数量提示 |
| 小程序 | `pages/member-home/member-home.wxml`、`pages/member-points/member-points.json`、`.wxml` | 客户首页与积分明细 |
| 小程序 | `pages/notices/notices.js`、`.wxml` | 通知文案；**新增旧系统标题显示映射**（§1.4） |
| 小程序 | `pages/patients/patients.wxml`、`pages/workbench/workbench.wxml` | 入口与卡片文案 |
| 小程序 | `pages/points/points.js`、`.json`、`.wxml` | 积分页标题、标签、表单、弹窗、无障碍 |
| 服务端 | `kernel/ledger/PointService.java`（7）、`PointExchangeService.java`（4） | 错误/权限提示文本 |
| 服务端 | `kernel/ledger/MemberPointService.java` | 客户明细标签 `补加积分` / `扣减积分`（读取时计算） |
| 服务端 | `kernel/notification/NoticeEvents.java` | 新通知标题 `补加积分` / `扣减积分` |
| 服务端 | `kernel/memory/BriefingService.java`、`kernel/briefing/DatabaseSummarySource.java` | 未开放查看提示；简报来源标签「积分计算依据」 |
| 测试 | `backend/src/test/.../channel/member/MemberPointIT.java:112` | 可见标签断言 `"Point 补加"` → `"补加积分"` |
| 证据 | `notes/miniapp-ui-evidence/T-POINT/`：`handoff.md`、`mapping.md`、`legacy-title-check.cjs` | 本记录、清单、映射行为测试 |

逐条「旧文案 → 新文案 / 次数 / 类别」见 [mapping.md](mapping.md)：118 条规则、125 处替换、21 个源文件（另 1 处测试断言）。替换由脚本按精确字符串执行，每条断言命中次数，未做全仓机械替换。

### 1.3 未改技术名的证明

对每个改动文件比较改动前后的 token 多重集合（ASCII 标识符、数字、标点、引号）：除 `notices.js` 新增映射外，**每个文件唯一的变化是删除文本 `Point`**，标识符、字段、数字、引号和标点数量完全一致。WXML 中被删的 `Point` 只出现在 `aria-label`（14）、`placeholder`（2）、文本节点或 `{{ }}` 表达式内的字符串字面量中，没有出现在 `wx:if`、`class`、`data-*`、`bind*` 中。

### 1.4 旧通知标题映射（逻辑改动）

`business_notice.content.title` 是服务端写入的系统字段。按 `git log -S` 核对，`NoticeEvents` 历史上只写过两个含 Point 的标题：`Point补加`、`Point扣减`。旧记录不迁移、不重发、不改存储，只在显示时映射：

```js
const legacyTitles = new Map([['Point补加', '补加积分'], ['Point扣减', '扣减积分']]);
// display(): content: { ...c, ...(legacyTitles.has(c.title) ? { title: legacyTitles.get(c.title) } : {}), ... }
```

- 精确全等匹配；用 `Map` 避免 `constructor`、`__proto__` 等原型链键误命中。
- 只替换 `title`；`patientName`、`actions[].note` 等用户原文原样显示。
- 返回新对象，不修改接口返回的原始行；提交请求只发送 `operationId`、`expectedVersion`、`note`，不回传 `content`。
- 服务端没有按标题分支的逻辑。

新旧通知样例：

| 存储中的 `content.title` | 写入来源 | 列表/详情显示 |
|---|---|---|
| `Point补加` | 本次之前的 `NoticeEvents` | 补加积分 |
| `Point扣减` | 本次之前的 `NoticeEvents` | 扣减积分 |
| `补加积分` / `扣减积分` | 本次之后的 `NoticeEvents` | 原样 |
| `推荐奖励` / `推荐带来的额外奖励` | 不变 | 原样（二级命名保持「推荐带来的额外奖励」） |
| `Point补加 `（带空格）、`point补加`、`constructor`、含 Point 的用户文本 | 非系统标题 | 原样 |

其他旧数据无需映射：客户积分明细标签由 `MemberPointService` 读取时计算；简报来源标签由 `SummaryOutput.attach()` 读取时从当前快照附加，且 `sourceHash` 只覆盖简报数据、权限、日期、类型和配置，不含来源标签，旧摘要不会因改名被判过期。

### 1.5 保留的 Point 残留（逐项归类）

| 位置 | 类别 | 理由 |
|---|---|---|
| `miniapp/utils/point-number.js:1` | 技术标识 | 英文代码注释 |
| `miniapp/pages/notices/notices.js:6` | 技术标识 | 旧系统标题映射的匹配键 |
| `backend/.../ledger/PointService.java:16` | 技术标识 | 英文 Javadoc |
| `backend/.../assistant/CompatibleTextOrganizer.java:40` | 范围外 | LLM 提示词，§8.2 明确排除 |
| `backend/.../briefing/DatabaseSummarySource.java:32` `"Point "+field` | 技术标识 | 模型事实键，只作模型输入；界面 `factText` 由占位符替换为事实值，不显示该键。`AiGenerationIT:82` 断言模型输入含 `Point balance`，改动会破坏该契约 |
| `db/migration/V4、V5、V7` | 技术标识 | 已执行迁移，不可修改 |
| `miniapp/pages/workbench/business-flow.prototype.html` | 历史证据/原型 | `.html` 不在小程序上传白名单，不是注册页（B0 交接 W-5） |
| `notes/` 原型和历史证据（如 `wp5-3-evidence/notice-page-check.cjs` 的 `title:'Point补加'` 夹具） | 历史证据 | 保持原样；该夹具现可作为旧标题样例 |
| 测试中的 `旧Point记录`（`AppointmentIT:92`）、`{{N1}}30Point`（`SummaryOutputTest:26`） | 用户原文 / 反例输入 | 分别为调整原因原文和必须被拒绝的捏造句 |
| 后台管理网页 | 范围外 | 不在本任务范围 |

## 2. 实际检查（本机 macOS，Node；无微信开发者工具、Docker、WSL、PG）

| 命令 | 结果 |
|---|---|
| `node notes/miniapp-ui-evidence/T-POINT/legacy-title-check.cjs` | PASS（3 组：列表 owner/member、详情 owner/member 共 12 类标题、`display()` 不改原行） |
| 对 `notices.js` 做 4 个变异（`in` 对象查找、原地改写 `c.title`、模糊 `replace('Point','')`、改错映射值）后重跑上条 | 4 个变异全部失败（被拦截），源文件已恢复 |
| `node notes/wp7-1-real-entry-evidence/run-page-checks.cjs` | PASS，13 个脚本 |
| `node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp7-1-r2-evidence/phone-errors-check.cjs` | PASS |
| 同上方式：`wp5-1-evidence/point-page-check.cjs`、`wp5-3-evidence/notice-page-check.cjs`、`notice-entry-check.cjs`、`wp2-2-evidence/member-page-check.cjs`、`wp3-2-evidence/member-home-page-check.cjs`、`member-points-page-check.cjs` | 均 PASS（改动前基线同为 PASS） |
| `wp5-2-evidence/exchange-page-check.cjs` | **失败于 `assert.ok(bell)`**（前 9 项 PASS）；**既有问题**：在 B0 之前的 `ab33067` 与本任务起点 `f34b703` 上同样失败，与本改动无关，未修复 |
| `wp5-2-evidence/id-page-check.cjs` | **失败于 `assert.ok(selected)`**；**既有问题**：在 `ab33067` 与 `f34b703` 上同样失败，未修复 |
| `git diff --check` | 无空白错误 |
| `mvn -q -o test-compile` | **未执行成功**：本机 Maven 仓库没有 Spring Boot 依赖，离线无法解析父 POM；按约束不下载依赖、不配置新环境 |

Java 测试排查：扫描 `backend/src/test` 中全部含 `Point` 的字符串字面量，仅 4 处：`MemberPointIT:112`（已同步）、`AiGenerationIT:82`（模型事实键，保留）、`AppointmentIT:92`（用户原文）、`SummaryOutputTest:26`（反例）。没有测试断言本次改动的错误提示原文。

## 3. Copilot 代码 review

- **作者自查**（Claude Opus 5.5，参与编码）：核对 PT-01～PT-05 的代码侧条件（见 §4）、上面的 token 证明、残留分类、Java/Node 断言扫描。
- **非作者独立 review**：见 §5。

## 4. PT-01～PT-05 代码侧状态

| ID | 代码侧证据 | 状态 |
|---|---|---|
| PT-01 术语覆盖 | mapping.md 覆盖 8 个注册页（briefing、exchanges、member-home、member-points、notices、patients、points、workbench）的正文、导航标题（3 个 `.json`）、按钮、输入提示、弹窗、无障碍标签及简报来源；残留逐项归类（§1.5） | 静态完成；待 DSH 看图确认 |
| PT-02 余额语义 | 只改单位文字，数量表达式、`point-number.js` 精确字符串逻辑和状态判断未动（§1.3） | 静态完成；待 DSH 用 FAKE 100/60 场景确认 |
| PT-03 错误及权限 | `PointService`、`PointExchangeService`、`BriefingService` 提示改为中文积分；错误码、HTTP 状态、写入逻辑未变（token 证明） | 静态完成；待 Codex 跑 PG 测试 |
| PT-04 新旧记录与隐私 | 新标题由 `NoticeEvents` 写入，旧标题显示映射有行为测试；用户原文不改；推荐奖励标题与隐私字段未触碰 | 行为测试 PASS；待 DSH 看新旧通知、Codex 跑通知 IT |
| PT-05 UI 与回归 | 13 脚本与 R2 拒绝模拟在 macOS Node 下 PASS | 待 DSH UI 确认与 Codex 在 WSL 复跑 |

## 5. 非作者独立 review

- 审查人：Copilot CLI `code-review` 子代理，模型 **GPT-6.1-Sol（gpt-6.1-sol）**，未参与编码；只读审查未提交的工作树 diff（基于 `f34b703`）。
- 结论：**PASS with notes**——无阻断或重要问题，无需修复。仅为独立代码审查，不代替 PG 集成测试、DSH UI 确认或 Codex 最终验收。
- 逐项核验作者声明：变更边界（token 多重集与字符级 diff）；残留分类与展示链路（`DatabaseSummarySource:32` 事实标签不直接展示，渲染读取 `value`，来源按钮读取独立引用标签）；旧通知映射（Map 精确匹配，列表/详情、OWNER/MEMBER 共用 `display()`）；`sourceHash` 不含引用标签、`SummaryOutput.java:60` 读取时附加当前引用；`MemberPointService:92` 读取时计算标签；措辞、精度与推荐奖励隐私不变；无测试仍断言旧文案。
- 审查人实际运行：`legacy-title-check.cjs`、13 脚本入口、积分/通知/手机号错误三项定向检查，均 PASS。
- 审查人注明的边界：后端仅静态核验；真实 LLM 自由文本未验证（按约束不调用）；未做微信 UI 和宽度验收；历史原型不作为回归证据。

## 6. 交给 DSH 的验收步骤（现有 FAKE 环境，不复用 B0 截图）

1. DevTools 打开本提交，FAKE 登录老板：工作台 → 客户 → 积分页：检查标题「积分」、余额「N 分」、补加/扣减表单「积分数量 · 必填」、提交确认弹窗。
2. 输入小数、0、超长数量（如 `90071992547409931`）：提示为中文积分措辞，输入保留，数量原样显示不变形。
3. 客户 FAKE 余额 100、申请 60：首页显示「100 分」及「其中 60 分申请中」；兑换页部分兑现、取消余量后数量与改动前一致。
4. 通知页：一条旧通知（`Point补加`）与一条本次新产生的补加通知均显示「补加积分」；推荐奖励通知仍为「推荐奖励」/「推荐带来的额外奖励」，不出现第三方姓名、手机号、消费金额。
5. 简报：关闭积分查看权限时显示「老板尚未开放积分查看」；打开后「积分概况」与来源「积分计算依据」。
6. 以上在 320 与 390 宽度分别检查正/负数量和长数量的换行，按「亲测/看图」分别记录。

## 7. 交给 Codex 的验证命令（既有 WSL）

```bash
node notes/wp7-1-real-entry-evidence/run-page-checks.cjs
node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp7-1-r2-evidence/phone-errors-check.cjs
node notes/miniapp-ui-evidence/T-POINT/legacy-title-check.cjs
node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp5-1-evidence/point-page-check.cjs
node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp5-3-evidence/notice-page-check.cjs
# 既有 PG 门控下的定向服务端测试（不重跑全套 997 项）：
# surefire 同时包含 *Test 与 *IT：
mvn -Dtest='ClinicPointIT,MemberPointIT,PointExchangeIT,BriefingIT,AiSummaryIT,AiGenerationIT,NotificationIT,SummaryOutputTest' test
```

重点断言：`MemberPointIT:112` 的标签列表含 `补加积分`；`AiGenerationIT:82` 仍断言模型输入含 `Point balance`（确认事实键未改）。`exchange-page-check` / `id-page-check` 的既有失败请按起点 `f34b703` 对照判断。命令参数请按仓库既有 PG 门控方式调整。

## 8. 未执行项

- 微信开发者工具编译、FAKE 页面操作、320/390 截图（无环境，交 DSH）。
- 服务端编译与 PG 集成测试（无 Maven 依赖与 PG，交 Codex）。
- 真实微信、手机号授权、真实 LLM、真机、上传、部署：按约束不开展。

## 9. 本批状态

开发、作者自查与非作者代码 review（PASS with notes，无需修复）完成；等待 DSH UI 确认和 Codex 非作者最终审核。未关闭 T-POINT，B1 不得开始。
