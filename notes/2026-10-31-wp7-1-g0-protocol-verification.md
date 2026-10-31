# WP7.1 G0：微信手机号授权协议核验报告

> 状态：**已交报告，待 Codex 非作者复审。本报告不自称 PASS，不构成 R2 启动依据。**

---

## 0. 执行信息与偏差声明

| 项 | 实际值 |
|---|---|
| 起始提交 | `4460758`（Merge remote origin/main (review docs) into main） |
| 分支 | `main` |
| 起始工作区 | clean（`git status --short` 无输出） |
| 交接文档 | `docs/2026-10-31-g0-protocol-verification-claude-code.md` |
| 核验日期 | 2026-10-31 |

### 0.1 与交接文档预期的偏差（如实记录，供复审者判断证据效力）

1. **执行工具不是交接文档指定的 Claude Code。** 实际执行工具为 **GitHub Copilot CLI**，
   模型为 **Claude Opus 5（`claude-opus-5`）**。交接文档标题与 §2 面向 Claude Code 编写，
   本次由不同载体执行，仓库纪律约束按交接文档原文遵守。
2. **运行环境为 macOS，不是交接文档要求的 WSL。** 本任务为纯文档核验，未运行后端、
   未连数据库、未执行任何测试，环境差异不影响本报告结论；但也因此**不能**以本次执行
   替代任何需要 WSL 内运行的验收。
3. **官方正文不是由本会话直接抓取的。** 本会话的 `web_fetch` 与 `curl` 均被权限策略
   拦截（`Permission denied because no interactive user response was available`）。
   官方正文由具备网络访问能力的 research 子代理读取并回传原文摘录。
   G0 的决定性来源（`getPhoneNumber` 服务端接口页）由**两个相互独立的子代理分别读取**，
   请求体参数表、返回字段表、错误码表三处逐字一致；其余来源为单次读取。
   复审者若要求一手抓取证据，应视本报告为**待一手复核**。
4. 仓库根目录**不存在** `AGENTS.md` 与 `CLAUDE.md`（`ls` 返回 exit 1），
   交接文档 §2 要求的该项前置阅读无对象可读。

### 0.2 本次未执行的事项

- 未运行任何后端测试、未启动应用、未连接数据库、未执行迁移。
- 未调用任何真实微信接口，未产生任何计费调用。
- 未访问云服务器，未读取、未输出任何 AppSecret / access_token / session_key / 真实 code。
- 未修改 backend / miniapp / scripts / 配置 / 规格 / 计划正文 / checkbox / dashboard。
- 未开始 R2，未改动 `RuntimeSafety` 的 G0 守卫。

---

## 1. 建议结论

**倾向：G0 的核心问题「平台是否提供把一次手机号授权与一个确定 openid 关联起来的保证」
—— 官方文档给出了肯定答案，但该保证是「可选启用的单向校验」，只有在 R2 实现
强制传入 openid 时才成立。**

决定性原文（`phonenumber.getPhoneNumber` 请求体参数表，逐字）：

> `openid` | string | 否 | 用户openid， 填入后会校验openid和code的绑定关系，并在不匹配时报错

据此：

- **平台确实持有 code↔openid 的绑定关系，并愿意在服务端为调用方校验它。**
  这正是 WP2.2 材料契约所需、此前被记为「未确认」的那一项。
- 但这个保证有三个必须写清的限定：
  1. **它是可选的。** 参数「否」。不传 openid 时，接口不做任何身份一致性校验，
     会直接返回手机号。`Verified` 里 openid 与 phone 的关联就退化为本地假设。
  2. **它是单向 pass/fail，不是可验证凭证。** 返回体（`errcode`/`errmsg`/`phone_info`）
     与 `phone_info.watermark`（仅 `timestamp`、`appid`）**均不含 openid 或任何用户身份标识**。
     系统只能得到「微信没报错」，拿不到可独立验算的绑定证明。因此**不得**在任何文档中
     把它描述为密码学绑定或签名。
  3. **它把正确性责任放在调用方。** 基础库 2.21.2 起的新方式不再要求先 `wx.login`，
     平台默认不强制配对；是否校验由我们每次请求是否带 openid 决定。
