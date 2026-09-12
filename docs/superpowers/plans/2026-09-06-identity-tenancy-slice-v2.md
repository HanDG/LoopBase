# LoopBase 第一实施切片「身份与租户」实施计划 v3.1（v19.1 规格修订版）

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.
>
> **本计划不含完整实现代码**（用户明确要求：只写 plan，不提前写完整 Java 类、测试类、配置文件）。任务内给出接口示意、短伪代码、关键 SQL 约束与验收要求；实现时以两份规格为准绳，规格冲突时先提出再动工。

**Goal:** 交付能让现场人员独立操作的身份与租户基础：空库 bootstrap → 管理员小程序绑定（真实微信授权 + 手机号声明）+ PC 手机号声明登录与小程序登录确认 → 最小 PC 后台开诊所指定老板 → 老板登录真实小程序邀请前台 → 前台取得正确角色 → 商户选择与切换、权限隔离、撤权、老板转让、租户停启用、管理员授权与审计 → 凭证解绑裁决与身份合并逐项落点 → 真实微信、真机验收。**本阶段认证不使用短信（2026-09-06 用户裁定）：手机号是声明字段、不验证持有权，唯一可验证认证要素 = 微信授权（服务端 code2session，不信任客户端提交的 openid）。** **完成形态包含实际小程序页面与最小 PC 后台页面；REST/curl/模拟登录只是开发中间手段。**

**Architecture:** 单体 Spring Boot。全部身份语义住内核包 `com.loopbase.kernel.identity`（含端口 `MiniappSessionExchange`——code → openid/unionid 置换；`SmsSender` 端口已随 v19 短信决策整体删除），实现住通道层、platform 装配；通道层 `com.loopbase.channel.*` 只翻译凭证，不写身份逻辑。Bearer 不透明令牌（无 cookie → CSRF 结构性不适用）。多租户单库。前端为零构建链的最小实现：PC 后台 = Spring Boot 托管的静态 HTML + 原生 JS（同源调 REST，无 npm/无框架）；小程序 = 微信原生（WXML/WXSS/JS，无跨端框架）。

**Tech Stack:** Java 17、Spring Boot 3.3.x、MyBatis Plus、Flyway + PostgreSQL 16（docker compose，专用实例）、ArchUnit。无 Lombok、无 Testcontainers、无 Spring Security。

**Spec（本计划的需求依据，执行者须同时阅读）：**
- `docs/superpowers/specs/2026-09-04-identity-tenancy-design.md`（**v19.1**——2026-09-06 实施计划评审后用户决策修订 + 2026-09-07 计划复审收口[两处残留清理、§8a 小程序拒绝与旧 PC 收口、§4a identity 行锁钉死]，**待复审**）
- `docs/superpowers/specs/2026-09-04-loopbase-kernel-design.md`（**v19**——同源修订，**待复审**）§3 包根与依赖矩阵、§7.1–7.3、§10 技术栈、§11 实施顺序
- `立项决策纪要.md`（已核对）；`notes/2026-09-04-wechat-platform-feasibility.md`（微信事实底座）

**项目纪律（贯穿全部任务）：** 打通业务流，不做生产级应用。不引入通用权限平台、无人使用的配置机制、备用认证、生产级高可用或远期框架。**本阶段认证不使用短信**（优先于规格 v18 及旧计划的一切短信要求）：不实现短信验证码、日志验证码、短信发送、短信供应商适配器，也不预建供未来使用的短信扩展机制；不引入人工核身或额外认证通道替代首次绑定中的短信验证。

---

## 0. 版本依据与状态核对

| 项 | 核对结果 |
|---|---|
| 内核规格版本 | **v19**（v18 十六轮评审闭合 + 2026-09-06 用户决策修订：SmsSender 端口删除与 `MiniappSessionExchange` 命名、流程① 短信项删除、流程②/§11 步骤 2「验证码登录契约」改「手机号声明绑定契约」、「管理员双要素」改「管理员小程序登录确认」、§11 步骤 1 门禁作用域补注——待复审）✓ |
| 身份规格版本 | **v19.1**（v19 同源修订：§3a 手机号声明与认领边界[取代验证码登录契约]、§4 邀请生命周期冻结、§5③④ 重写、§8/§8a 受限会话降为会话级与 PC 登录仅手机号声明、§9 实体清单[sms_code 删除、invitation 收录、session 受限标记会话级、identity 身份级受限标记删除]、§10 断言组同步、§11 开放项；**v19.1 计划复审收口（2026-09-07）**：§4 步骤 2 残留清理、§8 标题残留清理、§8a 补小程序拒绝与旧 PC 401 收口、§4a 绑定/换号/解绑/合并统一 identity 行锁——待复审）✓ |
| 本计划版本 | **v3.1 = v3 的原地收口修订**（2026-09-07 计划复审四处硬伤 + 两项意见：① 初始会话签发路径——无 active grant 一律先签 PLATFORM，单商户也经 select-tenant，管理员兼商户角色同路进入本人商户；② 登录确认小程序拒绝端点 + 旧 PC 轮询 401 收口；③ 绑定/合并/换号/解绑统一 identity 行锁协议；④ fake 模式模拟身份选择入口；⑤ 防漏跑门控按预期测试类逐一核对；⑥ 规格两处残留清理）。v3（2026-09-06 用户评审指令五节修订：短信决策、Q1–Q5 裁定、④论证重写、三处修正、结构统一）的可运行路径组织（M0–M5）、页面覆盖、分层验收骨架保留 |
| 旧计划处置 | 旧计划已被用户移至 `docs/BK/2026-09-06-identity-tenancy-slice-bk.md` 暂存：不修改、不续写、其 12 项计划级决策不视为已认可需求。旧计划仅作技术参考（DDL/接口设计素材），凡引用处均在 §4.3 冲突清单与 §4.1 实现细化中重新裁决 |
| 前置门禁 | 按摩纸面推演（内核 §11 第 1 步）：**Q3 已裁定**——门禁作用域 = §4.1 内核通用对象集（记忆层结构对象），身份模块不在该对象集内，本切片不被门禁阻塞；身份先行 ≠ 门禁完成，后续内核通用对象编码前仍必须先过门禁（内核 v19 §11 已落位） |
| 流程① 外部动作 | 微信账号注册（企业服务号+小程序，诊所主体）+ ICP 备案——用户进行中，属本切片真实接入验收（M5）的外部前置，不阻塞 M0–M4 本地开发；**短信服务商与签名报备已从注册清单删除（v19）——短信不再出现在外部缺口清单** |

## 1. 切片目标与完成形态

**目标（来自用户指令，逐条有落点）：**

1. 管理员从空库 bootstrap 开始，完成小程序绑定（真实微信授权 + 手机号声明）、PC 手机号声明登录与小程序登录确认 → M1（T2–T7）
2. 管理员通过最小 PC 后台开通诊所、指定老板 → M2（T8）
3. 老板登录真实小程序、邀请前台；前台登录取得正确角色 → M2（T9/T10）
4. 商户选择与切换、权限隔离、撤权、老板转让、租户停用/启用、管理员授权与审计 → M2/M3/M4（T9–T13）
5. 身份合并、凭证解绑裁决逐项安排落点（不笼统藏在「用户管理」）→ M4（T14 凭证裁决、T15 身份合并，各自独立任务）
6. 真实微信、真机验收（**无短信项**——本阶段认证不使用短信）→ M5（T16/T17）

**不实现（沿用规格安排，非削减）：** AI、推荐积分、治疗任务、简报、会员 H5、会员激活/绑定/触达、`rebinding_confirmation` 凭证变更确认事务、`binding_token`、`wechat_event_log`、订阅余额两表、H5/OAuth 凭证路径——均属 c 阶段或后续实施步骤（见 §3.1 映射表）。**短信全家（验证码/日志码/发送/适配器/扩展机制）按 v19 用户决策整体删除，属「不做」，不是延后。**

**过程记录入口：** 所有 Task 的实际提交、测试输出、审核结论、修复结果和外部缺口统一记录在 `notes/implementation-progress.md` 对应阶段；开发开始前该文件可以不存在，首次产生交接证据时创建。较长日志和截图放在 `notes/` 下，并从该记录链接。协作分工、工具模型配对和验收规则以 `docs/superpowers/plans/2026-09-07-agent-development-workflow.md` 为准，本计划不重复这些通用规则。

**完成形态三层（详见 §10）：** ① 本地自动测试全绿（真实 PostgreSQL、并发真实执行、防漏跑门控——集成测试未执行不得判该层通过）；② 小程序 + PC 页面在开发者工具/本地环境联调走通四条关键路径（含商户切换回路）；③ 真实微信（体验版真机）端到端验收（外部条件就绪后；无短信项）。

## 2. 页面清单与关键用户路径

### 2.1 小程序页面（微信原生，6 页）

| 页面 | 路径 | 内容与状态 |
|---|---|---|
| 登录/绑定页 | `pages/index/index` | 进入即 `wx.login` 换会话：已绑定 → NO_CHANGE 登录（不再要求手机号）→ **一律先得平台会话（D2 v3.1）**→ 有商户角色进商户选择页（单商户自动 `select-tenant` 进工作台、多商户出选择页——同一换发路径，不跳过）、无角色出空态；未绑定（后端返回 UNBOUND）→ 显示**手机号输入表单（仅手机号，无验证码——手机号是声明字段，§3a）**，提交时**重新** `wx.login` 取新 code（见 §6.4）。绑定被拒（OPENID_CONFLICT / REPLACE / ADD）→ 统一提示「绑定未完成，请联系平台管理员」（防探测，不区分原因） |
| 我的商户页 | `pages/tenants/tenants` | 平台会话下的商户列表（商户名+角色）→ 点击换发租户会话进工作台（**v3.1：管理员兼商户角色者同页见本人商户，同路 select-tenant 进入**）。空态：普通身份显示「暂无可管理的商户，请联系平台开通」（规格 §3）；管理员身份显示「平台管理员」标记 + 「登录确认」入口（带待确认角标）。**多商户身份自工作台返回本页的切换回路入口（D18）** |
| 工作台（壳） | `pages/workbench/workbench` | 租户名+当前角色+**「返回商户选择」入口（D18：`back-to-platform` 撤租户会话、换发平台会话、回商户选择页——与 select-tenant 对称轮换）**。老板：显示「员工管理」入口；前台：占位「更多功能建设中」（对话录入/简报属实施顺序第 5–6 步） |
| 员工管理页 | `pages/staff/staff` | 老板专用（requireOwnerTenantSession）：邀请前台（输入手机号）→ 生成邀请；在职角色列表（老板/前台 active 行）；撤前台权（确认弹窗，撤权即同事务失效其未消费邀请） |
| 登录确认页 | `pages/login-confirm/login-confirm` | 管理员专用：待确认事务卡片（手机号尾号 + 发起时间 + 警示文案「仅当你本人刚在 PC 发起登录时确认」，规格 §8a）；6 位确认码输入（码由 PC 登录页显示、人工转述）；操作 = 确认 / 拒绝 |
| 我的页 | `pages/profile/profile` | 身份手机尾号、修改手机号（本人自助：**新手机号声明**——仅占用校验，无验证码，§6.4/规格 §8）、退出登录 |

### 2.2 PC 后台页面（静态 HTML + 原生 JS，Spring Boot 同源托管，6 页）

| 页面 | 路径 | 内容与状态 |
|---|---|---|
| 登录页 | `/login.html` | **仅手机号（无验证码字段）**→ 发起登录：成功 → 受限态显示 6 位确认码 + 倒计时 + 轮询状态（2–3s），提示「请在小程序『登录确认』页输入此码」；统一失败（号未注册/无授权/未绑小程序）→ 「登录失败：请确认手机号正确且已完成小程序绑定」（防枚举，规格 §8a）；过期/作废 → 「该确认已失效，请重新发起登录」+ 重新发起按钮；确认成功 → 自动换发全权会话进后台 |
| 租户管理页 | `/tenants.html` | 租户列表（名称/业态/状态/版本）+ 开通表单（名称、业态、老板手机号）+ 停用/启用操作 + 进入角色视图 |
| 角色管理页 | `/roles.html` | 单租户角色列表（active 行）；撤前台权（租户级角色裁决）；老板转让表单（新老板手机号；新老板须已登录小程序——未注册时给出提示） |
| 管理员授权页 | `/admins.html` | grant 列表（含授予人类型 system-bootstrap/自然身份、状态）；授予（手机号）；停用（含「至少一名在位」拒绝提示） |
| 裁决页 | `/adjudicate.html` | ① 凭证解绑裁决：按手机号查身份 → 凭证列表 → 选 active 凭证 → 证据类型（书面记录/面对面核身）+ 描述 → 执行（证据契约见规格 §5——**仅凭新手机号声明+新 openid = 证据不足必须拒绝**）；② 身份合并：被并手机号 + 保留手机号 → 前置预检展示（凭证冲突/grant/已合并）→ 执行或展示拒绝原因 |
| 审计查询页 | `/audit.html` | 按租户 / 平台范围筛选、分页、只读 |

**bootstrap 无页面**：一次性部署动作（部署配置即信任根），由脚本调用一次（见 T4）——控制台不可能先于首位管理员存在，脚本不是切片完成形态的例外。

### 2.3 关键用户路径（每条跨双端、逐段可验收）

- **路径 A（空库 → 管理员绑定与登录）**：空库 → 脚本执行 bootstrap（配置手机号）→ 管理员打开小程序 → index 页 UNBOUND → 绑定表单（**手机号声明，无验证码**）→ 绑定成功（FIRST_BIND；grant 身份的平台会话按管理员会话签发——grant 决定权限、不决定绑定准入）→ 我的商户页（平台管理员标记）→ PC 打开 `/login.html`：**输入手机号发起** → 受限态显示确认码 → 小程序登录确认页出现待确认卡片（尾号+时间）→ 输码确认 → PC 页轮询到已确认 → 自动进入租户管理页。
- **路径 B（开诊所 → 老板 → 前台）**：管理员 PC 租户页开通诊所（老板手机号 → **OWNER active 角色行直接物化，不经邀请**，D17）→ 老板小程序 index 页 UNBOUND → 绑定（FIRST_BIND，角色已在位、无需消费）→ **平台会话 → 商户选择页 → 单商户自动 `select-tenant` 进工作台（v3.1：与多商户同路，登录不直接签发租户会话）** → 员工管理页邀请前台手机号 → 前台小程序绑定（FIRST_BIND + FRONTDESK 邀请同事务消费）→ **平台会话 → 商户选择 → 以「前台」角色进工作台**。
- **路径 C（权限、生命周期与商户切换）**：老板撤前台权（同事务失效其未消费邀请）→ 前台下一次请求即 401 → 重登后我的商户空（提示联系平台）→ 老板重新邀请（新邀请行）→ 前台重登重新入职（**新 active 行，非复活旧行**）；管理员 PC 转让老板（新老板已登录为前提）→ 旧老板会话立即失效；管理员停用租户 → 该租户全部会话立即失效、登录提示「商户已停用」→ 启用 → 旧会话不复活、重新登录正常；**商户切换：同一用户（多商户身份）进商户A → 返回商户选择 → 进商户B，全程无需退出微信重新绑定，且不能访问另一商户数据（D18 验收）**。
- **路径 D（裁决 → 重新绑定 / 合并）**：老板换微信 → 新 openid 绑定被拒（REPLACE，统一提示）→ 管理员 PC 裁决页对该身份旧凭证执行解绑裁决（证据契约）→ 老板用新微信重新绑定成功（FIRST_BIND；**解绑后至重绑前为可认领窗口，§3a 诚实边界**）；重复身份 → 管理员合并表单预检 → 执行合并（整体原子）→ 被并手机号释放，该号再声明 = 新建身份。

## 3. 规格条目 → 本切片任务／后续阶段映射（收敛）

### 3.1 映射表（身份规格 v19 逐条）

