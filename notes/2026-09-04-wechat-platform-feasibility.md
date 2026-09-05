# 2026-09-04 微信生态对「小微商户 AI 助理 SaaS 平台」的可行性边界调研

- 调研日期：2026-09-04（§1.6 为 2026-09-05 增补——第五轮外部评审发现 spec 引用的事实未入账本；§1.1 的关注前提为同日十轮评审后补账）
- 服务对象：LoopBase（面向小微商户的 AI 助理平台；试点=牙科诊所）
- 方法：全部结论优先引用微信官方文档原文（developers.weixin.qq.com / mp.weixin.qq.com / developer.work.weixin.qq.com / open.weixin.qq.com 的具体页面），每条证据附 URL。官方文档无法确认的结论显式标注「未从官方文档确认」及来源等级。

## 来源等级说明

| 等级 | 含义 |
|---|---|
| A | 本次调研直接抓取到的官方文档页面原文 |
| B | 官方文档页面存在、能确认能力存在，但细节（参数/数字）本次未完整抓取 |
| C | 未从官方文档确认：行业常识 / 推断（在文中显式标注） |

> 备注：本次会话 Web 搜索工具不可用（403），调研以直接抓取已知官方 URL 为主；部分旧版文档 URL（offiaccount 系）已重定向到新版服务指南结构（doc/service/guide/…），文中给出的 URL 为实际抓取成功的地址。

---

## 1. 服务号主动触达能力现状

### 1.1 模板消息：官方文档仍在线、仍可用（仅认证服务号）

- 结论：模板消息接口仍是官方文档的现行能力，页面明确写「模板消息能力可正常使用」。仅「认证后的服务号」可申请。**发送对象须为已关注该服务号的用户——主规格 §7.2「已关注 → 模板消息可用」的承重前提以此条为事实来源（2026-09-05 十轮评审后补账，等级 A）**。每账号同时可用 25 个模板；日调用上限 10 万次，粉丝数超过 10W/100W/1000W 时上限相应提升。模板消息可携带跳转：`url`（跳网页/H5）与 `miniprogram`（`appid`+`pagepath` 跳小程序），两者同时填写时优先跳小程序。
- 证据：
  - 「不合法的 OpenID ，请开发者确认 OpenID （该用户）是否已关注公众号，或是否是其他公众号的 OpenID」——**发送接口错误码 40003 的解决方案原文**：发送对象按已关注用户设计，未关注即落入错误码排查路径—— https://developers.weixin.qq.com/doc/service/api/notify/template/api_sendtemplatemessage （2026-09-05 补账，等级 A）。**残留（等级 C）**：未关注 openid 的具体错误码（40003 或其他）未从全局错误码页确认——该页 URL 已随文档树重组、未能抓取；注册后实测一条发送即可定码，不影响「已关注 → 可用」的正面前提
  - 「只有认证后的服务号才可以申请模板消息的使用权限并获得该权限」「当前每个账号的模板消息的日调用上限为10万次，单个模板没有特殊限制」「每个账号可以同时使用25个模板」—— https://developers.weixin.qq.com/doc/offiaccount/Message_Management/Template_Message_Interface.html
  - 「模板跳转链接（海外账号没有跳转能力,url 和 miniprogram 同时不填，无跳转，url 和 miniprogram 同时填写，优先跳转小程序）」「miniprogram：跳转小程序时填写……appid：小程序appid……pagepath：小程序跳转路径」—— https://developers.weixin.qq.com/doc/service/api/notify/template/api_sendtemplatemessage
- 未从官方文档确认（等级 C）：2020 年前后微信曾公告「新认证服务号不再开放模板消息、改用订阅通知」的政策调整。本次未能抓到该公告原文（官方公告页抓取失败）；且模板消息接口文档当前仍写「模板消息能力可正常使用」「认证服务号可以申请」，两者并存。**建议**：以目标账号在公众平台后台的实际可申请状态为准，开发前用真实账号验证一次。

### 1.2 订阅通知（公众号）：一次性订阅=1 条/次授权；长期订阅仅公共服务类目

- 结论：
  - 一次性订阅：用户订阅一次，认证服务号可不限时间地下发 1 条对应通知（每授权一次=1 条）。
  - 长期订阅：可长期多次下发，但「仅向政务民生、医疗等公共服务领域开放」。
  - 已关注用户下发到号内，未关注用户也**能收到**（下发到「服务通知」）——即订阅通知不要求用户先关注。
  - **现行服务号 bizsend 接口不提供独立 H5 跳转**：可选 `page` 仅允许绑定小程序内页面；不填则卡片无跳转。旧 `/doc/offiaccount/Subscription_Messages/api.html` 曾写可跳图文/网页/小程序，但该旧文档树已重组，不能继续作为本项目服务号接口的承重依据。
- 证据：
  - 「通知类型：分为一次性订阅和长期订阅」「一次性订阅：指用户订阅一次，认证服务号可不限时间地下发一条对应的订阅通知」「长期订阅：指用户订阅一次，认证服务号可长期多次下发通知」—— https://developers.weixin.qq.com/doc/offiaccount/Subscription_Messages/intro.html
  - 「长期订阅通知仅向政务民生、医疗等公共服务领域开放」—— https://developers.weixin.qq.com/doc/offiaccount/Subscription_Messages/intro.html
  - 下发位置的旧文档引文保留作历史线索；跳转能力以现行服务号发送接口为准：「点击模板卡片后的跳转页面，仅限本小程序内的页面」—— https://developers.weixin.qq.com/doc/service/api/notify/notify/api_sendnewsubscribemsg.html
