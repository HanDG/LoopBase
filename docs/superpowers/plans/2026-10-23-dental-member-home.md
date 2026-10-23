# WP3.2：客户首页与 Point 查看实施子计划及验收用例

日期：2026-10-23。版本：v0.2。状态：**Astra/xhigh独立计划复审最终PASS，两项非阻塞P3建议均闭合；39组待执行，未编码、未运行本稿新增测试**。固定审阅提交`f20c299763839e58f3aa9213be5aebf4c2b4d016`、哈希及结论见[独立报告](../../../notes/2026-10-23-wp3-2-plan-independent-review.md)；之后仅同步状态归档，不改已审正文与用例。起点 `3884867071683c7a16bb05a7360aa0395ace70f1`，`main`、工作区干净。根 Codex 是本轮计划文档唯一写入者，非产品经理、非本稿独立放行者；执行工具 Codex，作者模型沿当前会话配置，未取得具体模型 ID，不补造。非作者独立 Codex/Astra/xhigh 已结束计划复审；实现执行者及最终实现验收者在另行派发前保持未指定。

依据：[校准路线 C2/C4](2026-09-06-business-path-to-gate-one.md)、[补充契约 v0.3 §3/4/5](../specs/2026-10-09-dental-business-contract.md)、[需求 §3.2/4.1/5.1–5.3/9](../../../notes/2026-10-08-business-requirements.md)、[UI/UX 设计 §3/5](../../../notes/2026-10-09-business-design.md)、[身份基线 v19.1](../specs/2026-09-04-identity-tenancy-design.md)、[内核 v19 §3](../specs/2026-09-04-loopbase-kernel-design.md)、[协作规则](2026-09-07-agent-development-workflow.md)。术语使用“客户”，技术 Patient/Member 名称保留。

## 1. 前置、业务结果与停止边界

WP5.1 已完成老板发放/调整及牙医查看开关，见[验收及第二路复审](../../../notes/2026-10-22-wp5-1-sol-review.md)。WP2.2 在 `8b19df0` 获[独立本地 Task PASS](../../../notes/2026-10-23-wp2-2-independent-acceptance.md)，归档提交 `3884867`；其最小六字段本人回显不等于完整首页。真实手机号/账号能力 E01、真机和生产仍未通过；本地隔离 fake 可以按相同契约继续，不回退声明手机号或增加诊所逐人审批。

本任务交付：客户从已验证的本人入口进入首页，看到当前诊所、本人的 Point 余额；进入明细，按区查看已登记奖励/全部变动，查看每笔安全详情与同账户原奖关联，返回首页、刷新、退出重登仍能读到同一账户。授权取消、已有资料复用、缺姓名、老板停止/恢复等继续沿 WP2.2，不重造身份入口。

仅消费已有 V4–V6 数据。WP5.2 才实现兑换申请、兑现及其历史；WP5.3 才实现通知，WP6 才实现预约/计划。当前不造这些表、空 API、假历史或“申请中 0”等未实现状态；不显示可点击但不能办理的申请/预约按钮。后续历史分区在相应功能实际落地时补入，不能把本任务未显示称为完整兑现/申请历史已完成。无支付、金额/兑换率、消费信息、诊疗记录、推荐人名单、CRM、统计或 AI。

## 2. 已核对的现有实现与改动范围