| 规格条目 | 落点 |
|---|---|
| §1 五件事（认证/身份/租户/角色授权/会话） | 全切片（M0–M4） |
| §1a 请求四分类 | T2：**精确免会话白名单（D19，method+path 逐项枚举，不用 `/api/auth/**` 通配）** + 白名单外无会话一律 401（覆盖四分类的拒绝面）。微信回调类端点、受信内部任务类**本切片无对象**（事件回调属 c 阶段、内部任务属后续模块）——不建 |
| §2 三层身份模型 + 两类会话 | T1（表）/ T2（会话校验）/ T3（身份与凭证服务） |
| §2 规则 4 平台级初始会话 + 跨商户多角色门户选择 | **D2/T5（v3.1：初始会话一律平台级——无论有无商户角色，单商户也经 select-tenant）** + T9（我的商户 + select-tenant 换发租户会话[唯一入口，接受 PLATFORM/PLATFORM_ADMIN]）+ **back-to-platform 切换回路（D18，按 grant 动态判定换发目标）** |
| §3 角色×终端矩阵、各端登录 | 小程序登录/绑定 T5；PC 管理员登录 T6；管理员小程序=登录确认器+强制绑定端 T5/T6/T7。公众号行、会员行 → c 阶段 |
| **§3a 手机号声明与认领边界（v19）** | 全局约束（§5）+ T5（绑定流 ③=手机号声明、认领边界正例断言）+ T6（PC 登录仅手机号声明发起）+ T12（换手机号新号声明）——无验证码、无 SMS 结构断言 |
| §4 商户入驻流（后台开通） | T8（开租户 = 建 tenant + **OWNER active 角色直接物化**，D17）/ T9（前台邀请消费）。自助入驻不做（§4.4 明确不做） |
| **§4 邀请生命周期（v19 冻结）** | T8（生成：仅老板、FRONTDESK、`(租户, 手机号)` PENDING 唯一）/ T9（消费：单次原子、永不复活、ROLE_CONFLICT）/ T11（撤权同事务失效）/ T12（换号失效）/ T15（合并失效） |
| §4a 租户级 6 项 | 开租户 T8；停用/启用 T11；角色裁决（老板转让、前台撤权）T11；**会员关系解除 → 随会员建档切片实现（Q2 已裁定）**；**白名单收紧 = 出站分类条目的租户级收紧，随首个出站消费方实现（Q1 已裁定，本切片无对象不建）**；审计查询 T13 |
| §4a 平台级 3 项 | 授予/停用 grant T4（服务）/T13（页面）；换绑/解绑人工裁决 → **解绑形态** T14（换绑批准形态载体 `rebinding_confirmation` 属 c 阶段，无对象）；身份合并 T15 |
| §4a 管理查询与租户查询代码路径分离 / 全量审计 | T4（审计基座）+ T13（查询端点，显式 target 参数、独立 mapper 路径） |
| §5 绑定唯一顺序（v19） | T5：v1 子集 = FIRST_BIND / NO_CHANGE / ⑤ OPENID_CONFLICT（拒绝转裁决）/ REPLACE（拒绝转裁决）/ ADD（结构性不可达）。③ = 手机号声明（无兑换动作）；④ = 基础绑定放行 + 角色授予有条件（五条规则）。ADD/REPLACE 自助通道（凭证变更确认事务）→ c 阶段 |
| §5 凭证变更确认事务、`rebinding_confirmation`、`binding_token`、物料码 | c 阶段（规格 §9 明注） |
| §5 建档（复用凭证事实） | 流程③ v1 部分，随提取工序（实施顺序第 4 步）——本切片不建 |
| §6 微信生态约束映射 | T5（openid 每端不同、appid 冻结、服务端置换）/ T16（体验版+调试模式跳过域名校验，调研 §1.6 补 2 等级 A） |
| §7 与内核其他模块关系 | 后续模块；本切片不建（内核其余子包不存在） |
| §8 生命周期表（v19） | 前台撤权（同事务失效未消费邀请）/老板转让（失效旧老板名下未消费邀请）/停启用 T11；换手机号（本人+新号声明+旧号邀请失效）T12；二次放号（受限会话**会话级**、管理员小程序登录确认）+ bootstrap T4/T6 |
| §8a 登录确认契约（v19：发起仅手机号声明；v3.1：补小程序拒绝端点、旧 PC 轮询 401 收口） | T6 |
| §9 数据模型（v19） | T1：本切片 **9 表** = identity、wechat_credential、tenant、role、invitation、platform_admin_grant、login_confirmation、session、admin_audit。**`sms_code` 已删除（v19）；`identity` 无身份级受限标记（受限 = session 行级标记）**。c 阶段 5 表不建 |
| §10 测试要点（v19） | §9 映射表（本计划 §9） |
| §11 开放项 | 全部不进本切片（PC 扫码登录 v1.x、手机号持有权验证按需评估[重新引入须先修订 §3a]、备用认证不做） |
| 内核规格 §3 依赖矩阵 + ArchUnit | T0 |
| 内核规格 §11 实施顺序（v19） | 第 1 步按摩推演门禁（Q3 已裁定：身份不被阻塞、门禁未来对象不可绕过）；第 2 步 = 本切片；第 0 步流程① = M5 外部前置（短信项已删） |

### 3.2 四个重点检查结论（沿用 v2 检查框架，按 v19 更新）

**检查 1：商户与管理员当前登录需要的绑定分支，与 c 阶段凭证变更事务之间的依赖。**
商户（老板/前台）与管理员在 v1 的登录只需要 **FIRST_BIND**（无凭证身份首次绑定：真实微信授权 + 手机号声明）与 **NO_CHANGE**（已绑定 openid 幂等登录，不要求手机号）两个分支。其余三个分支：**ADD_APPLICATION** 结构性不可达（服务号/H5 凭证签发属 c 阶段，v1 唯一微信入口是共享小程序）；**REPLACE_APPLICATION**（换微信）与 **⑤ OPENID_CONFLICT**（openid 已属其他身份）都走「须完成凭证变更确认事务，或转平台管理员人工裁决」（规格 §5——v19 明确：手机号声明不是任何 ADD/REPLACE 的放行材料）——确认事务属 c 阶段，故 v1 唯一处置出口 = **管理员解绑裁决**。即：登录所需分支与 c 阶段事务**零依赖**，拒绝分支有完整兜底（见检查 2）。此为实现细化 D6。

**检查 2：同应用换绑采用管理员裁决兜底时，是否有完整、可操作的裁决→重新绑定路径。**
有，逐步落点齐全（路径 D 已演练到终态）：
1. 老板换微信：小程序绑定提交（新 openid + 手机号声明）→ 分类 REPLACE_APPLICATION → 统一拒绝提示「联系平台管理员」（不泄露分类原因，防探测）；
2. 管理员 PC `/adjudicate.html`：按老板手机号查身份 → 看到该身份 MINIAPP 应用 active 凭证 → 选择「书面记录 / 面对面核身」证据类型 + 填写描述 → 执行解绑裁决（凭证置 UNBOUND、平台级审计含受影响租户清单）；
3. 老板在新微信上重新走绑定：此时身份无 active 小程序凭证 → 分类回到 **FIRST_BIND** → 绑定成功、重获既有角色（角色行未动）。
⑤ OPENID_CONFLICT 场景同路径（裁决解绑的是「另一身份名下」的那条 active 凭证）。前置校验齐全：解绑对象必须是 active 凭证（非 active 不可作为解绑对象，规格 §10）；证据契约封闭（**仅凭新手机号声明+新 openid = 证据不足必须拒绝**，规格 §5 v19——手机号声明与验证码同样不构成证据）。
**认领窗口的诚实边界（v19 新增）**：解绑后、真实持有人重绑前，该身份处于可认领状态（§3a——与首绑同一认领边界，知道手机号者可先认领）。这是接受的残余而非可消除项；运营配对缓解 = 管理员在核身场景下即时解绑、持有人即时重绑。验收记录须如实断言此窗口存在（T14），不得宣称「解绑后只有原持有人可重绑」。

**检查 3：最小 PC 后台封闭清单中，哪些操作本次有实际对象、哪些依赖后续业务模块。**

| 封闭清单操作 | 本切片实际对象 | 结论（Q1/Q2 已裁定） |
|---|---|---|
| 开租户 | 有（试点诊所） | 实现（T8，OWNER 直接物化） |
| 停用租户 / 重新启用租户 | 有 | 实现（T11） |
| 角色裁决——老板转让 | 有 | 实现（T11） |
| 角色裁决——前台撤权 | 有（老板邀请产生的前台） | 实现（T11，老板小程序 + 管理员 PC 双操作面） |
| 角色裁决——会员关系解除 | **无**（会员关系由流程③建档产生，实施顺序第 4 步） | **Q2 已裁定：随会员建档切片一并实现**，本切片不建 |
| 白名单收紧 | **无消费方**（本切片无出站分类条目） | **Q1 已裁定：语义 = 出站分类条目的租户级收紧（内核 §4.2），不涉查询/字典/配置；随首个出站消费方实现，本切片不建；未来阶段承诺不变** |
| 审计查询 | 有（上述操作全部落审计） | 实现（T13） |
| 平台级——授予/停用 grant | 有 | 实现（T4/T13） |
| 平台级——换绑/解绑人工裁决 | **解绑形态有对象**（REPLACE/OPENID_CONFLICT 兜底、合并冲突处置出口）；换绑批准形态无对象（`rebinding_confirmation` 属 c 阶段） | 实现 T14（仅解绑形态，映射表已列明） |
| 平台级——身份合并 | 有（重复身份：同一人两个手机号分别被开通/邀请等） | 实现（T15，含完整 §4a v15/v16/v18 语义） |

即：封闭清单 9 项中 **7 项本次实现、各有实际对象与页面**；2 项（会员关系解除、白名单收紧）经用户裁定归属后续消费方切片，**不默默削减**——封闭清单穷举语义保持，未实现项在管理端点层面不存在（未列即拒绝的封闭性不受影响）。

**检查 4：按摩纸面推演等既有前置门禁是否有完成证据、是否阻塞本切片。**
**Q3 已裁定（2026-09-06）**：`notes/` 下仍无推演记录，但门禁作用域 = 内核 §4.1 通用对象（会员、服务目录、预约、到店事件、推荐关系、欠账、出站消息记录——记忆层结构对象，实施顺序第 4 步才编码）；身份模块（`kernel.identity`）不在该对象集内 → **门禁不阻塞身份切片编码**；同时**身份先行 ≠ 门禁完成**，后续内核通用对象编码前仍必须先过门禁（内核 v19 §11 已补注落位）。本切片 M0–M4 均为身份域，不触碰 §4.1 对象。

## 4. 实施决定

### 4.1 实现细化（最小可行选择 + 理由；规格未逐字冻结处由本计划钉死）

- **D1 认证载体 = Bearer 不透明令牌**。令牌 256 位随机、库中只存 sha256 哈希、`Authorization: Bearer` 传输、永不出现在 URL；确认码同样只存哈希（明文仅 PC 登录发起响应展示一次）。无 cookie → CSRF 结构性不适用；「会话轮换」纪律保留为权限变化时撤销旧会话+签发新会话（select-tenant/back-to-platform 换发、登录确认完成后受限会话换发全权会话，规格 §8 末行沿用前身纪律）。理由：三类客户端（PC 静态页、小程序、脚本）统一一种机制；最小且满足规格「短过期+可续期+可撤销」。
- **D2 会话四分类落位**：`session.kind ∈ {PLATFORM, PLATFORM_ADMIN, TENANT}` + `restricted` 标记（**会话级**，v19——`identity.pending_confirmation` 已删除）。签发点（**v3.1 收口：初始会话一律平台级，租户会话只有 select-tenant 一个入口**）：**PLATFORM = 无 active grant 身份的小程序登录/绑定——无论有无商户角色**（角色已在位的老板/前台首绑或登录同样先拿平台会话，再经商户选择进入租户会话；规格 §2 规则 4「平台级会话 → 选商户 → 换发租户会话」——**单商户自动进入也走同一 `select-tenant` 换发，不因单商户在登录事务直接签发 TENANT**）；PLATFORM_ADMIN = ①持 active grant 身份的小程序登录/绑定（规格 §8 ②「按 §2 管理员会话签发」）②PC 登录确认完成后换发；TENANT = **select-tenant 换发（唯一入口）——接受 PLATFORM 与 PLATFORM_ADMIN 两种来源**（管理员兼商户角色者经同一端点进入本人商户：换发 TENANT 后 grant 保持不变，`back-to-platform` 按 grant 动态重查再签发对应平台会话）；受限（PLATFORM+restricted）= 管理员 PC 登录发起（**唯一产生场景**，v19）。校验顺序：撤销标记 → 过期 → 身份状态（MERGED 全拒）→ kind 对应校验（PLATFORM_ADMIN 需 active grant **动态成立**；TENANT 需 role active + 角色版本号相等 + tenant active + 租户版本号相等）。受限会话仅放行登录确认的 status/cancel/complete 三端点。理由：规格 §2 两类会话 + §8 受限态的最小实现；版本号相等校验使撤权/停用「下一次请求即失效」不需要额外写路径；「登录即 TENANT」的捷径会使多商户选择与商户切换回路出现第二套初始路径，破坏轮换纪律。
- **D3 管理员 PC 登录入口仅限平台管理员、发起仅需手机号声明**（v19）：`POST /api/auth/login/pc {phone}`——发起不构成认证；身份不存在 / 无 active `platform_admin_grant` / 无 active 小程序凭证 → **统一 401「登录失败：请确认手机号正确且已完成小程序绑定」**（防枚举，不区分三种失败，规格 §8a）；通过 → 签发受限会话 + 创建确认事务（确认码明文仅此一次返回）。全权会话的唯一门 = §8a 小程序凭证确认（四项等值校验）。理由：封死「无凭证者凭手机号拿到管理员会话」——手机号声明定位身份，微信授权在场才是防线。
- **D4 `invitation`（商户邀请）为规格 v19 收录实体**（§9）：`invitation(tenant_id, phone, role_type, status PENDING/CONSUMED/INVALIDATED, invalidate_reason REVOKED/MERGED/PHONE_CHANGED/ROLE_CONFLICT, created_by_identity_id, created_at, consumed_at, consumed_by_identity_id, invalidated_at)`；**`(租户, 手机号)` PENDING 部分唯一索引**（同手机号同租户至多一条待消费——重复邀请在 PENDING 存续期被唯一索引拒绝，规格 §10）；消费永不复活已停用角色行；互斥冲突 → 不产生角色、邀请失效留痕 ROLE_CONFLICT、绑定继续（§4 生命周期）。
- **D5 邀请消费只发生在全权会话签发路径**：① FIRST_BIND 绑定事务（按声明的手机号匹配同租户 PENDING 邀请）；② NO_CHANGE 小程序登录事务（按 openid 定位到的身份的手机号匹配——被撤权前台重新被邀请后的「重登即再入职」路径，新 active 行非复活）。受限会话不消费邀请（不变量写进服务层断言）。
- **D6 v1 绑定子集 = FIRST_BIND / NO_CHANGE / OPENID_CONFLICT（拒绝转裁决）/ REPLACE（拒绝转裁决）/ ADD（结构性不可达，防御性拒绝）**。② 的 MERGED 拒绝分支在 v1 手机号路径**结构性满足**（`locateOrCreateByPhone` 并入非「已合并」的既有身份、已合并号码不参与定位——定位永不返回 MERGED 身份，该号声明 = 新建身份）；显式判定仍实现并在单测以构造输入断言（c 阶段令牌路径成为真实入口）。理由与依赖分析见 §3.2 检查 1；处置出口完整性见检查 2。
- **D7 绑定调用方鉴权（规格 §1a v12/§5 ⑦）的结构性满足**：小程序绑定端点在同一请求内由服务端 code2session 置换 openid（客户端只交 code，永不自报 openid）——「调用方当前微信授权 openid == ② 冻结的 new_openid」由构造保证，事务内仍显式断言换取值与冻结值一致。绑定是单请求流（② 冻结与 ⑦ 提交同事务），不存在跨请求事务 id（那是 c 阶段两段式确认事务的鉴权面）。详见 §6.4。
- **D8 平台告警记录 = 结构化日志行**（slf4j WARN，组件 `PlatformAlerts`）：规格 §5「首次绑定 → 平台告警记录（无短信，v19）」的唯一载体。告警基础设施不做（生产级纪律）。
- **D9 合并对非 active 的 role 行不迁移**（历史行留在被并身份名下可查）；active 行去重归并（保留身份既有 active 优先，被并重复行置停用留痕）。规格 §4a v15 ② 的字面落位。
- **D10 测试策略（前身纪律移植，无 Testcontainers）**：`docker compose` 起一次性 PostgreSQL 16（专用实例，宿主端口 55432，建 `loopbase` 与 `loopbase_test` 两库）；集成测试 = `@SpringBootTest` + `@EnabledIfSystemProperty(named = "loopbase.postgres.enabled")` 门控，经 `scripts/backend-pg-tests.sh` 统一跑；每用例前 JdbcTemplate 按 FK 安全序清表；`mvn test`（不带属性）只跑纯单元测试（ArchUnit 等）。**防漏跑门控（v19 收紧；v3.1 按类核对，复审修正：预期集合排除抽象基类）**：脚本的预期集合 = 本次构建产生的、**可独立执行的具体集成测试类**——枚举 `target/test-classes` 下 `*IT` 类时**排除抽象测试基类与辅助类（`AbstractPostgresIT` 不作为独立测试类要求执行——抽象基类无独立 surefire 报告，计入会使门控恒败）**；逐类核对 surefire 报告中该类**已执行且 `Tests run > 0`、跳过数 < 执行数**（任一预期类缺失/未执行/全跳过 → 脚本失败退出）；合并 `Tests run > 0` 仅作最低兜底——仅有 ArchUnit 通过、集成测试未执行（被门控静默跳过），不能判定该层验收通过（见 §10.1；门控自验见 T0 验收⑤）。
- **D11 端口与实例隔离**：后端 `server.port = 8090`（**8080 已被运行中的 shopcove-backend 容器占用**——环境核对实测，绝不可复用）、PostgreSQL 55432（当前空闲）、compose 项目名与容器名 `loopbase-*` 前缀。绝不连接 ShopCoveAI 的 MySQL/Redis/MinIO 容器或任何跨项目数据库。
- **D12 PC 后台 = 静态 HTML + 原生 JS，同源托管**：页面与 API 同一 Spring Boot 应用（`src/main/resources/static/`），无 CORS、无构建链、无前端框架；token 存 localStorage + 显式登出。理由：最小可行地满足「实际页面」要求，不引入前端工程化（打通业务流纪律）；Bearer 单一认证机制不被第二种会话机制稀释。
- **D13 小程序 = 微信原生项目（`miniapp/`，无跨端框架）**，仓库在 `/mnt/d`（Windows D 盘）→ 微信开发者工具（Windows 侧）直接以 `D:\Project\LoopBase\miniapp` 打开；后端跑在 WSL2，开发者工具以 `http://localhost:8090` 访问（WSL2 NAT 的 localhost 转发），勾选「不校验合法域名」（调研 §1.6 补 2 等级 A）。真机路径见 T16。
- **D14 换手机号使旧手机号的 PENDING 邀请失效**（INVALIDATED，reason=PHONE_CHANGED）——规格 §4 失效三源之三（v19 收录冻结，不再是计划级补丁）。理由：邀请按手机号定向，身份换号后旧号上的待消费邀请若不失效，下一个使用旧号的新身份会在登录时错误消费它拿到角色。
- **D15 老板转让的新老板资格 = 身份存在 + 持 active 小程序凭证**（「新老板以自己手机号声明完成登录/绑定」的字面校验：已完成登录即已绑定凭证，规格 §8 v19）。转让 = 管理员显式裁决**直接物化**新老板 OWNER active 行（不经邀请，§5④）；转让目标已是本租户 active 前台 → 同事务停用其前台行 + 物化老板行（老板/前台互斥，规格 §2 规则 3）；**同事务失效旧老板手机号名下未消费邀请**（规格 §8）。
- **D16 bootstrap 执行形态 = 一次性脚本调用**（curl/脚本 POST，见 T4），授予人 = `system-bootstrap` 枚举、仅表空可执行、单事务原子。无页面（先有鸡才有蛋）；这不是「完成形态用 REST」的违例——bootstrap 是部署动作，规格定位「部署配置即信任根」。
- **D17 认领边界落位与开租户直接物化（v19）**：开租户 = 管理员显式裁决——单事务 `locateOrCreateByPhone(老板手机号)`（身份无凭证时即创建，处于可认领状态，§3a 诚实边界）+ **直接物化 OWNER active 角色行**（显式管理操作落审计，不经邀请消费）+ 建 tenant。**老板角色的唯一来源 = 管理员直接物化（开租户/老板转让），永不经邀请**；邀请的 role_type 值域本切片仅 FRONTDESK。持该手机号的身份首次绑定时角色已在位、无需消费任何邀请（规格 §5④ 管理员路径）。无邀请的自然人仍可完成基础绑定（基础放行）。
- **D18 商户切换回路（v19 新增，补齐 §2 规则 4 的回路）**：`POST /api/session/back-to-platform`（TENANT 会话）= 撤销当前租户会话 + 换发平台会话，与 `select-tenant`（撤平台会话 + 签发租户会话）对称；工作台设「返回商户选择」入口。**换发目标按 grant 动态判定（v3.1）：无 active grant → PLATFORM；有 active grant → PLATFORM_ADMIN（管理员兼商户角色从本人商户返回后重获管理员会话，grant 不因进入商户而失效）**。验收 = 路径 C 切换段：同一用户进商户A → 返回选择 → 进商户B 全程无需退出微信重新绑定，A 会话在进入 B 时已撤销（旧 token 访问 A 数据 → 401），轮换全部落撤销记录（规格 §10 商户切换断言组）。
- **D19 认证入口白名单精确化（v19 收紧；v3.1：登录确认五端点扩为六端点）**：免会话白名单**逐项枚举 method + path**（`POST /api/auth/miniapp/session`、`POST /api/auth/miniapp/bind`、`POST /api/auth/login/pc`、`POST /api/admin/bootstrap`、静态资源 GET），**不用 `/api/auth/**` 通配**。登录确认六端点全部需要会话且各按对应凭证校验：`GET …/pending` + `POST …/confirm` + `POST …/reject` = 小程序全权会话（受限会话与其他形态拒绝）；`GET …/status` + `POST …/cancel` + `POST …/complete` = 受限会话限定（其余一律 403）。白名单以常量穷举承载并有单测断言其无通配、无未列端点漏放。理由：白名单通配会把「查询/取消/确认/拒绝/完成」等需会话端点错误暴露为免会话入口。