- 未从官方文档确认（等级 C）：长期订阅的具体类目清单未公开在文档页；**商业医疗机构（民营牙科诊所）是否属于「医疗等公共服务领域」而可申请长期订阅，官方文档没有给出答案，需在开放平台/公众平台后台申请时向官方核实**。推断：该政策面向政务民生与公共服务机构，商业机构大概率不在列，不能作为主依赖。

### 1.3 群发接口：服务号每月 4 条（自然月）

- 结论：服务号每月（自然月）4 条群发权限，订阅号每天 1 条。可全部粉丝或按标签群发（另有按 OpenID 列表单独接口）。开启「API 群发保护」后，群发全部用户需管理员在后台确认，否则失败。群发前有原创校验，非人工审核。
- 证据：
  - 「订阅号每天1条的群发权限」「服务号每月（自然月）4条的群发权限」「可选择发送给全部用户或某个标签」「群发全部用户时需要等待管理员进行确认」—— https://developers.weixin.qq.com/doc/service/guide/product/message/Batch_Sends.html
- 含义：每日/每周全员推送不可行；每月 4 次的「图文群发」是上限内的低频通道。

### 1.4 客服消息：48 小时窗口，窗口外不能主动发

- 结论（公众号）：
  - 用户向服务号发消息 → 48 小时内可发 5 条客服消息。
  - 关注服务号、扫描二维码、点击自定义菜单（仅「点击推事件、扫码推事件、扫码推事件且弹出提示框」3 种菜单类型）→ 触发窗口但仅 1 分钟内可发 3 条。
  - 窗口外无主动发送能力。
- 证据：
  - 「用户发送消息 → 5条 / 48小时」「点击自定义菜单 → 3条 / 1分钟」「关注服务号 → 3条 / 1分钟」「扫描二维码 → 3条 / 1分钟」「仅有点击推事件、扫码推事件、扫码推事件且弹出"消息接收中"提示框这3种菜单类型」—— https://developers.weixin.qq.com/doc/service/guide/product/kf/intro.html
- 结论（小程序客服消息，商户侧对话可用）：
  - 用户在小程序内发消息 → 48 小时内可发 5 条客服消息；用户进入客服会话（open-type=contact）→ 1 分钟内可发 2 条。
- 证据：
  - 「开发者可以在一段时间内（目前为 48 小时）调用客服接口」「用户发送消息：5 条 / 48 小时」「用户进入客服消息：2 条 / 1 分钟」「需要将 button 组件 open-type 的值设置为 contact，当用户点击后就会进入客服会话」—— https://developers.weixin.qq.com/miniprogram/dev/framework/open-ability/customer-message/send.html 、 https://developers.weixin.qq.com/miniprogram/dev/framework/open-ability/customer-message/customer-message.html

### 1.5 小程序订阅消息（会员侧）

- 结论：一次性订阅=用户授权一次发 1 条；日下发上限：开通支付能力的小程序 3kw/日，未开通 1kw/日（当前配额口径）。长期订阅在本页仅有金融类目示例，完整类目清单未在文档页公开。
- 证据：
  - 「次数限制：开通支付能力的小程序下发上限是3kw/日，没开通的是1kw/日」—— https://developers.weixin.qq.com/miniprogram/dev/framework/open-ability/subscribe-message.html
- 未从官方文档确认（等级 C）：小程序长期订阅的类目清单（页面仅见「金融业-银行、金融业-收单商户服务」示例）；商业医疗机构是否可用长期订阅。

### 1.6 发送结果回执与事件推送细节（2026-09-05 增补，spec v5/v6 的事实底座；同日六轮评审后二次补账；七轮评审后三次补账）

> 本节由第五轮外部评审驱动增补：v5 的 spec 引用了 40249、订阅事件字段、subscribe_msg_sent_event、TEMPLATESENDJOBFINISH 等事实但未入账本，且「模板消息同步即最终」被官方文档推翻。以下全部为直接抓取官方文档页面原文（等级 A）。六轮评审发现仍有两条 spec 承重事实未入账（体验版调试、防重入 key）与一条订阅通道 msgid 事实缺口，同日二次补账（标"补 2"）。**七轮评审证实补 2 的「订阅消息事件 MsgID 与发送返回同源」为跨产品误引（引文出自小程序文档，通道是服务号 bizsend），并驱动三次补账（标"补 3"）：直接核验了服务号订阅通知发送接口 bizsend 的返回参数表——无 msgid，事实与 spec v7 声称的底座相反，v7 该行作废，spec v8 重设计订阅通道回执建模。**

- **模板消息发送接口同步返回 msgid + errcode**（等级 A）：
  - 「`"msgid number 消息id"`」「`"errcode number 错误码"`」及返回示例「`"errcode":0,"errmsg":"ok","msgid":200228332`」—— https://developers.weixin.qq.com/doc/service/api/notify/template/api_sendtemplatemessage
