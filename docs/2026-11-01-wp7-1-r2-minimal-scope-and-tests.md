# WP7.1 R2：最小改动范围与未来测试清单（准备稿）

> **状态：待 Codex 复审；不授权开发；以 G0 通过为前置。**
> G0 当前**未放行**（原作者建议「条件通过」、关键依据待独立复核、真实接口未验证，
> 见 [G0 报告 §1.0](../notes/2026-10-31-wp7-1-g0-protocol-verification.md)）。
> 本稿在 G0 缺口未解决的前提下编写，**不假定任何缺口已解决**；
> 每条依赖 G0 的内容均标注所依赖的证据条目。
>
> **本稿只写方案与清单，未创建任何源码或测试，未执行任何测试。**
> 文中「拟新增」文件名仅为方案命名，仓库中**不存在**这些文件。
>
> **2026-11-01 第二次更新（一手核实后）**：经项目方授权解除抓取限制，
> 官方正文已一手核实。本稿相应更新三处：
> **（a）§2.2 取令牌改为采用 `getStableAccessToken` 普通模式，缓存设计显著简化**（P4 关闭）；
> **（b）§1 新增 P7「服务器出口 IP 白名单」**，这是原稿完全遗漏的部署硬前置；
> **（c）测试组 D/G 据确切配额数字与 `errno 1400001` 调整。**
> 依据见 [G0 报告「第二次修订」](../notes/2026-10-31-wp7-1-g0-protocol-verification.md)。

---

## 0. 执行信息

| 项 | 值 |
|---|---|
| 执行载体 | GitHub Copilot **CLI** |
| 模型 | Claude Opus 5（`claude-opus-5`） |
| 操作系统 | macOS（Darwin 25.6.0） |
| 起始提交 | `c42f3af` / `main` / 工作区 clean |
| 环境限制 | **无微信开发者工具、无本地 Docker、无 WSL**；按交接文档要求**不配置新环境** |
| `AGENTS.md` / `CLAUDE.md` | 仓库中**不存在**（`ls` 返回 exit 1），按已提交的协作规划执行 |

**本轮未执行**：未安装任何工具/依赖，未建库、未启动容器或服务，未执行 Maven
或任何产品测试，未调用微信接口，未读取私有 env/密钥/云配置，未部署、未付费。
文档检查只用现有 Git/文本工具完成。

---

## 1. 前置条件（全部未满足则不得开发）

| 前置 | 当前状态 | 依赖 |
|---|---|---|
| P1 G0 获 Codex 独立放行 | **未满足** | G0 报告 §1.0、D-G0-1（~~D-G0-5 已于 2026-11-01 一手核实解决~~） |
| P2 `verifiedAt` 契约语义裁定 | **未裁定** | D-G0-3 |
| P3 号码字段与国家码策略裁定 | **未裁定** | D-G0-2 |
| ~~P4 取令牌方式裁定~~ | **已解决**（2026-11-01）：采用 `getStableAccessToken` 普通模式 | D-G0-6，G0 报告 §3.3 |
| P5 账号资质（非个人主体 + 已认证 + 计费 0.03 元/次） | **外部未就绪，未核实** | G0 报告 §8 G1 |
| P6 域名与 ICP 备案 | **外部未就绪，未核实** | G0 报告 §8 G2、**§5.9**。**配置时须注意端口陷阱：不配端口则请求 URL 连默认 `:443` 都不能带**；证书信任链须完整（iOS 不接受自签名）、TLS ≥ 1.2 且需兼容旧 Android |
| **P7 服务器出口 IP 已加入小程序后台白名单**（新增） | **外部未就绪，未核实** | G0 报告 §8 G2b、D-G0-9。否则取令牌直接 `40164`，整条链路不通 |
| **P8 实时验证组件是否引入的裁定**（新增） | **未裁定**，倾向**不引入** | D-G0-8、G0 报告 §5.3 |
| **P9 隐私保护指引已配置并声明「收集你的手机号」**（新增） | **外部未就绪，未核实** | G0 报告 §8 G1b、§5.7、D-G0-12。**未声明则组件直接禁用**（`errno 112`）；提审不得勾「未采集隐私」 |
| **P10 授权入口位置的合规确认**（新增） | **未确认** | G0 报告 §5.13、D-G0-15。授权须由用户主动发起且与手机号正当相关；**不得**在启动/首页浏览时弹出，「不回退手填」不得成为全小程序准入门槛。属设计确认，无需外部资源，**可立即完成** |

P1–P4 属文档/裁定层，P5–P6 属外部账号层。**本稿通过复审 ≠ P1–P6 已满足。**

---

## 2. 最小改动范围：文件与职责

权威约束来源为
[WP7.1 余项计划 §4.2](superpowers/plans/2026-10-31-dental-real-miniapp-entry.md)。
下表「当前状态」均为本轮只读核对所得。

### 2.1 Provider 与端口

| 文件 | 当前状态 | 最小必要改动 | 调用方/配置/测试到达面 | 复用与保留 | 前置与验收 |
|---|---|---|---|---|---|
| `kernel/identity/port/MemberPhoneAuthorization.java` | 9 行窄端口，`exchange(loginCode, phoneCode)` → `Verified(applicationId, openid, phone, verifiedAt, source)` | **不改。** openid 在适配器内部产生并立即回传给手机号接口，无需提升到端口签名（G0 报告 §7.1） | 唯一调用方 `MemberAuthorizationService:50` | 全部保留 | 端口不变即无需回归 |
| `channel/wechat/LocalMemberPhoneAuthorization.java` | fake 夹具，`@Component` 无条件注册；`exchange` 内部按 `isFakeEnabled() && fakeMode` 判 503 | **加 Bean 互斥条件**，使其与真实 Bean 不同时生效。**不改其夹具语义**，不把已验 fake 改成真实 | `MemberAuthorizationService` 构造注入 | `l!=p` 配对、`used` 一次性、503 语义全保留 | 既有 `MemberAccessIT` 等须仍绿 |
| **拟新增** `channel/wechat/WeChatMemberPhoneAuthorization.java` | **不存在** | 真实适配器：code2Session 取 openid → **强制携带 openid** 调用手机号接口 → 校验 `watermark.appid` → 号码/时点判定 → 产出 `Verified` | 同上构造注入；受 `loopbase.member.phone-authorization-enabled` 与 `loopbase.wechat.mode=real` 共同控制 | 复用 §2.2 的网络工厂与安全错误包装 | **依赖 G0 §1.1 的 openid 参数证据（待复核）**；验收见 §3 测试组 B |