| 当前接缝 | 实际行为及本任务要求 |
|---|---|
| `channel.member.MemberController` | 已有 authorize/enter-clinic/clinics/me 和老板本人访问管理；保留两阶段和六字段 me 契约。新增 Point 只读路由可用独立 `MemberPointController`，不扩大免会话白名单 |
| `kernel.memory.MemberEntryService.me` | 以 source session 取身份，`MemberProofService.lockMember` → 锁后 validate → 数据库时钟检查 → 解析本人关联；当前只回 patientId/name/phoneTail/tenantName/roleType/verificationSource，可参考其权限步骤，不能调用它拿一个客户端可改 patientId 后绕过 ledger 重验 |
| `MemberProofService`、`SessionService`、`SessionMapper` | 已有 identity→tenant→proof→session 锁、动态凭证/号码/依据/角色/诊所验证及续期 CAS；复用，不新增平行身份/授权缓存，也不修改已通过的生命周期语义 |
| `kernel.ledger.PointService`、`ClinicPointController` | 所有诊所 Point 入口仅 OWNER/FRONTDESK；内部 DTO 含 operation.source、客户/推荐链、操作者、原因及自由备注。**不得直接返回后删字段或把 authorize 改为接受 MEMBER**。新增 ledger 内窄本人读服务，从会话解析本人、SQL 白名单投影 |
| V5 `point_account/point_entry/point_operation/clinic_point_setting` | 当前仅 REWARD/ADD/DEDUCT 条目，金额为 bigint；余额无账户时读0但不开户；没有申请/兑现。复用索引和同诊所同账户外键，预计无需迁移，V1–V6 不改 |
| `pages/member/member`、`app.json` | 现有授权/补姓名/恢复/退出和最小 ready 视图；当前 `_readMe` 成功之后才可进入新首页，落 token、跳转均检查原流程归属。保留原生按钮 attempt/key/dataset 的 P2 修复及回归 |
| 建议新增 `pages/member-home` 与 `pages/member-points` | 客户页面与员工 `pages/points` 分开。后者可用同一路由的 entryId 区分列表/详情实例；新增页面须注册，空栈直达也能回首页或授权入口，不让用户困在详情。最终路由以此计划的范围内最小实现为准 |
| `pages/points`、工作台/客户详情 | 老板查看权限设置和牙医只读入口已经存在；本任务校验可达并复用，不新建设置表/第二开关，客户端不使用员工“查看来源与经过”入口 |
| `utils/request.js`、现有 Page harness | 已有 isCurrent 及同 token 旧401守卫；新首页/列表/详情逐请求接入，保留旧 T7/T10、资料/Point、WP2.2 的有效反例，不能只测自造状态机 |

允许范围：上述新增本人 Point 通道/ledger 只读服务、必要窄身份复用接缝、客户入口及新页面/app.json、对应 HTTP/PG/Page 测试、只读设置入口的必要 UI 接线与证据。不顺手重构员工服务、迁移、授权、账本写入或未消费模块；确需改变已审契约时先记录具体冲突并定向复审。

## 3. 页面与使用者感受

| 页面/状态 | 本期实际内容、入口与返回 |
|---|---|
| 本人首页 | 当前诊所和本人称呼、显著“剩余 XX Point”、小字“仅反映系统已登记记录”、主入口“查看 Point 明细”；诊所选择/重新授权和退出作为次操作，不堆内部身份/版本/来源字段。fake 明确标识模拟。预约模块未落地前不出现假日期/假空态 |
| 明细列表 | “奖励明细 / 全部变动”两个真实 Tab，默认奖励；全部变动含 REWARD/ADD/DEDUCT，不漏调整。每笔仅安全事项名称、增减 Point、登记时间，详情再看当时余额；加载更多按需。后续兑现记录/申请历史暂不渲染，不将“尚未实现”写成“从未兑现” |
| 明细详情 | 安全类型/数量、登记时间、“本次登记前/后余额”；如有同账户原奖关联可打开原奖励。历史余额明确是当时值，不覆盖首页当前余额；不显示内部原因、操作者身份、消费者/其他领取人或“查看推荐来源”按钮 |
| 无账户或无条目 | 已通过本人鉴权才可显示余额0、“暂无已登记奖励/变动”；无账户不创建账户。失败/未授权不显示0冒充成功 |
| 部分读取失败 | me 成功但余额失败：余额位置显示未读取及重试；列表/详情失败仅重读相应 GET，不重跑 authorize/enter 或写入。权限失效清本人敏感视图，显示重新进入指引；无无限转圈或自动重放旧材料 |
| 返回、刷新、重显 | 详情回原 Tab/列表位置，列表回首页；无上一页时有显式本人首页入口。onShow/手动刷新按当前 token 重新校验，不显示上一身份/诊所缓存。新读取成功才替换显示；读取期间不把旧值称为当前余额 |