- **模板消息有异步发送结果事件 TEMPLATESENDJOBFINISH**（等级 A）——同步成功 ≠ 送达：
  - 字段：ToUserName、FromUserName、CreateTime、MsgType、Event、**MsgID**、Status；示例「`<Event><![CDATA[TEMPLATESENDJOBFINISH]]></Event> <MsgID>200163836</MsgID> <Status><![CDATA[success]]></Status>`」；失败状态示例「`failed:user block`」「`failed: system failed`」—— https://developers.weixin.qq.com/doc/offiaccount/Message_Management/Template_Message_Interface.html
- **错误码 40249 禁止发送营销内容**（等级 A，发送接口错误码表）：
  - 「`40249 禁止发送营销内容`」（该行未给出解决方案说明）；接口页另有原则表述「不支持广告等营销类消息以及其他所有可能对用户造成骚扰的消息」—— https://developers.weixin.qq.com/doc/service/api/notify/template/api_sendtemplatemessage 、 https://developers.weixin.qq.com/doc/offiaccount/Message_Management/Template_Message_Interface.html
- **订阅授权/拒收事件的官方字段**（等级 A，**无通用事件 id、无 MsgId**）：
  - 弹窗操作场景：ToUserName、FromUserName、CreateTime、TemplateId、SubscribeStatusString、PopupScene（TemplateId 描述为「模板 id（一次订阅可能有多条通知，带有多个 id）」；PopupScene 合法值「1 弹窗来自 H5 页面」「2 弹窗来自图文消息」）；管理订阅场景：ToUserName、FromUserName、CreateTime、TemplateId、SubscribeStatusString，且「仅推送用户拒收通知」—— https://developers.weixin.qq.com/doc/service/guide/product/subscription_messages/push.html
- **订阅通知发送结果事件 subscribe_msg_sent_event 字段**（等级 A，**含 MsgID**）：
  - ToUserName、FromUserName、CreateTime、TemplateId、**MsgID（消息 id）**、ErrorCode（「推送结果状态码（0表示成功）」）、ErrorStatus（推送结果状态码文字含义）—— https://developers.weixin.qq.com/doc/service/guide/product/subscription_messages/push.html
- **微信服务器事件推送的重试机制**（等级 A）：
  - 「微信服务器在五秒内收不到响应会断掉连接，并且重新发起请求，总共重试三次」；回复空串则「微信服务器不会对此作任何处理，并且不会发起重试」—— https://developers.weixin.qq.com/doc/offiaccount/Message_Management/Passive_user_reply_message.html
  - **来源范围说明**：该原文出自公众号「被动回复用户消息」文档，描述的是微信服务器向开发者服务器推送消息/事件的重试行为；对异步回执事件（TEMPLATESENDJOBFINISH、subscribe_msg_sent_event）推送的重试适用面未在文档中单独明示——回执事件本身也可能按同机制重试，spec 的回执处理按「至多一次状态迁移」幂等设计，不依赖重试次数。
- **~~订阅消息事件的 MsgID 与发送接口返回值同源~~（补 2 登记，补 3 作废——跨产品误引）**：
  - 补 2 引的「**消息id（调用接口时也会返回）**」出自**小程序**订阅消息文档（ https://developers.weixin.qq.com/miniprogram/dev/framework/open-ability/subscribe-message.html ）；但 spec 的订阅通知通道走的是**服务号** bizsend 接口，**服务号**的事件推送文档中 MsgID 字段说明仅「消息 id」二字、无「调用接口时也会返回」表述（ https://developers.weixin.qq.com/doc/service/guide/product/subscription_messages/push.html ）。七轮评审指出该误引，补 3 直接核验服务号发送接口返回参数表后证实：bizsend 同步返回**无 msgid**（见下条），「同源」的前提不存在。此条保留作误引修正记录，**不得再作为任何设计的事实依据**。
- **服务号订阅通知发送接口 bizsend 的同步返回参数表：仅 errcode + errmsg，无 msgid**（等级 A，补 3——spec v8 订阅通道回执重设计的事实底座）：
  - 接口页： https://developers.weixin.qq.com/doc/service/api/notify/notify/api_sendnewsubscribemsg.html （path `/cgi-bin/message/subscribe/bizsend`；适用范围：公众号（仅认证）、服务号（仅认证））
  - 返回参数仅两行：「`errcode number 错误码`」「`errmsg string 错误描述`」；返回示例「`{"errcode":0,"errmsg":"ok"}`」——**参数表中无 msgid 字段**。
  - 「无特殊错误码，可参考通用错误码」「本接口无特殊注意事项」。
  - 请求参数：template_id（必）、page（否，「点击模板卡片后的跳转页面，**仅限本小程序内的页面**」）、touser（必）、data（必）、miniprogram_state（必，「developer为开发版；trial为体验版；formal为正式版；默认为正式版」）、lang（必，正文语言）。
  - **文档自相矛盾迹象（等级 C，注册后实测）**：代码示例含 `"client_msg_id":"MSG_000001"` 但参数表无 client_msg_id；代码示例含参数表未列的 `miniprogram` 对象（appid、pagepath）。参数表与代码示例至少有一处失真，**发送返回是否实际携带 msgid/client_msg_id 以注册后实测为准**；在实测前，设计不得假设 bizsend 返回可用于回执关联的标识。
  - **产品事实（补 3）**：订阅通知模板卡片的 page 跳转目标「仅限本小程序内的页面」——服务号订阅通知的跳转端是**小程序页面**，无独立 H5 落地能力（与模板消息可跳 url 不同）；此事实影响「会员侧仅 H5、无小程序」假设——会员要点开订阅通知卡片即需进入绑定的小程序。