- 因此，**G0 的判定应当是「条件通过」**：协议层面可以支撑 WP2.2 契约，
  **前提是把「getPhoneNumber 请求必须携带本次 code2Session 得到的 openid」
  写成 R2 的硬约束并以用例固定**；若 R2 实现省略该参数，G0 的结论立即不成立。
- 同时仍有若干语义是官方未写明的盲区（见 §5.2），其中「结果未知时能否重试同一 code」
  直接影响 A07/A09/A10 的实现策略，必须按保守方向处理，不能按推测实现。

**本报告不自称独立 PASS。** 最终 G0 是否通过、以及「条件通过」是否足以解除
`RuntimeSafety` 守卫，由 Codex 非作者复审裁定。

---

## 2. 官方来源

来源索引见 `notes/wp7-1-real-entry-evidence/provider-contract/sources.md`（S1–S6）。
证据级别统一为：**官方文档正文**（无一手实调，无第三方资料）。

交接文档给出的两个 URL 在本次访问中已失效，现行路径如下：

| 交接文档 URL | 结果 | 现行路径 |
|---|---|---|
| `.../OpenApiDoc/user-info/phone-number/getPhoneNumber.html` | 404 | `.../server/API/user-info/phone-number/api_getphonenumber.html` |
| `.../server/API/getting_started/api_getAccessToken.html` | 404 | `.../server/API/mp-access-token/api_getaccesstoken.html` |

> 建议：交接文档/计划里引用这两个 URL 的位置应更新。本次按纪律**未改动**计划正文，
> 仅在此登记，由裁定方决定是否修订。

---

## 3. 接口字段事实

### 3.1 `auth.code2Session`（S2）

`GET https://api.weixin.qq.com/sns/jscode2session?appid=&secret=&js_code=&grant_type=authorization_code`

- 返回：`openid`、`session_key`、`unionid`、`errcode`、`errmsg`
- 错误码：`-1` system error｜`40029` code 无效｜`40226` 高风险用户拦截（code blocked）｜`45011` 分钟级限流

### 3.2 `phonenumber.getPhoneNumber`（S1，两次独立读取一致）

`POST https://api.weixin.qq.com/wxa/business/getuserphonenumber?access_token=ACCESS_TOKEN`

请求体：

| 参数 | 类型 | 必填 | 官方说明（原文） |
|---|---|---|---|
| `code` | string | 是 | 手机号获取凭证 |
| `openid` | string | **否** | 用户openid， 填入后会校验openid和code的绑定关系，并在不匹配时报错 |

返回体：`errcode`、`errmsg`、`phone_info`。

| `phone_info` 字段 | 类型 | 官方说明 |
|---|---|---|
| `phoneNumber` | string | 用户绑定的手机号（国外手机号会有区号） |
| `purePhoneNumber` | string | 没有区号的手机号 |
| `countryCode` | string | 区号 |
| `watermark` | object | 数据水印 |

| `watermark` 字段 | 类型 | 官方说明 |
|---|---|---|
| `timestamp` | number | 用户获取手机号操作的时间戳 |
| `appid` | string | 小程序appid |

**返回体内不含 openid、unionid 或任何其他用户身份标识。**

错误码：

| errcode | 错误描述 | 官方解决方案 |
|---|---|---|
| `-1` | system error | 系统繁忙，此时请开发者稍候再试 |
| `40013` | invalid appid | 请求appid身份与获取code的小程序appid不匹配 |
| `40029` | code 无效 | js_code无效 |
| `45011` | api minute-quota reach limit mustslower retry next minute | API 调用太频繁，请稍候再试 |

「注意事项」小节原文：**「本接口无特殊注意事项」**。

### 3.3 `auth.getAccessToken`（S3）

`GET https://api.weixin.qq.com/cgi-bin/token?grant_type=client_credential&appid=&secret=`
，`expires_in` 在 7200 秒以内；官方推荐改用「稳定版接口调用凭据」。

### 3.4 两种 code 的时效与一次性（S4）

