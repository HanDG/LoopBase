# WP5.3：本期通知接缝实施子计划及验收用例

日期：2026-10-25。版本：v0.2。状态：**非作者 Astra/xhigh 独立计划最终PASS；一项非阻塞建议已落实并定向复核通过；55组新增用例全部待执行**。已审正文固定于`84339c5ad4ab511e6a30550fed9dca125171a3a8`，SHA256及两轮结论见[独立报告](../../../notes/2026-10-25-wp5-3-plan-independent-review.md)；本次仅同步状态，不改已审正文/用例。用户要求先展开计划和用例、独立复审通过后再开发；本稿不以计划检查替代实现验收。起点 `7be63452bc94a3b0bc88197841a06425364eccb0`，main、工作区干净。根 Codex 为计划唯一写入者；执行工具 Codex，作者模型沿当前会话配置（未取得具体 ID，不补造），非产品经理及独立放行者。

依据：[校准路线 C1–C5 / WP5.3](2026-09-06-business-path-to-gate-one.md)、[需求 §3.2/5.1–5.3/9](../../../notes/2026-10-08-business-requirements.md)、[设计 §3/5.3](../../../notes/2026-10-09-business-design.md)、[补充契约 v0.3 §7–8](../specs/2026-10-09-dental-business-contract.md)、[身份 v19.1](../specs/2026-09-04-identity-tenancy-design.md)、[内核 v19 出站端口方向及三态](../specs/2026-09-04-loopbase-kernel-design.md)、[协作规划](2026-09-07-agent-development-workflow.md)。当前 UI 用“客户”，Patient/Member 技术名保留。

## 1. 前置、交付和外部边界

WP5.1、WP2.2、WP3.2、WP5.2 已获本地 Task PASS；WP5.2 实现 `e7b3203`、修复 `06e2f8e`、[最终归档](../../../notes/2026-10-24-wp5-2-independent-acceptance.md) `7be6345`。其独立全量 684/0/0/0、21 个具体 IT 是前置证据，不是本期新测试通过。当前 V1–V7 共21业务表，源码没有 OutboundSender、业务通知表或公众号发送实现。

本期完成“奖励/申请/处理/Point变化保存 → 可靠待通知 → 发送结果 → 老板必要时另行联系 → 两端从旧通知看最新事实”。客户通知首页只放入口，历史与诊所通知情况分区查看，不堆进 Point 主页面。通知不增加审批、付款、另一笔兑换申请或诊疗内容。

| 本期必须落地 | 边界 |
|---|---|
| 同事务通知事件、提交后发送、重启继续待发送、结果可回溯 | 不引入 MQ、通用事件总线、旧 B/C 草稿/审批义务/订阅余额平台 |
| 客户自己的通知列表/详情，老板通知情况与另行联系记录 | 不做简报（WP4.1）、智能整理/对话、统计或通用 CRM |
| OutboundSender 内核端口、channel 实现、platform 装配；本地有限 fake | 不把 MINIAPP OpenID、手机号或 OFFICE_ACCOUNT 枚举当成已验证公众号收件人 |
| 新奖励、申请和处理通知；每次兑现合并一条 | 预约通知在 WP6.1/6.2 首次消费时接入，本期不预建预约对象和调度 |
| 当前真实账号材料具备时，实现所选通道最小适配并单独留证 | 材料缺失时本地链路可验收，真实公众号路径保持“外部未就绪”，不得称通知业务已全部真实可用 |

不回补上线前所有旧操作的通知，不因重放历史业务操作补造通知。业务正文、现有账本和幂等结果不能为补发而改写。无短信、新收费认证、群发/客服消息兜底、支付或生产放行。

### 1.1 真实公众号条件核验（尚未完成）

计划独立复审时尚未取得账号答案。**复审后用户于2026-10-25补充确认：沿用服务号，已注册、尚未认证；现有可用通知模板仍未确认。** 本次仅补充账号事实，不改已审业务规则/55组用例，不据此认定具备真实发送资格，也不自动增加认证支出。旧[微信可行性调研](../../../notes/2026-09-04-wechat-platform-feasibility.md)仅为历史调研，不是当前诊所账号材料。2026-10-25 尝试读取以下官方资料失败，限定官方域检索未取得有效结果，故本计划不声称已完成最新 API 核实：