- **服务号订阅通知事件推送 = 三事件，字段口径（等级 A，补 3 重新核验）**：
  - subscribe_msg_popup_event（用户操作订阅通知弹窗）：FromUserName、CreateTime、TemplateId（「模板 id（一次订阅可能有多条通知，带有多个 id）」）、SubscribeStatusString（accept=「用户点击"同意"」/reject=「用户点击"取消"」）、PopupScene（「场景」：1=「弹窗来自 H5 页面」、2=「弹窗来自图文消息」）
  - subscribe_msg_change_event（用户管理订阅通知）：**仅推送 reject**
  - subscribe_msg_sent_event（发送订阅通知，场景=「调用 bizsend 接口发送通知」）：ToUserName、FromUserName、CreateTime、TemplateId、MsgID（「消息 id」，无更多说明）、ErrorCode（「推送结果状态码（0表示成功）」）、ErrorStatus（「推送结果状态码文字含义」）；脚注「*失败仅包含因异步推送导致的系统失败」
  - 全部出自 https://developers.weixin.qq.com/doc/service/guide/product/subscription_messages/push.html （补 2 已登记其中两事件字段，补 3 补齐三事件全口径并确认 MsgID 说明无「调用接口时也会返回」字样）
- **文档树重组（补 3，影响后续核验的 URL 体系）**：
  - 旧 `/doc/offiaccount/` 文档树已拆分为 `/doc/subscription/`（公众号，原订阅号）与 `/doc/service/`（服务号）两套；旧 offiaccount 部分页面（如 Subscription_Message/api.html）现只返回升级公告。**本项目通道是认证服务号，核验一律走 `/doc/service/` 树**；既有引文中 offiaccount 路径的（模板消息事件页、被动回复页）仍可访问，暂沿用。
- **模板消息发送接口的防重入参数 client_msg_id**（等级 A，补 2）：
  - 「`client_msg_id string 防重入id。对于同一个openid + client_msg_id, 只发送一条消息,10分钟有效,超过10分钟不保证效果。若无防重入需求，可不填`」—— https://developers.weixin.qq.com/doc/service/api/notify/template/api_sendtemplatemessage
- **开发者工具与真机调试模式跳过服务器域名校验**（等级 A，补 2——第一关联调路径的底座）：
  - 「在微信开发者工具中及手机开启调试模式时，不会进行服务器域名的校验。」；正式域名要求：「小程序只可以跟指定的域名进行网络通信」「域名必须经过 ICP 备案」（HTTPS/WSS）—— https://developers.weixin.qq.com/miniprogram/dev/framework/ability/network.html
- 未从官方文档确认（等级 C）：**重试发起的请求内容是否与原请求完全相同**（原文只写「重新发起请求」）——若重试内容有变化，按内容计算的自然幂等键可能失效；设计上以「余额为保守计数」的产品语义兜底（主规格 §7.2），注册后用真实回调验证重试内容一致性。~~另（等级 B）：订阅消息发送接口返回参数表的字段名与结构~~（补 3 已核验：服务号 bizsend 返回参数表仅 errcode/errmsg、无 msgid，等级 A，见上；遗留等级 C 项=代码示例与参数表不一致处——client_msg_id、miniprogram 对象——注册后实测真实返回）。

---

## 2. 会员侧轻量主动入口

### 2.1 H5 网页授权（OAuth2）

- 结论：仅认证服务号可用（「已认证的政府、事业单位和媒体类型的公众号也有权限」）。`snsapi_base` 静默授权，只能拿 openid；`snsapi_userinfo` 弹出授权页、需用户手动同意，可拿昵称、头像（注：2021-10-20 起服务号用户信息接口不再返回性别及地区）。需在后台配置「网页授权域名」，`code` 只能用一次、5 分钟过期。
- 证据：
  - 「网页授权支持已认证的服务号使用」「snsapi_base：不弹出授权页面，直接跳转，只能获取用户openid」「snsapi_userinfo：弹出授权页面，可通过openid拿到昵称、性别、所在地」「这种授权需要用户手动同意」「只有当scope为'snsapi_userinfo'时返回 unionid」「code只能使用一次，5分钟未被使用自动过期」—— https://developers.weixin.qq.com/doc/service/guide/h5/auth.html
  - 2021-10-20 起不返回性别/地区（同一页面顶部公告）。

### 2.2 通知/菜单携带链接跳转

- 结论：跳转能力齐备——
  - 模板消息：`url` 跳 H5、`miniprogram`（appid+pagepath）跳小程序；
  - 公众号订阅通知：现行 bizsend 的卡片跳转仅支持绑定小程序页面，不能直接跳 H5；`page` 不填则无跳转；
  - 自定义菜单：`VIEW` 事件跳网页链接，`view_miniprogram` 事件跳小程序路径（事件里携带小程序路径）。
- 证据：
  - 见 1.1、1.2 引用；菜单： 「VIEW：点击菜单跳转链接时……EventKey：设置的跳转URL」「view_miniprogram……EventKey：跳转的小程序路径」—— https://developers.weixin.qq.com/doc/offiaccount/Custom_Menus/Creating_Custom-Defined_Menu.html

### 2.3 公众号自定义菜单