沿当前样式：浅灰底/白卡片、清晰标题和留白，Tab 选中态与主按钮区别；主要信息在首页，长记录/详情按需进入。320/390 宽度无横向溢出、长整数不截断、不依赖颜色单独表达增减；加载/空/失败/失效可辨，点击区和底部操作可达，原生返回/取消无业务写入。信息结构从设计继承，本轮不扩大为新原型或全套视觉规范。

## 4. 本人 API 与隐私白名单（实施约定）

新增入口全部要求有效、非受限 **MINIAPP TENANT / MEMBER**，且有效 proof 与本人 link 当前匹配。无需客户端提供 patientId/tenantId/identityId；它们不能决定账户。OWNER/FRONTDESK 包括同一人的员工会话、PLATFORM/PLATFORM_ADMIN/PC/受限会话均不能代读；员工本人须另以 MEMBER 进入。牙医 Point 开关只控制员工，不控制客户本人读自己的余额。

| 方法/路径 | 请求及唯一返回字段 |
|---|---|
| `GET /api/member/point` | 无业务参数；`{balance, asOf}`。balance 为当前非负十进制整数字符串，asOf 为服务器读取时间，不是消费时间/最后消费日期 |
| `GET /api/member/point-entries?beforeId=...&kind=...` | kind 缺省/ALL 为全部变动，REWARD 为奖励；其他值400。beforeId 可空，否则正 bigint 十进制 ID；固定每页50，查51判断 hasMore。返回 `{items, hasMore, nextBeforeId}`，按 id DESC；items 仅下述安全条目 |
| `GET /api/member/point-entries/{id}` | 仅当前诊所本人条目；返回同一安全条目，不附内部 operation/source/result/payload。原奖跳转也走此接口重新按本人限制 |

安全条目固定字段：`id, kind, label, delta, balanceBefore, balanceAfter, recordedAt, originalEntryId`。id/originalEntryId/nextBeforeId 为十进制 ID 字符串，关联或下页不存在时 null；kind 仅 REWARD/ADD/DEDUCT；所有 Point 数字为十进制整数字符串，delta 负数带负号，前端展示正数可加“+”，不经 Number/parseInt/浮点运算。recordedAt 取服务端原登记时间，非消费日期。关联只允许同 tenant、同本人账户原奖，不能输出他人/其他诊所条目引用。

label 由可信枚举/布尔标志确定生成：DIRECT→“推荐奖励”，INDIRECT→“推荐带来的额外奖励”；普通 ADD/DEDUCT→“Point 补加/Point 扣减”；有原奖关联的调整→“奖励登记更正”；已登记 historicalOutstanding 的 ADD→“历史未兑现奖励补加”。增减方向由 delta 表达，补加/更正不伪装成新推荐或实际兑现。客户看不到 raw level、完整原因或自由备注；不把包含姓名的 reason 做关键字替换后发送。未知种类不猜测分类，应以受控错误/不可用处理，后续任务显式扩展映射与断言。

调整文案优先级明确：`ADD && historicalOutstanding=true` 优先显示“历史未兑现奖励补加”，即使同时关联原奖；其余有关联原奖的 ADD/DEDUCT 显示“奖励登记更正”，再其余才使用普通补加/扣减名称。原奖关联与历史标记各自保留，不改变WP5.1允许的载荷或旧账，只决定本人安全文案。

必须从 SELECT/DTO 构造处白名单输出，不复用内部 `operationView/entryWithOperation/rewardDetail`；取安全历史标志时只投影必要布尔值，不把整个 JSON 返回。禁止字段及内容包括消费者/推荐人/其他领取人姓名与号码、身份/推荐链、consumerPatientId、operationId及内部来源对象、payload/result、内部 reason/note/source_snapshot、消费金额、访问管理原因。me 六字段契约保持不变，Point 业务不塞进 me。新接口响应 `Cache-Control: private, no-store`，不在持久缓存或调试日志落完整业务响应。