**两个 Bean 的互斥是本节关键**：当前 `LocalMemberPhoneAuthorization` 是无条件
`@Component`，新增真实 Bean 后会与之冲突。最小做法是为两者加互斥的
`@ConditionalOnProperty`（真实 Bean 要求 `phone-authorization-enabled=true`，
fake Bean 要求其为 false 或缺省），使**关闭态下只有 fake Bean 在位、零真实外呼**。
不引入 `@Primary`、不引入 Bean 名称歧义、不新增工厂层。

### 2.2 网络与访问令牌

| 文件 | 当前状态 | 最小必要改动 | 调用方/配置/测试到达面 | 复用与保留 | 前置与验收 |
|---|---|---|---|---|---|
| `channel/wechat/WeChatMiniappSessionExchange.java` | `:36-42` connect 3s / read 5s / `Redirect.NEVER`；`:46-50` 接受 `text/plain` JSON；`:66-71` 异常包装不泄漏含 secret 的 URL | **原则上不改。** 若要共享 `boundedBuilder()`，它当前是 package-private static，提取为共享工具需列全调用方 | 唯一调用方 `MiniappAuthController`（`:55`、`:81`） | 禁重定向与异常包装直接复用 | 若改共享逻辑，须回归既有 `MiniappAuthIT` |
| **拟新增** 共享网络工厂（如 `channel/wechat/WeChatHttp.java`） | **不存在** | 承载计划 §4.2 要求但**现在缺失**的三项：单请求 **≤5 秒总期限**（含响应体读取）、**响应体大小上限**、**JSON 字段验证** | 真实 provider + 令牌能力；如改造则含 code2Session | — | **这三项是新增能力，不是复用。** 现有 `readTimeout(5s)` 是单次读取停滞上限，**不是总期限**（G0 报告 §7.6）。验收见测试组 E |
| **拟新增** `channel/wechat/WeChatAccessTokens.java` | **不存在** | 单实例**进程内、按 AppID** 缓存：依平台 `expires_in` 保守过期、并发合并刷新、失败不缓存成功、重启重取、失效时只失效本地缓存 | 真实 provider | — | **不引入 Redis、后台刷新框架、持久令牌库或任何新依赖**；验收见测试组 D。**2026-11-01 定稿：采用 `getStableAccessToken` 普通模式**，细则见下 |

> **2026-11-01 令牌方案定稿（P4 关闭）。**
> 采用 `POST https://api.weixin.qq.com/cgi-bin/stable_token`，
> 请求体 `grant_type=client_credential` + `appid` + `secret`，
> **不传 `force_refresh`**（即普通模式）。官方明确此接口为推荐方式。
>
> 该选择对实现复杂度的直接影响：
>
> 1. **普通模式在有效期内重复调用不会更新 token，且平台会提前 5 分钟更新。**
>    即平台侧本身即提供幂等与刷新前置 → 本地「并发合并刷新」从**正确性必需**
>    降级为**纯粹的调用次数优化**。最小实现可只做简单的 `synchronized` 取用，
>    不需要 single-flight / future 去重框架。
> 2. **配额 1 万次/分钟、50 万次/天**（官方数字，G0 B5 已关闭），
>    小诊所量级不可能触顶 → 不需要配额治理、限流器或预算告警。
> 3. **强制刷新模式每天仅 20 次且需间隔 30 秒** → **R2 一律不得使用 `force_refresh=true`**。
> 4. **令牌失效不得按错误码识别。** 官方列出**三个**失效码：
>    `42001 access_token expired`、`40001 invalid credential...`、`40014 invalid access_token`
>    （G0 §5.11、N24）。写 `if (errcode == 40001)` **必然漏掉另外两个**，
>    且这是本场景最容易写出的实现。
>    **正确做法：靠 `expires_in` 提前量主动刷新，不做按码的被动分支。**
> 5. **硬禁令：`getPhoneNumber` 调用失败后，后端不得自动刷新令牌并重试。**
>    code 可能已被消费 → 重试要么必败，要么**二次扣费**。
>    失败一律如实上报，由客户端按 §2.5(b) 决定。本项目范围内**没有**可安全被动重试的接口。
> 6. **`errcode` 反序列化必须用可空 `Integer` 并另行正面校验业务字段** ——
>    官方明确「成功时部分接口不返回 `errcode`」（G0 §5.11、D-G0-14）。
>    既有 `WeChatMiniappSessionExchange:72-78` 已是该模式，新 provider **须沿用，不得退化为 `int`**。
> 7. 令牌存储字段/缓冲**至少 512 字符**（官方要求）。
> 8. 该接口与 `getAccessToken` 的凭证**完全隔离** → R2 只用其中一个，不得混用。
> 9. **出口 IP 必须在白名单内**（`40164`，官方解决方案为「请在接口IP白名单中进行设置」），属 P7，不是代码能解决的问题。
> 10. **日志须记录微信返回的 `rid`**（形如 `rid: 68aeabxx-...`）连同 `errcode`。
>     `rid` 非个人信息，且是向微信反馈问题的唯一凭据。官方另提供
>     API 诊断工具 `/console/devtools/debug` 可用于排障。
> 11. **不需要中控服务器。** 普通版 `getAccessToken` 因「重复获取导致上次失效」
>     而要求中控统一刷新；**稳定版在有效期内不换令牌，恰好免除该架构要求**（N25）。
>     单体直接调用即可 —— 这是选稳定版的又一条实质收益。
>
> 结论：令牌能力的最小实现**比原稿更小**，不增加任何依赖。

> **不重构成通用 HTTP 平台。** 共享工厂只服务这三次微信调用，
> 不抽象为全局客户端，不修改其他业务请求的默认超时。

### 2.3 服务、配置与守卫