- [模板通知 API](https://developers.weixin.qq.com/doc/service/api/notify/template/api_sendtemplatemessage.html)
- [订阅通知 API](https://developers.weixin.qq.com/doc/service/api/notify/notify/api_sendnewsubscribemsg.html)
- [模板消息说明](https://developers.weixin.qq.com/doc/service/guide/product/template_message/Template_Message_Interface.html)

真实适配前须核对实际账号/AppID、可用通知能力/模板与字段限制、关注或订阅等发送条件、客户及老板各自的收件人关联来源、链接到现有小程序的能力与登录回跳、同步受理/异步回执语义及凭证保管。不能宣称一种接口对所有账号都可用；不根据历史文档预设 provider msgid/回执能力。真实发送仅对用户明确指定并授权的测试收件人；不在仓库/日志写密钥、token、原始 OpenID 或真实手机号。

材料未就绪时 real 配置关闭且不能伪装成功，待通知归入“需另行联系”。fake 明确“模拟，不代表公众号已发送”，不能绕过 MEMBER 本人权限。所选真实通道需要新增账号关联、网页入口或材料修改时，只展开完成该实际路径的定向接缝，冻结后复核，不先搭多通道平台；影响其余本地链路的部分仍可进行。

## 2. 可操作流程与页面

| 身份/入口 | 主信息与动作 | 异常/返回 |
|---|---|---|
| 客户首页右上“通知” | 本人按时间倒序消息，摘要只含本人业务事项；分页；点击历史正文及“查看最新记录” | 未加载不伪造空列表；失败可重读；列表/详情有返回与本人首页，空栈也正确 |
| 客户通知详情 | 冻结的登记时间、本人事项与数字；提示历史消息，余额/申请以最新页面为准 | 不展示原始错误、收件人凭证、内部原因/联系备注、第三人信息；阅读不操作账/申请 |
| 老板管理→通知情况 | “需另行联系 / 全部通知”两区；客户、业务事项、时间、发送状态 | 与工作台申请铃铛分开；一笔申请仍只一笔待办，不把阅读当处理，不把通知数加进申请数 |
| 老板通知详情 | 原业务入口、各次发送结果、另行联系经过；符合条件时“重新发送”或“已另行联系” | 已受理不说已送达；未知先明确核实未收到；联系确认仅结束跟进，不改原失败史/业务状态 |
| 同人员工/本人切换 | MEMBER 仅本人消息；OWNER 仅本诊所管理；牙医不进入 Point 通知管理 | 即使已开员工 Point 查看，也不借此开放新通知管理权限；其未来预约类入口由 WP6 定义 |

另行联系保存前确认确已联系，可选内部备注，记录当前操作人/时间。重新发送显示本条历史内容和当前对象、提示可能已有在途消息；明确失败可手动重试，结果未知必须额外确认“已核实未收到”及核实依据，不提供自动重试开关。详情不能让患者操作老板的联系/发送表单。

通知深链仅携带类型及 noticeId 等白名单引用，不带会话 token、姓名/手机号或任意 URL。登录完成后保留受限通知目的地并重新鉴权：MEMBER 入口当前成功后固定回首页，OWNER 入口也须接入这一明确回跳；不能假设旧入口已支持。身份不符给安全拒绝/本人首页入口，不提示通知所属人。logout、身份/诊所切换、重新发起登录须同步清掉旧回跳意图和 timer，并使在途响应失效；不扩展通用路由框架。

## 3. 通知目录、冻结内容与合并

每个成功业务操作按“operationId + 通知目的 + 收件业务对象”唯一创建事件。一次 REWARD 可有两名不同受益人，每人一条；同一保存重试是重放，不新建；另一笔明确保存是合法新业务，不能因数量相同吞掉。

| 源操作 | 收件人/内容 | 合并及注意 |
|---|---|---|
| REWARD | 实际各受益客户；“推荐奖励”或“推荐带来的额外奖励”、本次数及登记后余额 | 不暴露来源客户/推荐链/消费；无该级奖励不造该级事件 |
| ADD / DEDUCT（含历史未兑补加） | 该客户；Point补加/扣减等固定业务事项、正负变动及登记后余额 | 原因必填规则保留，但内部自由原因不能复制到消息 |
| APPLY | 当前诊所老板；申请人、数量、期望方式及同一 requestId | 客户已获得保存反馈，不额外制造余额变动通知；期望方式不等于已付款 |
| CANCEL（客户或老板） | 该客户；取消未兑现部分、已登记兑现数、结束状态、余额未变 | 不说退回/扣除Point；不额外制造一笔老板待办 |
| REDEEM（有关联申请） | 该客户；本次实际登记兑现、登记后余额及申请当前结果 | 一条同时表达余额与申请，不能拆成两条 |
| REDEEM（无申请） | 该客户；现场实际登记兑现及登记后余额 | 不补造申请；不能省掉余额变化通知 |
| REDEEM_CORRECT | 该客户；更正实际数量、净差额及登记后余额，有关申请的当前结果 | 如50→30为补回20，不是新奖励或又兑现30；已结束不重开 |

消息以同事务 typed facts 生成安全结构/正文并冻结格式版本，不序列化完整 result_json/source_snapshot/自由备注。数字是事件登记时快照，使用“登记后剩余”及记录时间，不能延迟发送后冒称当前余额。旧消息不重写；链接读最新允许事实。修正旧申请但当前另有新申请时明确区分：旧申请不重开，新申请若余额不足可提示当前余量，不把旧新 requestId 混成一笔。

当前OPEN申请余量大于余额时，相关变化消息如实保留申请余量并提示联系诊所，不缩小/自动取消。推荐关系纠正、资料登记/更新、权限设置、通知阅读/联系标记、GET及原操作重放均不新增上述业务通知。将来新增预约源事件须另有类型与验收，不复用 Point 事项冒充。

客户 DTO 采取白名单：noticeId、noticeType、发生时间、安全正文/数字、受限最新记录引用。本人请求不接受 patientId/tenantId/收件人选择；通知详情、正文、分页、跳转均重验当前本人 proof/link/有效 MEMBER 会话及停止/合并/换号边界。老板私有 DTO 可有申请人姓名、方式和内部联系经过，但不输出完整 OpenID/token/provider原文。ID、Point、版本、游标全链十进制字符串，已拿到 Number 再 String 化不能修复大ID失真。

## 4. 最小持久化、端口与结果语义

新增 V8，不改写 V1–V7，不回填旧业务通知，不改变原 point_operation 的 kind/结果格式。只增加当前确需的有限记录（最终SQL名称可遵守已有命名，但以下约束不可丢）：

| 记录 | 当前消费及约束 |
|---|---|
| business_notice | tenant、业务操作外键/来源类型及引用、收件目的/业务对象、安全冻结正文与版本/事件时间、当前发送状态/attempt/version、另行联系跟进状态。业务操作+目的+对象唯一，同租户复合约束；客户收件对象固定本人，老板申请通知只存逻辑OWNER目标 |
| notice_attempt | notice、递增序号、当前实际收件身份/凭证及账号/通道指纹、开始/结束及受理/拒绝/未知结果、受支持时provider关联id。notice+序号唯一；provider键按所选通道的实际唯一范围约束，不能假定全渠道通用 |
| notice_action | OWNER联系/重试的operationId、目标/动作/精确有效载荷、版本前后/结果、操作人时间、内部核实/联系备注。当前actor+tenant+operationId唯一；同键同载荷重放，同键改载荷409。不复用Point操作伪造一笔账 |

三类记录分别承担可靠事件、网络尝试、管理写操作的防重审计，不建独立草稿/义务/阅读状态/通用回执收件箱。已读数量不是本期目标，通知查看不要求新增业务写。SQL字符串宽度须覆盖实际枚举（吸取 REDEEM_CORRECT 列宽复审经验），约束/索引/旧数据保留由迁移真实验证。

OutboundSender 接口由 kernel 的有限通知模块声明，返回 Accepted / Rejected / Unknown；channel 提供所选实际适配及测试fake，platform装配。内核不import channel/platform/pack/assistant，不在 ledger 引入微信SDK/API。先复用当前事务/JDBC/调度设施，不新增库来包一层 HTTP。

| 持久状态/老板表达 | 进入条件与允许动作 |
|---|---|
| PENDING／待发送 | 业务已提交，尚无实际发送尝试；调度可领取 |
| SENDING／发送中 | 已持久保存发送尝试，网络调用可在锁外执行；不能同时人工再发 |
| ACCEPTED／通道已受理 | provider明确受理；不是已送达。没有可核验送达证据，不显示“客户已收到”，不盲重试 |
| FAILED／未发送成功 | provider明确拒绝，保留安全错误说明；需另行联系或老板显式重试 |
| UNKNOWN／发送结果未知 | 超时/网络/崩溃无法确定是否受理；需核实，禁止自动重试 |
| BLOCKED／条件未就绪 | 真实通道/收件关联/当前权限或发送条件不足；需另行联系，修复条件后老板显式重试 |

“需另行联系/已另行联系”与发送结果是两条信息：联系标记不把 FAILED/UNKNOWN 变成 SENT，不增加Point或结束申请。重试仍为原 notice 的新 attempt，冻结内容不变；每次重试重验当前资格和收件关联。新尝试开启新的跟进，旧联系记录保留。若所选真实通道确有可验签的送达回执，只在实际消费时补该通道最小验证/当前attempt条件迁移及用例，不能用 Accepted 代替；本地fake不为真实送达背书。

## 5. 事务、崩溃、锁序和生命周期

1. `PointService.reward/adjust` 及 `PointExchangeService.apply/cancel/redeem/correct` 在原业务事务写业务事实、operation重放结果和事件，再做源会话最终时钟校验/finish。任一事件入库失败、最终会话过期等须整体回滚；原重放分支不额外入事件。提交前无任何 provider 调用，通知失败不回滚已提交事实。
2. 可靠调度只扫描已提交 PENDING，有界批量/周期兜底（例如5秒，属于配置，不作业务秒达保证）。领取时持久化当前 attempt、state/version；提交释放业务/资格锁后调用 provider，再用当前attempt/version条件保存结果。不能只用易失 afterCommit callback 代替持久积压。
3. 在领取前崩溃：重启仍可领PENDING。领取已提交后无论在调用前还是调用后崩溃：超时SENDING统一转UNKNOWN，因为无法证明没发过；不重置PENDING或自动重发。网络已发出之后的通用异常按Unknown，不能当明确失败。
4. 两个worker只一人领取。人工重试和worker抢占串行；当前attempt/version CAS。旧尝试迟到结果保留其审计，不能覆盖新尝试、联系记录或业务状态；若以后接回执也必须按实际关联键定位尝试，不能按患者/业务ID猜测。
5. 原写账锁序仍为 grant域→有序identity→tenant→patient/proof→account→request→redemption→源session。事件插入不得在末端再取owner身份/凭证锁：客户申请只保存逻辑OWNER收件目标，由独立派发事务解析当前老板，避免与老板转让/撤权反向死锁。
6. 派发事务先确定并按身份规格顺序锁grant/相关identity、tenant，再锁notice/attempt；需要重验角色时在锁前取候选、锁后核对，变化则整次重试选取，不能先锁notice再反取identity。通知管理写也在既有身份前缀后锁notice/action，最后校验源session；不能持通知锁再回取账户/申请锁。派发不用业务发起人的过期会话延续其写权限，也不需要读取/锁住全部账本来发送历史安全消息。
7. 客户收件业务对象在保存时固定，不跟着手机号改投另一人。派发前重验本人关联、identity、tenant状态及公众号凭证归属；MINIAPP凭证不得替代OFFICE_ACCOUNT凭证。现有credential没有具体公众号AppID证明，真实适配必须验证其与配置账号的一致来源，不能凭枚举成功发给错误账号。
8. 老板通知在领取时按当前有效OWNER解析；转让先完成则只给新OWNER，领取先完成后已提交的网络尝试无法撤回，记录实际收件人和线性化边界。停用/解绑/合并/换号使待发关联不可确认时BLOCKED，不自动换收件人。沿用现有PatientMergeGuard：已有客户业务资料的身份合并仍拒绝；不能为了通知并发用例放开合并。已实际发出的外部消息不能承诺撤回。
9. 客户/老板通知读取和写入仍执行当前source session/授权检查，私有GET/POST响应no-store；跨租户/跨本人ID安全拒绝。旧通知跳转不复活旧token、旧角色、旧patient link；凭历史正文能看到的只限当前被授权账户。

## 6. 实现接线清单与页面所有权

| 接缝 | 最小改动及必须回归 |
|---|---|
| PointService / PointExchangeService及现有集成测试 | 就原事务插入typed事件，保持授权、账户算法、重放格式、最终时钟；测试奖励双收件人与同次合并、失败零变化 |
| kernel通知模块 / V8 / platform | 有限notice/attempt/action、调度与OutboundSender；真实通道未配置fail-closed；空库与V7升级，原数据/重放不变，ArchUnit边界不放宽 |
| channel member/clinic | MEMBER本人列表/详情；OWNER通知列表/详情/context、retry/contact。受保护API，不扩充私有查找白名单；AuthTokenFilter添加相同no-store约束 |
| miniapp member-home / workbench / app.json | “通知”与管理内“通知情况”入口，申请铃铛口径保持；复用现有样式分区和错误组件，新增最少notice列表/详情表单 |
| member.js、index/tenants和auth接缝 | 仅增加受限notice回跳目的地，消费方服务端重验；同token新流程亦需代次+attempt，不以token相同判仍拥有旧流程。OWNER未登录链的RoleService.MerchantEntry→SessionController `/api/me/tenants`→tenants选诊所→`/api/session/select-tenant`请求及回包tenantId须在JSON边界即保精度，不能等notice-context再修复；仅定向适配这条实际消费链，不扩成全站ID重构 |
| member-read、page操作/number helper | 复用只读GET及精确字符串；新写采用已验exchange未知结果模式，不把GET helper变自动POST重试器 |
| fixture / fake / harness / runtime配置 | fake只覆盖本期明确结果、崩溃与慢回包；配置缺失不造成功；新增隔离DevTools项目/端口/库，旧三期资源保留 |

API最小契约（均受当前session鉴权，具体类名不成为新增抽象要求）：

- `GET /api/member/notices[?cursor=...]`、`GET /api/member/notices/{id}`：仅本人安全视图，每页50，有明确nextCursor；latestTarget是白名单type/id，由目标端点再次鉴权。
- `GET /api/clinic/notice-context`：从当前OWNER会话输出规范十进制字符串actorId/tenantId，不能把旧`/me`数值ID转字符串作pending分区。
- `GET /api/clinic/notices?filter=CONTACT|ALL[&cursor=...]`、`GET /api/clinic/notices/{id}`：OWNER、本诊所；私有诊断经白名单映射，无provider原文。
- `POST /api/clinic/notices/{id}/retry`：operationId、expectedVersion；UNKNOWN额外notReceived确认及核实依据。仅FAILED/UNKNOWN/BLOCKED可尝试；重验资格后新建一次attempt，不复制notice。
- `POST /api/clinic/notices/{id}/contact`：operationId、expectedVersion、confirmedContact、可选内部备注。已联系重复用原op回显，不重复产生联系经过；换op也不得把无实际动作的重复标记说成又联系一次。

严格拒绝额外recipient/actor/openid/channel/status/content/url/业务数量覆盖等写字段；ID、版本、整数数量显式校验。400保留输入，401仅当前拥有流程处理失效；409重读再决定，不能偷偷换操作ID再发。写超时/5xx/本地清pending失败时保留原operationId+有效载荷，当前WXML展示“核对本次操作”，按当前服务端验证scope分区；查证或同op重放恢复，成功后仅GET失败不得重POST。source授权失败不在后台自动写。

所有await后改视图/token/跳转/排timer前核对流程代次、业务attempt及token；start/cancel/logout/身份切换/重发时同步停已排timer/retry，使在途回包失效。列表→详情返回来源Tab和滚动上下文；无栈OWNER回工作台、MEMBER回本人首页。确认/重试/核对按钮必须在真实WXML分支可达，不能只靠harness调用方法证明。

## 7. 实施顺序与证据交接

| 步骤 | 工作及进入/完成条件 |
|---|---|
| P0 计划冻结/独立审查 | 本稿提交并冻结正文SHA；全新非作者Codex/gpt-6-astra/xhigh只读审计划、契约与实际接缝；有实质问题由根修订后定向复核。明确计划PASS才进入代码 |
| P1 事件原子性与安全正文 | WSL先写能暴露漏/重复/泄漏/最终过期的集成反例，再接源业务和V8；不先搭UI假成功 |
| P2 发送与管理恢复 | 有界调度/三态/人工联系重试；真实资格与锁序/生命周期/崩溃反例；未就绪通道不真实发送 |
| P3 两端UI与受限回跳 | 原生入口/分区、列表/详情、OWNER两写表单、错误及未知结果可见恢复；OWNER未登录→大tenantId选诊所→回通知的HTTP JSON全链保精度，原单诊所自动选择/多诊所手选均回归；旧授权T7/T10和Point/兑换路径回归 |
| P4 WSL+官方DevTools | 隔离资源与有限fake完成下表本地用例；运行源码/副本/构建与迁移一致性、重启回读留证；材料具备时单独实测E组 |
| P5 提交停写/独立验收 | 非实现/修复作者Codex/Astra/xhigh按固定提交复核，必要WSL反例；作者修复后定向复核。本地PASS、真实公众号、真机、诊所试用、生产GO分列 |

运行命令以实际仓库入口为准：WSL `scripts/backend-pg-tests.sh` 的完整门禁、定向新Notification IT及现有PointExchangeIT/MemberPointIT、ArchUnit；WSL Node运行新Page/HTTP JSON精度及旧T7/T10等harness。先核对脚本用法/数据库，串行共享测试库，不能在旧现场库跑清理测试。测试计数以实际Surefire与防漏发现的具体IT为准，不预报固定新增数量。原生实操不由HTTP脚本/DOM推断替代，fixture/API准备须注明。

证据沿用单主记录 `notes/implementation-progress.md`，实现时新建 `notes/wp5-3-evidence/README.md` 索引下表用例→实际命令/输出/截图/提交，未执行写原因；计划审查报告为 `notes/2026-10-25-wp5-3-plan-independent-review.md`。不修改旧验收证据、不勾旧路线checkbox/dashboard、不push/发布/部署。

## 8. 验收用例（55组，全部待执行）

每组是行为集合，不是预计JUnit测试数。H/C为WSL真实HTTP+PostgreSQL/故障交错，U为实际Page和必要WXML可达性harness，D为官方DevTools隔离fake原生点击，R为回归门禁，E为真实外部路径；互相不能替代。

### H：事实、安全与发送（24组）

| 编号 | 输入/动作 | 必须断言 |
|---|---|---|
| H01 | 有直接/间接受益的奖励保存 | 业务+两名客户各一事件同提交，各自正确名称/数量/余额；不是只保存一个收件人 |
| H02 | 同op重放、改载荷重放、另op同数量 | 同op零新增，冲突409零变化，另op合法新增；重放旧上线前op无补发 |
| H03 | ADD/DEDUCT/历史未兑补加 | 每次一条相应客户消息，正负/余额准确；内部原因不出现在安全正文 |
| H04 | MEMBER申请 | 一条当前逻辑OWNER事件与同requestId；无客户余额假变动，不新增申请/铃铛笔数 |
| H05 | 双方取消未兑/部分已兑余量 | 只通知取消余量，保留实际数和余额；阅读/刷新无业务写 |
| H06 | 部分/全部/现场有关联兑现 | 每次一条合并余额+申请结果，数值/原请求一致，无双通知 |
| H07 | 无申请现场兑现 | 有本人余额消息，无虚构申请；其他当前申请不足时准确提示 |
| H08 | 50→30、30→50、同数更正 | 净差额正确；零差额业务拒绝/重放不发；已结束不重开，新旧申请不混用 |
| H09 | 消息延迟后又发生业务 | 老消息正文/数字不变且标历史时间，latestTarget读最新真实结果 |
| H10 | 插入第2收件事件失败、最终源session过期 | 业务/op/entry/notice均零变化，无调用provider；不能只回滚通知 |
| H11 | 提交前/后provider探针，明确拒绝 | 提交前零调用；拒绝只改attempt/notice，账/余额/申请/op不回滚 |
| H12 | 网络超时/断开、调用后抛异常 | UNKNOWN且无自动重发；Accepted只显示受理而非送达 |
| H13 | 未配real/无合法OA绑定/条件不足 | BLOCKED与需另行联系，MINIAPP/电话不能伪装OA收件资格，不打印secret |
| H14 | FAILED/BLOCKED显式重试 | 原notice新attempt，冻结正文不变，当前资格重验；未纠正条件仍不能发送 |
| H15 | UNKNOWN重试不确认/确认未收到 | 前者拒绝，后者仅一次新attempt且核实依据审计；不声称网络恰好一次 |
| H16 | 另行联系、重复标记、原op重放 | 发送原史不变，跟进关闭/操作人时间保留，零业务写与零额外消息 |
| H17 | MEMBER跨客户/tenant/员工通知猜ID、D开关 | 列表/正文/跳转全拒；D不能借Point只读权进入新管理；私有no-store |
| H18 | 正文、DTO、错误、游标、跳转泄漏探针 | 客户无第三方姓名/手机号/链/消费金额/内部原因；OWNER无token/openid/provider原文 |
| H19 | >2^53相邻ID/Point与游标、actualHTTP JSON→页面；未登录通知深链→大tenantId诊所列表→选诊所→回通知 | 精确字符串全链，scope不取旧/me数值；列表/选诊所请求及回包均不先经过Number；单诊所自动/多诊所手选不串租户、跨账户/消息ID不碰撞 |
| H20 | 51+条列表、两Tab、最新详情 | 分页不漏重，跟进过滤真实，旧链接最新鉴权；阅读不扣账或接单 |
| H21 | 伪造额外写字段/非法版本/数字及方法 | 400/403/404/409合约明确，保留输入，禁止GET变写或客户端选收件人 |
| H22 | V7现有库升级/空库V8、旧账重放 | 旧数据/返回不变，枚举宽度/FK/唯一/索引实测，未批量补发旧操作 |
| H23 | OutboundSender装配/架构墙负例 | kernel→channel/platform仍禁止，fake/real禁混；无真实配置不能成功装作已发 |
| H24 | source GET/登记/关系纠正/设置/通知阅读 | 不产奖励/消息事件；原账本及申请铃铛仍按业务事实计算 |

### C：并发、崩溃与生命周期（12组）

| 编号 | 建立的真实交错 | 必须断言 |
|---|---|---|
| C01 | 两worker同PENDING、人工retry碰SENDING | 一个当前attempt/一次调用；SENDING禁止第二次重试 |
| C02 | 业务提交前崩溃/回滚与扫描并发 | 未提交看不到，回滚无孤儿事件；提交后扫描可领 |
| C03 | 领取前重启；领取提交后调用前崩溃 | 前者PENDING继续，后者UNKNOWN不自动再发 |
| C04 | provider可能已接受、结果入库失败重启 | UNKNOWN可追溯，业务不回滚；重启不偷偷重复外发 |
| C05 | UNKNOWN核实重试后旧结果晚到 | 旧attempt仅保留审计，当前新attempt/跟进/业务状态不被覆盖 |
| C06 | 两老板页面contact/retry同版本及同op | 一个生效；同op重放、异载荷409；无重复联系/发送 |
| C07 | 申请入事件碰老板转让，两序 | 没有末端owner身份锁/死锁；领取当前owner，记录已领取先发边界 |
| C08 | 派发候选读取后角色/身份/tenant停用 | 按规格锁前缀重验；先失效则BLOCKED，无错误凭证调用 |
| C09 | OA解绑/本人link变更/换号/合并碰领取 | 不投给号码新持有人，已领取先行的外部不可撤回边界有实际断言；有客户业务资料的合并按PatientMergeGuard拒绝且零变化，不为测试放开合并 |
| C10 | notice管理写与源session撤销/时钟到期 | 最终校验整体回滚action/attempt，原通知/账不被修改 |
| C11 | 多客户账写/通知扫描/身份操作锁压力 | 有界完成、无反向锁；没有持notice再取account/request/identity |
| C12 | 旧通知跨新登录、tenant切换/停恢复/合并 | 每次GET与latestTarget按当前权限；旧token/旧link不复活 |

### U：页面与异步所有权（10组）

| 编号 | 动作 | 必须断言 |
|---|---|---|
| U01 | 客户首页/老板管理入口与角色切换 | 正确显隐，独立通知/申请铃铛；D无入口且直接路由无管理写 |
| U02 | 列表/详情/两Tab、加载/空/失败/重读 | 不用过期值造空/成功；长正文按分区，所有一级页有回首页 |
| U03 | OWNER联系/重试必填、确认/退出/重复点击 | 显式校验、保留输入、未确认不写，按钮真实WXML可达，双击同op |
| U04 | 两POST的超时/500/已存清pending失败 | 当前页可见核对入口复用原op；GET失败仅重GET，不重复外发 |
| U05 | start/cancel/logout/切身份/重新发起前已有请求 | 每个await后的token/跳转/视图/排timer守代次+attempt+token，旧结果零作用 |
| U06 | 动作前已排timer，动作后timer触发 | 同步clear并使回调失效；同token新流程也不能被旧回调覆盖，去owns负例必须失败 |
| U07 | 通知深链→登录→授权当前身份→通知；OWNER组合真实HTTP相邻大tenantId选诊所 | 受限回跳保持，单诊所自动/多诊所手选及select-tenant回包精度正确；错误用户安全拒绝，旧登录回包不覆盖新目的地，无任意URL/token入链接 |
| U08 | notification context/大ID→pending→HTTP回显 | 用真实JSON字符串scope/相邻ID，不用Number再String；不同actor/tenant互不读pending |
| U09 | 通知latestTarget→本人Point/申请或OWNER申请 | 重新鉴权，来源Tab返回正确；空栈OWNER回工作台、MEMBER回本人首页 |
| U10 | 320/390逻辑宽度、可见危险/核对按钮 | 无横向信息挤压，主内容首页、历史分区；原生未覆盖时如实区分harness测量与真机 |

### D：官方开发者工具实操（6组）

| 编号 | 原生点击流程 | 留证 |
|---|---|---|
| D01 | 老板保存直接/间接奖励，A/B客户分别开通知 | 两人正确安全正文/余额，历史详情及最新跳转，fake明确标注 |
| D02 | 客户申请→老板通知→部分/全部实际登记 | 同request铃铛；一次兑现一条合并通知，读消息不处理申请 |
| D03 | 客户/老板取消、现场无申请、更正 | 余额/余量/结束经过对齐，旧新申请分清；历史正文不改 |
| D04 | fake拒绝/未知/条件不足→老板核实/联系/重试 | 状态区分、确认及WXML当前页核对可点；两POST失败后原op核对可达 |
| D05 | 两身份/两诊所及错误深链、返回、登录回跳 | 错人拒绝、D无权、旧流程不串、空栈方向正确；不靠setData/callMethod伪装点击 |
| D06 | 隔离服务同库重启、新登录回读 | 源码/运行副本/构建及迁移匹配；业务表与notice/attempt/action行快照解释一致；未碰旧现场资源 |

### R / E：完整回归与真实外部路径（3组）

| 编号 | 范围 | 完成判据 |
|---|---|---|
| R01 | WSL完整后端门禁、新旧Page/T7/T10/Point兑换/精度harness | 实际计数零失败/漏跑；负对照确实失败后恢复；已过检查不无因重跑 |
| E01 | 实际账号与模板、收件关联来源/发送条件/链接能力核验 | 当前官方资料+账号实际证据及诊所文案确认；不明项写未就绪，不据fake/历史调研PASS |
| E02 | 仅获授权测试收件人的真实通知与真机打开 | 实际受理/可核验送达分别留证；旧链接当前权限/登录回跳/模板隐私核对；材料或真机缺失保留未执行 |

24H+12C+10U+6D+1R+2E=55组。本地验收必须有H/C/U/D/R相应实际证据及独立结论；E缺失不阻断无关本地结果，但本期真实公众号通知可用性仍未验收。设计/计划PASS、本地实现PASS、真实外部PASS分别记录。