不存在/他人/其他诊所条目统一404及无第三方信息的错误；非法ID/游标/筛选或不支持的患者/诊所等业务参数400，不先查别人是否存在。无效会话/依据401，错误会话类型403；错误不回显内部 JSON/第三方资料。新路由 POST/PUT/DELETE 均不实现，不放宽原诊所端口的 MEMBER 拒绝，不新增免会话白名单。

分页只限定当前 tenant+本人 patient 后再用 id 游标，不用游标定位他人账户。翻页时其他新记录可在下一次刷新出现；旧游标不混入比它新的条目，不声称跨多页一个冻结快照。过滤变更重置本 Tab 的游标及请求所有权，不串页、不重复追加；空页 nextBeforeId=null。页面累计/首页余额不由当前分页条目相加推断。

## 5. 事务、生命周期与异步所有权

### 5.1 每个本人读请求

ledger 内新增窄本人读服务接收 sourceSessionId，遵守既有依赖墙，不把 ledger 查询塞到 identity。通道仅接线和 DTO/错误转换，不以管理员/员工权限调用内部 Point 读。只读服务可按 `MemberEntryService.me` 的协议复用 `SessionMapper`、`SessionService`、`MemberProofService`，无需抽象通用查询平台。

1. 在短事务内读取源 session，初验 kind/channel/restricted。按现有 `lockMember` 取得 `identity UPDATE → tenant NOKU → authorization → session`；它会取得行锁，因此不要误用 PostgreSQL `readOnly=true` 事务。
2. 锁后重新读取/验证当前 session、身份、凭证/应用/openid、当前手机号、proof id/version/status、MEMBER/tenant状态和版本，按数据库 `clock_timestamp()` 核对源会话自然过期。不能只信过滤器进入时的快照。
3. 从匹配 authorization+identity+tenant 的 `member_patient_link` 解析唯一本人 patient，核实同诊所资料。全部 Point 查询在 SQL 上限定该 tenant/patient；详情在此范围内查 id。不能用请求或其他端点先查到的 patientId 作为授权。
4. 读取余额/条目/安全登记时间及必要枚举，普通 MVCC SELECT，**不创建/锁账户、不写任何业务记录**。账本写当前先 identity/tenant 后 account/session；本读已有 tenant NOKU 可与其串行，不在 session 后加 account/其他身份锁，也不倒过来锁 grant。
5. 返回前再次做源会话当前性和数据库时钟检查；整个请求在该事务权限线性化点之前有效才可返回。读取先完成时允许返回当时本人事实，撤权先提交则不返回业务内容；不承诺网络传输后撤回已展示内容。

首页 me 与余额为两个受保护请求，不宣称它们是单一数据库快照；前端必须校验相同页面流程/源token，任一401收口清空，不能拿旧 me 继续显示新诊所余额。列表/详情同样每次验证。GET 不增减账、不登记浏览为处理/奖励/消费，不产生新资料/推荐/计划/通知/申请。AuthTokenFilter 既有续期可按原规则发生，不将正常会话续期混称业务零写入。

换号/解绑/停止/停诊/退出/自然过期后，下一请求即沿 WP2.2 拒绝；恢复不复活旧 token，重新授权/进入取得的新会话才可恢复。不得为新只读接口复制一份不检查 proof 的路径。更改推荐关系不重算旧奖，读取只报告账本实际已有条目；OWNER继续通过既有写服务登记。

### 5.2 页面所有权

开始读取、重复刷新、切 Tab、进入/返回详情、onHide/onUnload、取消、logout、换身份/诊所及重新授权均界定原流程结束；同步失效当前 generation/attempt，停止已排 timer/retry。每次请求捕获 token、代次、目标页面/条目及 Tab/游标；每个 await/回调后、写视图/缓存/跳转/清token或重排请求前验证归属。