| 文件 | 当前状态 | 最小必要改动 | 到达面 | 复用与保留 | 前置与验收 |
|---|---|---|---|---|---|
| `kernel/identity/service/MemberAuthorizationService.java` | `:41` `NOT_SUPPORTED`（网络在持锁事务外）；`:52-56` 校验应用/openid/号码正则/时点窗口/来源；`:58-59` 仅捕 `DataIntegrityViolationException`→409；`:72-105` 独立写事务 | **只读核对为主。** 唯一可能需改处：§2.4 的异常映射缺口 | 控制器 `/api/member/authorize` | 两阶段、NOT_SUPPORTED、摘要唯一、绑定分类、依据/会话原子提交**全部保留** | 既有 `MemberAccessIT`/`MemberConcurrencyIT` 须仍绿 |
| `kernel/identity/service/MemberForms.java` | 字段白名单 + 长度/类型校验 | **不改。** 已能拒绝前端自报 `phone`/`openid`/`role`/`tenantId` 等多余字段 | 同上 | 全部保留 | 测试组 B 复用其拒绝能力 |
| `kernel/identity/service/MemberSettings.java` | `fakeEnabled`/`applicationId`/`scenes`/`fakeFixtures`；`allowFake()` 已有 | **可能需加** `phoneAuthorizationEnabled` 读取器——该键目前**只被 `RuntimeSafety` 经 `Environment` 读取**，`MemberSettings` 无对应属性 | provider、RuntimeSafety | 现有属性与 `tenant(scene)` 校验保留 | 新增属性须有默认 false |
| `platform/RuntimeSafety.java` | `:21-22` **只要 `phone-authorization-enabled=true` 即启动失败**（注释 "G0 is unresolved"）；`:32-34` real 模式要求非空 appid/secret；`:30-31` 模拟配置须 local profile | **不得简单删除该守卫。** 须替换为合法模式/配置校验：`wechat.mode=real` + 非空且匹配的 AppID + 合法 scene 映射 + **不得夹带 fake 依据/夹具/local profile** + 不启用 MINIAPP 平台管理；**默认仍为 false** | 启动期，先于数据源与迁移 | `:19` 平台管理台守卫、`:26-31` 模式校验、`:35-40` 数据源校验全部保留 | **替换守卫必须在 P1 满足之后**；验收见测试组 A |
| `backend/src/main/resources/application.yml` | `:32-33` 已有 `loopbase.member.phone-authorization-enabled: false`（注释已写明 pending G0）；`wechat.mode: real`、`appid`/`secret` 空占位 | **默认值不改。** 仅在需要时补非敏感说明 | 全局 | 空占位纪律保留 | 不读写私有 env、密钥或云配置 |

### 2.4 必须修复的实现缺口（G0 报告 §6.2 / D-G0-7）

`MemberController:28` 的 `@ExceptionHandler` **只处理 `MemberAccessException`**；
`MiniappExchangeException` 的 401 映射位于 `MiniappAuthController:90`，
**不覆盖 `/api/member/authorize`**。因此真实 provider 若沿用
`WeChatMiniappSessionExchange` 的风格抛 `MiniappExchangeException`，
将落到 `GlobalExceptionHandler:47-53` 的兜底 → **500 `internal`**，
违反计划 §4.2「保持 400/401/409/503 等现有可解释语义」。

**最小修法（二选一，待裁定）**：

1. 真实 provider 内部把上游失败转为带恰当 status 的 `MemberAccessException`
   （传输/未知 → 401 或 503；限流 → 503），**不新增异常类型**；
2. 或为 `/api/member/authorize` 链路补 `MiniappExchangeException` 映射。

倾向第 1 种：改动只在新增文件内，不触碰既有控制器，回归面最小。

### 2.5 小程序端

计划 §4.3 与交接文档均确认**小程序既有入口与单请求 30 秒 timeout 已完成**。
**本稿不建议改动小程序。** 若后续确需改，须给出具体原因与受影响的 Page 反例
（覆盖在途回包与已排定 timer 的所有权边界），且**不为测试新增 timer**。

> **2026-11-01 第三次更新：隐私合规不构成前端改动，但构成两项契约要求。**
>
> **（a）隐私弹窗：采用官方弹窗，前端零代码。** 官方原文「无需开发者适配开发，
> 自动向 C 端用户展示」。**不自行实现** `wx.getPrivacySetting` /
> `wx.onNeedPrivacyAuthorization` / `<button open-type="agreePrivacyAuthorization">`
> 或耦合按钮——那属于新增前端能力。前端**只需**在既有失败路径上正确处理
> `errno 112`（未声明）、`103`/`104`（用户拒绝）与 `appid privacy api banned`：
> 不回退手填、给出可理解说明、工作人员入口仍可走。详见 G0 报告 §5.7。
>
> **（b）`operationId` 的两种重试语义必须写入前端契约**（G0 报告 §5.4、D-G0-11）：
>
> | 客户端观察到 | 判别依据 | 正确动作 |
> |---|---|---|
> | **明确失败** | `options.fail` 且 **`statusCode` 为 4xx**（非 401） | 回到入口，用户可重新授权；**必须配新的 `operationId`** |
> | **结果未知** | `options.fail` 且 **`statusCode === 0`**（网络失败/超时/`fail interrupted`），或 5xx / 401 / `operation_completed_reauthenticate` | 进入「结果未确认」态，**引导用户「重新登录核对」**；**绝不把旧材料当新材料重交** |
>
> **判别信号（本仓库形态，2026-11-01 代码核对订正）**：
> 官方规则是「只要收到服务器返回，无论 `statusCode` 都进 `success` 回调」，
> 但 `miniapp/utils/request.js` **已在封装层归一化**：非 2xx 转入 `options.fail`
> 并保留真实 `statusCode`，网络失败亦转入 `options.fail` 但置 **`statusCode: 0`**。
> → 故本仓库**不存在**「只写 `fail` 分支会漏掉 4xx/5xx」的陷阱；
> 真正要守的是**「调用方必须用 `statusCode === 0` 区分两种语义」**。
>
> **关于「原样重放」**：早先版本要求「结果未知 → 原样重放原请求」。
> 代码核对发现 `member.js:_failed()` 选择了**不重放、引导 `reconnect()` 免费核对**。
> 该选择更保守（绝不误用旧材料、绝不二次扣费），代价仅是在「请求根本没发出去」
> 这一情形下多花 0.03 元。**予以确认**，「原样重放」**降级为可选优化，不作验收项**。
> 必须守住的只有：**两种语义被区分，且结果未知时不重交旧材料**。见 G0 §5.14。
>
> **既有实现已满足本项**（`_failed()` 的 `unknown` 判定、`_begin()` 每次新 `operationId`）。
> 本项由「待实现」改为「**已满足，R2 只需回归**」。
>
> **（c）扣费完整性的两条硬约束**（G0 §5.12、D-G0-16，官方《计费误差排查指南》）：
>
> 1. **触发 `bindgetphonenumber` 回调后，必须立即隐藏按钮或置 `disabled`。**
>    否则用户连点会**重复授权并重复扣费**（每次 0.03 元）。
>    **已满足**：`beginPhoneAuthorization` 在 `bindtap` 即置 `busy: true`，
>    按钮 `disabled="{{!scene || busy}}"`，比官方要求更早。
> 2. **授权弹窗存续期间禁止任何路由跳转**（`wx.reLaunch`/`navigateTo`/`redirectTo`/`navigateBack`）。
>    官方明确这会导致**收不到回调** —— 后果是**已扣费但拿不到 code**，无法补救。
>    **已满足**：全仓唯一跳转在 `_readMe()` 成功之后与用户主动的 `goStaff()`；
>    `request.js` 的 401 处理**只清 token、不跳转**，无全局跳转拦截器。
>
> **（c-2）但发现一条同类的新风险，R2 必测**（G0 §5.14、**D-G0-17**）：
> `beginPhoneAuthorization` 在 `bindtap` 内轮换按钮的 `wx:key`，
> 使**按钮元素在授权弹窗打开期间被重建**；而 `authorizePhone` 用
> `e.currentTarget.dataset.phoneAttempt` 做归属校验，比对的是**旧** attempt。
> 若平台在回调时读取的是**当前元素**的 dataset，校验将失败 →
> **回调被静默丢弃 → 已扣费却拿不到 code**。
> 因 G0 守卫未解除、本地只走 `fakeMemberAuthorization` 模拟分支
> （而该分支**不经过按钮归属校验**），**该路径从未经真实调用验证**。
> 最小修复方向：把 key 轮换移到本次尝试**确实结束**之后
> （`authorizePhone` 无 code 分支、`_failed`、`_invalidate`）。见测试 **R2-F18**。
>
> **（d）授权入口位置的合规约束**（G0 §5.13、D-G0-15）：
> 授权只能发生在**用户主动发起、且与手机号有正当关联**的业务动作内
> （如「建档/绑定就诊人」），**不得**在启动或首页浏览时弹出。
> 「不回退手填」的范围限定在**该动作内部**，不得成为整个小程序的准入门槛，
> 否则落入官方「不合理索要手机号、中断正常使用流程」的处理范围。
> **2026-11-01 代码核对：已满足。** `member.wxml` 为「客户本人入口」页，
> 并列「授权手机号并继续」与「**重新登录核对**」两个按钮，均需用户点击，
> 无启动即弹窗，且提供了不依赖手机号的替代路径。**P10 判定通过。**

