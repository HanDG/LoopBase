# WP2.2：客户身份与本人权限实施子计划及验收用例

日期：2026-10-22。版本：v0.3。状态：**Astra/xhigh计划级独立复审通过，三项P2及两项建议全部闭合**，固定审阅提交及范围见[复审报告](../../../notes/2026-10-22-wp2-2-plan-independent-review.md)。48组验收定义均待实施执行，本轮未编码、未运行相应测试。起点 `b05562584ecc9ec15aaa76185926b579ac81f391`，工作区干净。当前根Codex主会话为计划文档唯一写入者，不兼任产品经理或本计划独立放行者。

依据：[校准路线C2](2026-09-06-business-path-to-gate-one.md)、[补充契约v0.3 §3.1–3.3/4.3](../specs/2026-10-09-dental-business-contract.md)、[身份基线v19.1](../specs/2026-09-04-identity-tenancy-design.md)、[内核v19 §3](../specs/2026-09-04-loopbase-kernel-design.md)、[需求§3.2/4.1/9](../../../notes/2026-10-08-business-requirements.md)、[业务设计§6](../../../notes/2026-10-09-business-design.md)、[协作规则](2026-09-07-agent-development-workflow.md)。用户已统一使用“客户”，现有Patient/Member技术标识保留。本稿只细化WP2.2，不重开已批准的无短信、无需诊所逐人审批等取舍。

## 1. 可交付结果及停止边界

本任务打通：从服务端已登记的诊所入口→客户主动授权手机号→服务端认证→复用已有资料或补姓名建基本资料→原子换发MEMBER会话→查看最小本人身份回显→退出/重新进入；老板可以停止/恢复本诊所客户本人的访问，资料与账本保留。

WP3.1首流、WP5.1人工奖励及调整已有独立本地验收，称呼更改已有当前源码DevTools定向实操；实际依据见[主记录](../../../notes/implementation-progress.md)、[WP5.1独立复审](../../../notes/2026-10-22-wp5-1-sol-review.md)、[称呼实操](../../../notes/customer-terminology-evidence/native/README.md)。这些不证明客户授权入口已存在。现有V1–V5共16表、MEMBER枚举/预建关系不等于已授权。

本任务只做必要入口及本人权限接缝：完整客户首页/Point明细归WP3.2，兑换申请/兑现归WP5.2，公众号及通知归WP5.3，预约/计划/简报归后续。不给MEMBER开放现有诊所查询或Point接口，不新增CRM、会员运营后台、短信、支付、消费数据或真实临床信息。最小本人回显不能当成WP3.2首页完成。

本轮交付计划和可执行的验收定义，独立计划复审通过后才具备按本稿派发编码的条件；编码前另明确唯一实现者、执行工具/模型及非实现者验收角色，不自动启动代理写代码。

## 2. 已核对的实现与改动必须到达的位置

| 现有接缝 | 当前事实及实施要求 |
|---|---|
| `channel.auth.MiniappAuthController` / `BindingService` | 旧session/bind使用wx.login或声明手机号；bind含邀请消费、商户概要、按grant发PLATFORM_ADMIN。客户authorize不能直接套用整个bind请求或伪造phone，须复用最小锁内分类/凭证写入逻辑，第一阶段不查memory、不消费员工邀请，不返回商户或客户业务资料 |
| `BindingService.merchantsOf` / `RoleService.activeMerchantRoles` | 后者已限OWNER/FRONTDESK，前者目前遍历全部ACTIVE角色；同步使旧登录/绑定响应中的merchants仍仅商户角色，MEMBER不混入“我的商户”，不改变老板/牙医角色含义 |
| `AuthTokenFilter` | 当前只有逐项method/path白名单，新增且仅新增`POST /api/member/authorize`免会话；不能放行整个`/api/member/**`，enter-clinic必须走有效会话及服务内重验 |
| `SessionService` / `SessionMapper` / `Session` | 现有validate/renew只验身份、角色/诊所版本；新增MEMBER依据与关联重验，续期CAS同义。扩展IssueSpec/SessionView时覆盖Binding、LoginConfirmation、selectTenant/backToPlatform及相应测试构造，旧会话字段保持兼容空值；旧无依据MEMBER会话失败关闭 |
| `PatientService` / V4 | 工作人员服务只允许OWNER/FRONTDESK；自助入口用独立窄方法/服务，不伪造OWNER复用create。V4的created_role、history actor_role/action检查目前不接受本人，新增迁移只放开本任务需要的MEMBER登记来源及访问管理动作 |
| 换号/解绑/合并/角色/租户服务 | 在原事务内接授权依据失效；业务资料存在时沿用合并保护。`TenantService.enableTenant`现为先UPDATE tenant再插审计，新增identity→tenant路径会与审计operator外键KEY SHARE反向；须将启用审计移到tenant写锁前，保留同事务回滚。不得添加提交后异步清理来替代撤权 |
| 小程序index/tenants/workbench/profile及新member入口 | 原商户自动进入仍按旧路；带诊所scene才走客户入口。本人入口有独立状态/存储归属，不把MEMBER送入老板工作台。资料来源回看增加“客户本人”标签，不把其标成牙医或登记人未知 |
| 测试、夹具和inventory | 新建真实HTTP/PG用例、实际Page handler harness、官方DevTools用例；既有身份/首流/Point/架构墙回归，迁移inventory按实际新增表更新。旧原始日志/截图/hash不改 |

当前没有`/api/member/authorize`、`enter-clinic`及客户本人页面；以下接口、字段和文件是计划，不是现有实现。技术文件名可以细化，但职责、鉴权、事务和断言不能删减。

## 3. 对外契约与页面路径

### 3.1 两阶段入口及最小查询