同 token 的旧401也不能清掉新流程；旧第一页不能覆盖新刷新，新旧分页不能互相追加；失败重试只发当前目标 GET，不能跳回旧 entryId 或 authorize/enter。新读页面无须自动轮询/后台timer；如不新增timer则明确无新timer、仍重跑既有T7/T10已排timer/retry反例，不为测试创造定时器。

保留 WP2.2 已修原生按钮 attempt/key/dataset：同 token、同scene 的旧同意和拒绝事件不消费新授权流程；成功 me 后跳首页也须当前归属，迟到 me 不能把已退出/新身份带回旧首页。退出按现有捕获token撤会话/清本地规则；进入员工入口不把 MEMBER 转成员工权限。用户重复点击只读入口不累积无尽路由栈，详情返回来源明确。

## 6. 实施步骤（未执行）

| 步骤 | 实施内容 | 主要证据 |
|---|---|---|
| P1 | 获得实现授权并指定唯一写入者、工具/模型、非实现者验收角色；核验WSL/JDK/Node/专用PG和干净基线；复核V6/19表，默认不迁移 | 本轮不等于已派发实现 |
| P2 | 先写本人权限、严格DTO/恶意内部备注、跨人/租户ID、只读不开户、生命周期及分页的HTTP/PG失败反例 | H/C；缺防护基线必须失败 |
| P3 | 新增最小ledger本人只读服务与通道，固定投影、精准整数和索引分页；保留旧员工接口/写锁序及所有拒绝边界 | H01–H18、C01–C06 |
| P4 | 授权成功接本人首页，交付首页/列表Tab/详情/原奖返回/错误与空态；复用老板设置及牙医只读入口 | U/D；不出现未实现办理入口 |
| P5 | 覆盖新首页/列表/详情及原授权跳转的代次/attempt/token，敏感视图清理、同token与已排timer反例 | U01–U08、旧WP2.2/T7/T10 |
| P6 | WSL串行定向和全量、服务重启回读及业务指纹；官方DevTools正常点击/返回/刷新/失效/窄屏，两身份和两诊所 | R01、D01–D05；真实条件E01单列 |
| P7 | 提交代码及实际证据停写，非作者Astra等独立验收、发现则修复复核；主记录归档，产品经理之后另行同步checkbox/dashboard | 本地Task与外部/生产分开 |

本期不改首流、WP5.1、WP2.2历史验收证据或替它们重写结论。新增测试的具体类必须纳入全量防漏跑门禁，不把旧360项当本任务完成。

## 7. 验收用例（全部待执行）

固定虚构甲乙诊所，甲老板O/牙医D；本人张三A、另客户B，A在乙也有独立资料/授权/余额；同一人另有员工角色。用正式WP2.2双阶段产生有效MEMBER，不用无proof旧会话来假测403。老板通过真实WP5.1发两种推荐奖励20/10、普通补加7、关联原奖扣减3、历史未兑现补加40；账户/条目预期隔离核对。除标明串联外每例独立夹具。内部备注、原因、source快照注入唯一第三方姓名/手机号/消费样例哨兵，仅用于隐私测试，不新增消费字段。

### 7.1 HTTP/PG H