- 结论：服务号可用；按钮事件类型含 CLICK、VIEW（跳链接）、view_miniprogram（跳小程序）、scancode_push、pic_*、location_select；支持「个性化菜单」（不同用户群体看到不同菜单）。
- 证据：
  - 「创建个性化菜单……让公众号的不同用户群体看到不一样的自定义菜单」及事件类型表—— https://developers.weixin.qq.com/doc/offiaccount/Custom_Menus/Creating_Custom-Defined_Menu.html
- 未从官方文档确认（等级 C）：菜单数量上限（一级 3 个、每个一级下二级 5 个）与 miniprogram 按钮是否要求公众号已关联该小程序，本次未抓到原文，但为公众平台通用规则，开发时以后台校验为准。

---

## 3. 一个认证服务号 + 一个小程序服务多商户

### 3.1 unionid / openid 机制

- 结论：**同一微信开放平台账号**下的移动应用、网站应用、小程序、小游戏、公众号、服务号、微信小店等，同一用户 unionid 唯一。即：把认证服务号和小程序绑定到同一个微信开放平台账号后，用户在两端是同一个 unionid，可据此打通会员身份。openid 仍是「每应用不同」的（服务号 openid 与小程序 openid 不同），unionid 是跨应用唯一标识。网页授权只有在 scope=snsapi_userinfo 且服务号绑定开放平台后才返回 unionid。
- 证据：
  - 「只要是同一个微信开放平台账号下的移动应用、网站应用、小程序、小游戏、公众号、服务号、微信小店……用户的 UnionID 是唯一的」—— https://developers.weixin.qq.com/miniprogram/dev/framework/open-ability/union-id.html
  - 「只有当scope为'snsapi_userinfo'时返回 unionid」—— https://developers.weixin.qq.com/doc/service/guide/h5/auth.html
- 未从官方文档确认（等级 C）：一个开放平台账号可绑定的公众号/小程序数量上限（行业通行为各 50 个），本次未抓到官方原文。

### 3.2 两种「多商户」架构

- 模式 A：平台方自持 1 个认证服务号 + 1 个小程序，所有商户共用账号，会员数据按平台内部 tenant_id 隔离。
  - 可行性：技术上完全可行（unionid 在同一开放平台账号下唯一；同一微信用户在所有商户下是同一个 openid/unionid，平台内部维护「用户—商户—会员」多对多关系即可，不需要微信侧做任何事）。前身项目 docs/06 已确立「openid/unionid 不直接作为跨租户主键、手机号优先作业务识别依据」的正确原则。
  - 代价：会员（粉丝）全部混在一个号里、推送按商户品牌化受限、商户无法带走自己的会员资产、多商户共用一个「客服消息窗口/群发额度/模板额度」。
- 模式 B（官方提供的多商户载体）：第三方平台（服务商）模式。每商户注册自己的认证服务号/小程序，扫码授权给平台；平台作为服务商代开发、代运营。
  - 证据：「第三方服务商可以通过调用官方接口能力，为商家提供公众号代运营、小程序代注册、代开发等服务」「获取商家扫码授权后，为商家提供代开发、代运营公众号和小程序服务」「商家只需要将部分权限授权给服务商即可，且可以随时解除授权」「由微信团队面向所有通过开发者资质认证的第三方开发者提供的官方平台」—— https://developers.weixin.qq.com/doc/oplatform/Third-party_Platforms/2.0/product/Third_party_platform_appid.html
  - 这是有赞/微盟类 SaaS 的通行模式。平台需「开发者资质认证」（企业主体）；商户各自的主体、认证、类目由商户负责。
- 先例（等级 C，未从官方文档确认）：挂号/预约类平台（微医、114 挂号等）与连锁品牌（连锁口腔、连锁零售）普遍采用「集团/平台一个主体注册一个服务号 + 一个小程序，多门店/多机构共用，内部按机构/门店隔离」或「服务商代运营多商户」两种模式之一；微信官方不提供「一个账号服务多商户」的专门文档，第三方平台文档即官方提供的多商户载体。

### 3.3 主体要求

- 结论：
  - 服务号：官方表述为面向「企业和组织」——「服务号：给企业和组织提供更强大的业务服务与用户管理能力」（对比订阅号「为媒体和个人提供一种新的信息传播方式」）。即个人主体不能注册服务号（推断其为注册规则，等级 A 表述支持 + C 级细节确认）。
  - 小程序：医疗相关类目**仅非个人主体**可选；个人主体开放类目不含医疗。
- 证据：
  - 公众号类型描述—— https://mp.weixin.qq.com/
  - 小程序服务类目页：「医疗服务」类目仅在非个人主体分类下；个人主体开放类目仅含物流、教育（仅信息展示）、交通（代驾）、生活服务、餐饮（排队）、旅游（出境WiFi）、工具、商业服务、体育等，且「生活服务-丽人」明确「不包含医疗美容服务，如提供医疗美容服务，需选择对应医疗类目」—— https://developers.weixin.qq.com/miniprogram/product/material/
- 含义：牙科诊所小程序必须选「医疗服务」类目，需企业/组织主体，且需《医疗机构执业许可证》或《中医诊所备案证》《诊所备案证》（三选一）；「就医服务」（挂号、缴费、查报告单）也是可选医疗子类目。个人开发者无法正式发布医疗小程序（可开发版/体验版调试，正式发布受限）。微信认证费用与年审金额本次未抓官方原文（等级 C，行业通行为 300 元/年/主体）。