### 4.2 用户已裁定事项记录（2026-09-06 评审指令；原 v2 待确认 Q1–Q5 全部关闭）

- **Q1 白名单收紧——已裁定**：指**出站分类条目的租户级收紧**（内核规格 §4.2——限制某租户可用哪些出站类别与通道），不涉本切片的任何查询/字典/配置项；不在本切片实现（无出站消费方，建了就是无人使用的配置机制）；随首个真实出站消费方一并实现；未来阶段承诺不变（不删除）。规格 §4a/§3 已按此落位。
- **Q2 会员关系解除——已裁定**：随会员关系建档切片（流程③）一并实现；本切片内无 `(身份, 租户, 会员)` 行，端点无从操作。
- **Q3 按摩纸面推演门禁——已裁定**：门禁约束内核 §4.1 通用对象集；身份模块不在对象集内，身份切片先行不被阻塞；**身份先行 ≠ 门禁完成**，后续内核通用对象编码前仍必须先过门禁（不可绕过）。内核 v19 §11 已补注。
- **Q4 短信供应商选择——已裁定：整体取消**。不实现验证码、日志验证码、短信发送、短信供应商适配器，不预建短信扩展机制；原计划的供应商待定项、短信开发任务、真实短信验收全部删除；**短信不再出现在外部缺口清单中**。
- **Q5 小程序注册——已裁定**：小程序注册仍是 M5 真实微信/真机验收的外部前置；AppID 未就绪期间以 fake 适配器本地开发（code2session 模拟）；**真实微信与真机验收必须保持「未完成」状态，不冒充完成**；注册时点由用户另行提供（唯一剩余开放时点，不阻塞 M0–M4）。

### 4.3 与旧计划的冲突清单（旧计划暂存于 `docs/BK/`，其决策不作为需求）

| # | 旧计划决策 | 本轮要求/规格 | 裁决 |
|---|---|---|---|
| C1 | 决策 ②「PC 后台 = 纯 REST API，无 HTML 控制台（curl 操作）」 | 用户指令「必须包含实际小程序页面和最小 PC 后台；REST 接口、HTTP 客户端操作只能作为开发中间手段」 | **用户要求胜出**（明令）：PC 建 6 页最小后台（D12）；REST 端点保留为页面同源依赖，curl 仅开发中间手段 |
| C2 | 决策 ③「`SmsSender` v1 实现 = `LoggingSmsSender`（日志输出验证码）」 | v19 用户决策：本阶段认证不使用短信（§3a） | **短信整体删除**（用户裁定优先于旧计划与规格 v18）：无验证码、无日志验证码、无 `SmsSender` 端口/实现/配置键、无短信验收项；开发态免会话登录面只剩 code2session fake 适配器。日志验证码原为「开发中间手段」，随短信删除一并消失——绑定/登录不再有任何码类中间手段 |
| C3 | 旧计划整体不含小程序页面（仅 REST 端点 + IT 测试） | 用户指令「必须包含实际小程序页面」 | **用户要求胜出**：小程序 6 页（D13），并按可运行路径重排任务（旧计划按「骨架→DDL→服务→端点」分层组织，本轮明确禁止该组织方式） |
| C4 | 决策 ⑧「白名单收紧：append-only `tenant_whitelist_entry`，v1 无消费方（仍实现）」 | Q1 裁定（§4.2） | **已闭合**：语义改判为出站分类条目的租户级收紧（内核 §4.2），随首个出站消费方实现，本切片不建、不建表、不留配置机制；未来阶段承诺不变 |
| C5 | 决策 ①⑤⑥⑦⑨⑩⑪⑫（Bearer 令牌、消费时点、绑定子集、code2session 服务端换取、告警日志行、合并非 active 不迁移、测试门控、MERGED 定位口径）+ 决策 ④（invitation 载体） | 与规格 v19 逐条对照：①⑤⑥⑦⑨⑩⑫ 仍成立；④ 演进为 v19 邀请生命周期（永不复活/ROLE_CONFLICT/(租户,手机号) 唯一——不再是计划级补丁而是规格冻结）；⑦ 告警日志行成为唯一后置动作（短信删除） | 以实现细化 D1/D4/D5/D6/D7/D8/D9/D10/D14 形式**重新裁决保留**（非沿用旧计划授权，而是按 v19 规格重新推导） |

## 5. 全局约束（Global Constraints，全部任务隐含遵守）

- **包根与依赖矩阵（内核 §3）**：`com.loopbase.platform`（组合根）/ `com.loopbase.kernel`（本切片只建 `kernel.identity` 子包）/ `com.loopbase.channel`（本切片建 `channel.shared/auth/tenant/admin/wechat`——**无 sms 子包，v19**）。kernel 不依赖 channel/assistant/pack/platform；channel 不依赖 assistant；构建期强制 = ArchUnit（T0）。
- **调用接缝（内核 §3 接缝 3，v19）**：`MiniappSessionExchange` 端口归 `kernel.identity`（`wx.login` code → openid/unionid，fake/real 双模式），实现住通道层，platform 装配——服务端不信任客户端直接提交的 openid。**`SmsSender` 端口已删除（v19）：`kernel.identity` 不再有该接口，不存在短信实现、配置键或供应商依赖。**
- **手机号声明与认领边界（身份 §3a，v19——取代验证码契约）**：手机号 = 声明字段，用户填写即默认真实，**不验证号码持有权**；无短信验证码/日志验证码/短信发送/供应商适配器/预建扩展机制，无人工核身或额外认证通道替代；手机号保持平台身份定位主键，非「已合并」身份上的唯一约束不变；**可验证的唯一认证要素 = 微信授权**；已有 active 微信凭证的身份不受认领影响（另一微信声明该号 = REPLACE/⑤ 冲突 → 拒绝转裁决，不存在凭手机号覆盖既有微信绑定的路径）；**文档与实现不得宣称手机号归属已验证**。
- **绑定唯一顺序（身份 §5，v19）**：② 服务端按 appid 冻结 target_application 与 new_openid、先身份状态校验（MERGED 拒绝——v1 手机号路径结构性满足，显式分支保留，D6）再分类（客户端不得自报应用）；③ = 手机号声明（定位身份：新建或并入非「已合并」的既有身份——本身不构成认证）；④ = 基础绑定放行 + 角色授予有条件（五条规则：基础身份绑定不要求邀请或既有角色；商户角色授予必须来自有效邀请或既定管理员角色裁决；无邀请不产生任何新商户角色；已有角色的用户解绑后重绑不要求重新消费已消费邀请；grant 有效性决定管理员权限、不决定普通身份能否绑定）；⑤ openid 冲突 = 该 openid 在其他身份下已有 **active** 绑定 → 拒绝转人工；⑦ 单一提交点（同一事务重验 ④⑤、调用方微信授权与目标应用凭证现状后原子写凭证 + 签发会话）；任一步失败 = 拒绝且不泄露失败原因细节（防探测）。
- **无 SMS 结构不变量（v19）**：代码库不存在 `SmsSender` 接口/实现/配置键（`loopbase.sms.mode` 不存在）、不存在 `sms_code` 表、不存在短信供应商 SDK 依赖、不存在验证码请求端点——以 ArchUnit/依赖与结构断言承载（规格 §10 二次放号断言组：结构断言）。
- **身份行锁协议（v3.1，规格 §4a）**：凡写 identity 行或其从属凭证/角色的事务——绑定（§6.4）、换手机号（T12）、解绑裁决（T14）、身份合并（T15）——**统一先 `SELECT … FOR UPDATE` 目标 identity 行、锁内重验身份状态（含 MERGED）后再写**；合并按 **id 升序**锁双方 identity 行（防死锁）并在锁内重验前置。不保留「advisory lock / 凭证行锁任选」「逐行条件更新」等任选实现——绑定与合并必须落在同一把锁上，否则「绑定定位无凭证身份 A 后暂停 → 合并把 A 并入 B 提交 → 绑定恢复向 A 首插凭证」的交错可在 MERGED 身份下留下 active 凭证（部分唯一索引不禁止向 MERGED 身份插凭证——身份维度无 active 约束）。交错两序均安全：合并先提交 → 绑定锁内重验见 MERGED 拒绝；绑定先提交 → 合并锁内重验归并该新凭证或按同应用冲突前置拒绝——**MERGED 身份下无 active 凭证**（规格 §4a v19.1）。
- **两类会话（身份 §2）**：平台级会话没有租户业务数据访问权——普通身份仅读「我的商户」列表；管理员一切操作走封闭清单并落审计；平台管理员唯一权威源 = `platform_admin_grant`（实现不得另写 role 表的平台管理员行，规格 §8 v9）。
- **会话失效纪律（身份 §8）**：角色停用/换人/租户停用触发的失效不可续；停用租户 = 主动撤销全部会话 + 租户版本号 +1；启用不递增版本（停用时已撤销全部会话，旧会话靠撤销标记不复活）。受限 = 会话级标记（v19），唯一产生场景 = 管理员 PC 登录尝试；换端、重新登录不受旧受限会话影响。
- **c 阶段排除项（本切片不建表不做流程）**：`member_subscription`、`subscription_reservation`、`wechat_event_log`、`rebinding_confirmation`、`binding_token`、H5/OAuth 绑定、会员激活/触达、ADD/REPLACE 凭证变更确认事务。
- **令牌与凭证安全**：令牌/确认码只存哈希；`Authorization: Bearer` 传输；永不出现在 URL。
- **真实凭证纪律（前身教训）**：微信 AppID/AppSecret 等一律经环境变量注入（`application.yml` 只留空占位），**永不提交仓库**。
- **测试诚实纪律**：本计划中一切「验收要求/断言」均为**未来验收要求**——执行时必须真实运行并让输出可见；不得把「预期通过」写成「已经通过」；脚本必须防零测试/静默跳过误判（D10：`*IT` 合并 `Tests run > 0`）。

## 6. 实施细节落定

### 6.1 邀请生命周期（规格 §4 v19 冻结语义的落位）

- **载体**：`invitation` 表（D4 字段清单）。**老板角色永不经邀请**（唯一来源 = 管理员直接物化：开租户 D17 / 老板转让 D15）——邀请的 role_type 值域本切片仅 FRONTDESK。
- **生成**：仅老板（`role`=OWNER 且 active，经 TENANT 会话校验）可为本人租户生成 `(租户, 手机号, FRONTDESK)` 邀请，状态 PENDING（T8 服务/T9 端点）。**(租户, 手机号) PENDING 部分唯一索引**：同租户同手机号已有 PENDING → 再生成被唯一索引拒绝（明确提示「已有待消费邀请」，不静默覆盖）。
- **消费（D5，仅两处全权会话签发事务内）**：① FIRST_BIND 绑定事务——按**声明的手机号**匹配同租户 PENDING 邀请；② NO_CHANGE 登录事务——按 openid 定位身份后按**身份手机号**匹配（重新入职路径）。消费动作 = 单次原子、不可重放：置 CONSUMED + 物化角色，语义为——该身份在该租户**无 active 同角色行** → 插入**新 active 行**；**已有 active 同角色行 → 幂等跳过（不复活、不新行）**；**DISABLED 行存在 ≠ active 行，永不重新激活**；与既有 active 商户角色（老板/前台互斥）冲突 → 不产生角色、该邀请置 INVALIDATED（reason=ROLE_CONFLICT）、**绑定流程本身继续**。
- **失效（三源，规格 §4）**：① 撤权（T11）——撤权操作**同一事务内**使该身份名下同 `(租户, 手机号, 角色类型)` 的全部 PENDING 邀请失效（reason=REVOKED；老板转让对旧老板名下未消费邀请同理）；② 身份合并（T15）——被并身份手机号名下未消费邀请失效（reason=MERGED，不迁移）；③ 换手机号（T12）——旧手机号定向的未消费邀请失效（reason=PHONE_CHANGED）。无 TTL（PENDING 直到消费/失效）。
- **重新授权**：撤权后的再次授权 = 撤权之后的**显式操作**（新邀请 → 下次登录物化新 active 行；或管理员裁决直接物化）——不是旧角色行的复活，也不是旧邀请的复活。
- **非拒绝性**：无邀请的绑定不被 ④ 拒绝（§6.4）——邀请只决定「是否物化角色」，不是绑定准入条件。

### 6.2 四类会话与受限状态（v19：受限 = 会话级）