| ID | 前置/动作 | 必须断言 |
|---|---|---|
| H01 | 所有新GET端点；无/过期/受限/PC/PLATFORM/PLATFORM_ADMIN/OWNER/FRONTDESK/有效MEMBER会话矩阵 | 仅有效MINIAPP MEMBER可读；授权白名单无新增，拒绝前不暴露资料；同人员工会话不例外 |
| H02 | 预建MEMBER/旧声明bind/普通登录无proof，或依据缺失/无link | 不得读余额/列表/详情；无依据旧会话401、有效但错误角色403，零业务写入 |
| H03 | A有本人资料无账户/条目，重复读取/刷新 | 余额字符串0，列表空/游标null；账户/条目/资料/推荐/成功操作零新增；不称以前从未消费/兑现 |
| H04 | 正式发两类奖励、多次同人同数独立奖励，读取余额和记录 | 与WP5.1账本逐笔一致，不合并多笔；名称“推荐奖励/推荐带来的额外奖励”，不暴露来源客户，余额不靠分页累计 |
| H05 | 普通补加/扣减、原奖关联调整、历史未兑现补加，含历史ADD同时关联原奖 | delta/前后余额/时间/安全label正确；组合时显示“历史未兑现奖励补加”并保留同账户原奖链接，非历史关联调整显示“奖励登记更正”；原奖励保留，不冒充新推荐/兑现，不输出内部原因 |
| H06 | A请求B条目、乙诊所条目，或B/乙的原奖ID直达/伪造跳转 | 统一404，无他人存在性或来源数据；A在甲乙余额/明细独立，不按平台身份合并 |
| H07 | beforeId为空/边界/他人ID，kind=ALL/REWARD/非法值；注入patientId/tenantId/actor/openid等参数 | 合法游标只影响本人分页，不查别人存在性；非法/不支持参数400、无内容；不能选账户，不能绕本人过滤 |
| H08 | 本人51+条目翻页、空末页，奖励/全部变动分别分页 | 顺序/hasMore/nextBeforeId正确、无重漏；null结束不反复请求；过滤变更不沿用旧游标，SETTINGS不混入积分条目 |
| H09 | bigint边界Point（含大于2^53）、负delta、较大ID和游标 | 数量/前后余额/ID字符串无截断或科学计数；UI不浮点转换；非法/溢出ID400，零业务改变 |
| H10 | 内部来源/自由备注/原因含第三方哨兵，奖励两领取人同事项；查所有新列表/详情及错误 | 递归精确键白名单，原奖/翻页同样；序列化响应/页面/错误不含哨兵、另一领取人及内部operation/source/payload/result；非前端隐藏 |
| H11 | me+Point分别读取，姓名/号码发生已有合法变更，已有资料重入 | me仍仅原六字段，当前尾号；姓名不因授权输入覆盖，余额不塞me；变号旧proof不能继续取Point |
| H12 | 每请求逐个改变proof状态/version/link、credential状态/归属/应用、当前号、角色/tenant状态/version | summary/list/detail及原奖直达当次/下一次拒绝；换回旧号码或老板恢复后旧token仍不可用；新合法进入才可读 |
| H13 | O关闭/开启牙医Point开关，D用员工会话和另一个有效本人MEMBER会话 | D默认员工拒读，开启只读、所有写仍拒绝；O可保存/回看开关，D不能改/看设置历史；本人余额始终按本人资格、不受员工开关影响 |
| H14 | MEMBER调用旧诊所资料/来源/奖励/Point/设置/写端点；新端点POST/PUT/DELETE | 旧API继续拒绝MEMBER，新API无写行为，无管理员代读或姓名搜索旁路；账本/账户/来源/开关完全不变 |
| H15 | 读列表/原奖详情多次；调整原因/备注为空或超长历史原值；关系纠正 | 读取不触发奖励、重算或修改源记录；只生成安全固定label，完整内部原因仍仅老板端可见；旧链变化不改旧奖励 |
| H16 | 源会话退出/自然过期/老板停止后请求；恢复、新进入并重读 | 旧资格不复活；读失败不返回旧缓存，合法新源读相同持久账本；不重新建档/开户 |
| H17 | summary/list/detail/404/401的缓存及错误契约 | 成功敏感响应private,no-store；错误无内部SQL/第三方载荷；前端不持久化业务响应，日志无token/授权材料/完整业务内容 |
| H18 | 同隔离库重启，新会话读取；与老板当前账本、全部delta及原快照比较 | 余额精确相等、奖励/调整/历史/开关保持；没有Point业务新增，来源历史不变；现有会话续期另列，不误报业务写入 |

### 7.2 真实并发 C

用真实PG事务/闩锁及 `pg_blocking_pids` 证明等待，锁前/锁后屏障分别构造两种提交顺序；不以顺序调用/固定sleep充当竞争。只拿明确loopbase_test，测试串行。至少为本人scope缺失、DTO污染、代次守卫三类提供旧/缺防护实现实际失败的反例，临时改动后还原源码哈希。