### 2.6 明确不做

不预建 DDL、不新增身份/客户表、不新增迁移（计划 §4.2 预计无需迁移；若实际需要，
**先补规格复审**再动）；不换账号；不做国际号码扩展；不碰通知/AI/支付/通用 CRM；
不建 scene 管理后台或小程序码生成服务；不为「未来灵活」增加任何层级。

**2026-11-01 新增的「明确不做」项：**

- **不启用「API 安全」加密与签名模块**（RSA/SM2 签名 + AES256_GCM/SM4_GCM 加密）。
  服务端直连 `api.weixin.qq.com` 走 TLS，链路无第三方中继，TLS 已覆盖该威胁；
  启用需引入密钥对生成、平台证书、密钥轮换与管理员扫码配置流程，属过度扩张。
  依据与完整理由见 G0 报告 §5.5、D-G0-13。
- **不引入手机号实时验证组件** `getRealtimePhoneNumber`（D-G0-8、G0 报告 §5.3）。
- **不自行实现隐私授权弹窗**（见 §2.5(a)）。
- **不新增任何「按微信错误码分支」的逻辑**（G0 报告 §5.6、§5.11）。
  一律「`errcode ≠ 0` 即拒绝」，不区分 `40029`/`40163`/`40099`；
  令牌失效亦**不按 `42001`/`40001`/`40014` 分支**，靠 `expires_in` 提前量主动刷新。
- **不为令牌引入中控服务器/独立刷新服务**。该要求来自普通版「重复获取导致上次失效」，
  而稳定版在有效期内不换令牌，已免除之（G0 §5.11、N25）。
- **不做任何自动重试**：`getPhoneNumber` 失败后不刷新令牌重试、不换 code 重试。
  code 可能已消费，重试要么必败要么**二次扣费**。重试决策一律归客户端（§2.5(b)）。
- **不做计费自动对账**。官方口径是 We 分析埋点 + 人工提供 `timestamp,openid` 清单，
  属运营动作；R2 仅在运维说明中记录该口径，不写代码。

**现有接口与表若已满足，即明确不改。**

---

## 3. 未来测试清单（全部待执行）

**执行分工**：本轮**只写清单**，未创建 harness，未执行任何产品测试。
后续由 **Codex 在其现有 WSL 专用环境**执行单测 / HTTP stub / PG / 必要的完整后端门控；
**Windows 侧**做 DevTools 相关项；**真实微信与真机**在账号、授权、预算就绪并获允许后另验。
Copilot 侧因无 Docker/DevTools 而不执行，**不因此降低验收标准，也不要求安装它们**。

历史的 947 后端 / 13 脚本结果**只作基线**，不计入下表；
下表全部为**待执行**，**计划条数不等于通过数**。

### 测试组 A — 配置及互斥（A03 / A11）

| ID | 对应 | 输入/故障 | 可观察断言 | 目标文件 | 层级/环境 | 前置 | 状态 |
|---|---|---|---|---|---|---|---|
| R2-A1 | A03 | 默认配置启动 | 零真实外呼；在位的是 fake Bean；`phone-authorization-enabled` 为 false | 拟新增 `RuntimeSafetyTest` 用例 | 单测 / WSL | — | **待执行** |
| R2-A2 | A03 | `phone-authorization-enabled=true` 但 `wechat.mode=fake` | 启动失败，且**早于**数据源与迁移 | 同上 | 单测 / WSL | P1 | **待执行** |
| R2-A3 | A03 | 启用但 AppID 空 / 与 scene 映射不匹配 | 启动失败，不回显任何密钥 | 同上 | 单测 / WSL | P1 | **待执行** |
| R2-A4 | A03 | 启用同时夹带 fake 夹具或 local profile | 启动失败（真实配置不得夹带模拟依据） | 同上 | 单测 / WSL | P1 | **待执行** |
| R2-A5 | A03 | 真实/fake Bean 同时满足条件 | 不可能同时在位；容器启动期即判定 | 拟新增 Bean 互斥用例 | 单测 / WSL | P1 | **待执行** |
| R2-A6 | A11 | 能力关闭时调用 `/api/member/authorize` | **503 `authorization_unavailable`**，零外呼，**不回退手填号** | 既有 `MemberAccessIT` 可扩展 | 集成 / WSL+PG | — | **待执行** |
| R2-A7 | A03 | 启用真实能力同时开 MINIAPP 平台管理 | 启动失败（`RuntimeSafety:19` 语义保持） | 拟新增用例 | 单测 / WSL | P1 | **待执行** |

### 测试组 B — 材料关联（A02 / A05 / A06）