| 会话形态 | 签发点 | 校验（每次请求） | 权限面 |
|---|---|---|---|
| 平台普通会话（PLATFORM） | **无 active grant 身份的小程序登录/绑定（T5）——无论有无商户角色（v3.1：角色已在位的老板/前台首绑或登录同样先拿平台会话）** | 撤销/过期/身份 ACTIVE | 仅 `GET /api/me`、`GET /api/me/tenants`（我的商户）、select-tenant、登出 |
| 平台管理员会话（PLATFORM_ADMIN） | ① 持 active grant 身份的小程序登录/绑定（T5，规格 §8 ②）② PC 登录确认完成后换发（T6） | 撤销/过期/身份 ACTIVE/**active grant 动态校验** | 封闭清单操作（`/api/admin/**`，AdminGuard）+ 小程序「登录确认」页（确认器职责）+ **select-tenant 进入本人商户（如有 active 商户角色，v3.1）** |
| 租户会话（TENANT） | **select-tenant 换发（T9，唯一入口）——来源 = PLATFORM 或 PLATFORM_ADMIN（v3.1：管理员兼商户角色同路进入本人商户）** | 撤销/过期/身份 ACTIVE/role ACTIVE + **角色版本号相等** + tenant ACTIVE + **租户版本号相等** | 该租户该角色权限内（v1 = 老板员工管理 / 前台只读工作台壳）+ `back-to-platform`（D18，按 grant 动态判定换发目标） |
| 受限平台会话（PLATFORM + restricted） | 管理员 PC 登录发起（T6，**唯一产生场景**） | 撤销/过期/身份 ACTIVE | 仅登录确认的 status / cancel / complete 三端点；其余一律 403 |

- **受限是会话行级标记**（v19：`identity.pending_confirmation` 已删除）：同一身份可同时持受限会话与全权会话互不污染；旧受限会话随其登录尝试作废/完成而收口；换端、重新登录不受旧受限会话影响（旧尝试随新事务作废收口，规格 §8 ①/§8a）。
- **受限会话不得**：查看「待我确认」类列表、发起换绑、触达任何业务端点（过滤器层硬约束 + IT 断言）。

### 6.3 令牌携带、保存、过期、续期、撤销

- **携带**：一律 `Authorization: Bearer <token>`。PC 页面 `fetch` 封装统一注入；小程序 `wx.request` 封装统一注入。
- **保存**：PC = localStorage（键 `loopbase_token`，登出清除；接受 XSS 面换最小实现——v1 无用户生成内容）；小程序 = `wx.setStorageSync('loopbase_token')`。
- **过期**：TTL 12h（配置 `loopbase.session.ttl-hours`），服务端只存哈希与过期时间。
- **续期**：`POST /api/session/renew`——当前会话仍有效（含各版本号校验）则滑动延展；**撤权/停用/合并触发的失效因版本号/撤销标记不过校验而不可续**（规格 §8「触发的失效不可续」的构造性满足）。
- **撤销**：① 用户登出（revoke 本会话）；② 权限事件主动撤销：撤权/转让（revoke 该身份该租户全部会话 + 角色版本 +1）、租户停用（revoke 该租户全部会话 + 租户版本 +1）、grant 停用（revoke 该身份平台会话）、合并（revoke 被并身份全部会话）、select-tenant/back-to-platform/登录确认换发（revoke 被换发会话——轮换纪律）——主动撤销与版本号校验双保险，下一次请求即 401。

### 6.4 绑定前微信认证上下文的保存与提交校验（v19：请求体 = code + phone 两件套）

- **小程序侧**：`wx.login` 的 code 一次性、5 分钟有效——**提交时才取新 code**（页面加载时的 code 不复用；避免用户输入手机号耗时超 code 有效期）。绑定请求体 = `{code, phone}` 两件套一次提交（**无验证码字段——手机号是声明，§3a**）。
- **服务端侧（D7）**：绑定端点在**同一请求同一事务**内：code → `MiniappSessionExchange` 置换 openid（② 按配置 appid 冻结 target_application=MINIAPP 与 new_openid）→ 身份定位（`locateOrCreateByPhone(phone)`——③ 手机号声明；已合并号码不参与定位、定位即新建，② MERGED 分支结构性满足）→ 分类 → ④ 邀请判定（基础放行 + 有条件物化）→ ⑤ 冲突检查（(应用, openid) active 部分唯一索引承载，规格 §9）→ ⑦ 原子写凭证 + 消费邀请物化角色 + 签发会话。**无跨请求绑定状态**（「绑定前上下文的保存」在 v1 单请求流中退化为服务端在事务内冻结与重验；跨请求事务 id 是 c 阶段两段式确认的形态，本切片不建）；调用方鉴权（openid == 冻结值）由构造保证并显式断言。
- **④ 的 v1 落位（用户裁定重写，非 v18 字面语义）**：**基础绑定放行，角色授予仍有条件**。绑定准入只受 ② 身份状态与 ⑤ 约束；④ 决定的是「是否物化角色」——五条规则见 §5 全局约束绑定顺序条目。管理员路径 = 开租户/角色裁决时直接物化 active 角色行（D17），持该手机号的身份绑定时角色已在位、无需消费；grant 的存在与否不构成绑定准入（无 grant 者绑定 = 普通平台会话，规格 §10）。

**绑定事务伪代码（v19）：**

```
事务：openid ← exchange(code)                      // ② 冻结 MINIAPP + new_openid（appid 来自配置）
      identity ← locateOrCreateByPhone(phone)      // ③ 手机号声明定位；② MERGED 不参与定位（结构性满足，防御分支保留）
      锁 identity 行（SELECT … FOR UPDATE）→ 锁内重验 status ≠ MERGED
                                                    // §5 身份行锁协议（v3.1）——与合并/换号/解绑同一把锁
      类别 ← classify(identity, MINIAPP, openid)    // NO_CHANGE / FIRST_BIND / OPENID_CONFLICT / REPLACE / ADD
      OPENID_CONFLICT|REPLACE|ADD → 统一拒绝（转裁决；不泄露类别）        // ⑤ / c 阶段
      断言 exchange 结果 openid == 冻结值           // 调用方鉴权（构造成立仍显式断言，规格 §5⑦ v12/v13）
      消费 PENDING 邀请 → 物化 role（幂等：active 存在跳过；DISABLED 永不复活——仅当无 active 行且邀请有效时
                                产生新 active 行；与既有 active 商户角色互斥 → 不产生角色、邀请失效留痕
                                ROLE_CONFLICT、绑定继续）                                      // ④（§6.1）
      写凭证（FIRST_BIND 插入；NO_CHANGE 不写）+ 签发会话                                      // ⑦ 单一提交点
提交后（非事务内）：FIRST_BIND → PlatformAlerts 告警记录（无短信，D8）
```

### 6.5 管理员首次绑定入口、PC 登录双端行为（v19：全流程无验证码）

- **首次绑定入口**：bootstrap 后，管理员打开小程序 → index 页自动 `wx.login` → 后端返回 UNBOUND（该 openid 无绑定）→ 显示手机号表单（手机号 = bootstrap 配置手机号；grant 与否不影响放行）→ 提交 → FIRST_BIND（grant 身份的平台会话按管理员会话签发）→ `PlatformAlerts` 告警（无短信）。绑定完成即可承担「登录确认器」。
- **PC 端等待页行为**（login.html）：输入手机号发起 → 三查（身份存在 ∧ active grant ∧ active 小程序凭证）任一不满足 → 统一「登录失败：请确认手机号正确且已完成小程序绑定」（防枚举）；通过 → 受限态显示 6 位确认码 + 有效期倒计时 + 轮询 `GET /api/auth/login-confirmation/status?attemptId=`；状态为待确认 → 继续等待；**已确认 → 自动 `POST …/complete` 换发全权会话进入后台**；**已过期 → 「确认码已过期，请重新发起登录」+ 重新发起按钮**；**已作废/已取消 → 「该确认已失效，请重新发起登录」（规格 §8a 意见 4）+ 重新发起按钮**（重新发起 = 新事务，旧事务终态）；**轮询 401（v3.1）→ 同样收口为「该确认已失效，请重新发起登录」+ 重新发起按钮**——新一次发起在同一事务内撤销旧受限会话，旧 PC 的轮询会先收到 401 而非读到作废终态：等待页把该 401 当作失效信号（不套用通用 401 跳登录、不继续轮询、不无限等待）；被小程序拒绝时受限会话仍有效，轮询读到 VOIDED 终态按已作废文案呈现。
- **小程序端确认页行为**（login-confirm）：进入即拉取本人待确认事务（须小程序全权会话）；卡片显示**手机号尾号 + 发起时间 + 警示文案**；输入 6 位码（人工自 PC 页转述）确认，或点拒绝——**拒绝（v3.1）= `POST /api/auth/login-confirmation/reject`：与 confirm 同门凭证校验（小程序全权会话）、目标 = 本人名下当前待确认事务、无需输码、原子置 VOIDED（拒绝即作废，与 PC 发起方主动取消的 CANCELLED 区分）、全审计；终态或不存在 → 无可拒绝项、不迁移状态**；确认码错 → 计失败（3 次即作废该事务，须重新走登录）；事务已终态（确认/过期/作废/取消）→ 界面显示终态并退出卡片。
- **时序不变量**（规格 §8a）：创建新确认事务时，同身份既有待确认事务自动作废，且**旧受限会话的撤销与旧事务作废在同一事务内（v3.1）**——旧 PC 尝试失败收口 = 等待页把轮询 401 呈现为「该确认已失效，请重新发起登录」（旧 PC 轮询先收到 401 而非读到作废终态；不要求读到 VOIDED，也不无限等待）；同身份至多一个待确认事务；并发确认仅一个成功；任一终态后旧码/旧尝试不可重放；同一身份 PC 登录尝试 5 次/小时限流（命中 → 429「尝试过于频繁，请稍后再试」，不与三种失败混淆）。

### 6.6 微信认证适配器：开发与真实验证步骤（v19：仅 MiniappSessionExchange，短信适配器不存在）

**`MiniappSessionExchange` 端口（`kernel.identity.port`，通道层实现）：**
- 开发态：`FakeMiniappSessionExchange`（mode=fake，默认）——确定性映射（code 形如 `dev:openid:xxx` 时直接透出 openid；其余 code 返回固定开发 openid）。用途：IT 断言与开发者工具免真实 AppID 快速联调（开发中间手段）。**页面要触达该规则必须经模拟身份面板（v3.1，见下）**——普通页面不产生 `dev:openid:` code，全部请求会落在同一固定开发 openid，无法完成多角色旅程。
- 真实态：mode=real + `WeChatMiniappSessionExchange`（`GET api.weixin.qq.com/sns/jscode2session?appid&secret&js_code&grant_type=authorization_code`，errcode≠0 → 置换失败 = 当次登录/绑定失败，统一「登录失败」不泄露细节）。
- 真实验证步骤（T16）：小程序注册完成（Q5）→ AppID/AppSecret 经环境变量注入 → 微信开发者工具导入 `miniapp/`（真实 AppID）→ 真机/工具内 `wx.login` 产生真实 code → 后端真实置换得到 openid → 同设备重登 openid 稳定 → 换绑/冲突场景用另一微信号验证分类。

**模拟身份选择（v3.1，fake 模式联调专用——`dev:openid:` 规则的页面入口）：**
- 小程序 `config.js` 增加 `fakeIdentity` 开关（默认 `false`，仅 fake 联调构建置 `true`）。
- `pages/index/index` 顶部「模拟身份」面板（仅 `fakeIdentity === true` 时渲染）：预置三个模拟身份 `sim-admin` / `sim-boss` / `sim-frontdesk`（列表可追加），显示当前选中项。
- 选择即写入本地存储（`loopbase_sim_identity`）并**清除既有会话存储**（`loopbase_token` 等——换人退干净，不得双身份并行持 token）。
- 此后登录/绑定提交的 code 不取 `wx.login`，而是 `dev:openid:<所选模拟标识>`（如 `dev:openid:sim-boss`）——后端 fake 适配器既有规则透出对应 openid。
- `mode=real` 或 `fakeIdentity=false`：面板不渲染、不接管 code（真实模式只接受真实微信授权）。
- 验收见 T7（面板机制）与 §10.2（三身份各自经页面完成旅程）。

**短信：不存在（v19 §3a 用户决策）**——无 `SmsSender` 端口、无 fake/logging/real 实现、无供应商 SDK、无验证码端点与配置键；原「真实短信验证」验收层整体删除。若未来需要手机号持有权验证，须先修订规格 §3a 并重评短信通道外部前置与限流契约（规格 §11 开放项），不在本切片预建任何接口。

## 7. 文件结构总览

```
backend/
  pom.xml
  docker-compose.yml                        # loopbase-pg（postgres:16-alpine，宿主 55432，独立 compose 项目名 loopbase）
  docker/init/01-create-test-db.sql         # 创建 loopbase_test 库
  README.md                                 # 运行/测试/联调说明
  src/main/resources/application.yml        # 数据源/Flyway/server.port=8090/loopbase.* 配置（密钥仅占位，实参走环境变量）
  src/main/resources/db/migration/V1__identity_tenancy.sql   # 9 表 + 部分唯一索引（T1）
  src/main/resources/static/                # PC 最小后台（login/tenants/roles/admins/adjudicate/audit.html + app.js + style.css）
  src/main/java/com/loopbase/
    platform/LoopBaseApplication.java       # 组合根：@SpringBootApplication + @MapperScan + 端口装配（wechat fake 默认）
    platform/WebConfig.java                 # 过滤器注册 + 精确免会话白名单（D19）
    kernel/identity/
      port/MiniappSessionExchange.java      # 端口（T5）——SmsSender 已删除（v19）
      domain/*.java                         # 枚举与 PO（随任务引入）
      mapper/*.java                         # MyBatis Plus mapper
      TokenGenerator.java                   # 令牌/确认码生成 + sha256（T2）
      SessionService.java                   # 签发/校验/续期/撤销/换发（T2/T9）
      IdentityService.java                  # 定位/建档/换手机号（T3/T12）
      CredentialService.java                # 凭证查询/解绑（T3/T14）
      PlatformAdminGrantService.java        # bootstrap/授予/停用（T4）
      BindingService.java                   # §5 绑定唯一顺序 v1 子集（T5）
      LoginConfirmationService.java         # §8a（T6）
      AdminAuditService.java                # append-only 审计 + 查询（T4/T13）
      InvitationService.java                # 邀请生成/消费/失效（T8/T9/T11/T12/T15）
      TenantService.java                    # 租户生命周期（T8/T11）
      RoleService.java                      # 角色物化/撤权/转让/有效角色（T9/T11）
      MergeService.java                     # 身份合并（T15）
      PlatformAlerts.java                   # 告警日志行（T5）
    channel/
      shared/AuthTokenFilter.java           # 四分类过滤器 + 精确白名单 + 受限约束（T2）
      shared/AdminGuard.java                # /api/admin/** 守卫（T4）
      shared/ApiError.java + GlobalExceptionHandler.java
      auth/MiniappAuthController.java       # 小程序会话/绑定（T5）
      auth/AuthController.java              # PC 管理员登录发起（T6）
      auth/SessionController.java           # me/我的商户/renew/logout/select-tenant/back-to-platform（T2/T9）
      auth/LoginConfirmationController.java # §8a 端点：pending/confirm/reject（小程序全权）/status/cancel/complete（受限）（T6，v3.1 六端点）
      auth/IdentityController.java          # 换手机号（T12）
      tenant/TenantRoleController.java      # 老板工作台：邀请/撤权（T9/T11）
      admin/AdminTenantController.java      # 租户级封闭清单操作（T8/T11）
      admin/AdminIdentityController.java    # 裁决/合并/授权（T4/T14/T15）
      admin/AdminAuditController.java       # 审计查询（T13）
      wechat/WeChatMiniappSessionExchange.java  # 真实 code2session（T5 骨架 / T16 验证）
      wechat/FakeMiniappSessionExchange.java    # 开发态实现（T5）
  src/test/resources/application.yml        # loopbase_test 库 + wechat fake 模式
  src/test/java/com/loopbase/
    architecture/ArchitectureWallTest.java  # ArchUnit（T0，含无 SMS 结构断言）
    AbstractPostgresIT.java                 # 门控 + 清库基类（T1；抽象基类——不进入门控预期集合，v3.1 复审修正）
    kernel/identity/*IT.java / channel/*IT.java
miniapp/                                    # 微信原生小程序（Windows 侧开发者工具直接打开）
  project.config.json / app.json
  config.js                                 # baseUrl（devtools: http://localhost:8090）+ fakeIdentity 开关（v3.1：模拟身份面板/代码接管，仅 fake 联调构建启用）
  utils/request.js                          # wx.request 封装（Bearer 注入/401 处理）
  pages/{index,tenants,workbench,staff,login-confirm,profile}/
scripts/
  backend-pg-tests.sh                       # PG 集成测试门控脚本（断言 *IT 合并 Tests run > 0）
  bootstrap-admin.sh                        # 一次性 bootstrap 调用（T4）
```

配置键（v19）：`loopbase.wechat.mode`（fake|real）、`loopbase.admin.bootstrap-phone`、`loopbase.session.ttl-hours`——**无 `loopbase.sms.mode`**。

每文件单一职责；服务类只做身份语义；端点只做翻译与响应；页面只做展示与调用。

---

## 8. 任务序列（按可运行路径组织，M0 → M5；v19 重排：原「验证码契约」与「真实短信」两任务删除，编号 0–17）

> 每任务八要素：目标与可见结果 / 规格依据 / 依赖与外部前置 / 模块页面文件 / 接口 / 数据约束与事务边界 / 验收（正例·失败·并发——**全部为未来验收要求**）/ 完成证据。接口均为示意（字段可随实现微调，语义不可）。

### M0 空库就绪

#### Task 0：环境核对落档与后端骨架（含内核墙）
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Sol（独立验收代理，非实现作者）
- **最终放行者**：Codex / Terra（验收代理，非产品经理、非实现作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 基础复审

- **目标与可见结果**：`mvn test` 在空业务下通过 ArchUnit 墙；`docker compose up -d` 起 loopbase-pg（55432）；应用可启动（空路由）。仓库新增 `backend/`、`scripts/`、`.gitignore`（target/、密钥文件）。
- **规格依据**：内核 §3（包根+矩阵+ArchUnit 两条通道层规则）、§10 技术栈；身份 §3a（无 SMS 结构不变量——ArchUnit 承载）。
- **依赖与外部前置**：无（纯本地）。环境事实已核对（§11）：Java 17.0.20 ✓、Maven 3.8.7 ✓、Docker 29.3.0 ✓、**8080 被 shopcove-backend 占用 → 用 8090**、55432 空闲。
- **模块/文件**：`backend/pom.xml`、`docker-compose.yml`、`docker/init/01-create-test-db.sql`、`platform/LoopBaseApplication.java`、`platform/WebConfig.java`（占位）、`application.yml`（端口 8090、PG 数据源、`loopbase.wechat.mode=fake`、`loopbase.admin.bootstrap-phone` 空占位、`loopbase.session.ttl-hours=12`——**无 sms 配置键**）、`ArchitectureWallTest.java`、`scripts/backend-pg-tests.sh`。
- **接口**：无业务端点。ArchUnit 规则：kernel 不依赖 channel/assistant/pack/platform；channel 不依赖 assistant、不依赖 `channel.conversation..`（包尚不存在，规则先立）；**无 SMS 结构断言**：`com.loopbase` 下不存在名为 `SmsSender`/`SmsCodeService` 的类、`channel.sms` 包不存在、pom 无短信 SDK 依赖。
- **数据约束与事务边界**：compose 项目名 `loopbase`、容器 `loopbase-pg`、卷 `loopbase_pgdata`——与运行中的 shopcove-* 容器完全隔离；两库 `loopbase`、`loopbase_test`。
- **验收要求**：① `mvn test` 通过且输出显示 Tests run ≥ 1；② `docker compose up -d` 后 `psql`（经 55432）可连两库；③ 故意在 kernel 类 import channel → ArchUnit 失败（验证墙真的拦）；④ `scripts/backend-pg-tests.sh` 在无 PG 时明确失败退出（防静默跳过）；⑤ **门控自验（v3.1 复审修正）**——预期集合排除抽象基类与辅助类：抽象 `*IT` 基类存在（T1 起即 `AbstractPostgresIT`）时脚本正常通过（基类不计为预期测试类、不要求独立执行报告）；人为使任一具体 `*IT` 缺失或全部跳过 → 脚本明确失败退出。
- **完成证据**：commit；`mvn test` 输出（含测试计数）；compose ps 截图/文本；ArchUnit 反例的失败输出。
- **步骤**：`- [x]` 骨架与配置 → `- [x]` ArchUnit 墙（正例+反例+无 SMS 结构断言）→ `- [x]` compose 与测试脚本 → `- [x]` mvn test 全绿 → `- [x]` commit。

#### Task 1：数据库基线与身份切片 9 表
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Sol（独立验收代理，非实现作者）
- **最终放行者**：Codex / Terra（验收代理，非产品经理、非实现作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 基础复审

- **目标与可见结果**：Flyway 迁移建出 §9（v19）的 9 表与全部部分唯一索引；`loopbase_test` 库可重复迁移/清库。
- **规格依据**：身份 §9 全部（v19：sms_code 删除、invitation 收录并含 `(租户, 手机号)` PENDING 唯一、session 受限标记会话级、identity 无身份级受限标记；v12/v13 并发载体、v16 手机号部分唯一索引）。
- **依赖**：T0。
- **模块/文件**：`V1__identity_tenancy.sql`、`AbstractPostgresIT.java`、各表 PO/枚举骨架（domain）。
- **接口**：（表清单见 §3.1；关键字段）`identity(id, phone, status ACTIVE/MERGED, created_at)`——**无 pending_confirmation（v19）**；`wechat_credential(id, identity_id, application MINIAPP/OFFICE_ACCOUNT, openid, unionid null, status ACTIVE/UNBOUND, bound_at, unbound_at)`；`tenant(id, name, business_type, status ACTIVE/DISABLED, version, created_at, disabled_at)`；`role(id, identity_id, tenant_id, role_type OWNER/FRONTDESK/MEMBER, status ACTIVE/DISABLED, version, created_at, disabled_at)`；`invitation(tenant_id, phone, role_type, status PENDING/CONSUMED/INVALIDATED, invalidate_reason REVOKED/MERGED/PHONE_CHANGED/ROLE_CONFLICT, created_by_identity_id, created_at, consumed_at, consumed_by_identity_id, invalidated_at)`；`platform_admin_grant(id, grantee_identity_id, grantor_kind NATURAL_IDENTITY/SYSTEM_BOOTSTRAP, grantor_identity_id null, status ACTIVE/REVOKED, granted_at, revoked_at)`；`login_confirmation(id, admin_identity_id, expected_wechat_credential_id, pc_attempt_id, code_hash, expires_at, fail_count, status PENDING/CONFIRMED/EXPIRED/CANCELLED/VOIDED, created_at, confirmed_at)`；`session(id, token_hash, identity_id, kind, restricted, tenant_id null, role_type null, role_version, tenant_version, channel PC/MINIAPP, expires_at, revoked, revoked_at, created_at)`；`admin_audit(id, operator_kind IDENTITY/SYSTEM_BOOTSTRAP, operator_identity_id null, scope TENANT/PLATFORM, op_code, target_tenant_id null, affected_tenant_ids null, target_identity_id null, params_summary, evidence_type null, evidence_description null, created_at)`（append-only）。
- **数据约束（关键 SQL，逐条承重）**：
  ```sql
  CREATE UNIQUE INDEX uk_identity_phone_active ON identity(phone) WHERE status <> 'MERGED';          -- v16 手机号释放
  CREATE UNIQUE INDEX uk_credential_identity_app_active ON wechat_credential(identity_id, application) WHERE status = 'ACTIVE';  -- v12 同应用单 active，⑦ 并发载体
  CREATE UNIQUE INDEX uk_credential_app_openid_active ON wechat_credential(application, openid) WHERE status = 'ACTIVE';        -- v13 ⑤ 并发载体
  CREATE UNIQUE INDEX uk_role_identity_tenant_role_active ON role(identity_id, tenant_id, role_type) WHERE status = 'ACTIVE';
  CREATE UNIQUE INDEX uk_grant_grantee_active ON platform_admin_grant(grantee_identity_id) WHERE status = 'ACTIVE';
  CREATE UNIQUE INDEX uk_invitation_tenant_phone_pending ON invitation(tenant_id, phone) WHERE status = 'PENDING';               -- v19 (租户,手机号) 至多一条待消费
  ALTER TABLE platform_admin_grant ADD CONSTRAINT ck_grant_grantor CHECK (
    (grantor_kind = 'SYSTEM_BOOTSTRAP' AND grantor_identity_id IS NULL)
    OR (grantor_kind = 'NATURAL_IDENTITY' AND grantor_identity_id IS NOT NULL));                     -- v7 表示空间分离
  COMMENT ON COLUMN tenant.version IS '停用递增（§8 v4/§9）；启用不递增——停用已撤销全部会话';
  ```
- **验收要求**：迁移在空库可重放（flyway clean→migrate 幂等）；两个凭证明文冲突场景直接违反部分唯一索引被库拒绝（手工 SQL 反例）；MERGED 身份的手机号可被新身份占用（部分唯一索引行为断言）；同一 `(租户, 手机号)` 第二条 PENDING 邀请被唯一索引拒绝。
- **完成证据**：迁移文件 + IT（迁移后断言表/索引存在）绿、测试计数输出。
- **步骤**：`- [x]` DDL → `- [x]` IT 基类（门控+清库 FK 安全序）→ `- [x]` 迁移断言 IT → `- [x]` commit。

### M1 空库 → 管理员绑定与 PC 登录（第一条端到端路径，v19：全程无验证码）

#### Task 2：会话服务与请求四分类过滤器（含精确白名单）
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Astra（独立验收代理，非实现/修复作者）
- **最终放行者**：Codex / Astra（验收代理，非产品经理、非实现/修复作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 独立复审

- **目标与可见结果**：白名单外一切路径无会话即 401；四类会话（§6.2）签发/校验/续期/撤销可用；受限会话被过滤器约束在三个端点；免会话白名单精确到 method+path（D19）。
- **规格依据**：身份 §1a（四分类）、§2（两类会话）、§8（会话过期与撤销、失效不可续、受限会话级）；本轮 §6.2/6.3/D19。
- **依赖**：T1。
- **模块/文件**：`SessionService.java`、`channel/shared/AuthTokenFilter.java`、`ApiError`/`GlobalExceptionHandler`、`channel/auth/SessionController.java`（me/renew/logout 部分）、`TokenGenerator.java`。
- **接口**：过滤器从 `Authorization: Bearer` 解析 → 注入请求属性（身份/会话/租户上下文）；**免会话白名单（穷举，D19）**：
  ```
  POST /api/auth/miniapp/session      // wx.login code → 会话/UNBOUND
  POST /api/auth/miniapp/bind         // 首次绑定（code + 手机号声明）
  POST /api/auth/login/pc             // PC 管理员登录发起（手机号声明）
  POST /api/admin/bootstrap           // 一次性部署动作
  GET  /（静态资源：PC 页面与 JS/CSS）
  ```
  `GET /api/me`（任意有效会话）→ 会话形态/身份尾号；`POST /api/session/renew` → 延展或 401；`POST /api/session/logout` → 撤销本会话。登录确认六端点不在白名单（v3.1）：pending/confirm/reject 需小程序全权会话、status/cancel/complete 需受限会话（T6 落地端点，T2 先立过滤器规则）。
- **数据约束与事务边界**：校验序 = 撤销 → 过期 → 身份状态 → kind 校验（§6.2 表）；TENANT 会话校验含 role/tenant 双版本相等；续期延展在同一 UPDATE 内以「当前仍有效」为条件（CAS，规格 §8 失效不可续）。
- **验收要求**：白名单外无会话 401；**白名单外的方法变体（如 GET /api/auth/login/pc）同样 401（method+path 精确匹配断言）**；受限会话访问非确认端点 403；TENANT 会话跨租户参数被租户上下文拒绝（为 T9/T11 的隔离断言打底）；renew 对已撤销/版本不符会话 401；身份置 MERGED 后其全部会话立即失效（为 T15 打底）；白名单常量单测断言无通配符。
- **完成证据**：过滤器 IT 绿 + 计数输出。
- **步骤**：`- [x]` 会话服务与过滤器+白名单常量 → `- [x]` me/renew/logout → `- [x]` 四分类 IT → `- [x]` commit。

#### Task 3：身份与凭证内核服务（基座）
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Astra（独立验收代理，非实现/修复作者）
- **最终放行者**：Codex / Astra（验收代理，非产品经理、非实现/修复作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 独立复审

- **目标与可见结果**：`locateActiveByPhone` / `locateOrCreateByPhone` / 凭证查询（按身份+应用 / 按应用+openid）可用，供绑定与登录分类。
- **规格依据**：身份 §2 第二层（手机号定位并入非「已合并」既有身份；已合并号码 = 新建身份——v17/v19 口径）、§9 凭证不变量。
- **依赖**：T1。
- **模块/文件**：`IdentityService.java`、`CredentialService.java`（查询部分）。
- **接口**：`locateActiveByPhone(phone)`（条件 `status <> 'MERGED'`，与 `uk_identity_phone_active` 同口径）；`locateOrCreateByPhone(phone)`（并发同号建档仅一个身份——由部分唯一索引承载，冲突侧重查并入）；`findActiveByIdentityAndApp(identityId, MINIAPP)`、`findActiveByAppAndOpenid(MINIAPP, openid)`。
- **数据约束与事务边界**：同号并发建档 = 索引冲突 → 单事务内重查并入（不报错给用户）；身份状态校验统一走 ②（MERGED 早于一切；定位口径使手机号路径结构性满足，D6）。
- **验收要求**：并发两个 `locateOrCreateByPhone` 同号 → 同一身份；MERGED 号码定位返回空（→ 新建身份）。
- **完成证据**：IT 绿 + 计数输出。
- **步骤**：`- [x]` 服务与查询 → `- [x]` 并发 IT → `- [x]` commit。

#### Task 4：管理员授权域（bootstrap / 授予 / 停用）与管理守卫
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Sol（独立验收代理，非实现作者）
- **最终放行者**：Codex / Terra（验收代理，非产品经理、非实现作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 阶段复审

- **目标与可见结果**：空库可 bootstrap 出首位管理员；管理员可授予/停用他人 grant；「至少一名在位」与并发互停成立；`/api/admin/**` 由 AdminGuard 保护。
- **规格依据**：身份 §8 ②（bootstrap 全部 v5–v8 冻结项；v19 绑定准入与 grant 脱钩）、§8 v9（单一权威源）、§4a 平台级第 3 项、§10（bootstrap 断言组）。
- **依赖**：T1/T3；审计基座随本任务引入（bootstrap/授予/停用即有审计行）。
- **模块/文件**：`PlatformAdminGrantService.java`、`channel/shared/AdminGuard.java`、`channel/admin/AdminIdentityController.java`（bootstrap/grants/revoke 端点）、`AdminAuditService.java`（append-only 基座 + op_code 枚举）、`scripts/bootstrap-admin.sh`。
- **接口**：
  - `POST /api/admin/bootstrap`（免会话白名单成员，D19；一次性）：读配置 `loopbase.admin.bootstrap-phone`，`locateOrCreateByPhone` → 写首条 grant（授予人 = SYSTEM_BOOTSTRAP）。表非空 → 永久拒绝；配置手机号与库中已有身份无关（不校验存在性——信任根即配置）。
  - `POST /api/admin/grants {phone}`（PLATFORM_ADMIN）：`locateOrCreateByPhone` 物化/复用身份 + 写 grant（授予人 = 当前管理员身份）——被授予身份可无凭证（可认领状态，§3a）。
  - `POST /api/admin/grants/{id}/revoke`（PLATFORM_ADMIN）：停用 grant + 主动撤销该身份平台会话。
  - AdminGuard：`/api/admin/**` 要求 PLATFORM_ADMIN kind 且 active grant 动态成立（bootstrap 端点例外白名单）。
- **数据约束与事务边界**：**bootstrap 与停用共用 grant 域串行化**：事务首句 `SELECT pg_advisory_xact_lock(920501)`；bootstrap = 锁内「表空检查 + 写入」单事务（并发至多一个成功，规格 §8 v7）；停用 = 锁内「active 计数 >1 校验 + 置 REVOKED + 撤会话」单事务（并发互停至多一个提交，规格 §8 v8）；`ck_grant_grantor` 承载表示空间分离。
- **验收要求（§10「管理员绑定与登录确认」前半 + 「单一权威源」）**：表空 bootstrap 成功且授予人 = system-bootstrap；表非空再执行 → 永久拒绝；**并发 bootstrap 至多一个成功**；停用最后一名在位管理员 → 拒绝；**仅剩两名 active 时并发互停 → 至多一个提交**；bootstrap 后只产生 grant 行、无任何 role 行；直接构造的平台管理员 role 行不授予任何权限（守卫只认 grant）；授予新管理员 → 平台级审计行（含受影响租户清单 = 其全部商户角色所在租户）。
- **完成证据**：IT 绿（并发用例双线程/CountDownLatch）+ 计数输出；bootstrap 脚本落盘。
- **步骤**：`- [x]` 审计基座 + op_code 枚举 → `- [x]` bootstrap（含并发 IT）→ `- [x]` 授予/停用 + 互停 IT → `- [x]` AdminGuard + IT → `- [x]` commit。

#### Task 5：小程序会话与绑定流（v1 子集）
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Sol（独立验收代理，非实现作者）
- **最终放行者**：Codex / Terra（验收代理，非产品经理、非实现作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 认证路径复审

- **目标与可见结果**：小程序 `wx.login` 换会话；未绑定者经手机号声明完成 FIRST_BIND 绑定；已绑定 NO_CHANGE 登录（不要求手机号）；OPENID_CONFLICT / REPLACE 统一拒绝。绑定/登录成功即入「我的商户」流（商户部分 T9，本任务先返回会话与角色概要）。
- **规格依据**：身份 §5 绑定唯一顺序（v19：② 冻结+MERGED、③ 手机号声明、④ 五条规则、⑤ 并发载体、⑦ 单一提交点 + v12 调用方鉴权）、§3 各端登录（小程序行）、§3a 认领边界、§10 绑定顺序安全/基础绑定放行/认领边界断言组。
- **依赖**：T2/T3；Fake 适配器（真实适配器代码同任务落位、mode 配置切换，真实验证在 T16）。
- **模块/文件**：`kernel/identity/port/MiniappSessionExchange.java`、`channel/wechat/FakeMiniappSessionExchange.java`、`channel/wechat/WeChatMiniappSessionExchange.java`、`BindingService.java`、`InvitationService` 消费部分（本任务先落服务签名与调用点，生成在 T8——消费 IT 以服务直调构造 PENDING 邀请行）、`PlatformAlerts.java`、`channel/auth/MiniappAuthController.java`。
- **接口**：
  ```
  POST /api/auth/miniapp/session {code}         → 200 {token, kind, restricted:false, merchants:[…概要]}
       openid 已绑定（NO_CHANGE）→ 签发会话（D2 v3.1：无 active grant → PLATFORM，**无论有无商户角色**——
                                    角色已在位的老板/前台重登同样先拿平台会话；有 active grant → PLATFORM_ADMIN，§8 ②）
                                    并消费该身份手机号上的 PENDING 邀请（重新入职路径，D5②）
       未绑定 → 403 {code:"UNBOUND"}             → 客户端转绑定表单
  POST /api/auth/miniapp/bind {code, phone}     → 200 {token, kind, …}   // 单请求单事务，§6.4 伪代码；kind 同上（无 active grant → PLATFORM 无论有无商户角色；有 → PLATFORM_ADMIN）
       分类拒绝（OPENID_CONFLICT / REPLACE / ADD）→ 400 统一「绑定未完成，请联系平台管理员」
  ```
- **数据约束与事务边界**：§6.4 伪代码（v19）——③ 无兑换动作（手机号声明即定位）；④ 消费语义按 §6.1（永不复活/ROLE_CONFLICT/绑定继续）；⑦ 单一提交点；**身份行锁（v3.1，§5 协议）——定位后先 `SELECT … FOR UPDATE` 锁 identity 行、锁内重验 status ≠ MERGED 再分类写入，与 T15 合并（id 升序锁双方）落在同一协议上**。
- **验收要求（§10 适用子组，全部未来验收要求）**：**基础绑定放行正例**——无邀请、无角色的自然人（fake openid + 新手机号）绑定成功、获 PLATFORM 普通会话、零角色产生；**认领边界正例**——无凭证身份（如被授予 grant/预授予角色的手机号）由知道该号的第二人 fake openid 首绑 → 认领成功、预授予角色/grant 权限随之生效（接受边界，断言行为如实发生，§3a）；**初始会话路径正例（v3.1）**——构造「身份持 OWNER/FRONTDESK active 角色、无 grant」（角色行直插，T8 语义预演）首绑/重登 → 得 **PLATFORM**（不因角色已在位直接签发 TENANT）、我的商户含该租户、须经 select-tenant 才换发 TENANT；构造「身份兼 active grant 与 active 商户角色」登录 → 得 **PLATFORM_ADMIN**（grant 优先）且 me/tenants 仍返回本人商户；另一微信（新 openid）声明已绑定手机号 → REPLACE 拒绝、凭证零变化、不签发会话；openid 已属其他身份 → OPENID_CONFLICT 拒绝转人工；**同一 openid 并发绑定两个不同身份（两笔 FIRST_BIND）→ 仅一笔提交**（`uk_credential_app_openid_active` 冲突侧拒绝、凭证零变化）；**同一身份并发两笔同应用绑定 → 仅一笔提交**（`uk_credential_identity_app_active`）；MERGED 分支防御性拒绝（单测构造 classify 输入，D6）；NO_CHANGE 登录换设备（同 identity 新 openid）→ REPLACE 拒绝（v1 出口）；**NO_CHANGE 登录不要求手机号**（请求体仅 code）；首次绑定 → PlatformAlerts 告警日志行断言（**无短信**——无发送调用可断言：端口不存在）；多端合并：同手机号声明仅小程序路径 → 同一身份。
- **完成证据**：IT 绿 + 计数输出；真实适配器代码落位（mode=real 分支）。
- **步骤**：`- [x]` 端口 + 两实现 → `- [x]` 绑定服务与分类 + 消费钩子 → `- [x]` 并发/防探测/认领边界 IT → `- [x]` commit。

#### Task 6：登录确认与 PC 管理员登录（§8a v19 + 受限会话）
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Sol（独立验收代理，非实现作者）
- **最终放行者**：Codex / Terra（验收代理，非产品经理、非实现作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra §8a 复审

- **目标与可见结果**：管理员 PC 仅凭手机号发起 → 受限会话 + 确认码；小程序确认页放行；PC 换发全权会话。路径 A 后端全通。
- **规格依据**：身份 §8 ①②（v19：受限会话级、管理员小程序登录确认）、§8a 全文（v19：发起仅手机号声明、统一拒绝文案、四项等值校验为唯一放行门）、§10（登录确认断言组、二次放号断言组）。
- **依赖**：T2/T4/T5。
- **模块/文件**：`LoginConfirmationService.java`、`channel/auth/AuthController.java`、`channel/auth/LoginConfirmationController.java`、`AdminAuditService`（确认事务全量审计：发起/确认/拒绝[v3.1]/过期/取消/作废）。
- **接口**：
  ```
  POST /api/auth/login/pc {phone}  → 200 {token(受限), attemptId, confirmCode(明文仅此一次), phoneTail, expiresAt}
       统一拒绝（身份不存在 / 无 active grant / 无 active 小程序凭证）→ 401「登录失败：请确认手机号正确且已完成小程序绑定」
       发起限流：同一身份 5 次/小时 → 429「尝试过于频繁，请稍后再试」
  GET  /api/auth/login-confirmation/pending   （小程序全权会话）→ 待确认事务卡片（尾号+时间）
  POST /api/auth/login-confirmation/confirm   （小程序全权会话）{code} → 四项等值校验（§8a v10）
  POST /api/auth/login-confirmation/reject    （小程序全权会话，v3.1）→ 本人名下当前 PENDING 事务原子置 VOIDED
       （拒绝即作废——与 PC 发起方 cancel 的 CANCELLED 区分；无需输码；全审计；终态/不存在 → 无可拒绝项不迁移）
  GET  /api/auth/login-confirmation/status?attemptId=   （受限会话）→ {status, expiresAt}
  POST /api/auth/login-confirmation/cancel    （受限会话）→ 取消本次尝试
  POST /api/auth/login-confirmation/complete  （受限会话）{attemptId} → 换发 PLATFORM_ADMIN 全权会话
  ```
- **数据约束与事务边界**：`login_confirmation` 冻结 (admin 身份, expected_wechat_credential_id, pc_attempt_id 随机不可预测) 三元组 + 码哈希 + 5 分钟有效；**发起事务**：三查通过才创建 + 撤该身份既有受限会话（单一在途尝试）+ 旧待确认事务置 VOIDED——**旧受限会话撤销与旧事务作废在同一事务内（v3.1）**，旧 PC 轮询 401 由等待页收口为「该确认已失效」（§6.5，不承诺读到 VOIDED）；**确认事务**：小程序会话 openid → active credential，四项同时校验（credential.id == expected ∧ credential.identity_id == 管理员身份 ∧ application == MINIAPP ∧ 状态 == PENDING）才原子置 CONFIRMED——并发仅一个成功；码错 3 次 → VOIDED；到期由查询时惰性判定 EXPIRED（无后台任务）；**拒绝事务（v3.1）**：小程序全权会话定位本人名下当前 PENDING 事务 → 单事务原子置 VOIDED + 审计留痕（拒绝入作废态留痕）；此时发起方受限会话仍有效，PC 轮询可读到 VOIDED 终态；终态/不存在 → 幂等无可拒绝项（不迁移状态）；**受限 = 会话行级标记**（签发受限会话即置位；complete 换发新全权会话并撤销受限会话）。
- **验收要求（§8a/§10 逐项）**：三种发起失败（未注册/无 grant/无小程序凭证）→ **同一文案同一状态码（防枚举断言）**；fresh bootstrap 管理员未绑定时发起 → 拒绝（强制绑定端成立）；用目标管理员的小程序凭证 + 正确码 → 成功；正确码 + 其他身份小程序凭证 / 同身份服务号凭证（凭证行直插模拟，v1 不可产生）/ 已解绑凭证 → 全部拒绝；确认 A 尝试不放行 B 尝试；过期、并发消费唯一成功、旧码重放，逐项断言；**新发起替代旧尝试（v3.1）**——新发起在同一事务内作废旧事务并撤销旧受限会话，旧 PC 轮询得 401（等待页收口为失效提示，§6.5）；**小程序拒绝（v3.1）**——正确凭证拒绝当前 PENDING 事务 → 置 VOIDED + 审计留痕、发起方受限会话仍有效且轮询可读到 VOIDED 终态、PC 等待页呈现「该确认已失效」；无 PENDING/已终态 → 幂等无可拒绝项；受限会话调 reject → 403；审计五态全量（拒绝入作废留痕）；受限会话只能访问 status/cancel/complete；**换端重登不受旧受限会话影响**（受限会话级断言：受限签发后该身份另端全权登录正常，旧受限会话权限面不变直至收口）。
- **完成证据**：IT 绿 + 计数输出；`curl` 冒烟脚本（开发中间手段）演示路径 A 后端全通。
- **步骤**：`- [x]` 确认事务服务 + 审计 → `- [x]` PC 登录发起（三查+防枚举+限流）→ `- [x]` confirm/complete + 换发 → `- [x]` §8a 断言组 IT → `- [x]` commit。

#### Task 7：M1 页面——小程序登录/绑定页、登录确认页；PC 登录页
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Sol（独立验收代理，非实现作者）
- **最终放行者**：Codex / Terra（验收代理，非产品经理、非实现作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 页面路径复审

- **目标与可见结果**：**路径 A 在页面层走通**：空库 → bootstrap → 管理员在微信开发者工具完成绑定（手机号声明表单）→ PC 页输入手机号发起、看到确认码、小程序确认、PC 自动进后台首页（此时为占位导航）。
- **规格依据**：身份 §3（管理员小程序=绑定端+确认器）、§8a；本轮 §6.5（双端等待/过期/作废页面行为）。
- **依赖**：T5/T6（后端）；开发者工具（Windows 侧打开 `miniapp/`，`config.js` baseUrl=http://localhost:8090，勾选「不校验合法域名」）。
- **模块/文件**：`miniapp/pages/index/`、`miniapp/pages/login-confirm/`、`miniapp/utils/request.js`、`miniapp/config.js`、`static/login.html` + `static/app.js`（fetch 封装、token 存取、轮询）。
- **接口（页面行为）**：index 页顶部**模拟身份面板（v3.1，§6.6——仅 `config.js` `fakeIdentity=true` 时渲染：预置 sim-admin/sim-boss/sim-frontdesk，选择即写存储并清除既有会话存储，此后登录/绑定 code = `dev:openid:<所选>`；real 模式不渲染、不接管 code）**；index 页状态机 = 自动登录 → UNBOUND → 绑定表单（**仅手机号**，提交时重新 wx.login——fakeIdentity 模式下取 `dev:openid:<所选>`）→ 成功跳商户页（T10 前为占位）→ 绑定失败统一提示；login-confirm 页 = 拉取待确认卡片（尾号+时间+警示）→ 输码确认 / 点拒绝（reject 端点，v3.1）→ 终态反馈；login.html = 手机号输入 → 发起（统一失败文案）→ 受限态（确认码大字展示 + 倒计时 + 2–3s 轮询）→ 确认成功自动 complete → 跳 tenants.html（占位）；过期/作废态按 §6.5 文案。
- **数据约束与事务边界**：无新增（纯页面）；token 经 request 封装注入；401 统一跳登录——**唯一例外（v3.1）：login.html 等待页的轮询 401 = 失效信号**（新发起已在同事务撤销旧受限会话）→ 呈现「该确认已失效，请重新发起登录」+ 重新发起按钮，不跳通用登录页、不继续轮询。
- **验收要求（联调清单，人工+可脚本化）**：路径 A 全程页面走通；错误确认码/过期/作废各态页面表现正确；确认码错误 3 次事务作废后 PC 显示「该确认已失效」；未注册手机号发起 → 统一失败文案（页面不区分原因）；**模拟身份面板（v3.1）**——fake 联调构建下面板可见，选择 `sim-boss` 后完成登录/绑定，后端收到的 openid 即 `sim-boss`（Fake 适配器透出）；切换为 `sim-admin` 后旧会话存储已清除（不双身份并行持 token）；`fakeIdentity=false` 时面板不渲染、code 走 `wx.login` 正常路径；**小程序拒绝后 PC 收口（v3.1）**——小程序点拒绝 → PC 等待页轮询读到作废 → 显示「该确认已失效，请重新发起登录」；**新发起替代旧尝试后旧 PC 收口（v3.1）**——旧 PC 保持轮询、另一 PC 对同一管理员手机号重新发起 → 旧 PC 轮询收到 401 → 显示「该确认已失效」（非跳登录页、非继续等待）。
- **完成证据**：状态、提交和结论写入 `notes/implementation-progress.md`；联调步骤、截图或文字实录作为 `notes/` 附件并由主记录链接；commit。
- **步骤**：`- [x]` request/config 基建 → `- [x]` index 页（手机号表单）→ `- [x]` login-confirm 页 → `- [x]` login.html → `- [ ]` 路径 A 联调实录（待微信开发者工具/真机）→ `- [x]` commit。

### M2 开诊所 → 老板登录 → 邀请前台 → 前台角色（第二条路径）

#### Task 8：租户开通（OWNER 角色直接物化）与邀请生成服务
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Sol（独立验收代理，非实现作者）
- **最终放行者**：Codex / Terra（验收代理，非产品经理、非实现作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 阶段复审

- **目标与可见结果**：管理员 PC 端可开通租户（= tenant + **OWNER active 角色行直接物化** + 审计，D17）；老板手机号对应的身份定位或创建（无凭证 = 可认领状态）；邀请生成服务可用（仅老板、FRONTDESK、`(租户, 手机号)` 唯一——服务层 IT 直调，端点随 T9 挂租户会话）。老板手机号收到「被开通」的事实由线下通知（无短信——v19 全平台无短信）。
- **规格依据**：身份 §4.1–4.2（开通 v1 唯一路径；开租户=录老板手机号+绑定老板角色[管理员显式授予，不依赖邀请]）、§4 邀请生命周期（生成）、§4a（租户级操作显式 target tenant + 审计）、§3a（预授予可认领边界）。
- **依赖**：T4（AdminGuard/审计）。
- **模块/文件**：`TenantService.java`、`InvitationService.java`（生成部分）、`RoleService.java`（物化接口）、`channel/admin/AdminTenantController.java`。
- **接口**：`POST /api/admin/tenants {name, businessType, ownerPhone}`（PLATFORM_ADMIN）→ 201 {tenantId}；`GET /api/admin/tenants`（列表：名称/业态/状态/版本）。开租户单事务 = `locateOrCreateByPhone(ownerPhone)` + 建 tenant（version=0, ACTIVE）+ **物化 OWNER active 角色行** + 审计（TENANT_CREATE，target_tenant_id）。「开租户」不执行启用语义（§10）。
- **数据约束与事务边界**：四写一事务；租户名不设唯一（小微场景重名合法）；businessType 现阶段仅作标注（业态包属后续步骤，不做任何业态分发）。邀请生成服务：仅 OWNER 且 active（调用方上下文校验）、本人租户、role_type 仅 FRONTDESK；`(租户, 手机号)` PENDING 已存在 → 拒绝（唯一索引承载，提示「已有待消费邀请」）。
- **验收要求**：开通后老板手机号有身份行（无凭证——可认领状态，§3a）+ **OWNER active 角色已在位**（老板首次绑定无需消费任何邀请，断言 invitation 表无行）；审计行完整；非管理员会话调用 → 403；无显式 target（路径参数缺失）→ 拒绝；重复开通同老板手机号至另一租户 → 两个租户各一条 OWNER active 行（uk_role 索引含 tenant_id 不冲突）；邀请生成（服务直调 IT）：非 OWNER 上下文 → 拒绝；`(租户, 手机号)` PENDING 重复 → 唯一索引拒绝。
- **完成证据**：IT 绿 + 计数输出。
- **步骤**：`- [x]` 开租户服务（含 OWNER 物化）→ `- [x]` 邀请生成服务 → `- [x]` IT → `- [x]` commit。

#### Task 9：邀请消费、角色物化、租户会话与商户切换
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Sol（独立验收代理，非实现作者）
- **最终放行者**：Codex / Terra（验收代理，非产品经理、非实现作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 切换路径复审

- **目标与可见结果**：前台绑定或登录后自动获得角色（邀请消费，§6.1 语义）；「我的商户」列表与 select-tenant 换发租户会话可用；**back-to-platform 切换回路可用（D18）**；老板可邀请前台。
- **规格依据**：身份 §4.2–4.3、§4 邀请生命周期（消费/ROLE_CONFLICT）、§2 规则 4（门户选择）、§10（多租户隔离、平台级会话边界、邀请生命周期断言组、商户切换断言组）。
- **依赖**：T5（绑定/登录事务消费钩子已在位）、T2、T8。
- **模块/文件**：`RoleService.java`（物化/activeMerchantRoles）、`InvitationService`（消费收口）、`channel/auth/SessionController` 扩展（`GET /api/me/tenants`、`POST /api/session/select-tenant`、`POST /api/session/back-to-platform`）、`channel/tenant/TenantRoleController.java`（`POST /api/tenant/staff/invite`）。
- **接口**：
  ```
  GET  /api/me/tenants                         （PLATFORM 或 PLATFORM_ADMIN 会话，v3.1）→ [{tenantId, name, roleType}]   // 仅 active role ∧ active tenant
  POST /api/session/select-tenant {tenantId}   （PLATFORM 或 PLATFORM_ADMIN 会话，v3.1——管理员兼商户角色同路进入本人商户）→ 换发 TENANT 会话（旧平台会话撤销——轮换；TENANT 唯一入口）
  POST /api/session/back-to-platform           （TENANT 会话）→ 撤销租户会话 + 换发平台会话（D18 对称轮换；**目标按 grant 动态判定（v3.1）：无 active grant → PLATFORM；有 → PLATFORM_ADMIN**）
  POST /api/tenant/staff/invite {phone}        （TENANT 会话 ∧ roleType=OWNER）→ FRONTDESK 邀请行
  ```
- **数据约束与事务边界**：消费 = 全权会话签发事务内（D5 两处，T5 已挂钩）；物化语义按 §6.1（幂等跳过 / 永不复活 / ROLE_CONFLICT）；select-tenant 与 back-to-platform = 撤旧签新单事务（轮换全落撤销记录）；邀请生成限 OWNER（前台 403）。
- **验收要求**：前台被邀请后首次绑定（FIRST_BIND）→ 同事务物化 FRONTDESK 新 active 行；已有凭证的前台被邀请后**下一次登录**（NO_CHANGE）→ 物化；**已有前台角色再被邀请 → 消费幂等跳过（不复活、不新行）**；**老板身份被邀请为前台 → 互斥冲突：不产生角色、邀请失效留痕 ROLE_CONFLICT、绑定流程继续**；**同一 `(租户, 手机号)` 重复邀请 → 唯一索引拒绝**；平台普通会话访问任何业务端点 → 拒绝（只有我的商户列表）；我的商户不含 DISABLED 租户/停用角色；跨租户参数（拿 A 租户会话访问 B 租户资源）→ 拒绝；前台调用 invite → 403；**商户切换（D18 验收）**：同一用户进商户A → back-to-platform → 进商户B 全程无需退出微信重新绑定；A 会话在进入 B 时已撤销（旧 token 访问 A 数据 → 401）；平台级→租户级→平台级轮换全部落撤销记录；**初始会话路径正例（v3.1）**——① 角色已在位的老板/前台首绑或登录 → 一律先得 PLATFORM（不因单商户/角色已在位在登录事务直接签发 TENANT），单商户身份登录后经同一 select-tenant 自动换发进入（与多商户同路）；② 兼 active grant 与 active 商户角色：PLATFORM_ADMIN 会话调 me/tenants 与 select-tenant → 正常进入本人商户、换发 TENANT 后 grant 行不变，从商户 back-to-platform → 重获 PLATFORM_ADMIN（grant 不因进入商户失效）；③ 无 grant 多商户身份 back-to-platform → 换发 PLATFORM。
- **完成证据**：IT 绿 + 计数输出。
- **步骤**：`- [ ]` 角色物化与消费收口 → `- [ ]` 我的商户/select-tenant/back-to-platform → `- [ ]` 邀请端点 → `- [ ]` IT（含切换回路）→ `- [ ]` commit。

#### Task 10：M2 页面——小程序商户选择/工作台/员工管理；PC 租户页
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Sol（独立验收代理，非实现作者）
- **最终放行者**：Codex / Terra（验收代理，非产品经理、非实现作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 页面路径复审

- **目标与可见结果**：**路径 B 在页面层走通**：管理员 PC 开通诊所（老板手机号）→ 老板小程序绑定 → 直进工作台 → 邀请前台 → 前台小程序绑定 → 以「前台」角色进工作台；**工作台「返回商户选择」入口可用（D18）**。
- **规格依据**：身份 §3 矩阵（老板主操作端/前台日常操作端）、§4；本轮 §2.1 页面定义。
- **依赖**：T7/T8/T9。
- **模块/文件**：`miniapp/pages/tenants/`、`pages/workbench/`、`pages/staff/`；`static/tenants.html`。
- **接口（页面行为）**：tenants 页 = 列表点击 → select-tenant → workbench；单商户自动进入（登录响应概要判定）；空态文案（普通身份 vs 管理员标记+确认入口）；workbench = 租户名+角色+**「返回商户选择」（back-to-platform → 回 tenants 页）**+员工管理入口（OWNER）；staff 页 = 邀请表单（手机号）+ 角色列表 +（撤权按钮 T11 起启用）；tenants.html = 开通表单 + 列表 + 状态列。
- **数据约束与事务边界**：无新增。
- **验收要求（联调）**：路径 B 全程页面走通；前台登录后角色显示「前台」且无员工管理入口；老板看到的前台列表与邀请记录一致；**双商户测试身份：A → 返回 → B 切换全程免重新绑定、A 数据不可达（D18 页面层验收）**；重复邀请（PENDING 已存在）页面提示「已有待消费邀请」。
- **完成证据**：联调实录；commit。
- **步骤**：`- [ ]` tenants/workbench 页（含返回入口）→ `- [ ]` staff 页 → `- [ ]` tenants.html → `- [ ]` 路径 B + 切换联调实录 → `- [ ]` commit。

### M3 权限与生命周期

#### Task 11：撤权、老板转让、租户停用/启用与会话即时失效
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Astra（独立验收代理，非实现/修复作者）
- **最终放行者**：Codex / Astra（验收代理，非产品经理、非实现/修复作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 并发复审

- **目标与可见结果**：路径 C 全通——撤前台权/转让老板/停启用租户后，相关旧会话下一次请求即失效；撤权同事务失效未消费邀请；审计双操作面完整。
- **规格依据**：身份 §8（前台离职撤权[v19：同事务失效未消费邀请]、老板换人/转让[v19：管理员直接物化+失效旧老板名下未消费邀请]、停用/重新启用 v4 闭合）、§4 邀请生命周期（失效①）、§4a（租户级角色裁决）、§10（撤权/停用即时性、邀请生命周期断言组）。
- **依赖**：T9/T10。
- **模块/文件**：`RoleService`（revokeRole/transferOwner）、`TenantService`（disable/enable）、`InvitationService`（失效①）、`channel/tenant/TenantRoleController`（撤权）、`channel/admin/AdminTenantController`（停/启用/撤权/转让）。
- **接口**：
  ```
  POST /api/tenant/staff/revoke {roleId}              （TENANT ∧ OWNER）→ 业务操作（老板面，无管理审计）
  POST /api/admin/tenants/{id}/roles/{roleId}/revoke  （PLATFORM_ADMIN，显式 target）→ ROLE_REVOKE 审计
  POST /api/admin/tenants/{id}/transfer-owner {newOwnerPhone}（PLATFORM_ADMIN）→ OWNER_TRANSFER 审计
  POST /api/admin/tenants/{id}/disable | /enable      （PLATFORM_ADMIN）→ TENANT_DISABLE/TENANT_ENABLE 审计
  ```
- **数据约束与事务边界**：撤权 = role 停用 + version+1 + 撤销该身份该租户全部会话 + **同事务失效该身份名下同 `(租户, 手机号, 角色类型)` 全部 PENDING 邀请（reason=REVOKED）**（单事务）；转让 = 前置校验新老板身份存在 ∧ active ∧ 持 active MINIAPP 凭证（D15；目标已是本租户 active 前台 → 停用前台行+物化老板行）+ **直接物化新老板 OWNER active 行** + 旧老板 OWNER 停用+version+1 + 撤旧老板该租户会话 + **同事务失效旧老板手机号名下未消费邀请**（单事务）；停用 = 撤销该租户全部会话 + tenant DISABLED + version+1（单事务）；启用 = 置 ACTIVE，**版本不递增**（停用已撤会话，旧会话靠撤销标记不复活）。
- **验收要求（§10「撤权/停用即时性」+「邀请生命周期」）**：撤权/转让/停用后既有会话下一次请求即 401（或「商户已停用」）；**停用→启用→旧会话仍拒绝（撤销标记）→重新登录成功**；转让前置不满足（新老板未登录过）→ 明确提示拒绝；老板面撤权与管理员面撤权双路径各自生效（老板面不产生管理审计、管理员面产生——双操作面语义）；转让后旧老板重登 → 我的商户不再含该租户；前台被撤权后重登 → 我的商户空 + 提示联系平台；**「已有前台角色 → 再次邀请 → 撤权 → 重新登录：角色不得恢复」**（消费永不复活停用行；撤权同事务失效了 PENDING 邀请——撤权后送达的旧邀请消费 → 拒绝）；**「邀请消费与撤权真实并发」**：撤权事务与消费事务对同一邀请行/角色行条件更新，行锁串行化，先提交者生效，全交错无角色复活中间态；grant 停用后管理员会话立即失效（T4 已建，此处回归断言）；**撤权后重新邀请 → 前台重登重新入职 = 新 active 行（重新授权正例）**。
- **完成证据**：IT 绿 + 计数输出。
- **步骤**：`- [ ]` 撤权双面（含邀请同事务失效）→ `- [ ]` 转让（含旧老板邀请失效）→ `- [ ]` 停/启用 → `- [ ]` 即时失效 + 并发 IT → `- [ ]` commit。

#### Task 12：换手机号自助 + 小程序「我的」页 + PC 角色管理页收口
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Sol（独立验收代理，非实现作者）
- **最终放行者**：Codex / Terra（验收代理，非产品经理、非实现作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 阶段复审

- **目标与可见结果**：本人持小程序凭证换手机号可用（新号声明 + 占用校验，无验证码）；旧号 PENDING 邀请失效；PC 角色管理页（撤权/转让表单）与租户停/启用操作在页面可用。
- **规格依据**：身份 §8（会员换手机号行的身份主键变更规则——v19：仅限本人、持有效小程序身份会话+新手机号声明；本人性由既有微信凭证会话承载，新号码是声明字段不验证持有权）、§4 邀请生命周期（失效③）、§10（换手机号权限）。
- **依赖**：T11。
- **模块/文件**：`IdentityService.changePhoneOwn`、`channel/auth/IdentityController.java`（`POST /api/identity/phone {newPhone}`，MINIAPP 渠道会话限定）、`miniapp/pages/profile/`、`static/roles.html`。
- **数据约束与事务边界**：单事务 = **先锁本 identity 行（§5 身份行锁协议，v3.1）** + 新号占用校验（`locateActiveByPhone(newPhone)` 为空——占用 = 被 active 身份持有，「已合并」不占用）+ 锁内重验身份持 active MINIAPP 凭证 + 更新 identity.phone + 旧号 PENDING 邀请置 INVALIDATED（reason=PHONE_CHANGED，规格 §4 失效③——D14）。占用 → 拒绝并提示转平台裁决（合并属 T15）。
- **验收要求**：本人小程序会话 + 新号声明 → 成功（身份 id 与既有角色关系不变）；PC 会话（管理员全权）调用 → 拒绝（仅小程序凭证通道）；目标号被 active 身份占用 → 拒绝；目标号仅被 MERGED 身份持有 → 成功（v16 口径）；换号后旧号 PENDING 邀请已失效（用旧号新建身份登录不消费）；换号后旧会话不受影响（token→身份，不停摆）。
- **完成证据**：IT 绿 + 计数输出；profile/roles 页联调记录。
- **步骤**：`- [ ]` changePhoneOwn 服务 + IT → `- [ ]` profile 页 → `- [ ]` roles.html 收口 → `- [ ]` commit。

### M4 裁决、合并、管理员授权与审计（封闭清单收口）

#### Task 13：管理员授权页 + 审计查询（封闭清单第 6 项租户级 + 平台级第 3 项页面化）
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Sol（独立验收代理，非实现作者）
- **最终放行者**：Codex / Terra（验收代理，非产品经理、非实现作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 查询审计复审

- **目标与可见结果**：`/admins.html`（授予/停用/在位约束提示）与 `/audit.html`（按租户/平台范围分页查询）可用；管理查询与租户查询代码路径分离可断言。
- **规格依据**：身份 §4a（审计查询=只读管理动作、显式 target、全量审计；管理查询与租户查询代码路径分离）、§10（平台级操作断言组）。
- **依赖**：T4/T8/T11（审计行已积累）。
- **模块/文件**：`AdminAuditService.listForTenant/listForPlatform`（显式 target 参数、独立 mapper 方法——不复用租户会话查询管线）、`channel/admin/AdminAuditController.java`、`static/admins.html`、`static/audit.html`。
- **接口**：`GET /api/admin/audit?tenantId=&page=`（TENANT 范围，显式 target）/ `GET /api/admin/audit?scope=PLATFORM&page=`（平台范围含受影响租户清单展示）；查询本身落 AUDIT_QUERY 审计行（管理对数据的唯一访问=审计查询，其自身留痕）。
- **数据约束与事务边界**：审计表 append-only（无 UPDATE/DELETE 路径，mapper 不提供）；分页稳定排序 created_at desc, id desc。
- **验收要求**：审计行含操作人（或 system-bootstrap）、时间、target/受影响租户清单、操作码、参数摘要、证据描述（裁决类）；grant 授予/停用、租户操作、确认事务五态、裁决、合并全部可在页面查到；无显式 target 的租户级查询 → 拒绝；管理员会话访问业务数据（非清单）→ 拒绝；「至少一名在位」停用拒绝的页面提示可见。
- **完成证据**：IT 绿 + 计数输出；页面联调记录。
- **步骤**：`- [ ]` 查询服务（路径分离）→ `- [ ]` 控制器 + IT → `- [ ]` 两页面 → `- [ ]` commit。

#### Task 14：凭证解绑裁决（平台级第 2 项·解绑形态）与「裁决→重新绑定」闭环
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Astra（独立验收代理，非实现/修复作者）
- **最终放行者**：Codex / Astra（验收代理，非产品经理、非实现/修复作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 解绑复审

- **目标与可见结果**：管理员 PC 裁决页可对指定 active 凭证执行解绑裁决（证据契约校验 + 平台级审计 + 受影响租户清单）；路径 D 前半闭环（老板换微信 → 裁决 → 重绑成功）。
- **规格依据**：身份 §5（管理员裁决证据契约 v5 冻结[v19 措辞：仅凭新手机号声明+新 openid = 证据不足] + 解绑形态 v14）、§4a（平台级操作：显式 target identity + 受影响租户清单）、§3a（解绑-重绑认领窗口诚实边界）、§10（解绑裁决与合并重发正例、非 active 不可解绑）。
- **依赖**：T3/T13。
- **模块/文件**：`CredentialService.unbind`、`channel/admin/AdminIdentityController`（`GET /api/admin/identities?phone=` 凭证视图、`POST /api/admin/credentials/{id}/unbind {evidenceType, description}`）、`static/adjudicate.html` 解绑表单。
- **接口**：解绑 = 单事务：**先锁目标 identity 行（§5 身份行锁协议，v3.1）→ 锁内重验凭证 active** → 置 UNBOUND + unbound_at → 撤销该身份全部会话（凭证失效，会话随身份凭证态收口——最小实现：撤销该身份 MINIAPP 通道会话）→ 审计（CREDENTIAL_UNBIND，PLATFORM 范围，target_identity，受影响租户 = 该身份全部商户角色所在租户，证据类型+描述）。证据契约：`evidenceType ∈ {WRITTEN_RECORD, IN_PERSON_VERIFICATION}` 且描述非空，二者缺一 → 拒绝；**仅凭「新手机号声明+新 openid」类描述不构成证据**（契约由表单类型约束 + 服务端校验承载，不接受自由文本替代）。
- **数据约束与事务边界**：非 active 凭证不可作为解绑对象（前置重验）；解绑后 `(应用, openid)` 释放（active 部分唯一索引不再占用——同 openid 可重绑，规格 §5⑤ v14「已解绑留痕行不阻塞同 openid 重绑」）；**解绑后至重绑前 = 可认领窗口（§3a）——验收记录如实断言窗口存在，不宣称只有原持有人可重绑**。
- **验收要求**：解绑 active 凭证成功 + 审计完整（含受影响租户清单与证据）；对 UNBOUND 凭证再执行 → 拒绝；证据缺失/类型非法 → 拒绝；**处置出口正例（§10）**：解绑后该身份重新走绑定（FIRST_BIND）成功、角色保持；openid 冲突场景（openid 在另一身份名下）→ 解绑该凭证 → 原身份重绑成功；管理员仅凭新手机号声明+新 openid 的裁决请求 → 拒绝（证据不足）；**认领窗口边界断言**：解绑后另一微信声明同手机号可完成绑定（可认领状态，§3a——如实断言，非缺陷）。
- **完成证据**：IT 绿 + 计数输出；adjudicate.html 联调记录（路径 D 前半）。
- **步骤**：`- [ ]` 解绑服务 + 证据契约 → `- [ ]` IT（含重绑闭环与认领窗口断言）→ `- [ ]` 裁决页解绑表单 → `- [ ]` commit。

#### Task 15：身份合并（平台级第 1 项，完整 §4a v15/v16/v18 语义 + v19 邀请失效）
- **验收执行者**：Claude Code / Claude 系列模型
- **独立复审者**：Codex / Astra（独立验收代理，非实现/修复作者）
- **最终放行者**：Codex / Astra（验收代理，非产品经理、非实现/修复作者）
- **执行工具**：Claude Code
- **执行模型**：Claude 系列模型
- **工作角色**：主开发
- **里程碑复审**：Astra 合并复审

- **目标与可见结果**：管理员 PC 合并表单：前置预检展示 → 执行整体原子合并 → 双身份审计；路径 D 后半闭环。
- **规格依据**：身份 §4a（合并全部：凭证归并前置 v13、非凭证语义 v15、整体原子边界与前置 v16、保留身份前置 v16/处置出口 v17、双身份审计 v18、凭证行 id 不变 v16 意见 1、手机号释放与邀请失效 v16/v19）、§10（合并断言组）。
- **依赖**：T14（冲突处置出口）、T4（grant 前置）、T1（索引载体）。
- **模块/文件**：`MergeService.java`、`channel/admin/AdminIdentityController`（`POST /api/admin/identities/merge {fromPhone, keepPhone}` + 预检端点）、`static/adjudicate.html` 合并表单。
- **接口**：预检（只读）= 双方身份定位 + 冲突清单（同应用双方 active 凭证 / 被并持 active grant / 保留身份 MERGED）+ 受影响租户清单预览。执行 = 单事务（伪代码）：
  ```
  前置核验（事务首，锁内）：先按 id 升序锁双方 identity 行（§5 身份行锁协议，v3.1——与绑定/换号/解绑同一把锁，无任选锁）
       from ≠ keep；双方定位成功（from/keep 非 MERGED——keep 为 MERGED → 拒绝）
       from 无 active grant（有 → 前置拒绝：先停用/转让 grant）
       双方无「同应用均 active」凭证（有 → 拒绝留痕，处置出口 = T14 解绑）
  同一事务：
       from 全部凭证行 identity_id 改指 keep（行 id 不变、不新建、不解绑）
       from 置 MERGED（手机号随部分唯一索引释放）
       from 全部 active 角色/会员关系去重归并至 keep（keep 既有 active 优先；from 重复行置停用留痕）
       from 全部会话撤销（+ MERGED 身份态校验兜底）
       from 手机号上全部 PENDING 邀请置 INVALIDATED（reason=MERGED，不迁移——v16/v19）
       审计：IDENTITY_MERGE，双身份记录（from_id 与 keep_id 都落 target/params——v18 载体）
  ```
- **数据约束与事务边界**：整体原子（任一步失败全部回滚、零变化——IT 以注入失败断言）；归并与 ⑦ 对同一身份的凭证写入经 **identity 行锁统一串行化（v3.1，§5 协议：合并按 id 升序锁双方 identity 行、锁内重验前置——取代 v3「advisory lock 复用 grant 域锁或凭证行锁」任选写法，任选锁不保证绑定与合并落在同一把锁上）**，规格 §4a「合并整体成功或整体拒绝、凭证零变化」；`uk_identity_phone_active` 使 from 手机号即时释放；处置出口载体 = 审计双身份字段（keep 曾被合并 → 循审计找到下游）。
- **验收要求（§10 合并断言组）**：无冲突合并成功——凭证归并（行 id 不变）、from 置 MERGED（再登录/发会话/绑凭证全拒）、角色去重归并（重复行停用留痕非删除）、旧会话立即失效、手机号释放（**该号再声明 = 新建身份**，v19 措辞）、PENDING 邀请失效留痕；任一步失败 → 全部零变化（注入失败断言）；凭证冲突 → 拒绝（审计留痕）→ **解绑裁决后重新发起成功（处置出口正例）**；from 持 active grant → 前置拒绝；keep 为 MERGED → 拒绝；已合并身份经绑定入口绕回 → ② 拒绝（防御分支单测断言，D6）；**归并与绑定真实交错（v3.1，取代 v3「串行化、无部分归并」）**——绑定事务定位无凭证身份 A 后暂停（不提交）→ 合并事务对同一 identity 行竞争锁：① 合并先取得锁并提交（A 置 MERGED）→ 恢复绑定 → 锁内重验见 MERGED、拒绝且凭证零变化；② 绑定先取得锁并提交（A 得 active 凭证）→ 合并锁内重验、将该凭证归并至 keep 或按同应用冲突前置拒绝——**两种交错序均断言 MERGED 身份下无 active 凭证**；审计含双身份 id。
- **完成证据**：IT 绿 + 计数输出；合并表单联调记录（路径 D 后半）。
- **步骤**：`- [ ]` 预检端点 → `- [ ]` 合并事务 + 原子性 IT → `- [ ]` 处置出口与并发 IT → `- [ ]` 合并表单 → `- [ ]` commit。

### M5 真实接入验收（v19：无短信项）

#### Task 16：真实微信 code2session 与体验版/真机环境打通
- **验收执行者**：用户（微信现场）
- **独立复审者**：Codex / Astra
- **最终放行者**：用户
- **执行工具**：微信开发者工具
- **执行模型**：用户
- **工作角色**：用户现场
- **里程碑复审**：Astra 适配复审

- **目标与可见结果**：真实 AppID 下小程序登录/绑定走真实 code2session（真实微信授权 + 手机号声明）；体验版真机可访问本地后端。
- **规格依据**：身份 §3/§5/§3a（真实微信授权为唯一认证要素）、§6；内核 §7.2 体验版与备案；调研 §1.6 补 2（调试模式跳过域名校验，等级 A）。
- **依赖与外部前置**：**Q5 小程序注册完成（AppID/AppSecret 可用）+ 体验成员**（老板+前台+创始人三人规模通常远低于上限，内核 §7.2）。未就绪则本任务保持缺口状态，不冒充完成。
- **模块/文件**：`channel/wechat/WeChatMiniappSessionExchange.java`（mode=real 启用）、`miniapp/config.js` 真实 baseUrl。
- **接口**：端口不变。环境打通路径：开发者工具（Windows）→ `http://localhost:8090`（WSL2 NAT localhost 转发）；**真机** → Windows 侧端口转发（`netsh interface portproxy` 把 Windows LAN IP:8090 → WSL 8090）+ 防火墙放行 + 手机体验版**开启调试模式**（跳过域名校验，等级 A 事实）——HTTPS/ICP 备案非本任务前置（正式发布才需要，内核 §7.2）。
- **数据约束与事务边界**：AppSecret 环境变量注入；code2session errcode ≠ 0 → 统一「登录失败」。
- **验收要求**：真实 code 置换 openid 并绑定成功（手机号声明表单，无验证码）；同一设备重登 openid 稳定（NO_CHANGE，不再要求手机号）；另一微信号绑定同手机号 → REPLACE 拒绝（真实分类验证，统一提示）；真机上路径 A/B 可操作（页面请求到达本地后端）。
- **完成证据**：真机/工具实录；验收记录；commit。
- **步骤**：`- [ ]` mode=real 配置 → `- [ ]` 开发者工具真实验证 → `- [ ]` 真机端口打通 → `- [ ]` 验收记录（外部未就绪：记录缺口）。

#### Task 17：三角色真机端到端验收与缺口固化
- **验收执行者**：用户（微信现场）
- **独立复审者**：Codex / Astra
- **最终放行者**：用户
- **执行工具**：微信开发者工具
- **执行模型**：用户
- **工作角色**：用户现场
- **里程碑复审**：Astra 终验复审

- **目标与可见结果**：管理员/老板/前台三条真实旅程在真机 + 真实微信下完整走通；外部缺口清单固化归档。
- **规格依据**：本轮 §10 第 3 层验收；内核 §1 成功判据端侧范围（体验版+最小 PC 后台）。
- **依赖**：T16（或其缺口记录）。
- **模块/文件**：`notes/implementation-progress.md` 保存状态、提交和结论；详细验收记录放在 `notes/` 并由主记录链接；无新代码（发现缺陷则回对应任务修复重验）。
- **接口**：——。
- **数据约束与事务边界**：验收用库 = 真实部署配置库（非测试库）。
- **验收要求（真机清单）**：路径 A（管理员 bootstrap→绑定[手机号声明]→PC 手机号发起→小程序确认）；路径 B（开诊所→老板绑定→邀请→前台绑定角色正确）；路径 C 抽查（撤前台权后前台真机立即失效；停用/启用；转让；**商户切换回路**）；路径 D 抽查（裁决解绑→重绑）；**未就绪项逐条列为缺口**（如 AppID 未就绪、体验成员未配置），缺口存在时相应验收标注「未完成」，不得视作通过。**无短信项（v19）**——验收清单不含任何短信收信断言。
- **完成证据**：验收记录文档（含缺口清单、日期、参与者）；commit。
- **步骤**：`- [ ]` 三旅程执行 → `- [ ]` 缺口清单固化 → `- [ ]` commit。

## 9. 规格断言 → 验收映射（身份 §10 v19 提取，本切片适用项）

| 规格断言（§10 v19） | 落点任务 |
|---|---|
| 多租户隔离（跨租户参数拒绝、双商户角色互不可见） | T9、T11 |
| 请求四分类（精确白名单外 401，method+path 匹配） | T2 |
| 平台级会话边界（普通身份仅我的商户；管理员仅封闭清单） | T2、T9、T13 |
| 绑定顺序安全 v1 子集（分类拒绝、并发载体 v12/v13、MERGED 防御分支、调用方鉴权） | T5、T15 |
| **基础绑定放行正例**（无邀请无角色自然人绑定成功、零角色、普通平台会话） | T5 |
| **手机号声明认领边界**（无凭证身份预授予被首填者认领——接受边界断言；REPLACE/冲突拒绝、凭证零变化；无 SMS 结构断言） | T5、T0、T14 |
| 换手机号权限（本人+小程序会话+新号声明；占用拒绝；MERGED 不占用；旧号邀请失效） | T12 |
| 二次放号（受限会话会话级、管理员 PC 唯一门=小程序确认、统一拒绝文案防枚举、告警落账、认领边界如实断言） | T4、T6 |
| 管理员绑定与登录确认（bootstrap 全组、§8a 全组、凭证等值四项、并发确认唯一成功） | T4、T6 |
| 平台管理员单一权威源（grant 唯一、role 行不授权、并发互停） | T4 |
| **邀请生命周期 v19 全组**（单次消费、幂等跳过、ROLE_CONFLICT、永不复活、撤权同事务失效、撤权/消费并发、(租户,手机号) 唯一、合并/换号失效） | T8、T9、T11、T12、T15 |
| **商户切换**（A→返回→B 免重绑、旧 token 401、轮换落撤销记录） | T9 |
| **初始会话签发路径（v3.1）**（无 active grant 一律先 PLATFORM 无论有无角色；单商户经同一 select-tenant 进入；管理员兼角色同路进本人商户；back-to-platform 按 grant 动态判定） | T5、T9 |
| 撤权/停用即时性（下一次请求即 401；停用→启用→旧会话仍拒→重登成功） | T11 |
| 平台级操作（无显式 target 拒绝、不授予业务数据访问、全量审计、管理/租户查询路径分离、清单外拒绝） | T8、T11、T13、T14、T15 |
| 身份合并（前置拒绝组、整体原子、归并语义、手机号释放、邀请失效、处置出口、双身份审计、已合并绕行） | T15 |
| 凭证解绑裁决（证据契约、非 active 拒绝、解绑→重绑出口、认领窗口边界） | T14 |
| 多端合并（同手机号声明仅小程序路径 → 同一身份；NO_CHANGE 不要求手机号） | T5 |
| 会话安全（轮换=撤销+换发、失效不可续、CSRF 不适用声明） | T2、T9、T11 |

不适用本切片（有对象缺失，映射表 §3.1 已列）：会员触达落点、会员四动作、跨商户建档、未激活会员建档全链路、商户兼会员（无会员关系/H5 端）、凭证变更确认事务断言组、**验证码契约断言组（v19 已随短信删除）**。

## 10. 三级验收安排

### 10.1 本地自动测试（每任务完成证据的基线）

- 运行方式：`scripts/backend-pg-tests.sh`（起/连 55432 的 `loopbase_test`，带 `-Dloopbase.postgres.enabled=true` 跑全部 IT）；`mvn test` 只跑单元/ArchUnit。
- **防漏跑门控（v19 收紧；v3.1 按预期测试类逐一核对，D10；复审修正：排除抽象基类）**：预期集合仅包含本次构建产生的、**可独立执行的具体集成测试类**——枚举 `target/test-classes` 下 `*IT` 类时**排除抽象测试基类与辅助类（`AbstractPostgresIT` 不作为独立测试类要求执行）**；逐类核对本次运行报告，该类已执行且 `Tests run > 0`、跳过数 < 执行数——**任一预期类缺失、零执行或全部跳过 → 脚本以失败退出**；合并 `Tests run > 0` 降为最低兜底断言；每任务完成证据必须附测试计数输出。**仅有 ArchUnit 通过、集成测试未执行，不能判定该层验收通过**——门控确认的是「当前任务预期的全部集成测试实际执行」（核对在脚本内完成，不建额外测试平台）。
- 并发用例（bootstrap、互停、绑定唯一、确认消费、撤权 vs 消费、合并串行化）必须真实多线程/多事务执行，不以「单线程顺序模拟」替代。

### 10.2 小程序与 PC 页面联调（开发者工具 + 本地后端）

- 覆盖：四条关键路径（§2.3 A–D，含路径 C 的商户切换回路）全程页面操作；各失败态页面表现（绑定拒绝统一提示、登录发起统一失败文案、确认码过期/作废/错 3 次、无角色空态）。
- 环境：Windows 微信开发者工具（`D:\Project\LoopBase\miniapp`，不校验合法域名）+ WSL2 后端（localhost:8090）+ fake 微信适配器。**无日志验证码类中间手段（v19 已删除）**——免会话操作全部经 fake code2session。
- **模拟身份联调（v3.1，§6.6）**：多角色旅程经 index 页「模拟身份」面板完成——`sim-admin` 走完路径 A（绑定 + 登录确认）、`sim-boss` 走完路径 B 老板段与路径 C/D 老板段、`sim-frontdesk` 走完路径 B 前台段与路径 C 被撤权段；**三个模拟身份各自经页面完成对应旅程、互不串号**；切换模拟身份时旧会话清除（同一时间不得以两个身份并行持 token）。
- 证据：联调实录（步骤 + 关键截图/文字）归档；curl 仅限辅助定位，不作为完成形态。

### 10.3 真实微信、真机（M5）

- 前置：**小程序注册（AppID/AppSecret）+ 体验成员**；体验版 + 手机调试模式（免域名校验）。**无短信前置（v19）**。
- 覆盖：T16/T17 清单。
- **缺口声明**：外部条件未就绪时，本地开发与 10.1/10.2 照常推进并明确标记 10.3 各项「未完成——外部前置缺失（列明哪项）」；缺口不得被静默吞掉。

## 11. 环境核对结果与风险（2026-09-06 实测）

| 项 | 结果 | 对策 |
|---|---|---|
| Java | 17.0.20（WSL Ubuntu OpenJDK）✓ | 满足内核 §10 |
| Maven | 3.8.7 ✓ | — |
| Docker/Compose | 29.3.0 / v5.1.0 ✓ | — |
| **端口 8080** | **被运行中的 `shopcove-backend` 容器占用** | LoopBase 后端用 **8090**；绝不复用/触碰 shopcove 容器 |
| 端口 55432 | 空闲 ✓ | loopbase-pg 专用；绝不连接 ShopCoveAI 的 MySQL(3306)/Redis(6379)/MinIO 或任何跨项目库 |
| WSL 网络 | NAT 模式 | 开发者工具经 localhost 转发可达；**真机需 Windows 侧 portproxy + 调试模式**（T16 步骤） |
| 仓库位置 | `/mnt/d/Project/LoopBase`（Windows D 盘挂载） | 小程序项目 Windows 工具可直接打开（D13）；后端/脚本一律在 WSL 内运行，不混用 Windows 路径调用 |
| ShopCoveAI 纪律 | 冻结标本；其 mvn test 触发真实 LLM 调用 | 本切片无 LLM 调用面；永不触碰该项目 |

## 12. 外部前置与开放时点汇总

**外部前置（流程①，与开发并行）：**
1. 小程序注册（AppID/AppSecret；诊所主体，医疗类目资质用于正式发布，体验版不受限）——T16/T17 前置。**Q5 已裁定：时点由用户另行提供**；未就绪期间 fake 适配器本地开发，真实微信与真机验收保持「未完成」。
2. ICP 备案——**非本切片前置**（体验版+调试模式可联调；正式域名要求在第一关 4 周运行前完成，内核 §7.2）。
3. 开放平台绑定（unionid）——本切片非依赖（unionid 仅辅助线索，v1 不用），c 阶段会员打通时才需要。

**（v19 删除项）短信服务商选定、签名/模板报备、真实短信验收——整体取消，不再出现在外部前置与缺口清单。**

**待用户确认项：无**（原 v2 的 Q1–Q5 已全部由 2026-09-06 评审指令裁定，记录见 §4.2）。唯一剩余开放时点 = 小程序注册完成时间（不阻塞 M0–M4 计划内容）。

**旧计划冲突裁决结果（§4.3）：** C1/C3 由用户指令明令裁决（页面为完成形态）；**C2 短信整体删除（v19 用户裁定，优先于旧计划与规格 v18）**；C4 按 Q1 裁定闭合；C5 按规格 v19 重新推导后以实现细化保留。

---

## v3 修订记录（相对 v2，2026-09-06）

1. **短信整体删除**（用户裁定一、Q4）：删除 v2 Task 2「验证码契约与短信端口」与 Task 17「真实短信适配器与真实验证」；`SmsSender`/`SmsCodeService`/`LoggingSmsSender`/`SmsController`/`channel.sms` 包/`loopbase.sms.mode`/`sms_code` 表全部移除；新增「无 SMS 结构不变量」全局约束与 ArchUnit 结构断言；绑定/登录/换号/PC 登录全流程改手机号声明（§3a）；短信从外部前置与缺口清单删除。
2. **任务重排为 T0–T17**（用户裁定五）：M0=T0–1、M1=T2–7、M2=T8–10、M3=T11–12、M4=T13–15、M5=T16–17；编号、依赖、页面归属、表清单、断言映射全部统一，无悬空引用。
3. **开租户改 OWNER 角色直接物化**（用户裁定一/规格 §4 v19）：不再生成 OWNER 邀请；老板角色唯一来源 = 管理员直接物化（开租户/转让，D17）；邀请 role_type 值域仅 FRONTDESK。
4. **邀请生命周期 v19**（用户裁定四 1）：消费永不复活停用行（删除 v2「DISABLED 存在则重新激活」）；ROLE_CONFLICT 失效留痕、绑定继续；撤权同事务失效 PENDING 邀请；`(租户, 手机号)` PENDING 唯一索引；重新授权 = 撤权后显式操作（新行）；新增「撤权 vs 消费真实并发」「再次邀请→撤权→重登不恢复」验收。
5. **商户切换回路**（用户裁定四 2）：`POST /api/session/back-to-platform`（D18）+ 工作台返回入口 + 路径 C 切换段与 §10.2 联调验收。
6. **认证白名单精确化**（用户裁定四 3）：免会话白名单逐项枚举 method+path（D19），删除 `/api/auth/**` 通配与短信白名单项；登录确认五端点各按对应会话/凭证校验。
7. **④论证重写**（用户裁定三）：删除「v18 字面语义」论证，明确写为「基础绑定放行，角色授予仍有条件」五条规则（§5/§6.4）。
8. **认领边界诚实声明**（用户裁定一）：§3a 认领窗口（预授予可认领、解绑-重绑窗口）落入检查 2/T5/T14 验收——断言行为如实发生，不宣称号码归属已验证。
9. **验收收紧**（用户裁定五）：防漏跑门控升级为「`*IT` 合并 Tests run > 0——仅有 ArchUnit 通过、集成测试未执行不能判定该层通过」（D10/§10.1）；三层验收无短信项。
10. **Q1–Q5 关闭**（用户裁定二）：§4.2 改「用户已裁定事项记录」；C4 闭合；§12 外部前置仅剩小程序注册时点。

## v3.1 修订记录（相对 v3，2026-09-07 计划复审收口）

四处硬伤 + 两项意见的局部收口；M0–M5 结构、任务编号、页面覆盖、短信决策均不变；配套身份规格升 v19.1（内核规格 v19 不变，复审判定无内核硬伤）：

1. **初始会话签发路径（硬伤 1）**：D2 重写——无 active grant 的小程序登录/绑定一律先签 PLATFORM（**无论有无商户角色**），角色已在位的老板/前台首绑/重登同样先拿平台会话；单商户自动进入也走同一 `select-tenant` 换发（不在登录事务直接签发 TENANT）；TENANT 唯一入口 = select-tenant，接受 PLATFORM 与 PLATFORM_ADMIN 两种来源（管理员兼商户角色同路进入本人商户）；back-to-platform 按 grant 动态判定换发目标（D18 补）。同步 §2.1/§2.3 路径 B/§3.1/§6.2/§9 映射表与 T5/T9 接口及验收（老板/前台先 PLATFORM、单商户经 select-tenant、管理员兼角色 PLATFORM_ADMIN→TENANT→back→PLATFORM_ADMIN 全程 grant 不失效三段正例）。
2. **登录确认拒绝与旧 PC 收口（硬伤 2）**：新增 `POST /api/auth/login-confirmation/reject`（小程序全权会话，与 confirm 同门校验；目标 = 本人名下当前 PENDING 事务；无需输码；原子置 VOIDED——拒绝即作废，与 PC 主动取消的 CANCELLED 区分；全审计；终态/不存在幂等无可拒绝项）；登录确认五端点扩为六端点（D19/T2/T6/§7 同步）；新发起在同一事务内作废旧事务**并撤销旧受限会话**——旧 PC 收口 = 等待页把轮询 401 呈现为「该确认已失效，请重新发起登录」（不走通用 401 跳转、不无限等待、不承诺读到 VOIDED；被拒时受限会话仍有效、轮询可读终态）；§6.5 时序不变量改写；T6/T7 补小程序拒绝、新尝试替代两条页面验收。
3. **绑定/合并/换号/解绑统一 identity 行锁（硬伤 3）**：§5 新增「身份行锁协议」——凡写 identity 行或其从属凭证/角色的事务一律先 `SELECT … FOR UPDATE` 目标 identity 行、锁内重验身份状态（含 MERGED）后再写；合并按 id 升序锁双方（防死锁）、锁内重验前置；**删除 v3「advisory lock 复用 grant 域锁或凭证行锁」任选写法**（任选锁不保证绑定与合并同锁——「绑定定位无凭证身份 A 后暂停 → 合并提交 → 绑定恢复向 A 首插凭证」交错可在 MERGED 身份下留下 active 凭证，部分唯一索引不禁止向 MERGED 身份插凭证）。§6.4 伪代码加锁步；T5/T12/T14 数据约束同步；T15 前置核验与数据约束改统一协议、验收改为真实交错两序断言（合并先提交 → 绑定锁内重验拒绝；绑定先提交 → 合并锁内重验归并或前置拒绝——两序 MERGED 身份下均无 active 凭证）。
4. **fake 模式模拟身份入口（硬伤 4）**：§6.6 新增「模拟身份选择」——`config.js` `fakeIdentity` 开关 + index 页模拟身份面板（预置 sim-admin/sim-boss/sim-frontdesk，可追加），选择即写存储并**清除既有会话存储**（换人退干净、不双身份并行持 token），此后登录/绑定 code = `dev:openid:<所选>`（透出既有 Fake 规则）；real 模式（mode=real 或 fakeIdentity=false）面板不渲染、不接管 code；T7 面板机制验收 + §10.2 三身份各自经页面完成对应旅程（管理员路径 A / 老板路径 B·C·D 老板段 / 前台路径 B 前台段·C 被撤权段）。
5. **防漏跑门控按类核对（意见 1；同轮复审修正）**：D10/§10.1 升级——预期集合 = 本次构建产生的可独立执行的具体集成测试类；枚举 `target/test-classes` 下 `*IT` 类时**排除抽象测试基类与辅助类（`AbstractPostgresIT` 不作为独立测试类要求执行——抽象基类无独立 surefire 报告，计入会使门控恒败）**；逐类核对运行报告该类已执行且 Tests run > 0、跳过数 < 执行数，任一预期类缺失/零执行/全跳过即失败退出；合并 > 0 仅作最低兜底；核对在脚本内完成，不建额外测试平台；**门控自验（T0 验收⑤）= 保留抽象基类时正常通过、漏跑任一具体 IT 时明确失败**。
6. **规格残留清理（意见 2，身份规格升 v19.1）**：§4 步骤 2「消费预授予获得角色」→ 老板角色已在位（与直接物化一致）；§8 标题「受限状态身份级、管理员双要素」→「受限会话级、管理员小程序登录确认」；§8a 补小程序拒绝端点与旧 PC 401 收口语义；§4a 钉死 identity 行锁（删「或逐行条件更新」任选项）。

---

*本计划依据：立项决策纪要（2026-09-04）+ 身份规格 v19.1 与内核规格 v19（2026-09-06 用户决策修订、2026-09-07 计划复审收口，待复审）+ 微信生态可行性调研（2026-09-04/05）+ 用户指令三轮（2026-09-06 页面联调版评审、同日短信决策修订、2026-09-07 复审收口指令）。旧计划 `docs/BK/2026-09-06-identity-tenancy-slice-bk.md` 暂存不动。*