| ID | 真实交错与结果 |
|---|---|
| C01 | summary/list/detail分别与OWNER奖励/补加扣减两序：读先可返回原已提交事实，写先返回新事实，无未提交条目/半份两级奖励；不创建账户、账本守恒、无session→account新反向锁 |
| C02 | 本人读取与OWNER停止/角色失效、停诊/再启用两序，含管理员本人为enable审计操作者：失效先不返回，读先仅当时本人事实，恢复不复活旧token，无identity/tenant审计反向锁 |
| C03 | 本人读取与换号/解绑/proof失效两序；失效先不能返回，读先允许当时最小安全结果，之后新读拒绝，不死锁、不迁移旧认领资格 |
| C04 | 读请求已通过过滤器但排队，logout/真实自然过期在锁前先发生；另读先完成；再加锁后校验通过、读取过程中跨自然过期的服务集成用例：最终数据库时钟屏障拒绝，无业务payload，读先仅线性化点事实 |
| C05 | 翻页期间新增奖励/调整、关系更正；新记录在刷新体现，旧游标仅继续本人旧范围，无他人混入/重复、余额不由当前页计算，原奖关联仍同本人 |
| C06 | D员工读取与OWNER开关关闭两序；另同一人的MEMBER读同时发生：关闭后新员工读拒绝，本人资格不混用该开关，不承诺跨设备擦除先前合法画面 |

C02要求停止/停诊先则全部本人端点拒绝；读取先则允许其线性化点事实，恢复不复活旧token，enable身份→tenant无审计反向边。C04要求自然过期按数据库真实时钟重验，失效先无业务payload；C06复用WP5.1员工开关语义，关闭后新员工读拒绝、已展示不承诺跨设备擦除，MEMBER本人资格不混用该开关。每组的具体参数及已跑/未跑分别留证，不把一例当整个矩阵通过。

C04补充用例预置短期有效源会话，在真实事务中调用本人读服务（区分正常过滤器续期路径），锁后校验有效后停在读取屏障，等待数据库真实时钟超过expires_at再继续，断言返回前检查401且没有业务响应/业务写入；不得并发修改已锁session伪装时间经过。分别对summary/list/detail执行，并保留未过期的正例；日志明确这是服务集成交错，不冒称HTTP过滤器未续期。

### 7.3 正式 Page handler U

| ID | 必须覆盖的真实handler与断言 |
|---|---|
| U01 | 授权取消/错误/缺姓名/成功、已有资料重登、仅当前me成功才进首页；新首页余额加载/成功/失败/空态不造0，不重复authorize/enter；fake标识明确 |
| U02 | 首页→奖励/全部变动→详情→同账户原奖→返回原Tab/列表→首页；有/无上一页、重复点击、刷新不堆积路由，无内部员工入口 |
| U03 | 刷新/切Tab/分页/详情目标变化前已在途成功及失败，含同token；旧页不能覆盖/追加新页或重排请求，旧401不清新token；当前401清敏感视图 |
| U04 | onHide/onUnload/cancel/logout/换身份或scene/重授权/重新进入前已在途的me/summary/list/detail，逐类成功和401/500/网络失败；无落旧视图、清新token、错跳转或多发请求 |
| U05 | GET失败、超时/响应丢失、重试与多次点击；仅原目标GET，成功POST enter后读失败不能再POST，旧游标/原entryId不串入新读取 |
| U06 | 继承WP2.2新12个同token同scene旧手机号同意/拒绝、旧30组合和落存储失败恢复；不因接首页跳转回退原P2；移除页面归属及scope保护的新反例确实失败 |
| U07 | 已排timer/retry后取消/隐藏/退出/重开，须同步清理且不能复活；若没有新timer明确无新增并实际跑旧T7/T10；不能只测在途HTTP |
| U08 | 客户不见内部自由原因/他人姓名/推荐来源与旧诊所余额；大整数逐字显示；员工开关关闭后清缓存/来源入口，MEMBER和同人员工访问相互独立，按钮与返回可达 |