- `wx.login` 的 js_code 与 `getPhoneNumber` 的 phone code：**均 5 分钟有效、均只能使用一次**。
- 官方明确：两种 code **作用不一样、不能混用**。
- 基础库 **2.21.2** 起的新方式**不再需要**先调 `wx.login`。

### 3.5 账号与域名条件（S4、S5）

- `getPhoneNumber` **仅对非个人主体且已完成认证的小程序开放**。
- 自 **2023-08-28** 起每次成功调用**收费 0.03 元**；政务民生、公立医疗机构、
  学历教育等类目免费；每账号 1000 次体验额度。
- 服务器域名：仅 https、必须 ICP 备案、不能用 IP 或 localhost、不支持父域名、TLS ≥ 1.2。
- **`api.weixin.qq.com` 不能配置为服务器域名** —— 与现有「两个接口都只在后端调用」
  的设计一致，这条反过来证明该设计是唯一合法形态。

---

## 4. 关联校验策略（服务端最小校验顺序）

下表描述从客户点击到 provider 返回 `Verified` **之前**的服务端校验顺序。
**不是可运行兑换代码**，不含重试/缓存/事务实现。

| # | 步骤 | 输入来源 | 执行后可当作受信事实的内容 | 拒绝条件 | 官方依据 / 盲区 |
|---|---|---|---|---|---|
| 1 | 收到 `loginCode` + `phoneAuthorizationCode` | 客户端 | **无**。两者此刻都只是不透明字符串 | 任一缺失/超长/非字符串 | 客户端自报一律不可信 |
| 2 | 取 access_token | 本地缓存或 `auth.getAccessToken` | 当前 AppID 的调用凭据 | 取不到则整体失败 | S3 |
| 3 | `code2Session(loginCode)` | 步骤 1 | **`openid`**：本次会话主体。`session_key` 本流程不需要，不落库 | `errcode≠0`；`openid` 为空 | S2 |
| 4 | `getPhoneNumber(code=phoneCode, openid=步骤3的openid)` | 步骤 1 + 步骤 3 | 微信已校验「该 phone code 确实绑定该 openid」 | `errcode≠0`（含 `40013` 跨 AppID、`40029` code 无效、`45011` 限流） | S1：「填入后会校验openid和code的绑定关系，并在不匹配时报错」。**openid 必传，不得省略** |
| 5 | 校验 `watermark.appid` | 步骤 4 返回 | 材料确属本小程序 | 与配置 AppID 不一致 | S1。与步骤 4 的 `40013` 形成双重检查 |
| 6 | 判定号码归属国 | `countryCode` / `purePhoneNumber` / `phoneNumber` | 可写入身份的号码形态 | `countryCode` 非预期值时**拒绝**，不得剥区号后当本地号 | S1 字段语义；**本系统策略，非平台强制** |
| 7 | 判定材料时点 | `watermark.timestamp` | 用户执行授权的时刻 | 过旧 / 未来时间 | S1 字段语义；容忍窗口为本系统策略 |
| 8 | 组装 `Verified` | 3–7 | `applicationId`=watermark.appid；`openid`=步骤3；`phone`=步骤6 结果；`verifiedAt`=watermark.timestamp；`source`=WECHAT | 任一缺失则不产出 | — |

伪代码（示意，非实现）：

```text
openid        := code2Session(loginCode).openid                 // 失败即止
phoneInfo     := getPhoneNumber(phoneCode, openid)              // openid 必传；不匹配→平台报错
assert phoneInfo.watermark.appid == configuredAppId
phone         := normalize(phoneInfo)                           // 未知 countryCode → 拒绝
assert timestampWithinWindow(phoneInfo.watermark.timestamp)
return Verified(watermark.appid, openid, phone, watermark.timestamp, WECHAT)
```

### 4.1 该策略成立的边界

步骤 4 是整条链路**唯一**把 openid 与手机号绑在一起的环节，且这个绑定
**不可事后验算**（返回体无 openid）。所以：

- 省略 openid 参数 → 步骤 4 退化为「拿号」，`Verified` 的 openid↔phone 关联变成
  本地拼装的假设。**这必须作为 R2 的硬失败条件，而不是建议。**