---

## 4. 商户侧入口

### 4.1 小程序内自建聊天界面（AI 对话）

- 结论：可行。`wx.connectSocket` 提供 WebSocket 长连接，最大并发 5 个；服务器域名须为 HTTPS/WSS、通过 ICP 备案、在小程序后台配置，不能配父域名/IP/localhost；小程序退后台后网络请求 5 秒未完成会被中断、回前台前无法发请求（影响长连接重连/心跳策略，可接受）。
- 证据：
  - 「wx.connectSocket 的最大并发限制是 5 个」「小程序必须使用 HTTPS/WSS 发起网络请求」「小程序进入后台运行后，如果 5s 内网络请求没有结束，会回调错误信息 fail interrupted」—— https://developers.weixin.qq.com/miniprogram/dev/framework/ability/network.html
- 含义：AI 助手聊天界面、消息列表、会话状态机全部可自建，属于普通 Web 开发范畴；微信不按条数限制小程序内自建会话（消息配额只约束微信官方消息通道：订阅消息/客服消息/模板消息）。

### 4.2 从个人微信会话向小程序转发内容

- 结论：**不存在把个人微信聊天记录整段转发进小程序的官方能力**（等级 C：官方能力清单中无此能力，微信消息类型仅限客服消息/订阅消息等固定通道）。用户只能：
  - 手动复制文本 → 在小程序内粘贴；
  - 截图 → 通过 `wx.chooseMedia`（相册/拍摄）上传到小程序。
- 证据（能力存在性）：
  - 选图/拍摄：`wx.chooseMedia`（媒体→视频分类下，选择图片/视频、相册/拍摄）—— https://developers.weixin.qq.com/miniprogram/dev/api/media/video/wx.chooseMedia.html
  - 录音：`wx.getRecorderManager` / `RecorderManager`（start/stop/pause/resume）—— https://developers.weixin.qq.com/miniprogram/dev/api/media/recorder/wx.getRecorderManager.html
- 未从官方文档确认（等级 C）：录音授权（scope.record）与格式限制细节、微信官方语音转文字（同声传译插件）的开放条件与费用。

### 4.3 商户侧信息录入的现实路径

- 结论：小程序内自建实时对话适合作为 AI 助理主入口，且不受微信官方消息条数配额。**当前 v1 输入选择 = 打字 + 手工粘贴文本**；拍照/截图上传和录音 + ASR 在平台能力上可行，但属于后续输入增强，不能从“能力可行”推导为 v1 前置。

---

## 5. 对照路线：企业微信（仅作参照）

### 5.1 客户联系：可添加个人微信客户

- 结论：企业微信员工可添加个人微信用户为「外部联系人/微信客户」进行工作沟通；官方能力含客户列表/详情、客户标签、客户群、企业群发、客户朋友圈、在职/离职继承、获客助手。前提：企业微信需企业主体认证（等级 C 细节未抓原文）；基础添加免费、获客助手等增值收费（等级 C 行业事实，未抓官方价目）。
- 证据：
  - 「企业内的员工可以添加外部企业的联系人进行工作沟通，外部联系人分为企业微信联系人和微信联系人两种类型」「配置了客户联系功能的成员所添加的外部联系人为企业客户」；目录含客户管理、客户群管理、客户朋友圈、企业群发、获客助手、在职/离职继承—— https://developer.work.weixin.qq.com/document/path/92109

### 5.2 会话存档：资质与同意要求

- 结论（硬约束）：
  - 存档对象：开启存档员工的工作沟通内容（内部会话 + 员工与外部联系人的会话）。
  - 员工侧：开启存档的员工登录客户端会经过「告知页面」，告知后企业才可通过 API 获取其内部会话。
  - 客户侧：员工与外部联系人（含个人微信客户）的会话，**必须经外部联系人同意**才会存档——「只有外部用户同意了当前会话的存储，才会进行存储」，且外部用户会收到「存储邀请」。
  - 数据获取：拉取仅限 5 天内的数据（需实时消费，不能补拉历史）。
- 证据：
  - 「开启存档的员工登录客户端，进入企业后会经过告知页面，获知后可继续使用」「员工在企业内的会话内容，经告知员工后，企业可通过API获取」「员工与外部联系人的会话内容，经外部联系人同意后，企业可通过API获取」—— https://developer.work.weixin.qq.com/document/path/91361
  - 「只有外部用户同意了当前会话的存储，才会进行存储」「外部用户会收到不同金融版企业的存储邀请」「拉取仅限5天内的数据」—— https://developer.work.weixin.qq.com/document/path/91552
  - 「企业可以统一设置存档的员工范围，并通过API获取开启存档员工的工作沟通内容」—— https://developer.work.weixin.qq.com/document/path/91360
- 未从官方文档确认（等级 C）：会话存档的收费方式与金额（按存档账号数/按接口调用量的具体价目未抓到官方原文；文档提及「金融版」场景）。企业微信侧使用前是否需签署专门协议也未抓到原文。

### 5.3 个人微信聊天记录的第三方读取

- 结论：不存在合规的第三方读取个人微信聊天记录的方案（等级 C，基于官方能力边界推断）。会话存档仅覆盖企微侧会话且需双方同意+5 天窗口；个人微信对话本身无任何开放接口给第三方读取。任何「爬取/外挂读取个人微信聊天」均为违规且高风险，本项目不应设计此类能力。