### 7.4 官方 DevTools D、回归 R、外部 E

| ID | 操作及应留证 |
|---|---|
| D01 | 隔离fake客户A正常授权/已有资料复用或无资料补姓名→首页0余额→O通过正常页面登记两种推荐奖励/补加扣减→A手动刷新当前余额/Tab/详情，回读PG；不注入业务Page数据替代正常入口 |
| D02 | 详情/原奖/分页/Tab/取消/返回/直接入口、退出重登；320及390视口检查留白/长整数/主操作/到底，无横向溢出需实际可测证据，工具不能测时明说，截图与源hash对应 |
| D03 | 两客户/两诊所切换、同人员工/本人切换，客户无内部来源/自由原因；OWNER设置开关→D拒/可读/再关闭、所有写仍拒；客户本人不被该开关误拒 |
| D04 | O正常停止A访问，A旧页面刷新拒绝；普通重登不恢复，O明确恢复后A合法新进入回读；授权取消/不可用/读取失败/当前401收口，旧响应交错可明确仅HTTP/Node覆盖 |
| D05 | 同隔离库重启新jar、正常新登录回读，归档前后/最终业务快照与余额/条目/历史/开关一致；保留冷启动/工具失败和受控mock范围，不将工具调用数算测试数 |
| R01 | WSL定向新增MemberPoint IT、架构墙及当前全量门禁逐IT防漏；原身份/Session/MemberAccess/MemberConcurrency/ClinicPatient/ClinicPoint和所有受影响Page/T7/T10/手机号事件反例；计本轮实际数量，不套用旧360 |
| E01 | 真实手机号能力、应用/材料归属/用户同意、真实授权成功/拒绝与真机仍独立待验；具备条件后验证本人主页/读取/撤权，fake不替代真实。通知/申请/预约不在本任务验收范围 |

共39组待执行：H18+C6+U8+D5+R1+E1。组数不是JUnit数量或工具调用数，组合逐项记实际覆盖，不预写已通过。

## 8. 命令、证据与复审交接

实施时在WSL Ubuntu-Hermes `/mnt/d/Project/LoopBase`（开工重核实际checkout）及专用PG/loopbase_test运行，不与其他代理共享库并行测试；Windows用于审阅与官方DevTools。计划命令：`backend` 下 `mvn -ntp test -Dloopbase.postgres.enabled=true -Dtest=MemberPointIT`（拟新增），需要并发独立类则纳门禁；最终根目录 `bash scripts/backend-pg-tests.sh`。新Page自检拟 `node notes/wp3-2-evidence/member-home-page-check.cjs` 和 `member-points-page-check.cjs`；原WP2.2 member/phone-event/owner、资料/Point、T7/T10脚本逐个回归，不因只读页面省略生命周期证据。

实施证据拟放 `notes/wp3-2-evidence/` 并关联各H/C/U/D/R/E，唯一交接主记录仍 `notes/implementation-progress.md`；源/原生副本逐文件hash、配置差异、业务指纹及进程归属明确。旧WP2.2/WP5.1库、窗口和原证据保留，不重置、不覆盖；新演示库及fake开关另行核验，仅虚构数据，真实token/原始授权材料不进日志。

本轮计划完成后先文档提交冻结，交新的未参与编写的 Codex/Astra/xhigh 子Agent只读复审隐私白名单、本人权限/锁序、只读边界、界面信息层次、用例可执行性和遗漏。独立者不写产品/文档、不跑共享DB；结果回传后根接回唯一文档写入，修订及原代理定向复核闭合并落盘。不得作者自批，不因计划PASS宣称新接口/页面已实现。

用户当前仅授权计划与独立复审，不派发WP3.2实现、真实微信/真机或后续任务；本轮不勾计划checkbox/dashboard，不push/部署。规划批准后仍需用户另行授权开发并指定实现/独立验收责任。