- 步骤 5 的 appid 比对**不能**替代步骤 4：watermark 只能证明「材料来自本小程序」，
  不能证明「材料来自这个 openid」。

---

## 5. 盲区与保守处理

### 5.1 已确认可依赖的事实

code↔openid 绑定校验（需主动传参）、`40013` 跨 AppID 拒绝、两种 code 各自
5 分钟且一次性、watermark 的 appid 与 timestamp、返回体无身份标识。

### 5.2 官方未写明的事项（**不得按推测实现**）

| # | 盲区 | 检索范围 | 保守处理 |
|---|---|---|---|
| B1 | 调用超时导致「是否已消费 code」未知时，能否重试同一 code | S1/S2/S4/S6 均未提及 | **不自动重放**。按已消费处理，让客户重新授权取新材料 |
| B2 | `watermark` 是否具备防伪/防重放用途 | S1 只给字段说明；「注意事项」原文为「本接口无特殊注意事项」 | 只当**可读的上游声明**使用（appid 比对、时点判断），**不当防伪凭证** |
| B3 | `40163 code been used` 是否适用于本场景 | 仅见于 S6 通用错误码页，标注 oauth_code 场景；S1、S2 的专项错误码小节均未列入 | 不预设该码会出现；按「任何 `errcode≠0` 一律拒绝」处理，不按码分支放行 |
| B4 | 权限未开通的专用错误码 | S1/S2/S4 三份均未出现 | A11「权限未开」场景不能断言具体错误码，只能断言「失败且不回退手填」 |
| B5 | access_token 并发获取/刷新的具体限制数字 | S3 未给 | 刷新合并、失败不缓存；不依赖未公布的配额数字 |
| B6 | 隐私协议配置的强制性要求 | S4 正文未写明 | 不在本报告断言；A11 隐私相关断言需另行核实 |
| B7 | HTTP 200 但 `errcode≠0` 的组合 | S1/S2 未逐字写出 | 属**据来源推导**（错误码表存在即意味着须判 errcode）。实现上一律先判 `errcode`，不以 HTTP 状态码作为成功判据 |

---

## 6. 反例场景与验收映射

「平台可否区分」= 仅凭微信返回能否判定；「本系统可否区分」= 加上本地校验后能否判定。

> 注意：`LocalMemberPhoneAuthorization` 通过 `l != p` 判断两份材料是否同一 Fixture，
> 那是**夹具自身的配对保证**。本节一律不把 stub 的拒绝能力写成平台能力。

| # | 场景 | 平台可否区分 | 本系统可否区分 | 拟判定 | 证据 | 将来验证层级 |
|---|---|---|---|---|---|---|
| 1 | 同一用户的 loginCode + 本人 phoneCode | 是（校验通过） | 是 | **接受**，产出 `Verified` | S1 绑定校验原文 | 集成（U/P） |
| 2 | A 的 loginCode + B 的 phoneCode（跨人混用） | **是**，前提是请求带 openid；不带则**否** | 是（取决于实现是否传 openid） | **拒绝** | S1：不匹配时报错 | 集成（P），需夹具断言「请求体确实带了 openid」 |
| 3 | 跨 AppID 材料 | **是** | 是（再加 watermark.appid 比对） | **拒绝** | S1 `40013`「请求appid身份与获取code的小程序appid不匹配」 | 集成（P） |
| 4 | 过期 / 已消费的 code | 是（`40029`，code2Session 另有 `40226`） | 是 | **拒绝**，引导重新授权 | S1/S2 错误码；S4 五分钟且一次性 | 集成（P） |
| 5 | 结果未知（超时 / 连接中断 / 5xx） | **否** | **否** | **拒绝且不重放**，返回可重来的有界失败 | B1 为盲区，取保守方向 | 集成（U/J） |

### 6.1 A02、A05–A12 逐项映射

