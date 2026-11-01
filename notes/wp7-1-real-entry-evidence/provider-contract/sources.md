# WP7.1 G0 官方来源索引（provider-contract）

访问日期：2026-10-31。来源为 developers.weixin.qq.com 官方文档正文。
本索引只记录「访问到的页面与其中被引用的原文位置」，结论见
`notes/2026-10-31-wp7-1-g0-protocol-verification.md`。

## 2026-11-01 第二次订正：已一手核实（取代下方第一次订正）

**证据级别：S1–S4 与新增 S3b 已由本机 `web_fetch` 一手直接读取官方页核实。**

- 本次重新取证经**项目方在场明确授权**解除上一轮「不得重新抓取」的限制。
  上一轮的拦截原因是 `Permission denied because no interactive user response was
  available`（**缺少交互审批**，非安全策略硬阻断）；所取均为**公开文档**，
  不涉任何凭据或隐私数据；**未使用浏览器、代理、镜像，也未委派子代理**。
- 核实结果：原子代理转述与官方正文**逐字一致**，未发现转述错误。
- **全部来源均已一手核实**（2026-11-01 补齐 S5 后，不再有「仅转述」的来源）。
  S6 的原记录路径本次 DNS/TLS 失败，但已由 **S6b** 现行路径一手补证。
- **盲区处置（2026-11-01 更新）**：**B2、B3、B6 已解决**（分别由 S10、S6b、S8+S9）；
  **B1 已重新分类为设计问题并给出解法**（不依赖官方文档，见报告 §5.4；
  其判别规则由 S5 提供官方依据，见报告 §5.8）；
  **B4 再解一项**（隐私未声明 `errno 112`）。
  **仅剩「账号权限未开通的专用错误码」一项仍无官方依据。**
- **元观察（两条，均降低「找不到」的证据价值）**：
  1. `wx.login` 页正文链接的 code2Session 路径本次 **404**，
     即**官方站内部链接自身就会失效**。故本索引记录的「某路径 404」
     仅用于订正表述，**不应被当作证据质量指标**。
  2. **抓取通用错误码页时存在系统性丢行**：`40001`/`40013`/`40014`/`45011`/`48001`
     全部缺失，而相邻码齐全；但其中 `40013`/`45011` 确凿印在 S1，
     `40001`/`40014` 确凿印在 S14/S15。
     → **本索引中一切「未找到 X」只意味着「本次未取得」，不意味着「官方未收录」。**