服务端预登记`scene→tenant_id`映射（本期可用显式服务端配置，不新增后台配置平台）；scene只是公开入口，不是认领凭证。无映射/停用诊所拒绝，不接受客户端任意tenant_id替代。测试夹具显式登记A/B两个scene。配置中没有的诊所不能靠拼ID进入。

| 方法/路径 | 请求与前置 | 成功/非成功结果及写入边界 |
|---|---|---|
| `POST /api/member/authorize` | 仅接受`operationId, scene, loginCode, phoneAuthorizationCode`；应用固定MINIAPP，服务端配置AppID；不接受phone/openid/identityId/patientId/role/authorized等伪证字段 | 200 `{status:AUTHORIZED, token, expiresAt, kind:PLATFORM, verificationSource}`。token为非受限MINIAPP普通平台会话，即使身份另有管理员grant也不由此发管理员会话。只提交身份定位/最小绑定、服务端授权依据及平台会话，不查询/建立客户资料，不返回匹配姓名、推荐、Point或其他诊所清单 |
| `POST /api/member/enter-clinic` | 仅接受`operationId, scene, name?`；有效非受限MINIAPP PLATFORM会话；服务端重验当前身份、ACTIVE凭证、当前号及目标诊所的有效依据，不以请求体指定本人 | 200 `{status:ENTERED, token, expiresAt, kind:TENANT, roleType:MEMBER}`，业务资料随后用新会话查询。已有资料直接复用、不以name覆盖。无资料且缺有效姓名返回200 `{status:NAME_REQUIRED}`，零业务写入、不撤平台会话；补姓名后可继续 |
| `GET /api/member/clinics` | 同上普通平台会话；只查identity侧“当前凭证有效依据∧本人ACTIVE MEMBER∧ACTIVE诊所”元数据，不能查询memory业务；不是通用平台业务口子 | 200 `{clinics:[{scene,tenantName}]}`，不含客户姓名、Point、其他关系、完整手机号；不与商户列表合并。不凭MEMBER关系或普通登录推断授权 |
| `GET /api/member/me` | MINIAPP TENANT/MEMBER，服务端解析本人及本诊所；每次完整重验授权和资料关联 | 200仅`{patientId,name,phoneTail,tenantName,roleType:MEMBER,verificationSource}`。phoneTail来自当前身份，不从登记快照取。无推荐链、内部备注/联系日期/原因、操作人、来源人、Point或其他客户ID |
| `GET /api/clinic/patients/{id}/member-access` | OWNER TENANT，目标归本诊所；非OWNER拒绝 | 当前MEMBER访问状态、是否已关联有效本人依据及访问管理经过；“关系未停止”不等于“已授权”。没有关联时明确尚未关联本人入口，不展示原始授权材料 |
| `POST /api/clinic/patients/{id}/member-access` | OWNER TENANT，目标归本诊所；严格字段`operationId, action:REVOKE或RESTORE, reason`，确认停止/恢复；FRONTDESK、MEMBER、平台管理员会话直接拒绝 | 保存后回显本诊所访问状态及原因/操作人/时间。停止只停MEMBER及其对应会话，保留客户/账本及该人的OWNER/FRONTDESK角色和会话；恢复必须是老板明确操作，不因客户重登/工作人员再次登记而自动发生 |

`/api/me`、logout、back-to-platform沿用既有基本身份/会话用途；`/api/session/select-tenant`仍只认商户角色，不能用它签MEMBER。客户路径只接受普通PLATFORM；既有PLATFORM_ADMIN不得凭管理员会话跳过本任务入口，须经authorize取得本任务普通平台会话。员工进入本人客户入口也走相同证明，不凭员工角色放行。

参数：operationId沿既有规则为非空、最长80、一次用户动作唯一；scene非空且有服务端登记；name修剪后1–80字。授权材料长度按适配器明确上限校验，不能无界保存。字段白名单拒绝注入，不静默信任多余字段。401用于无效/过期会话或材料；403用于角色/渠道/授权依据不足及解除关系；400用于格式/未登记scene；409用于幂等冲突、身份/当前号变化及已完成但token不可重取。未知服务器结果不宣称保存失败或未建档。

本期“授权手机号”不自动修改已绑定身份的全平台手机号：openid已绑定而当前号与授权返回号不一致时统一引导既有换号/平台处理，零换绑/零业务写入。分类仍按MERGED、NO_CHANGE、OPENID_CONFLICT、REPLACE、ADD、FIRST_BIND的既有裁定执行；不因手机号可验证而跳过原跨应用/不同微信冲突规则。

### 3.2 材料、提供方及未知结果

服务端身份端口负责置换同一用户动作内捕获的wx.login材料及平台手机号授权材料；微信网络调用在channel适配器，kernel不依赖channel。扩展或增加最小授权端口返回“已验证应用、openid、授权号码、服务端验证时间及FAKE/WECHAT来源”，不能把普通`MiniappSessionExchange.Session(openid,unionid)`当成已验证号码。

每次手机号按钮事件和登录取码属于同一前端attempt；取消、重新开始、退出、换scene/身份时均失效旧attempt。loginCode和phoneAuthorizationCode不同，不互换、不复用旧事件；服务端分别验证两项材料、固定应用及scene，持久依据只由验证结果产生。不能从前端operationId本身推导配对真实性或从旧bind/关注/声明号推导授权。真实适配时必须核对平台返回字段、应用归属及有效期；不从两次独立HTTP200推断平台未提供的密码学绑定。无法确认材料来源或关联条件时拒绝，不发授权依据。