| 用例 | 本报告对应内容 | 状态 |
|---|---|---|
| **A02** G0 核对官方字段、关联保证和错误 | §3 字段/错误码表、§4 可执行校验策略、§6 反例、§5.2 盲区 | **本报告即交付物**。关联保证已查实且**未**被写成密码学绑定；缺失项按保守方向停住，无手填替代 |
| **A05** 正常兑换与 HTTP200 内含 errcode、空体、畸形 JSON、缺字段、错应用、旧/未来时间、异常国家码 | §4 步骤 4–7；B7（先判 errcode）；步骤 6 异常国家码拒绝；步骤 7 时点判断 | 判据已齐。`verifiedAt` 取 `watermark.timestamp`，不伪造本地时间掩盖过期 → 见 §7.3 |
| **A06** 错关联/跨 AppID 材料、前端自报 phone/openid/role/tenantId | §6 场景 2、3；§4 步骤 1（客户端自报一律不可信） | 跨 AppID 与跨人混用均有平台级判据；多余伪证字段由 `MemberForms.fields` 白名单拒绝 |
| **A07** code 过期/重复；并发同 ID、同材料换 ID、同 ID 换载荷 | §6 场景 4；B1；`MemberAuthorizationService` 的 `login_digest`/`phone_digest` 防重 | **外部一次性（平台 `40029`）与本地 DB 防重是两类判据，报告中已分开**；B1 决定「未知结果」归入不可重放一侧 |
| **A08** access_token 命中/到期/并发刷新/失败/重启 | §3.3；B5 | 用 `expires_in`、按 AppID 隔离、刷新失败不缓存、不持久化明文 token。具体并发配额为盲区，用例不得断言数字 |
| **A09** token 无效、超时、5xx、限流、重定向、超大体 | §6 场景 5；B1；`45011` | **不自动重放旧 phoneCode**；不跟随携密钥重定向（现有 `WeChatMiniappSessionExchange` 已禁重定向，可沿用） |
| **A10** provider 成功后事务失败、提交后丢回包、并发完成晚到 | §4.1、B1 | 平台侧材料此时**已消费**，回滚后不可假称未消费；只能返安全 409 并要求重新授权。报告明确该结论来自保守处理而非官方承诺 |
| **A11** 开关/权限未开、用户拒绝、隐私未同意/能力不足 | B4、B6；§3.5 账号条件 | 「非个人主体 + 已认证」为硬条件（S4），可据此解释不可用；但**专用错误码与隐私强制性是盲区**，用例只能断言「失败 + 不手填回退」 |
| **A12** 证据中不得出现密钥、完整 code、完整 phone/openid | §0.2；本报告与 sources.md 全文 | 本报告**未出现**任何真实 AppID、AppSecret、token、session_key、code、手机号或 openid |

---

## 7. 与现有代码接缝的差异

基线接缝：`MemberPhoneAuthorization.exchange(String loginCode, String phoneAuthorizationCode)`
→ `Verified(applicationId, openid, phone, verifiedAt, source)`。

### 7.1 端口签名可以不改

`exchange` 只收两份原始材料，由实现内部完成 code2Session → getPhoneNumber 两步。
官方协议完全适配这一形状：openid 在**实现内部**产生并立即作为参数回传给
getPhoneNumber。**不需要把 openid 提升到端口签名上。**

但正因为 openid 只存在于实现内部，「是否真的传了 openid」在端口层面不可见。
→ **建议 R2 用一条集成用例断言 getPhoneNumber 请求体中实际携带了 openid**，
而不是只断言最终 `Verified` 的字段值。否则 §1 的「条件」无法被持续保证。

### 7.2 `Verified` 五字段的填充来源

| 字段 | 来源 | 说明 |
|---|---|---|
| `applicationId` | `watermark.appid` | `MemberAuthorizationService:52` 已与 `settings.getApplicationId()` 比对，无需改动 |
| `openid` | `code2Session` 返回 | 已校验非空 |
| `phone` | 见 §7.3 | 现有正则 `[0-9]{6,20}` |
| `verifiedAt` | 见 §7.4 | — |
| `source` | 固定 `WECHAT` | — |

### 7.3 号码字段选取（需裁定）

官方给三个字段。现有契约是单个 `phone` + `[0-9]{6,20}`。

- 大陆号码：`countryCode` = `86`，此时 `purePhoneNumber` 即 11 位手机号，
  与存量客户资料格式一致 → **建议取 `purePhoneNumber`**。