| # | 现行 URL | 页面/接口 | 2026-11-01 状态 | 引用内容 |
|---|---|---|---|---|
| S1 | `/miniprogram/dev/server/API/user-info/phone-number/api_getphonenumber.html` | `phonenumber.getPhoneNumber` | **200，一手读取** | 首句「接口应在服务器端调用，不可在前端直接调用」、请求体参数表（含 `openid` 可选参数原文）、返回字段表、`watermark`、错误码表（-1/40013/40029/45011）、「本接口无特殊注意事项」、支持服务通信二次加密和签名、第三方权限集 id 18 |
| S2 | `/miniprogram/dev/server/API/user-login/api_code2session.html` | `auth.code2Session` | **200，一手读取**（路径已变更，见下） | 查询参数四项必填、返回字段、错误码（-1/40029/40226/45011）、「本接口无特殊注意事项」、适用范围 |
| S3 | `/miniprogram/dev/server/API/mp-access-token/api_getaccesstoken.html` | `auth.getAccessToken` | **200，一手读取** | 调用方式、`expires_in`、错误码（含 **40164 IP 白名单**、**40243 AppSecret 冻结**）、不同应用类型 token 互相隔离 |
| **S3b** | `/miniprogram/dev/server/API/mp-access-token/api_getstableaccesstoken.html` | `auth.getStableAccessToken`（**新增**） | **200，一手读取** | POST `/cgi-bin/stable_token`、请求体四字段、普通/强制刷新两模式、1 万次/分钟与 50 万次/天、强制刷新 20 次/天且间隔 30 秒、平台提前 5 分钟更新、存储 ≥512 字符、与 getAccessToken 完全隔离、错误码含 40164/43002/45009 |
| S4 | `/miniprogram/dev/framework/open-ability/getPhoneNumber.html` | 前端 `getPhoneNumber` 开放能力 | **200，一手读取** | 账号条件（非个人主体、已认证、境外主体仅部分地区）、0.03 元/次、免费类目、1000 次体验额度三版共用、**查询节点与扣费节点**、**`errno 1400001` 额度不足**、`phone-number-no-quota-toast`、基础库 2.21.2、code 5 分钟一次性、两种 code 不能混用、**「不保证是实时验证」**、**「用户可自主添加号码」**、**实时验证组件 `getRealtimePhoneNumber` 的存在** |
| S5 | `/miniprogram/dev/framework/ability/network.html` | 网络 / 服务器域名 | **200，一手读取**（2026-11-01 补证） | 仅 https、须 ICP 备案、不支持 IP 与 localhost（局域网 IP 除外、禁本机 IP）、不支持父域名、TLS ≥ 1.2 与证书要求、`api.weixin.qq.com` 不可配置且「应将 AppSecret 保存到后台服务器」、**端口必须完全一致（不配端口则连 `:443` 都不能带）**、**`success` 回调含任意 statusCode**、**后台 5 秒 `fail interrupted` 且回前台前无法再请求**、默认超时 60s、最大并发 10、`referer` 固定不可设 |
| S6 | `/doc/oplatform/Return_codes/Return_code_descriptions_new.html` | 通用错误码 | 转述；**本次访问 DNS/TLS 失败**，已由 S6b 取代 | `40163 code been used` |
| S7 | `/miniprogram/dev/framework/open-ability/login.html` | 小程序登录（框架页） | **200，一手读取**（页内标注「最后一次编辑于 2026-06-16」） | 登录时序、`session_key` 不得下发到小程序、code 只能使用一次；**S2 现行路径由本页正文链接定位** |
| **S8** | `/miniprogram/dev/framework/user-privacy/PrivacyAuthorize.html` | 小程序隐私协议开发指南（**新增**） | **200，一手读取** | **「仅有在指引中声明所处理的用户信息，才可以调用……若未声明，对应接口或组件将直接禁用」**、2023-10-17 起无条件强制、官方隐私弹窗「无需开发者适配开发」、`errno 112`、`appid privacy api banned`、错误码 103/104、基础库 2.32.3 起支持 `getPhoneNumber\|agreePrivacyAuthorization` 耦合按钮、低于 2.32.3 不拦截 |
| **S9** | `/miniprogram/dev/framework/user-privacy/miniprogram-intro.html` | 用户隐私保护指引内容介绍（**新增**） | **200，一手读取** | 隐私类型与接口对照表：**「收集你的手机号」↔ `<button open-type="getPhoneNumber">`、`<button open-type="getRealtimePhoneNumber">`** |
| **S10** | `/miniprogram/dev/server/getting_started/api_signature.html` | 接口调用加密与签名（**新增**） | **200，一手读取** | 签名 `RSAwithSHA256`/`SM2withSM3`、加密 `AES256_GCM`/`SM4_GCM`、后台「API 安全」配置密钥、AAD 格式 `urlpath\|appid\|timestamp\|sn`、「只有部分 API 支持加解密」 |
| **S6b** | `/doc/oplatform/developers/errCode/` | 通用错误码（**S6 的现行可访问路径**） | **200，一手读取**（S6 原记录路径本次 DNS/TLS 失败） | `40029 invalid code / 无效的 oauth_code`、`40163 code been used / oauth_code已使用`、`40099 invalid code, this code has consumed.`、`40164`、`41004` 等 |
| **S11** | `/miniprogram/dev/api/open-api/login/wx.login.html` | `wx.login`（**新增**） | **200，一手读取** | **code 有效期五分钟**（一手确认，此前仅见于框架页 S7）、支持 `timeout` 参数、`fail` 回调自 2.24.0 起带 `errno`；**本页正文链接的 code2Session 路径 404** |
| **S12** | `/miniprogram/dev/component/button.html` | `button` 组件（**新增**） | **200，一手读取**（含属性表，分段读取） | `open-type` 合法值：`getPhoneNumber`（≥1.2.0）、`getRealtimePhoneNumber`（≥2.24.4）、`agreePrivacyAuthorization`（≥2.32.3）；**前两者在小程序插件中不能使用**；`phone-number-no-quota-toast` **默认 true、最低基础库 3.0.1**；**`bind:getphonenumber` Tips：「触发回调后应立即隐藏手机号按钮组件，或置为 disabled 状态，避免用户重复授权手机号产生额外费用」** |
| **S13** | `/doc/oplatform/developers/dev/guide` | 服务端 API 调用指南（**新增**） | **200，一手读取** | **「调用失败时会固定返回 `errcode` 和 `errmsg`」**、**「API 调用成功时，部分接口不会返回 `errcode` 和 `errmsg`」**、POST 的 `access_token` 走 QueryString 其余走 JSON body、三种 Token 类型 |
| **S14** | `/doc/oplatform/developers/dev/AccessToken` | AccessToken 使用指南（**新增**，页内「最后一次编辑于 2026-06-25」） | **200，一手读取** | 有效期 2 小时、**重复获取导致上次失效**、建议中控服务器、刷新时**新老令牌 5 分钟内都可用**、存储 ≥512 字符、**三个失效错误码 `42001`/`40001`/`40014` 及完整 JSON 示例（含 `rid`）**、「两者都可正常获取，**推荐使用稳定版**」 |
| **S15** | `/miniprogram/dev/server/API/mp-access-token/api_getaccesstoken.html` | `getAccessToken` 完整错误码表（**S3 的补充读取**） | **200，一手读取** | `-1`、`40001`、`40002`、`40013`、`40125`、**`40164` 调用接口的IP地址不在白名单中（解决方案：请在接口IP白名单中进行设置）**、`40243`、`41004`、**`50004` 禁止使用 token 接口**、**`50007` 账号已冻结**；**API 诊断工具** `/console/devtools/debug` |
| **S16** | `/miniprogram/dev/framework/open-ability/PhoneNumberGuide.html` | 手机号计费误差问题排查指南（**新增**） | **200，一手读取** | **回调后须立即隐藏或 disable 按钮，否则用户继续点击造成额外授权和计费**；**授权弹窗期间调用 `wx.reLaunch`/`navigateTo`/`redirectTo`/`navigateBack` 可能导致收不到 `bindgetphonenumber` 回调**；官方对账口径为 We 分析埋点 + 提供 `timestamp,openid` 清单 |