官方核验入口：[手机号组件](https://developers.weixin.qq.com/miniprogram/dev/framework/open-ability/getPhoneNumber.html)、[服务端手机号接口](https://developers.weixin.qq.com/miniprogram/dev/OpenApiDoc/user-info/phone-number/getPhoneNumber.html)、[登录](https://developers.weixin.qq.com/miniprogram/dev/framework/open-ability/login.html)。本次2026-10-22官方页面读取失败，未据社区文章假定当前账号能力、费用或材料细节；真实账号/能力及配对策略在实际接通前定向核验，不把此缺口写成真实授权已实现。

本地允许显式服务端fake适配器提供相同“材料成功/失败/错应用/已用/超时/未知”契约；测试凭证是受控的双材料及attempt夹具，不是任意`dev:手机号`。真实模式拒绝fake格式及fake依据；默认关闭、仅隔离本地配置打开，并在界面和证据标“模拟授权”。不新增认证费用、短信或诊所逐人审批作为本地实施条件。真实provider不可用时客户入口明确不可用，不回退手填号；员工旧入口不受影响。

token仍只存服务端哈希；不将明文token、session_key、原始授权code写日志、operation结果缓存或证据。授权请求只保存规范化有效载荷摘要/材料摘要与结果引用；固定AppID的秘密只在原有环境注入，不创建密钥或引入SDK平台。材料置换和所有外部网络调用均在业务持锁事务之外；不能在已持advisory/identity/tenant/session锁时调用provider。

### 3.3 防重与恢复（不引入认证缓存平台）

- authorize/enter各自按“应用+动作+operationId”防重，锁内比较有效请求摘要；不同scene/姓名/材料或不同源会话属于不同载荷，已完成同ID换载荷409。并发同ID至多一份依据/新会话/客户结果，无半份；重复材料换ID不能被当作又一次有效授权。老板访问管理沿用`patient_operation`的“诊所+实际操作者+operationId”作用域或等价唯一键，规范化载荷含目标patientId、REVOKE/RESTORE及修剪后的原因；同ID改人/动作/原因409，读到旧结果前仍重验当前OWNER会话，不与AUTH/ENTER的防重作用域混用。
- authorize可以先无锁读取已提交操作；已存在则按摘要返回已完成/冲突，不调用provider。不存在时在任何业务持锁事务之外置换材料，之后进入§4.2的数据库事务，在操作锁内再次防重。并发的无锁探测不能阻止所有重复provider调用：同材料一次成功消费、另一调用可失败/未知；若provider允许两次成功返回，DB操作唯一键与材料摘要唯一约束仍只接受一次提交，不以调用次数冒充消费或提交次数。
- 同ID、相同摘要、原动作已经提交后，不再置换一次性材料、不重新建资料/绑定/签会话；不从哈希还原或长期保存旧明文token。返回明确409 `operation_completed_reauthenticate`（无业务资料/旧token），页面显示“上次操作可能已完成，请重新登录后继续”。这是防重，不伪称可原样重取token。
- enter已撤源平台会话时，原Bearer重试先由过滤器401，不给它免鉴权例外去读结果。客户端保留未知状态，不在401就宣称资料未建。新wx.login正常登录后必须按实际kind分支：普通PLATFORM且依据仍有效才用新enter操作复用已有资料/关系；PLATFORM_ADMIN（含管理员兼客户，普通登录或back-to-platform均可能产生）不能直接重试enter或clinics，返回手机号授权流程以取得普通PLATFORM后再进入。无有效依据也重新授权，不为恢复扩大enter许可范围。旧资料/角色仍复用，不新增第二份。
- authorize置换失败/未知、材料已耗尽或事务失败时，不再进入绑定写事务；可再无锁检查同ID是否已提交，仅返回安全已完成提示，不返回token/资料。如果另一同ID请求尚未提交，不等待于持锁区调用provider、不宣称DB必定未提交，返回“本次授权结果未能确认，请重新授权”的安全错误。客户端新取有效材料，不自动重发旧code/退回声明号。DB事务回滚不能回滚平台已消费的一次性材料；成功消费但DB回滚时仍需新材料。若已提交但丢回包，新认证可复用已有身份/依据，旧会话按原退出/到期规则处理，不为重放存明文token。
- NAME_REQUIRED是未完成enter，不写成功操作记录或轮换；在仍有效的原平台会话下补姓名可继续（同操作ID可用，因为还没有完成摘要）。其他普通字段错误保留输入；用户主动取消不提交。
- 对外的“重新登录”不是后台重试timer。确需timer时在边界同步清除，并同时测在途回包及已排定timer；无timer实现如实记录，不虚造调度器。

## 4. 保存对象、事务和锁

### 4.1 当前切片的最小持久数据

V1–V5不修改，新增V6（实施时核对实际最新号）只承载本任务：

1. identity侧授权依据：id、identity_id、credential_id、application、验证号码、tenant_id、verified_at、source、status、version。应用固定MINIAPP；同身份/当前凭证/诊所至多一份有效依据，复用同样有效依据不翻旧版本；失效不可重新VALID，重新授权产生新依据ID。凭证、身份、诊所都有可校验引用。
2. identity侧授权/进入操作记录：动作、operationId、应用、规范化载荷摘要、身份/诊所/依据/源与目标会话引用、服务端时间；只记录已提交结果引用，不存token/code或客户业务快照。操作唯一键和授权材料摘要唯一约束防重复**数据库提交**（不保证provider只被调用一次）；记录与相应阶段事务一起提交。
3. memory侧本人资料关联：authorization_id、identity_id、tenant_id、patient_id及登记时间；唯一及复合外键保证依据和客户属于同身份/同诊所，不能只比较全局patient_id。授权第一阶段不能创建/查询此表。
4. session增加nullable授权依据id/version；仅新MINIAPP TENANT/MEMBER要求非空，其他会话继续原结构。MEMBER每次校验动态比对有效依据、ACTIVE凭证及其归属、应用/当前号码、角色/诊所版本与本人关联；renew CAS必须同义，旧无依据会话拒绝。基础会话不向客户端暴露内部授权材料。
5. clinic_patient/patient_history来源检查只扩展必要的MEMBER本人REGISTER；history增加OWNER停止/恢复访问动作`ACCESS_REVOKE/ACCESS_RESTORE`及前后快照（沿用现有action长度），工作人员回看对应动作标签/原因。MEMBER不能借此写CONTACT/REFERRAL或访问管理。现有客户唯一键保持；服务端登记人=本人、角色=MEMBER、时间/当前号快照真实，不伪造诊所人员。旧Point记录、历史来源及登记手机号不回写。

新建本人资料只填姓名及已验证当前手机号，推荐/备注/联系日期默认空，不开户Point、不建奖励/计划/预约/消息。同诊所同identity仅一份，已存在则不覆盖姓名；不能按旧登记手机号把新号持有人接到他人资料。

### 4.2 两阶段原子性

**authorize**：先验证请求格式/scene并无锁探测已完成操作→无持锁事务地置换材料，有限超时→把仅由服务端验证产生的结果交给单独的数据库事务边界（不能将provider调用包进外层@Transactional）。事务内按操作锁防重、重验材料摘要是否已提交→定位/锁身份并重新核对当前号、ACTIVE凭证及原绑定分类→锁定并重验目标诊所状态→保存或复用匹配依据→签普通MINIAPP PLATFORM会话→记操作引用。等待后若同ID已经完成，只返回安全已完成提示；同材料换ID已提交则拒绝，不能再签会话。任何DB绑定、依据、操作或会话失败全回滚；外部材料消费不回滚。首次绑定的既有告警在成功提交后触发，失败不发成功告警，告警失败不回滚。不能提前签会话、不能查询memory或消费员工邀请，不建长期IN_PROGRESS队列。

**enter-clinic**：一个负责整体事务的kernel服务，由channel调用，不能由控制器先建档再另开轮换事务。锁后重验源平台会话/依据/身份/当前凭证/号/scene及诊所→读取本人客户→缺姓名返回零写入→建立/复用MEMBER（已有DISABLED只拒绝）→新建/复用客户、登记真实本人来源及关联→冻结授权id/version与当前角色/诊所版本→CAS撤旧平台会话并签新MEMBER TENANT→记操作引用；任一点失败包括撤旧/签新都整体回滚。

普通登录/重登可复用仍有效且匹配的依据，但所有客户会话换发都必须走enter-clinic，不走商户select-tenant。基于旧材料缓存的“已授权”UI不能免除服务端重验。入诊所阶段失败可保留第一阶段已经提交的身份认证结果，不能错误地撤销它或声称客户资料已经建立。

### 4.3 生命周期与本人请求

| 原动作 | 必须在原事务同步完成的新增效果 |
|---|---|
| 当前号更改 | 该身份原授权依据失效，旧MEMBER会话下一请求/续期失败；改回原号不复活。资料当前号读取随身份更新，登记快照/旧奖保留。既有换号若由MEMBER发起，锁内先重验其源会话及依据，再做变更；最终会话存活检查不能因本操作有意失效的依据而把合法换号回滚 |
| MINIAPP凭证解绑/换绑 | 对应credential的依据同步失效，不按openid字符串重新认领旧依据；旧会话失败，新绑定后重新手机号授权。保留原裁决、审计及告警路径 |
| 无业务资料合并 | 沿现有双身份锁及PatientMergeGuard；有任何客户资料仍拒合并。可合并时双方尚未关联客户的旧依据失效，不迁移认领资格；凭证/身份/审计任一失败则依据失效也回滚 |
| 老板停止本人访问 | 本诊所当前ACTIVE MEMBER置DISABLED并递增版本，撤销其MEMBER TENANT会话，记录原因/操作者/前后状态；不删除客户/Point，不撤OWNER/FRONTDESK、其他诊所或平台会话。不直接套用“撤身份该租户全部会话”方法 |
| 老板恢复本人访问 | 只有明确OWNER动作可恢复；保留DISABLED历史行并创建新ACTIVE MEMBER，在目标身份/诊所串行锁内取历史MEMBER最大版本+1，不直接套用会插默认版本的`RoleService.materializeActive`。OWNER/FRONTDESK既有物化不改；不修改旧依据失效状态、不让旧会话复活。仍有效且匹配的依据可用新enter重新签会话，失效依据须重新授权 |
| 租户停用/启用 | 沿原版本和会话撤销；停用时授权/进入/本人请求均拒绝；启用不复活旧会话。`enableTenant`沿用grant域和操作人校验，将现有审计INSERT提前到tenant UPDATE之前，先取得审计操作者identity外键KEY SHARE，避免与本人identity→tenant锁序成环；审计和启用仍同一事务，失败整体回滚，不改启用版本或旧会话规则。后续重新进入仍逐项检查当前有效依据，不把停用本身当作永久删除资料 |
| 普通退出/轮换 | 只撤当前会话；不失效仍匹配的授权依据。back-to-platform不携带MEMBER业务访问能力；再次进诊所重验依据。退出/轮换后的旧请求不能清除新token/覆盖新视图 |

读本人me时也从会话解析patient_id并重验关联，拒绝请求体/路径注入，返回固定DTO；不能直接裁剪工作人员VIEW后把推荐人等中间字段泄露。本人不能调用诊所搜索/history/Point来源、工作人员写入、管理设置或管理员业务。未来WP3.2的所有本人查询复用同一上下文校验，不以隐藏按钮代替权限。

### 4.4 锁、并发与失效时刻

复用当前粗粒度协议，不先优化吞吐：操作防重advisory锁（分动作命名空间）→需要时既有grant域→涉及identity按id升序（本人目标FOR UPDATE，额外操作者沿现有NOKU）→tenant图载体NOKU→依据/本人资料关联及客户→源session。相同身份去重，不先持session再取identity，不把过期时刻冻结在排队前Java参数。

- authorize外部调用结束后才持操作锁→identity/凭证→tenant状态锁→依据→签session，不在已持identity后取grant域，不消费邀请或触碰memory。tenant为identity侧诊所实体，同一载体沿NOKU档位保证停用写入不能跨越最后状态检查；不修改资料推荐图，也不能把锁前scene/诊所快照当最终依据。外部调用不在此锁序内。
- 启用诊所的现有接缝也必须消除反向边：grant域→校验操作者/读目标→审计INSERT（先取operator identity KEY SHARE）→tenant UPDATE→提交，不能保留tenant写锁→审计identity外键的旧顺序；停用现有“先审计后UPDATE”同序保留。管理员兼客户本人为审计操作者时也不成环；不可只修authorize而遗漏采用同序的本人读/renew。
- enter/老板访问管理按操作锁→grant域（与人员/租户/资料写序一致）→身份升序→tenant→依据/客户→session，锁后重读；源角色/依据/当前号、诊所被先行修改时拒绝，不能依据过滤器已过就继续。
- 本人读及MEMBER续期在短事务中按identity→tenant→依据/关联→session重验，不在持session时反取identity；换号/解绑/合并持相同identity锁，读/续期先完成可线性化在撤权前，撤权先完成后不得放行。续期不能只在旧SQL上补EXISTS而沿用排队前的依据快照；其他类型会话保持既有行为。OWNER访问管理须锁内重验OWNER及其源session，过期/转让/退出先提交则零写入。
- 所有新写入及轮换在最终session屏障核对`expires_at > clock_timestamp()`及未撤销；MEMBER续期的SQL条件纳入依据/关联/当前凭证/号，不能仅加一次Java if。因本动作有意失效自己的依据，按§4.3验证合法前置及会话存活，不用失效后同义业务鉴权误回滚。
- 每条新增路径与现有绑定/建档/换号/解绑/合并/撤权/租户停启/退出/签发/续期画出实际锁序并测两种提交顺序；不得把死锁选败者当作锁协议正确，不能用只验证最终401掩盖本应零写入却已写半份资料。
- 同ID请求必须有真实PG等待证据；不同ID同身份/诊所也只有一份资料、ACTIVE MEMBER及有效关联。SQL唯一冲突用ON CONFLICT/事务整体拒绝处理，不在已中止的PG事务里catch后继续查询；失败结果不能变成500半提交。

## 5. 人能实际操作的最小页面

1. 带scene进入独立客户入口，显示“客户本人入口”“授权手机号并继续”；没有scene不把旧商户登录改为客户登录。取消授权仍留入口，不显示任何匹配业务资料。FAKE构建醒目标“模拟授权”，不放普通手机号输入代替授权按钮。
2. 授权后显示“正在关联您的资料”；NAME_REQUIRED只显示姓名必填、继续及取消。已有客户不要求再次填写姓名、不显示推荐关系。客户端不自己用phone查诊所客户列表。
3. enter成功只在当前flow/attempt/token归属仍有效时保存新token，再GET本人me，显示姓名、当前号尾号、诊所及“资料已关联”。成功后me读取失败只重读，不再提交建档；这是WP2.2最小回显，不加余额/计划占位页冒充WP3.2。
4. 再次登录/切换诊所先检查会话kind：普通PLATFORM再查当前凭证的“我的诊所”；PLATFORM_ADMIN先回授权取得普通PLATFORM，不在其上循环请求enter。员工“我的商户”仍独立。无匹配依据则提示重新手机号授权；关系已停止提示联系诊所，不自动申请/审批/恢复。
5. OWNER客户详情增加独立的“本人访问”状态/停止或恢复按钮，确认文案说明资料、奖励仍保留；填写原因保存，错误保留输入，取消无变动。牙医不显示管理按钮，服务端同样拒绝；不能复用员工撤权按钮误导客户身份。
6. 客户来源为MEMBER时，诊所端回看显示“客户本人”，既有老板/牙医来源标签不变。暂未绑定过本人入口的预建资料只陈述登记情况，不伪造“已授权/已关注”。

异步所有权以scene、来源token、登录/授权attempt和flow代次共同限定；每次await/回调及落/清token、跳转、改视图、重排timer前重验。start、取消、退出、换身份/scene、重新授权、页面隐藏/离开会失效旧流程并停已排timer；新一轮只能消费自己的结果。迟到401不能清新token；旧授权/旧enter成功不能自动进入旧诊所。若服务端已提交但客户端取消，UI不回滚或伪称删除，只按新的有效登录重新核对。

## 6. 实施步骤（以下全部待实施）

| 步骤 | 有界产物与退出条件 | 用例 |
|---|---|---|
| P1 | 冻结DTO/状态/scene及fake双材料边界、V6约束和锁序；开工核对资源/迁移，不先改旧规格或填通过记录 | H01–H04、C01 |
| P2 | authorize最小身份路径、材料验证/防重、普通平台会话；第一阶段无memory/邀请/业务输出，失败全回滚 | H05–H09、C02 |
| P3 | enter整体事务、自助来源、无姓名零写入、本人me/clinics及MEMBER会话验证/续期；不开放员工API | H10–H17、C03–C05 |
| P4 | 生命周期失效、合并保护延续、老板停止/恢复；修正enableTenant审计外键先于tenant写锁的必要接缝，仍同事务；当前员工/平台权限不变 | H18–H23、C02、C06–C09 |
| P5 | 原生客户入口、最小回显、独立角色列表、工作人员回看/访问管理；正式handler反例先失败后修复 | U01–U08 |
| P6 | 完整HTTP/PG/架构/身份/首流/Point回归、进程重启持久化、官方DevTools实走及真实授权条件单列 | R01、D01–D06、E01 |
| P7 | 作者提交停写，未参与实现的Astra等独立验收、必要定向修复/复核落盘；产品经理后续另行同步步骤/dashboard | 所有实际证据及未执行项 |

无预勾checkbox，计划通过不计实现完成。共享数据库测试串行，另一代理只读期间冻结写入，不由计划作者自己批准。

## 7. 验收用例（待执行，不是已通过）

每例记录初始身份/凭证/角色/依据/客户/会话及真实HTTP响应；错误断言同时核对DB零变化或明确允许的阶段1提交。场景分H/C/U/D/R/E，不把参数化组合或工具调用数累加成测试项。

### 7.1 HTTP、PG与边界 H

| ID | 初态及动作 | 必须观察到的结果 |
|---|---|---|
| H01 | 方法/路径白名单及各类会话探测所有新入口；尝试PUT authorize、无Bearer enter、PC/受限/OWNER/FRONTDESK/PLATFORM_ADMIN/MEMBER走enter | 仅精确POST authorize免会话；enter仅普通全权MINIAPP PLATFORM+依据可继续，其他按401/403拒绝；没有`/api/member/**`通配 |
| H02 | 未登记/跨诊所scene、停用诊所；注入tenantId/patientId/openid/phone/role/authorized、非法name/op/空code | 严格拒绝，零业务写入/依据/会话；有A依据不能用Bscene进入 |
| H03 | fake双材料分别无效、错应用、已用、不同attempt、超时、未知；real模式提交fake材料，或旧普通登录/声明号 | 不生成有效授权依据；无姓名/Point等匹配资料泄露；取消/失败不降级声明号，界面说明模拟/不可用 |
| H04 | 原V1–V5升级V6、约束反例、全新库迁移；伪造跨身份/跨租户的依据/关联、MEMBER写CONTACT来源 | 旧表/旧事实无损；新外键/唯一/check拒绝；无旧会话误升级、无未来业务空表；inventory逐表核对 |
| H05 | 首次有效授权，目标手机号已有预建身份/客户，但未绑定微信 | 复用身份、按FIRST_BIND建立凭证/依据/普通平台会话，阶段1没有memory查询/新增关联；不返回已有客户姓名/奖励、不消费员工邀请；首次绑定成功告警仅在提交后 |
| H06 | 已绑定同openid/同号NO_CHANGE；不同openid、跨应用ADD、openid属于另一身份、已合并/锁后变号 | 仅合法NO_CHANGE/首次绑定通过，其他按原分类统一拒绝；无自动换号/替换微信/授权串用，未泄露内部分类和他人资料 |
| H07 | 有平台管理员grant身份经客户authorize；普通旧商户登录/绑定含MEMBER角色的响应 | authorize仍签普通非受限PLATFORM，不发管理员权限；原商户merchants只含OWNER/FRONTDESK，会员关系未混入 |
| H08 | authorize同operation同摘要已提交后重试、换载荷重试、同材料不同ID | 已完成的无锁探测命中后不再置换/签发，返回安全重新认证提示，不返旧token；不同摘要409；同材料不能两次提交有效新授权。并发无锁探测均未命中时的provider调用/消费/提交分别按C01计数 |
| H09 | 在凭证、依据、平台session或操作记账处逐点失败，另模拟成功后丢响应 | DB全部回滚、无成功告警，但已消费的provider材料不可重用；后者只一份已提交事实，客户端明确未知并新材料重认，不缓存明文token、不造第二份凭证；告警失败不回滚 |
| H10 | 已有客户/同身份同诊所且有效依据，enter传不同name；员工本人已有OWNER/FRONTDESK另走客户入口 | 复用原客户/姓名，ACTIVE MEMBER独立，签MEMBER不是员工会话；只新会话可读me，旧平台无业务权，原员工角色/数据不变 |
| H11 | 无资料/无姓名→补空白/超长姓名→合法姓名；NAME_REQUIRED后同ID补姓名 | 前两步零业务写入、不轮换、原平台有效；合法只建立基本资料/本人来源/关联/角色，姓名修剪，Point/推荐/计划/预约/消息零新增 |
| H12 | enter在MEMBER、资料、history、授权关联、源session撤销、新session签发、操作记录逐点失败 | 所有本阶段写回滚、原平台会话有效；阶段1已提交依据保留，无半份资料/半轮换 |
| H13 | enter成功后旧Bearer重试；旧响应丢失→新正常登录/同有效依据，分别为普通身份及管理员兼客户 | 旧Bearer401且无旁路读结果；普通PLATFORM可新enter，PLATFORM_ADMIN须先手机号授权取得普通PLATFORM再enter；两种均复用原资料/关系、无第二份；同ID异源/载荷409，不存明文token |
| H14 | A/B诊所、甲乙客户；调用本人me、注入他人ID/分页/来源/员工/管理员路径 | 固定本人DTO；不能读他人姓名/号码/推荐/备注/来源/Point；旧诊所API及Point端点继续拒绝MEMBER，跨租户结果不泄露存在性 |
| H15 | 普通微信登录、旧bind、预建ACTIVE MEMBER、客户端“已授权”、授权失败后拿到的普通平台会话 | 没有有效依据均不能enter/me；有仍有效且匹配依据的正常重登可以再enter，无需诊所逐人审批 |
| H16 | 每次validate、me、renew、back-to-platform及再次enter，逐个改变依据状态/version、关联、credential归属/状态、手机号、角色/租户版本 | 当次/下一请求按边界拒绝；renew CAS不延长失效会话；back-to-platform不携带客户业务访问能力，旧无依据MEMBER不可用 |
| H17 | 我的诊所/我的商户；多诊所、多角色、缺依据/解除/停用场景 | clinics仅当前凭证有效依据+本人ACTIVE MEMBER+ACTIVE诊所元数据；商户仅OWNER/FRONTDESK；不列其他凭证或他人资料，不经memory查本人业务来拼平台清单 |
| H18 | 当前号改A→B→A；MEMBER发起合法换号，或先退出/过期再排队执行 | 合法变号同步使旧依据失效，旧会话不续不复活，当前号展示更新/历史不改；合法自失效不误回滚，源会话先失效则变号零写入 |
| H19 | MINIAPP解绑/原openid再绑/新openid绑定；无资料身份合并/有资料拒合并 | 依据同步失效，重新绑定或合并不迁移/恢复旧认领依据；原事务失败时依据失效也回滚，旧资料合并保护仍成立 |
| H20 | OWNER停止客户访问，有同人OWNER/FRONTDESK及其他诊所MEMBER；重复同操作、同ID改目标/action/reason、缺原因/取消/牙医/管理员代操作 | 仅本诊所当前MEMBER及其会话撤销，员工/其他诊所/平台会话不误撤；记录OWNER/原因/时间；相同规范化载荷防重、同ID改人/动作/原因409，作用域为诊所+操作者，非法零写入 |
| H21 | 已DISABLED客户：旧bind、authorize、enter、再次工作人员建档；随后OWNER明确恢复 | 普通行为均不静默复活；恢复新ACTIVE角色版本大于历史，旧会话仍失效，随后合法新enter才可用；失效依据仍须重新授权 |
| H22 | 租户停用/启用、普通退出/重登、身份本身失效；启用审计提前后注入tenant更新/审计失败 | 停用/失效时拒绝，启用不复活旧session、版本规则不改；启用和审计仍同事务，任一点失败均回滚且无伪成功审计。退出只撤会话，仍有效匹配依据可由新正常登录复用 |
| H23 | 本人创建来源与OWNER访问管理经过；诊所回看；客户尝试读取该历史 | 真实MEMBER/OWNER、server时间和前后状态；诊所显示“客户本人”，客户不能读内部原因/推荐资料；既有来源和Point原奖不变 |

### 7.2 真实并发与生命周期 C

| ID | 真实交错（两种提交顺序，不用顺序伪装） | 结果与证据 |
|---|---|---|
| C01 | 同ID相同/不同载荷authorize或enter，DB屏障让第二请求真实等待；provider另设两请求无锁探测均未命中的屏障，一次成功消费/另一次失败或两次返回验证结果 | pg_blocking_pids证实DB等待；provider调用可以两次，成功材料消费按提供方事实单列（fake一次性夹具至多一次），DB仅一次提交/签发。失败方再探测遇到已提交返回安全已完成；未遇到则结果未确认、新材料重认，不断言“DB未保存”。两次验证返回时锁内防重拦住第二次写；不同摘要冲突、同材料换ID也不多提交 |
| C02 | 同openid/同号不同ID授权与旧bind、号归属变化或停启诊同时进行；另构造管理员A兼客户：材料置换期间诊所停用，A启用并在审计/tenant屏障暂停，authorize持A身份欲取tenant，两种先后顺序 | 锁后重新分类/校验及诊所状态，合法最多一个绑定；启用先审计取identity外键、后tenant写入，与authorize的identity→tenant同向，无死锁败者；停诊先则不提交该次授权，授权先则后续进入仍按当前诊所状态。应提供保留旧enable审计顺序时会形成锁环的有效反例；拒绝不留DB半份，已消费材料不复活、失败不泄露身份分类 |
| C03 | 两个有效平台会话不同ID并发enter同诊所；再与工作人员同号建档竞争 | 同identity/tenant一资料一ACTIVE MEMBER，关联有效且姓名不被覆盖；两次独立有效轮换按各自源会话完成或明确拒绝，不死锁 |
| C04 | enter排在换号/解绑/依据失效之后，或enter先完成 | 失效先则零进入写入；进入先则后续失效涵盖新会话，旧依据不复活 |
| C05 | enter在撤旧/签新屏障，另一线程logout或真实自然过期；成功后响应丢失且新登录重入 | 源失效先则本阶段零提交；进入先按已提交事实恢复，不重复资料/关系；过期以实际clock_timestamp重评估 |
| C06 | OWNER停止/恢复与客户enter、MEMBER renew及本人me竞争 | 停止先则拒绝；进入/读先可在线性化点成功，停止后新请求失败；恢复不复活旧session；只影响目标MEMBER |
| C07 | 老板管理请求排队时转让老板、停诊、logout或自然过期先提交/后提交 | 先失权零管理写入；管理先完成有实际原因/来源，后续角色失效；不得只依据过滤器快照 |
| C08 | 合并无资料双身份与授权/本人建档竞争，含operator为目标身份、ID高低变化 | 合并先则旧依据失效、重验归属；建档先则合并保护拒绝；已知grant/identity/tenant/session锁序无环，注入失败整体回滚 |
| C09 | MEMBER读/renew与换号、解绑、角色解除、停启诊及logout的两种顺序，含管理员本人兼客户为enable审计操作者 | identity→tenant与启用的审计外键取锁同向，无审计尾部反向边；后发读/续期不绕失效，先完成读只回当时本人最小DTO；原依据不能借续期延命，无跨人/跨诊所泄露 |

### 7.3 正式Page handler U

| ID | 场景及断言 |
|---|---|
| U01 | scene入口/模拟标识/授权同意或取消/失败，授权前无客户业务信息；员工默认入口不改变，商户与诊所列表分开 |
| U02 | NAME_REQUIRED补姓名、空/超长/错误保留输入、取消和返回；已有资料不重复询名、不从客户端搜索手机号认领 |
| U03 | authorize/enter提交中防重复；丢回包不换操作ID盲建；旧token401按未知结果恢复；普通重登PLATFORM直接核对依据、PLATFORM_ADMIN先重新授权取普通PLATFORM，两种不误入员工/管理员界面或重复资料；NAME_REQUIRED不是提交成功 |
| U04 | enter成功后me失败只GET；当前成功才落token/跳转，落存储失败不冒称进入成功，能够重新认证核对 |
| U05 | start/取消/退出/隐藏/换身份或scene/再次授权前已经在途的wx.login、手机号事件、authorize、enter、me及晚到同token401 | 
| U06 | 先已排timer/retry再边界操作，证实同步取消且回调不能重排/发请求；无timer时明确无新增timer并跑旧T7/T10对应反例，不为测试建timer |
| U07 | OWNER停止/恢复的确认/原因/取消/错误/返回及MEMBER来源标签；FRONTDESK无管理入口；同人会员被停止后员工入口仍可用 |
| U08 | 不同scene/identity/来源token下的未知提交隔离，清旧敏感视图；复用授权不复用他人资料，旧异步结果不得覆盖新姓名/诊所/token |

U05必须逐项断言无清新token/旧视图覆盖/错诊所跳转/旧提交，不只检查页面最终状态；构造去掉流程守卫后实际失败的最小反例。按AGENTS同时覆盖“边界前已在途回包”和“边界前已排定timer”。

### 7.4 官方DevTools D及回归/外部 R/E

| ID | 真实页面动作及验收 |
|---|---|
| D01 | 服务端隔离fake双材料及预建客户：诊所scene入口→授权→关联→本人最小回显；页面声明模拟、姓名/号码尾号/诊所与PG一致，没有要求诊所审批，没有内部推荐/Point信息 |
| D02 | 独立无资料身份：授权取消零展示→重来授权→缺姓名→错误/返回/取消→合法姓名→保存回显；刷新/重登后仍一资料一MEMBER，Point/推荐/计划/预约零新增 |
| D03 | 旧普通bind/无依据登录进入客户入口被要求授权；不同scene不能查看其他人；有有效依据后重登/选我的诊所可重新进入，客户回工作台不能得到员工权限 |
| D04 | 真实保存进入在途重复点击及异常恢复，受控断回包或明确标注仅HTTP/Node已覆盖；不以单文件编译/工具响应数代替正常点击和持久回读 |
| D05 | 正常OWNER进入客户资料→停止（取消一次，再填原因确认）；客户旧会话拒绝、员工角色入口正常；普通重登不恢复；OWNER明确恢复→客户新enter可用，经过可回看 |
| D06 | 正常/错误/取消/返回/窄屏到底、退出重登、客户本人来源文字、无资料/无诊所/权限失效状态；测试后重启同隔离库，用新会话核对依据/关联/角色/来源和已存在Point不变 |
| R01 | WSL全量门禁逐IT类防漏跑；原Binding/Session/PhoneChange/CredentialUnbind/Merge/Role/Tenant、AuthTokenFilter白名单、ArchitectureWall、ClinicPatient/ClinicPoint、Page/T7/T10回归，补缺保护反例及新类inventory；按本轮实际计数记，不沿用244 |
| E01 | 单列实际小程序的手机号能力/应用归属/所需材料配对/用户同意及真实provider验收；可用后做真实授权/取消/重登/失效/真机，不能拿fake材料或wx.login成功顶替。官方页面本轮未读通、真实条件未确认；本地fake闭环可独立验收，不把未认证/收费/短信变成新增本地阻塞 |

总计48组待执行场景：H23+C9+U8+D6+R1+E1。每个ID可有若干真实参数组合，但不把本表组数当未来JUnit测试数；E01未完成时只能报本地范围，不宣告真实授权、真机或生产。

## 8. 执行命令、证据与独立交接

后端/数据库/脚本统一WSL LoopBase专用环境；Windows只做DevTools/浏览器/审阅。本轮仅文档与只读源码核查，**没有执行本表的新测试，没有新接口或迁移实现**。

计划命令：`backend`下新增具体`MemberAccessIT`并运行`mvn -ntp test -Dloopbase.postgres.enabled=true -Dtest=MemberAccessIT`；最终仓库根`bash scripts/backend-pg-tests.sh`。新Page harness预计`node notes/wp2-2-evidence/member-page-check.cjs`（当前不存在）；受影响已有脚本：`node notes/first-flow-evidence/patient-page-check.cjs`、`node notes/wp5-1-evidence/point-page-check.cjs`、`node notes/t10-evidence/t10-miniapp-page-state-check.js`、`node notes/t7-evidence/t7-miniapp-state-check.js`。

开工重查WSL checkout、JDK/Node、专用PG compose标签/库/迁移；只对明确的loopbase_test及新隔离fake演示资源测试，保留现有开发库/首流库/WP5.1库。不重置已部署迁移，不用生产凭据，不跨项目操作。测试用户/号码虚构，原始授权材料/token不得进入日志。DevTools副本和送审源码hash逐文件核对，配置差异单列。

唯一主记录`notes/implementation-progress.md`追加本任务，长日志/矩阵/截图放预计`notes/wp2-2-evidence/`并逐ID关联；真实与fake分层、失败与工具校准保留。计划/子Agent结论引用固定提交，不将聊天记忆当落盘证据。本轮只形成计划及复审文档；尚无实现、运行成功日志或实施证据目录。

计划提交并冻结后，交未参与编写的独立Codex/Astra按身份/权限/原子性/生命周期及用例可执行性复审；发现问题由根接回唯一文档写入权修订，再交原审查者定向复核，落盘后才能标计划通过。独立者只读，不改产品或跑共享DB。主代理不自批、不勾步骤、不刷新dashboard。

本任务实施的执行者/执行工具和模型、实现最终验收者尚未指定；本稿不把协作建议当成已派发。计划通过后若开展编码，按P1–P7另行记录实际责任与证据；本轮停止在计划级独立复审及文档提交，不把WP2.2设计通过扩成WP2.2实现、WP3.2或生产放行。
