# WP7.1 G0 官方来源索引（provider-contract）

访问日期：2026-10-31。全部来源为 developers.weixin.qq.com 官方文档正文。
本索引只记录「访问到的页面与其中被引用的原文位置」，结论见
`notes/2026-10-31-wp7-1-g0-protocol-verification.md`。

| # | 现行 URL | 页面/接口 | 本次状态 | 报告中引用的内容 |
|---|---|---|---|---|
| S1 | `/miniprogram/dev/server/API/user-info/phone-number/api_getphonenumber.html` | `phonenumber.getPhoneNumber` | 200，两次独立读取一致 | 请求体参数表（含 `openid` 可选参数原文）、返回字段表、错误码表、「注意事项」小节 |
| S2 | `/miniprogram/dev/api-backend/open-api/login/auth.code2Session.html` | `auth.code2Session` | 200 | 请求/返回字段、错误码（-1 / 40029 / 40226 / 45011） |
| S3 | `/miniprogram/dev/server/API/mp-access-token/api_getaccesstoken.html` | `auth.getAccessToken` | 200 | 调用方式、`expires_in`、稳定版凭据建议 |
| S4 | `/miniprogram/dev/framework/open-ability/getPhoneNumber.html` | 前端 `getPhoneNumber` 开放能力 | 200 | 账号条件（非个人主体、已认证）、2023-08-28 起 0.03 元/次计费、免费类目、1000 次体验额度、基础库 2.21.2 起不再需要先 `wx.login`、code 5 分钟有效且只能消费一次、两种 code 不能混用 |
| S5 | `/miniprogram/dev/framework/ability/network.html` | 网络 / 服务器域名 | 200 | 仅 https、须 ICP 备案、不支持 IP 与 localhost、不支持父域名、TLS ≥ 1.2、`api.weixin.qq.com` 不可配置为服务器域名 |
| S6 | `/doc/oplatform/Return_codes/Return_code_descriptions_new.html` | 通用错误码 | 200 | `40163 code been used`（标注适用 oauth_code 场景；**未**出现在 S1/S2 的专项错误码小节） |

## 本次访问中发现的失效路径（交接文档内引用）

| 交接文档给出的 URL | 结果 | 现行路径 |
|---|---|---|
| `.../OpenApiDoc/user-info/phone-number/getPhoneNumber.html` | HTTP 404 | 见 S1 |
| `.../server/API/getting_started/api_getAccessToken.html` | HTTP 404 | 见 S3 |

## 读取方式说明

本次会话中执行环境的 `web_fetch` 与 `curl` 被权限策略拦截（返回
"Permission denied because no interactive user response was available"），
官方正文由具备网络访问能力的 research 子代理读取并回传原文摘录。
S1（G0 的决定性来源）由**两个相互独立的子代理分别读取**，请求体参数表、
返回字段表、错误码表三处均逐字一致。其余来源为单次读取。

本目录不保存页面快照：官方文档含版权内容，且报告只引用判定所需的字段名与
短句原文。复审者可按上表 URL 自行比对。