> **全组以 G0 核准为条件**（依赖 G0 报告 §1.1 的 openid 参数证据，**当前待复核**）。
> **stub 只能证明本系统是否按约定传参，不能证明真实微信具备配对保证。**
> 该边界必须写在每条用例的说明里。

| ID | 对应 | 输入/故障 | 可观察断言 | 目标文件 | 层级/环境 | 前置 | 状态 |
|---|---|---|---|---|---|---|---|
| R2-B1 | A02 | 正常双材料 | **HTTP stub 断言请求体确实携带 openid，且该 openid 来自服务端 code2Session**，非客户端自报 | 拟新增 `WeChatMemberPhoneAuthorizationTest` | 单测 + stub / WSL | P1 | **待执行** |
| R2-B2 | A02/A06 | 手机号接口返回 `40013` | 拒绝，不产出 `Verified` | 同上 | 单测 + stub / WSL | P1 | **待执行** |
| R2-B3 | A06 | `watermark.appid` 与配置 AppID 不符 | 拒绝（与 `40013` 互为双重检查） | 同上 | 单测 + stub / WSL | P1 | **待执行** |
| R2-B4 | A05 | 返回缺 `phone_info` / 缺 `watermark` / 缺字段 | 拒绝，不进入身份写事务 | 同上 | 单测 + stub / WSL | P1 | **待执行** |
| R2-B5 | A06 | 请求体夹带 `phone`/`openid`/`role`/`tenantId` | **400**，由 `MemberForms.fields` 白名单拒绝 | 既有 `MemberAccessIT` | 集成 / WSL+PG | — | **待执行** |
| R2-B6 | A06 | 仅凭 `operationId` 或两个 HTTP 200 | **不得**据此推出同人证明；须有平台级判据 | 文档断言 + 用例说明 | 评审项 | — | **待执行** |

### 测试组 C — 解析 / 号码 / 时间（A05 / A06）

| ID | 对应 | 输入/故障 | 可观察断言 | 目标文件 | 层级/环境 | 前置 | 状态 |
|---|---|---|---|---|---|---|---|
| R2-C1 | A05 | HTTP 200 但 `errcode≠0` | 拒绝。**先判 `errcode`，不以 HTTP 状态码作成功判据**（G0 B7，据来源推导） | `WeChatMemberPhoneAuthorizationTest` | 单测 + stub | P1 | **待执行** |
| R2-C2 | A05 | 空响应体 / 畸形 JSON / 字段类型错误 | 安全失败，不泄漏上游正文 | 同上 | 单测 + stub | P1 | **待执行** |
| R2-C3 | A05 | 未知或空 `countryCode` | **在身份写入前拒绝**，不剥区号匹配旧资料 | 同上 | 单测 + stub | **P3 裁定** | **待执行** |
| R2-C4 | A05 | 大陆号码正常 | 按裁定形式取值（倾向 `purePhoneNumber`）；**项目策略，非官方强制** | 同上 | 单测 + stub | **P3 裁定** | **待执行** |
| R2-C5 | A05 | `watermark.timestamp` 早于 5 分钟 / 晚于 30 秒 | 被 `MemberAuthorizationService:52-54` 现有窗口拒绝。**阈值为项目拟定值** | 集成用例 | 集成 / WSL+PG | **P2 裁定** | **待执行** |
| R2-C6 | A05 | provider 用本地 now() 填 `verifiedAt` | **该用例须能失败**——否则窗口校验形同虚设，即 A05 所禁的「用 now 掩盖过期」 | 同上 | 集成 / WSL+PG | **P2 裁定** | **待执行** |
| **R2-C7** | A05 | **实测**真实调用中 `watermark.timestamp` 与服务端接收时刻之差（≥3 次，含「用户慢速点击」场景） | 记录实际偏差分布；**据此才能确定 5 分钟窗口是否安全**。官方未定义该时间戳语义，若其为「用户授权时点」则与 code 的 5 分钟有效期边界重合，正常流程可能被误拒（G0 §5.10、D-G0-3）。**在本用例给出数据前，不得上线严格窗口校验** | 手工记录 + `MemberAuthorizationIT` | 真机/DevTools + 真实调用 | **P5/P6/P7/P9** | **待执行** |

### 测试组 D — 访问令牌（A08 / A09）

| ID | 对应 | 输入/故障 | 可观察断言 | 目标文件 | 层级/环境 | 前置 | 状态 |
|---|---|---|---|---|---|---|---|
| R2-D1 | A08 | 连续两次调用 | 第二次命中缓存，不重复取令牌 | 拟新增 `WeChatAccessTokensTest` | 单测 | — | **待执行** |
| R2-D2 | A08 | `expires_in` 到期 | 按平台返回值保守过期后重取 | 同上 | 单测 | — | **待执行** |
| R2-D3 | A08 | 两个不同 AppID | 缓存按 AppID 隔离 | 同上 | 单测 | — | **待执行** |
| R2-D4 | A08 | 并发首次获取 | 合并为一次刷新（**优化项**，非正确性必需：平台普通模式本身幂等） | 同上 | 单测（并发） | — | **待执行** |
| R2-D5 | A08 | 刷新失败 | **不缓存成功**；下次重取 | 同上 | 单测 | — | **待执行** |
| R2-D6 | A08 | 进程重启 | 重新获取；**无持久化明文 token** | 同上 | 单测 | — | **待执行** |
| R2-D7 | A09 | 令牌明确失效（如 `40001`） | 只失效本地缓存；**走普通模式重取，不得 `force_refresh=true`**；当前授权**安全失败**；**不自动重放旧 phoneCode** | 同上 | 单测 + stub | P1 | **待执行** |
| R2-D8 | A08 | 请求构造 | **必须 POST `/cgi-bin/stable_token`**，请求体含 `grant_type`/`appid`/`secret`，**不含 `force_refresh`**；GET 会得 `43002` | 同上 | 单测 | — | **待执行** |
| **R2-D9** | A08 | 令牌长度 | 存储/传递**不截断**，容纳 ≥512 字符 | 同上 | 单测 | — | **待执行** |
| **R2-D10** | A09 | 平台返回 `40164` | 视为**环境配置失败**，不重试、不降级、不回退手填；日志须可辨识为 IP 白名单问题 | 同上 | 单测 + stub | P7 | **待执行** |
| **R2-D11** | A09 | stub 依次返回 **`42001`**、**`40014`**（两个非 40001 的令牌失效码） | **该用例须能抓到「只认 40001」的实现**。因 R2 采用「靠 `expires_in` 提前量主动刷新、不按码分支」，断言其行为与任意其他 `errcode≠0` **完全一致**（G0 §5.11、N24、D-G0-14） | 同上 | 单测 + stub | — | **待执行** |
| **R2-D12** | A08 | provider 收到**不含 `errcode` 字段**的成功响应体 | **正常判为成功**，不得 NPE、不得误判失败；且必须因缺少业务必需字段而在后续正面校验处拒绝畸形体（G0 §5.11、D-G0-14）。参照既有 `WeChatMiniappSessionExchange:72-78` | 同上 | 单测 + stub | — | **待执行** |