---

## 6. 前身项目调研总结（ShopCoveAI/docs/06-wechat-integration.md）

该文档是一份「接入原则 + 待验证清单」，深度为方向级（约 30 条要点），没有抓取过官方配额/窗口数字。

- 到 2026 年仍有效的结论：
  - 企业主体认证服务号优先；公众号与小程序尽量同主体；unionid 需开放平台绑定、只作辅助线索不跨租户合并；openid 不直接作为患者/会员业务主键；手机号优先作为同一租户内业务识别依据；「不同租户下同一手机号可以分别存在」——这些与本次调研的 unionid/多商户结论一致，是正确的设计底座。
  - 「通知不能假设无限制推送」「店员手动复制话术兜底」「公众号菜单作为稳定自助入口」「小程序码 + 场景参数（tenant_id/scene/referral_code）」——均为正确且仍成立。
- 本次调研补全/修正：
  - 「模板消息 vs 服务通知取决于账号类型/类目」→ 现在更精确：模板消息仍可用（日 10 万次上限），长期方向是订阅通知；订阅通知「未关注也能下发到服务通知」+「可跳小程序」是两个利好事实，前身文档未覆盖。
  - 前身未覆盖的新增硬约束：客服消息 48h/5 条窗口、群发服务号每月 4 条、网页授权仅认证服务号且 2021-10-20 起不再返回性别/地区、小程序医疗类目仅企业主体+执业/备案资质。
  - 前身未覆盖企微对照路线（会话存档需客户同意、5 天拉取窗口）。
- 过时/存疑：前身文档未涉及模板消息与订阅通知的迁移政策（本次同样未能从官方公告确认，见 1.1，标注未确认）；「服务号订阅消息（长期）」前身未提类目限制，本次确认长期订阅仅公共服务领域（商业医疗是否可申请未确认）。

---

## 7. 对本平台设计的直接影响（逐条）

### 7.1 「服务号每日给会员推简报」——不可行，必须重构
- 约束：服务号群发每月 4 条（自然月）且群发全员需管理员确认；客服消息只有 48h/5 条窗口；模板消息受 10 万次/日上限（且新号能否申请未确认）；长期订阅仅公共服务类目（商业医疗大概率不可用，未确认）。
- 替代模式：
  1. **一次性订阅通知为主触达通道**：每次会员产生动作后授权一次，对应发 1 条通知。若产品有会员小程序，卡片可跳其具体页面；LoopBase 当前会员端仅 H5，因此卡片不配置 `page`、只作提醒，H5 由公众号菜单进入。把「推送」建模成「事务触发、一次授权一条」，不建模成每日批量简报。
  2. **每月 ≤4 次的图文群发**：作为运营层低频通道（如月度简报），按标签群发。
  3. **自取入口**：LoopBase 当前会员侧由公众号菜单 VIEW 跳 H5；`view_miniprogram` 与会员小程序首页仅是平台可用能力，不是当前会员端路径。商户侧高频简报由商户小程序首页承载。
  4. **各通道前提彼此独立，不得合并成“扫码后全部可用”**：LoopBase 当前会员端不进小程序；H5 由关注服务号后从公众号菜单进入。模板消息是否可用取决于关注状态；一次性订阅通知必须另行取得该通知类型的一次授权；客服消息 48h/5 条窗口只由会员**主动发送消息**触发。关注/扫码事件本身仅有 1 分钟/3 条客服回复机会，不产生 48h 窗口，也不产生订阅余额；本项目不把客服消息作为触达通道。

### 7.2 「确认预约 / 确认推荐人 / 查积分」——一次授权一条，但 H5-only 时不能依赖卡片跳转
- 机会与限制：这些动作可按一次授权发一条，不消耗群发额度；现行服务号接口只能跳小程序页。LoopBase 当前闭环是「会员动作 → 授权 → 1 条无跳转提醒 → 公众号菜单进入 H5」，不得写成「订阅通知直接跳 H5」。

### 7.3 「一个认证服务号 + 一个小程序，多商户共用」——可行但有代价
- 约束：技术上可行（unionid 打通 + 平台内 tenant_id 隔离），但会员/粉丝混号、推送品牌化受限、商户无法带走会员资产、额度共享。
- 替代模式：试点阶段（创始人自有诊所）用「平台自持一号一小程序」最快；若走商业 SaaS 多商户，切换到**第三方平台（服务商）模式**：每商户自有认证服务号/小程序，扫码授权给平台，可随时解除（官方文档明确支持，见 3.2 模式 B）。建议架构上把「公众号/小程序账号」抽象为「商户可插拔资源」，为将来迁到第三方平台模式留口。

### 7.4 「会员被动接收为主」——触达通道全受「授权/窗口」约束
- 触达通道排序（按可行性）：公众号订阅通知（一次授权 1 条、未关注也能收；H5-only 时无卡片跳转）> 小程序订阅消息（需在小程序内授权）> 模板消息（若新号可申请，可直接跳 H5）> 客服消息（48h 窗口）> 群发（每月 4 条）。
- 设计含义：每条消息按所选通道分别校验前提——模板消息校验关注，订阅通知校验该类型授权余额；若远期使用客服消息，才校验用户发消息形成的窗口。一个通道的前提不得推导另一个通道可用；不可用时由商户侧人工触达兜底。

