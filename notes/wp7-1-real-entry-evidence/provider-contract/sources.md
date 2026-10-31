# WP7.1 G0 官方来源索引（provider-contract）

访问日期：2026-10-31。来源为 developers.weixin.qq.com 官方文档正文。
本索引只记录「访问到的页面与其中被引用的原文位置」，结论见
`notes/2026-10-31-wp7-1-g0-protocol-verification.md`。

## 2026-11-01 订正：证据级别与已知缺口

**证据级别：原会话子代理转述的官方正文，非一手读取，无独立第二方核实。**

- 2026-10-31 原会话的 `web_fetch`/`curl` 被权限策略拦截，正文由具备网络能力的
  research 子代理读取回传；下表「原文」均指子代理回传的逐字摘录。
- 2026-11-01 修订**未重新访问**该站点：当前环境读取微信官方站点已被安全策略阻止，
  且按交接文档要求**不得**换浏览器、代理、镜像或委派子代理绕过限制。
  因此本索引的证据级别**未提升**，下表状态栏的「200」是 **2026-10-31 的历史记录**，
  不表示 2026-11-01 重新验证可用。
- **已知缺口**：全部内容待独立正文核实；「稳定版接口调用凭据」只知其存在，
  未取得接口名、URL、字段与错误码；S6 的 `40163` 适用范围未在专项页确认。

| # | 2026-10-31 记录的 URL | 页面/接口 | 当时状态 | 报告中引用的内容 |
|---|---|---|---|---|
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
短句原文。复审者可按上表 URL 自行比对——**在当前环境无法访问该站点的前提下，
这一步必须由能够合法访问的一方完成**，本索引不以任何方式替代它。