### 测试组 E — 完整网络边界（A09 / A12）

> 本组覆盖 §2.2 指出的**当前缺失**的三项能力，是新增而非复用。

| ID | 对应 | 输入/故障 | 可观察断言 | 目标文件 | 层级/环境 | 前置 | 状态 |
|---|---|---|---|---|---|---|---|
| R2-E1 | A09 | 连接被拒 / 连接超时 | ≤3 秒内有界失败，异常不含 URL 与密钥 | 拟新增传输测试 | 单测（真实本地 socket） | P1 | **待执行** |
| R2-E2 | A09 | 响应头长时间不来 | 有界失败 | 同上 | 单测（真实传输） | P1 | **待执行** |
| R2-E3 | A09 | **响应体慢速分段、每段均未触发读取停滞超时** | **总耗时仍须被 ≤5 秒总期限截断**。此项**现有实现无法通过**（G0 §7.6） | 同上 | 单测（**必须真实传输，mock 无法覆盖**） | P1 | **待执行** |
| R2-E4 | A09 | 超大响应体 | 被大小上限截断并安全失败 | 同上 | 单测（真实传输） | P1 | **待执行** |
| R2-E5 | A09 | 上游 302 指向他处 | **不跟随**（`Redirect.NEVER` 可复用），不携密钥外发 | 同上 | 单测 | — | **待执行** |
| R2-E6 | A09 | 5xx / `45011` 限流 | 安全映射为可解释语义，**不返原始响应/code/URL/密钥** | 同上 | 单测 + stub | P1 | **待执行** |
| R2-E7 | A09 | 一次授权全流程 | **最多登录/取令牌/手机号三次顺序请求，无隐式重试**（计数断言） | 集成 + stub | 集成 / WSL | P1 | **待执行** |
| R2-E8 | A12 | — | **真实传输测试与仅 mock 的区别须在用例说明中写明**；mock 不能证明传输层边界 | 评审项 | 评审 | — | **待执行** |

### 测试组 F — 事务 / 防重 / 恢复（A07 / A10）

> 状态码断言一律依 G0 报告 §6.2 的实际映射，**不得写「一概 409」**。

| ID | 对应 | 输入/故障 | 可观察断言 | 目标文件 | 层级/环境 | 前置 | 状态 |
|---|---|---|---|---|---|---|---|
| R2-F1 | A10 | 正常全流程 | provider 调用发生在**业务锁外**（`NOT_SUPPORTED` 语义保持） | 既有 `MemberConcurrencyIT` 可扩展 | 集成 / WSL+PG | P1 | **待执行** |
| R2-F2 | A07 | 同 operationId + 同载荷 | **409 `operation_completed_reauthenticate`** | `MemberAccessIT` | 集成 / WSL+PG | — | **待执行** |
| R2-F3 | A07 | 同 operationId + 换载荷 | **409 `operation_conflict`** | 同上 | 集成 / WSL+PG | — | **待执行** |
| R2-F4 | A07 | 同材料换 operationId | **409** 授权材料已经使用（`login_digest`/`phone_digest` 命中） | 同上 | 集成 / WSL+PG | — | **待执行** |
| R2-F5 | A07 | 两种并发顺序 | 至多一次提交，无半份数据 | `MemberConcurrencyIT` | 集成（并发）/ WSL+PG | — | **待执行** |
| R2-F6 | A10 | provider 成功后事务回滚 | **零半份**；非 `DataIntegrityViolationException` 的提交期异常落 **500**，**不是 409** | 拟新增用例 | 集成 / WSL+PG | P1 | **待执行** |
| R2-F7 | A10 | 提交成功但回包丢失 | 当时**客户端收不到任何状态码**；**后续同 operationId 重试**才返 409 `operation_completed_reauthenticate`。两个时点必须分开断言 | 同上 | 集成 / WSL+PG | — | **待执行** |
| R2-F8 | A07/A10 | 上游超时导致消费未知 | **不自动重放新 code**；**原样重放原请求**（原 `operationId` + 原 code）应得到正确结果之一：已落库 → 409「上次操作可能已完成」且**不打上游**；未落库 → 正常走上游（G0 §5.4） | 同上 | 集成 + stub / WSL+PG | P1 | **待执行** |
| R2-F9 | A10 | 真实 provider 抛上游异常 | 返回**可解释语义**而非 500 —— 验证 §2.4 缺口已修 | 同上 | 集成 / WSL+PG | P1 | **待执行** |
| **R2-F10** | A07/A10 | 明确失败后**沿用旧 `operationId`** 配新 code | 必得 409 `operation_conflict` —— 证明「明确失败须换新 `operationId`」确为硬约束（G0 §5.4、D-G0-11） | 同上 | 集成 / WSL+PG | — | **待执行** |
| **R2-F11** | A07 | 已落库后重放**原请求原样** | 409 `operation_completed_reauthenticate`，且**上游零调用、零扣费**（stub 计数断言） | 同上 | 集成 + stub / WSL+PG | — | **待执行** |
| **R2-F12** | A07 | 上游已消费但我方未落库，随后换新 code + 新 `operationId` | 正常成功；**旧 code 的材料级防重不误伤新材料** | 同上 | 集成 + stub / WSL+PG | — | **待执行** |
| **R2-F13** | A07 | 小程序端：后端返回 **409 / 500** | 前端必须按 **`statusCode`** 判定（4xx=明确失败、`statusCode === 0`=结果未知），**不得把两者混为一谈**。注：本仓库 `request.js` 已把非 2xx 归一化进 `options.fail` 并保留真实 `statusCode`，故断言改为「**调用方须以 `statusCode === 0` 区分语义**」（G0 §5.8、§5.14、N17） | 小程序端用例 | DevTools / Windows | — | **待执行** |
| **R2-F14** | A07 | 小程序端：请求途中**切后台超过 5 秒**，触发 `fail interrupted` | 必须判定为**结果未知**（`statusCode === 0`），进入「结果未确认」态并引导「重新登录核对」，**不得把旧材料当新材料重交**；若实现选择重放，则重放须发生在**回到前台之后**。既有 `_failed()` 已满足，本用例为回归（G0 §5.14） | 同上 | DevTools / Windows | — | **待执行** |
| **R2-F15** | A07 | 小程序端：`bindgetphonenumber` 回调触发后**连续点击按钮** | 按钮已隐藏或 `disabled`，**不产生第二次授权**。该用例直接对应 0.03 元/次的重复扣费（G0 §5.12、N28、D-G0-16） | 同上 | DevTools / Windows | — | **待执行** |
| **R2-F16** | A07 | 小程序端：授权弹窗存续期间触发路由跳转（含**全局拦截器**的「登录态失效跳登录页」与已排定的跳转 timer） | **不得发生跳转**。官方指出此时跳转会导致收不到 `bindgetphonenumber` 回调 → **已扣费却拿不到 code**，且**无法靠重放补救**（G0 §5.12、N29） | 同上 | DevTools / Windows | — | **待执行** |
| **R2-F17** | A07 | 后端 provider 调用 `getPhoneNumber` 返回任意 `errcode≠0` | **不得自动刷新令牌后重试**（code 可能已消费 → 必败或二次扣费）；断言上游调用次数恰为 1（G0 §5.11） | `WeChatPhoneNumberProviderTest` | 单测 + stub | — | **待执行** |
| **R2-F18** | A07 | 小程序端：真实点击「授权手机号并继续」，**在授权弹窗存续期间按钮 `wx:key` 被轮换**（现有 `beginPhoneAuthorization` 即如此），用户随后确认授权 | **必须收到 `bindgetphonenumber` 回调且归属校验通过**。若回调被静默丢弃，则属「已扣费却拿不到 code」，与 F16 同类且无法补救。**该路径因 G0 守卫未解除、本地只走模拟分支而从未被真实验证**（模拟分支不经按钮归属校验）。**列为真实首次调用前的阻断项**（G0 §5.14、**D-G0-17**） | 小程序端用例 | DevTools / Windows | **P0** | **待执行** |
| **R2-F19** | A07 | 后端回归：同一 `operationId` 先以空姓名触发 `NAME_REQUIRED`，再补姓名重试 | 两次均正常（第二次不得返回 `operation_conflict`）。该行为依赖三条**承重不变量**：`digest` 含 `name`、`NAME_REQUIRED` **早返回且不写 `member_operation`**、`INSERT member_operation` 位于 `enter()` **最后一句**。若后人把 operation 记录前移（「先记意图」是常见重构），用户将被 `operation_conflict` **永久卡死**。已由 `MemberAccessIT:70-82` 守护，此处登记为**不得回归项**（G0 §5.14） | `MemberAccessIT` | 集成 / WSL+PG | — | **已有** |