### 7.5 「商户在小程序里与 AI 对话录入信息」——可行，微信无配额限制
- 自建 WebSocket 聊天可行；图片上传（wx.chooseMedia）、录音（RecorderManager + 自选 ASR）也是平台能力，但不等于 LoopBase v1 必须采用。
- 「个人微信聊天记录」没有合规自动读取/整段导入能力。LoopBase v1 的当前录入方式是**打字 + 手工粘贴已获授权使用的文本**；截图/拍照上传与 AI 图片解读仅是后续可选输入形态，不是 v1 核心能力，也不是“唯一合规录入方式”。

### 7.6 「每日简报给老板」——商户侧可行
- 商户即老板本人，授权意愿高：小程序订阅通知（每次授权 1 条）或小程序内「简报中心」自取即可，不受群发额度限制。

### 7.7 主体与类目：牙科试点必须企业主体
- 服务号仅企业/组织主体；小程序医疗类目仅非个人主体且需《医疗机构执业许可证》或《诊所备案证》。对试点（创始人自有诊所）无阻碍；对「个人开发者先验证原型」有阻碍——原型阶段用小程序测试号/体验版，正式发布须以企业主体注册并完成医疗类目资质。

### 7.8 企业微信对照路线的定位
- 企微「客户联系」适合「店员—顾客」工作沟通沉淀（员工个人微信客户），但无主动群发式触达，且会话存档必须顾客同意、员工被告知、只能拉 5 天内数据——**不能**作为「AI 自动分析顾客聊天」的合规通道，也不应设计读取个人微信聊天记录的任何功能。企微可作为商户侧内部协作与消息兜底，不建议作为主触达通道。

### 7.9 前身项目 docs/06 的决策在本次调研下全部成立
- 认证服务号优先、同主体、unionid 仅辅助、openid 非主键、手机号主键、人工兜底、菜单自助入口——与官方能力边界一致，无需推翻；需在其上叠加本文 7.1–7.8 的通道约束。

---

## 附：关键来源 URL 清单

| 主题 | URL |
|---|---|
| 模板消息接口 | https://developers.weixin.qq.com/doc/offiaccount/Message_Management/Template_Message_Interface.html |
| 发送模板消息（跳转字段/同步返回/40249） | https://developers.weixin.qq.com/doc/service/api/notify/template/api_sendtemplatemessage |
| 订阅通知事件推送（授权/拒收字段/subscribe_msg_sent_event） | https://developers.weixin.qq.com/doc/service/guide/product/subscription_messages/push.html |
| 被动回复（回调重试机制） | https://developers.weixin.qq.com/doc/offiaccount/Message_Management/Passive_user_reply_message.html |
| 公众号订阅通知（接口） | https://developers.weixin.qq.com/doc/offiaccount/Subscription_Messages/api.html |
| 公众号订阅通知（介绍/类目） | https://developers.weixin.qq.com/doc/offiaccount/Subscription_Messages/intro.html |
| 发送订阅通知 bizsend（服务号；返回仅 errcode/errmsg 无 msgid） | https://developers.weixin.qq.com/doc/service/api/notify/notify/api_sendnewsubscribemsg.html |
| 服务号订阅通知指南索引（文档树重组后的入口） | https://developers.weixin.qq.com/doc/service/guide/ |
| 群发消息 | https://developers.weixin.qq.com/doc/service/guide/product/message/Batch_Sends.html |
| 客服消息（服务号） | https://developers.weixin.qq.com/doc/service/guide/product/kf/intro.html |
| 小程序订阅消息 | https://developers.weixin.qq.com/miniprogram/dev/framework/open-ability/subscribe-message.html |
| 小程序客服消息 | https://developers.weixin.qq.com/miniprogram/dev/framework/open-ability/customer-message/customer-message.html 、 .../send.html |
| 网页授权 OAuth2 | https://developers.weixin.qq.com/doc/service/guide/h5/auth.html |
| UnionID | https://developers.weixin.qq.com/miniprogram/dev/framework/open-ability/union-id.html |
| 自定义菜单 | https://developers.weixin.qq.com/doc/offiaccount/Custom_Menus/Creating_Custom-Defined_Menu.html |
| 网络能力（WebSocket 5 并发；调试模式跳过域名校验） | https://developers.weixin.qq.com/miniprogram/dev/framework/ability/network.html |
| 选图 wx.chooseMedia | https://developers.weixin.qq.com/miniprogram/dev/api/media/video/wx.chooseMedia.html |
| 录音 RecorderManager | https://developers.weixin.qq.com/miniprogram/dev/api/media/recorder/wx.getRecorderManager.html |
| 第三方平台（服务商模式） | https://developers.weixin.qq.com/doc/oplatform/Third-party_Platforms/2.0/product/Third_party_platform_appid.html |
| 小程序服务类目（医疗） | https://developers.weixin.qq.com/miniprogram/product/material/ |
| 公众平台首页（账号类型） | https://mp.weixin.qq.com/ |
| 企微客户联系概述 | https://developer.work.weixin.qq.com/document/path/92109 |
| 企微会话存档概述 | https://developer.work.weixin.qq.com/document/path/91360 |
| 企微会话存档-使用前帮助 | https://developer.work.weixin.qq.com/document/path/91361 |
| 企微会话存档-常见问题 | https://developer.work.weixin.qq.com/document/path/91552 |