### 本次新发现的路径失效

| URL | 本次结果 | 现行路径 |
|---|---|---|
| `/miniprogram/dev/api-backend/open-api/login/auth.code2Session.html` | **404** | 见 S2 |
| `/miniprogram/dev/server/API/login/api_code2session.html`（推测） | **404** | 见 S2 |
| `/miniprogram/dev/OpenApiDoc/user-login/code2Session.html`（**由 `wx.login` 官方页正文链接给出**） | **404** | 见 S2 |

---

## 2026-11-01 第一次订正（已被上方第二次订正取代，保留备查）

**证据级别：原会话子代理转述的官方正文，非一手读取，无独立第二方核实。**

- 2026-10-31 原会话的 `web_fetch`/`curl` 被权限策略拦截，正文由具备网络能力的
  research 子代理读取回传；下表「原文」均指子代理回传的逐字摘录。
- 2026-11-01 修订**未重新访问**该站点：当前环境读取微信官方站点已被安全策略阻止，
  且按交接文档要求**不得**换浏览器、代理、镜像或委派子代理绕过限制。
  因此本索引的证据级别**未提升**，下表状态栏的「200」是 **2026-10-31 的历史记录**，
  不表示 2026-11-01 重新验证可用。
- **已知缺口**：全部内容待独立正文核实；「稳定版接口调用凭据」只知其存在，
  未取得接口名、URL、字段与错误码；S6 的 `40163` 适用范围未在专项页确认。