### 测试组 G — 权限及隐私（A11 / A12）

| ID | 对应 | 输入/故障 | 可观察断言 | 目标文件 | 层级/环境 | 前置 | 状态 |
|---|---|---|---|---|---|---|---|
| R2-G1 | A11 | 第一阶段（authorize）完成 | **不出现任何客户业务资料**；仅返回 token/过期/来源 | `MemberAccessIT` | 集成 / WSL+PG | — | **待执行** |
| R2-G2 | A11 | 第二阶段（enter-clinic） | 既有授权/撤权语义不变 | 同上 | 集成 / WSL+PG | — | **待执行** |
| R2-G3 | A11 | 用户拒绝授权 / 能力不足 | 自然语言说明且可返回；**无暗中手填回退**；工作人员入口仍按既定路径 | 同上 + Page 脚本 | 集成 + DevTools / Windows | — | **待执行** |
| R2-G4 | A11 | 权限未开通 | 安全失败。**不得断言具体错误码**——官方未给（G0 B4 该部分仍未解决） | 拟新增用例 | 单测 + stub | P5 | **待执行** |
| R2-G5 | A12 | 扫描全部响应/日志/异常链/证据 | **不含** AppSecret、access_token、session_key、完整 code、完整手机号、完整 openid | 既有扫描脚本可复用 | 脚本 / WSL | — | **待执行** |
| R2-G6 | A12 | 告警路径 | 仅事件 + 身份 ID + 分类；**手机号仅尾号，openid 不全量输出** | 同上 | 集成 / WSL+PG | — | **待执行** |
| R2-G7 | A12 | 上游正文 | **不直接回传**给客户端 | 同上 | 单测 + stub | P1 | **待执行** |
| R2-G8 | A11 | 来源隔离 | `WECHAT` 与 `FAKE` 来源不混用（`MemberAuthorizationService:55` 语义保持） | `MemberAccessIT` | 集成 / WSL+PG | — | **待执行** |
| **R2-G9** | A11 | 额度耗尽（`e.detail.errno === 1400001`） | **前端**用例：不调后端、不回退手填、给出可理解说明；工作人员入口仍可走（G0 B4、D-G0-10） | Page 脚本 | DevTools / Windows | P5 | **待执行** |
| **R2-G10** | A11/A12 | 文档与契约措辞 | 不得把所得号码描述为「实时核验」；须写明「平台不保证实时验证」（G0 §5.3、D-G0-8） | 评审项 | 评审 | P8 | **待执行** |
| **R2-G11** | A11 | 隐私未声明（`errno 112`） | 前端安全失败、不回退手填、给出可理解说明；**不得因隐私失败而降级为手填**（G0 §5.7） | Page 脚本 | DevTools / Windows | P9 | **待执行** |
| **R2-G12** | A11 | 用户在官方隐私弹窗拒绝（错误码 `103`/`104`） | 同上；且**不重复弹窗骚扰**（平台 10 秒内不再弹，直接报错，前端须能处理该直接报错） | Page 脚本 | DevTools / Windows | P9 | **待执行** |
| **R2-G13** | A11 | 基础库 **< 2.32.3** | 官方明确该区间**不集成隐私功能、不拦截**。断言既有流程不因此分叉、不出现未定义行为（G0 §5.7） | Page 脚本 | DevTools / Windows | P9 | **待执行** |
| **R2-G14** | A12 | 评审项 | **不得新增「按微信错误码分支」的逻辑**；一律 `errcode ≠ 0` 即拒绝（G0 §5.6、§5.11） | 评审项 | 评审 | — | **待执行** |
| **R2-G15** | A11/A12 | 评审项：授权入口的位置 | 授权只在**用户主动发起且与手机号正当相关**的业务动作内触发，**不在启动/首页浏览时弹出**；「不回退手填」不得成为整个小程序的准入门槛（G0 §5.13、N30、D-G0-15） | 评审项 | 评审 | — | **待执行** |
| **R2-G16** | A09 | 日志断言：任一微信失败响应 | 日志须同时含 `errcode` 与 **`rid`**，且**不含** AppSecret、`access_token`、手机号、`openid` 明文（G0 §5.11、N26） | `WeChatPhoneNumberProviderTest` | 单测 + stub | — | **待执行** |