- **非大陆或 `countryCode` 为空/未预期值时必须在身份写入前拒绝。**
  若直接取 `purePhoneNumber` 而忽略区号，不同国家的同号段会**误匹配到既有客户**
  （`MemberAuthorizationService:77` 的 `locateOrCreateByPhone` 按手机号定位）。
  这是数据层面的真实风险，不是理论风险。
- 本项是**本系统策略**，官方不强制。需裁定是否纳入 R2 范围。

### 7.4 `verifiedAt` 取值（需裁定）

`LocalMemberPhoneAuthorization` 用本地时间。官方 `watermark.timestamp` 的定义是
**「用户获取手机号操作的时间戳」**，是材料的真实时点。
A05 明确要求「不伪造 verifiedAt 掩盖平台材料过期」→ **真实实现应取
`watermark.timestamp`，不得用本地 now() 覆盖。**
夹具可继续用本地时间，但两者语义差异应在 R2 中显式处理。

### 7.5 `RuntimeSafety` 守卫不因本报告改变

`RuntimeSafety:21-22` 在 `loopbase.member.phone-authorization-enabled=true` 时
直接启动失败，注释写明 "G0 is unresolved"。
**本报告不修改该守卫，也不建议在 Codex 复审完成前修改。** 即使 G0 判为条件通过，
解除守卫也属于 R2 工作，须在 §1 的硬约束与 §7.3/§7.4 裁定落地之后。

### 7.6 可沿用的网络约束

`WeChatMiniappSessionExchange` 已有：`@ConditionalOnProperty(havingValue="real")`、
connectTimeout 3s / readTimeout 5s、禁止重定向、处理微信以 `text/plain` 返回 JSON 的
行为、异常包装避免泄漏含 secret 的 URL。
getPhoneNumber 适配器**建议沿用同一套约束**，直接服务于 A09、A12。

---

## 8. G0–G3 各自状态

| 门槛 | 本次判定 | 依据 |
|---|---|---|
| **G0** 协议与材料契约 | **条件通过（待复审裁定）** | §1。条件为「R2 必须强制传 openid」+ §7.3/§7.4 裁定 |
| **G1** 账号资质 | **未就绪，且本次无法核实** | S4：需非个人主体 + 已完成认证；2023-08-28 起 0.03 元/次。本次**未**核实目标小程序主体类型、认证状态、类目是否属免费范围、余额/额度 |
| **G2** 域名与备案 | **未就绪** | S5：https + ICP 备案 + 非 IP。本次未核实实际域名与备案状态 |
| **G3** | 本次未核验 | 不在交接文档 §4 范围内 |

G1 的「每次成功调用 0.03 元」对本项目有直接影响：小诊所场景下调用量小，
成本不是问题；但**它意味着每一次集成测试打真实接口都在花钱**，
R2 的用例设计应默认走夹具，真实调用只做极少量人工验证。

---

## 9. 待裁定事项（交 Codex / 项目方）

| # | 事项 | 建议 |
|---|---|---|
| D-G0-1 | G0 判「条件通过」是否成立 | 若成立，须把「getPhoneNumber 必传 openid」写入 R2 验收硬条件 |
| D-G0-2 | §7.3 号码字段与国家码拒绝策略 | 取 `purePhoneNumber`，未知 `countryCode` 拒绝 |
| D-G0-3 | §7.4 `verifiedAt` 取 `watermark.timestamp` | 建议采纳 |
| D-G0-4 | 交接文档/计划中两个 404 URL 是否修订 | 本次按纪律未改，建议修订 |
| D-G0-5 | 本报告官方正文经子代理读取（§0.1.3），是否需一手复核 | 由复审者决定 |

---

## 10. 交回说明

- 起始提交：`4460758`；结束提交：见本次 commit。**未 push。**
- 改动文件：本报告、`notes/wp7-1-real-entry-evidence/provider-contract/sources.md`、
  `notes/implementation-progress.md` 末尾追加段落。
- 未改动任何产品代码、配置、规格、计划正文、checkbox、dashboard。
- **不启动 R2**，等待 Codex 非作者复审。