| # | 2026-10-31 记录的 URL | 页面/接口 | 当时状态 | 报告中引用的内容 ||---|---|---|---|---|
| S1 | `/miniprogram/dev/server/API/user-info/phone-number/api_getphonenumber.html` | `phonenumber.getPhoneNumber` | 200，两次独立读取一致 | 请求体参数表（含 `openid` 可选参数原文）、返回字段表、错误码表、「注意事项」小节 |
| S2 | `/miniprogram/dev/api-backend/open-api/login/auth.code2Session.html` | `auth.code2Session` | 200 | 请求/返回字段、错误码（-1 / 40029 / 40226 / 45011） |
| S3 | `/miniprogram/dev/server/API/mp-access-token/api_getaccesstoken.html` | `auth.getAccessToken` | 200 | 调用方式、`expires_in` 上限；「推荐稳定版凭据」一句**仅记录存在，资料不足** |
| S4 | `/miniprogram/dev/framework/open-ability/getPhoneNumber.html` | 前端 `getPhoneNumber` 开放能力 | 200 | 账号条件（非个人主体、已认证）、2023-08-28 起 0.03 元/次计费、免费类目、1000 次体验额度、基础库 2.21.2 起不再需要先 `wx.login`、code 5 分钟有效且只能消费一次、两种 code 不能混用 |
| S5 | `/miniprogram/dev/framework/ability/network.html` | 网络 / 服务器域名 | 200 | 仅 https、须 ICP 备案、不支持 IP 与 localhost、不支持父域名、TLS ≥ 1.2、`api.weixin.qq.com` 不可配置为服务器域名 |
| S6 | `/doc/oplatform/Return_codes/Return_code_descriptions_new.html` | 通用错误码 | 200 | `40163 code been used`（标注适用 oauth_code 场景；**未**出现在 S1/S2 的专项错误码小节） |

## 2026-10-31 访问中报 404 的路径（归属已订正）

| URL | 来源 | 当时结果 | 当时记录的现行候选 |
|---|---|---|---|
| `.../miniprogram/dev/OpenApiDoc/user-info/phone-number/getPhoneNumber.html` | **原 G0 任务文档第 60 行确有此链接** | 404 | 见 S1 |
| `.../miniprogram/dev/server/API/getting_started/api_getAccessToken.html` | **原任务文档未给出**，子代理自行尝试的路径 | 404 | 见 S3 |

**订正**：原索引称两条均为「交接文档内引用」。核对原 G0 任务文档第 58–61 行，
其只给出四个 URL（login.html、framework 的 getPhoneNumber.html、
OpenApiDoc 的服务端手机号接口、network.html），**不含任何取令牌接口 URL**。
把第二条记成「交接文档给出的链接失效」是错误，本次订正。
两条的「现行候选」均为 2026-10-31 记录，本次**未重新核验**。

## 取证方式说明

本目录不保存页面快照：官方文档含版权内容，且报告只引用判定所需的字段名与
短句原文。复审者可按上表 URL 自行比对。

**2026-11-01 更新**：上方第二次订正表中标「200，一手读取」的条目，
已由本机直接访问官方页核实，复审者比对时应以该表的**现行 URL** 为准，
不要使用本页下方历史表中的旧路径（其中 S2 的旧路径已 404）。

## 2026-11-01 第三次补充：代码核对（非文档来源）

G0 报告 §5.14 一节的证据**不来自官方文档，而来自本仓库自身的代码**。
之所以单列，是因为此前几轮里有若干「关于代码」的断言
（前端是否只写 `fail` 分支、是否会沿用旧 `operationId`、是否在弹窗期间跳转等）
是由交接文档**转述**而来，未经读码确认。本轮逐条核对后，
改正了 1 条写错的结论、确认了 6 条、并发现 1 条新风险。

| 代号 | 文件 | 用途 |
|---|---|---|
| **C1** | `miniapp/utils/request.js` | 请求封装的失败归一化形态（`statusCode === 0` 为结果未知） |
| **C2** | `miniapp/pages/member/member.js` | `_begin()` / `_failed()` / `beginPhoneAuthorization()` / `authorizePhone()` / `_api()` |
| **C3** | `miniapp/pages/member/member.wxml` | 授权入口的合规判定（D-G0-15 / P10） |
| **C4** | `backend/.../WeChatMiniappSessionExchange.java` | 可空 `errcode` 的既有正确范本 |
| **C5** | `backend/.../MemberEntryService.java` | `enter()` 的三条承重不变量 |
| **C6** | `backend/.../MemberAccessIT.java` | 已守护上述不变量的既有集成测试 |

**这些是只读核对，本轮未修改任何代码。**
行号在报告正文中给出，复审者可直接按文件比对。