### 测试组 H — 受影响回归（C06–C10）

| ID | 范围 | 可观察断言 | 目标文件 | 层级/环境 | 状态 |
|---|---|---|---|---|---|
| R2-H1 | 既有成员访问回归 | `MemberAccessIT` 全绿 | 既有 | 集成 / WSL+PG | **待执行** |
| R2-H2 | 既有并发回归 | `MemberConcurrencyIT` 全绿 | 既有 | 集成 / WSL+PG | **待执行** |
| R2-H3 | 既有小程序登录回归 | `MiniappAuthIT` 全绿（仅在改动共享网络工厂时才成为必查项） | 既有 | 集成 / WSL | **待执行** |
| R2-H4 | Page 脚本回归 | 既有 Page 脚本全绿 | 既有 | DevTools / Windows | **待执行** |
| R2-H5 | 页面/异步流程 | **仅在确实触及页面或异步流程时**才补新反例，覆盖在途回包与已排定 timer 的所有权边界；**不为测试新建 timer** | 按需 | DevTools / Windows | **待执行** |

### 3.1 计数说明

| 轮次 | 组数/条数 | 分布 |
|---|---|---|
| 原稿（2026-11-01 第一版） | 8 组 57 条 | A7 / B6 / C6 / D8 / E8 / F9 / G8 / H5 |
| 第二次更新（一手核实） | 8 组 61 条 | A7 / B6 / C6 / **D10** / E8 / F9 / **G10** / H5 |
| **第三次更新（盲区处置）** | 8 组 68 条 | A7 / B6 / C6 / D10 / E8 / **F12** / **G14** / H5 |
| **第四次更新（补充取证）** | 8 组 71 条 | A7 / B6 / **C7** / D10 / E8 / **F14** / G14 / H5 |
| **第五次更新（取证收口）** | 8 组 78 条 | A7 / B6 / C7 / **D12** / E8 / **F17** / **G16** / H5 |
| **第六次更新（代码核对）** | **8 组 80 条** | A7 / B6 / C7 / D12 / E8 / **F19** / G16 / H5 |

第二次新增 4 条：D9（令牌长度 ≥512）、D10（`40164` IP 白名单）、
G9（前端 `errno 1400001`）、G10（措辞不得称「实时核验」）；
原 D8（「不得凭空断言配额数字」）因官方数字已取得而改写为请求构造断言。

**第三次新增 7 条**，全部来自 B1/B3/B6 的处置：
F10（旧 `operationId` + 新 code 必得 `operation_conflict`）、
F11（原样重放已落库请求 → 409 且上游零调用零扣费）、
F12（上游已消费未落库 → 换新材料新 ID 可成功）、
G11（隐私未声明 `errno 112`）、G12（官方弹窗拒绝 `103`/`104`）、
G13（基础库 < 2.32.3 不拦截）、G14（不得按微信错误码分支）；
同时 F8 由「不自动重放」改写为**可证伪的双路径断言**。

**第四次新增 3 条**，来自 S5 的一手补证（G0 §5.8–§5.10）：
C7（**实测 `watermark.timestamp` 偏差后才可启用严格窗口**）、
F13（后端 4xx/5xx 进入 `success` 回调 → 必须按 statusCode 判定，
抓「只在 `fail` 分支处理错误」的实现）、
F14（切后台 5 秒 `fail interrupted` → 原样重放且须等回前台）。

**第五次新增 7 条**，来自服务端调用指南、AccessToken 指南与计费排查指南：
D11（`42001`/`40014` 必须与 `40001` 行为一致 —— 抓「只认 40001」的实现）、
D12（成功响应**不含 `errcode`** 时不得 NPE 或误判）、
F15（回调后连点不得重复扣费）、
F16（授权弹窗期间不得路由跳转，含全局拦截器）、
F17（`getPhoneNumber` 失败后**不得**刷新令牌重试，上游调用次数恰为 1）、
G15（授权入口位置的合规评审）、
G16（日志须含 `errcode` 与 `rid` 且不含敏感值）。

**第六次新增 2 条**，来自对仓库既有代码的一手核对（G0 §5.14）：
F18（**授权弹窗存续期间按钮 `wx:key` 被轮换，回调仍须投递且归属校验通过** ——
现有实现即如此写，且因 G0 守卫未解除而从未真实验证，**列为 P0 阻断项**）、
F19（同一 `operationId` 的 `NAME_REQUIRED` → 补姓名流程不得退化为
`operation_conflict`；已由 `MemberAccessIT` 守护，登记为**不得回归项**）。
同时 F13 的断言由「须在 `success` 分支判 statusCode」改写为
「须以 **`statusCode === 0`** 区分明确失败与结果未知」——
因 `request.js` 已在封装层归一化，原断言形态对本仓库不成立；
F14 的「原样重放」由**要求**降级为**可选**，必守项改为「不得重交旧材料」。

**条数是计划量，不是通过量。** 历史 947/13 结果只作基线，
未来按实际执行报告新计数。

---

## 4. 拟执行顺序（依赖 G0 证据，当前不授权实现）

```text
1. openid := code2Session(loginCode).openid        // 失败即止
2. token  := accessTokens.get(appId)               // 依 P4 裁定的取令牌接口
3. info   := getPhoneNumber(code=phoneCode, openid=openid, token)
   // openid 必传 —— 依赖 G0 §1.1「填入后会校验openid和code的绑定关系，
   //                并在不匹配时报错」（证据待独立复核）
4. assert info.watermark.appid == configuredAppId  // 依赖 G0 §3.2 字段表
5. phone  := normalize(info)                       // 未知 countryCode 拒绝，依 P3
6. assert timestampWithinWindow(info.watermark.timestamp)  // 依 P2
7. return Verified(appid, openid, phone, watermark.timestamp, "WECHAT")
```

**全链路最多三次顺序外呼（1、2、3），无隐式重试。**

**边界重申**：stub 能验证本系统**是否按约定传参**，
**不能**证明真实微信具备配对保证。
**严禁**从 `operationId` 或两个 HTTP 200 自行推导同人证明。

---

## 5. 交回与停止点

- 本稿为**准备稿**，交 Codex 复审。
- **文档任务完成 ≠ G0 协议通过 ≠ R2 方案通过 ≠ R2 开发授权**，四者互不替代。
- **不自行进行 R2**；`RuntimeSafety:21-22` 守卫保持原状，默认仍关闭。
- 本轮未触及任何实际代码、测试或真实系统，未建设任何环境。
