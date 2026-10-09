# 小诊所一期校准：独立复审与修订复核

最新状态（2026-10-10）：**v0.3 已由原 Astra/Sol 两名独立代理定向复核 PASS，R1–R3 及操作人锁档位补件已闭合。** 通过范围为本期有限模型、身份权限及首流事务的设计依据，开发未派发、实现未验收；原按摩/跨业态通用冻结未通过。版本与送审哈希见末节。

以下保留 v0.1 首次独立复审原结论，不把后续修订写成首次已通过。

日期：2026-10-10。Task：WP0.1。结论：**待修订；合并后 1 项 P1、2 项 P2，当前不放行第一条业务流开发。** 本报告记录独立代理的结论，原作者只负责证据核对、去重及落盘，没有替代独立审核或最终放行。

## 复审身份、范围与版本

用户明确要求启用子 Agent，使用其他合适模型及推理。两名复审者均未参与本次文档编写，分别派发有界只读任务；中途因用量限制未完成，用户恢复用量后在原代理续审，没有把中断算成审核通过。

| 独立代理 | 实际指定模型 / 推理 | 主要范围 | 独立结论 |
|---|---|---|---|
| `/root/contract_review` | Codex `gpt-6-astra` / `xhigh` | 身份、权限、事务、生命周期、现有源码接缝 | 需修订：1 项 P1、1 项 P2 |
| `/root/plan_review` | Codex `gpt-6-sol` / `high` | 需求覆盖、实施顺序、门禁产物与证据边界 | 需补齐 WP0.1；1 项 P1、1 项 P2，第一条流暂不能开工 |

起始及结束 HEAD 均为 `e6af089`；评审对象是未提交工作树中的 v0.1 草稿，不是 HEAD 里不存在的新文件。两名代理完成并停止后，根代理才接作文档写入负责人，只新增本报告及追加进度。被评审规格、计划、需求、设计、原型与既存未知改动未修订，未提交、推送或发布。

本轮评审输入的 SHA-256（中断前、恢复时及报告写入前相同）：

| 文件 | SHA-256 |
|---|---|
| `docs/superpowers/specs/2026-10-09-dental-business-contract.md` | `8CD779334415B9E6A278D374EE81C6FBDF03D5D622C31F0C475DB944882561FF` |
| `docs/superpowers/plans/2026-09-06-business-path-to-gate-one.md` | `754FE16F64B8E8B7D03FDB1A419CEFC29E66C9DB3C022AFA4607CA28FEF58703` |
| `docs/superpowers/plans/2026-10-09-dental-first-flow.md` | `2A46B7F498B5A3A4C819E44E9194A71E09679A6A8429D78689B4E500F3DFC724` |
| `notes/2026-10-08-business-requirements.md` | `E039F4E09B43C14BC40F5DCCCE66BF08BE6FE41BF3EB1AEE43568B946B1B033F` |
| `notes/2026-10-09-business-design.md` | `BF02BE90A447A5E745C4FC7832B3B458AEF696F7C726D6D95D32493501940896` |
| `notes/2026-10-09-ui-flow-walkthrough.md` | `9FEB3CE08E6CB6F9A10013A047348478E628008DB1F3808217480825425F8887` |

以下行号均对应这批输入。两位复审者先读 AGENTS 及协作规划；范围包括补充契约、路线 C1–C5、第一条流、业务需求与相关设计/原型记录。Astra 另静态核对绑定、身份、角色、会话、合并、过滤器及相关既有测试。根代理只复核所引位置、链接及文件版本，不以作者自检给审核通过。

## R1 / P1：患者会话签发存在绕过手机号授权的契约缺口

来源：两位复审者分别核验，合并为一项。位置：[补充契约第 58 行](../docs/superpowers/specs/2026-10-09-dental-business-contract.md:58)，关联第 44、52–56 行。

诊所先为 ACTIVE 身份 I 建立患者资料及 ACTIVE MEMBER，但 I 尚无微信凭证。另一微信使用自己的合法 `wx.login code`，在旧绑定接口手填 I 的手机号，依原已接受的首次认领规则获得 I 的非受限小程序平台会话。第 58 行的新患者选诊所入口只要求有效平台会话、MEMBER、本人资料和活跃诊所；上述条件全部满足，却没有明确要求经第 52–56 行的手机号授权，或检查服务端患者授权依据。

静态调用链已核对：

1. [AuthTokenFilter 第 37 行](../backend/src/main/java/com/loopbase/channel/shared/AuthTokenFilter.java:37)：旧 `POST /api/auth/miniapp/bind` 在精确免会话白名单内。
2. [MiniappAuthController 第 61 行](../backend/src/main/java/com/loopbase/channel/auth/MiniappAuthController.java:61)：接受 `code + phone`。
3. [BindingService 第 145 行](../backend/src/main/java/com/loopbase/kernel/identity/service/BindingService.java:145)：按声明号码定位身份；第 190–206 行 FIRST_BIND 写凭证；第 262–269 行签发非受限 MINIAPP PLATFORM 会话，不要求商户角色。
4. 补充契约第 44 行预建 MEMBER，第 58 行允许以上平台会话换发患者租户会话。

依据：[需求第 31 行](2026-10-08-business-requirements.md:31)、[第 61–65 行](2026-10-08-business-requirements.md:61)及[设计第 142 行](2026-10-09-business-design.md:142)明确区分诊所建档、声明号码与患者手机号授权。旧[身份规格第 98–101 行](../docs/superpowers/specs/2026-09-04-identity-tenancy-design.md:98)是已接受的无短信声明边界，本发现不把该旧规则重新报为缺陷。

最小修订：预建 MEMBER 不等于患者本人已授权。所有 MEMBER 会话签发、重登及轮换统一检查服务端患者授权依据，明确其与身份、当前微信凭证、当前号码和换号/解绑生命周期的关系；已有微信绑定不能自动成为该依据。旧声明手机号流程保持原规则。WP2.2 至少补“旧 bind → MEMBER 选择拒绝”和“已完成患者授权后正常进入”的断言，真实能力未就绪时可用明确 fake 验证同一契约。

证据边界：这是按拟定第 58 行实现会产生的旁路，当前没有患者会话实现；没有执行越权请求，也没有声称已发生信息泄露。

## R2 / P2：首次自行建档的请求分类与事务入口未闭合

来源：Astra 独立复审。位置：[补充契约第 56 行](../docs/superpowers/specs/2026-10-09-dental-business-contract.md:56)，关联第 12、32、58、70 行。

无资料患者须整体建立 `kernel.memory` 患者资料、MEMBER 及授权关联，但保留的原边界为：

- [身份规格第 37–38 行](../docs/superpowers/specs/2026-09-04-identity-tenancy-design.md:37)：认证入口免会话，但只能调用身份认证服务，不能触达其他内核模块。
- [身份规格第 66–68 行](../docs/superpowers/specs/2026-09-04-identity-tenancy-design.md:66)：平台会话没有租户业务数据访问权。
- 新契约第 58 行：MEMBER TENANT 换发又要求已有患者资料及 ACTIVE MEMBER。

直接在免会话授权请求里建患者会违反第一项；换成普通平台会话建患者会违反第二项；先取得 MEMBER TENANT 则缺少建档前置。差异表尚未明确哪一条窄范围例外允许该首次建档，实施者必须自行决定授权边界。

最小修订：给出仅供首次本人关联/建档的受限授权入口，明确方法、路径、服务端授权材料、诊所来源、允许读写范围及整体事务；也可给出闭合的两阶段协议。同步将其对旧 §1a/§2 的有限修订写入差异表，普通认证及平台会话继续禁止业务访问。不需要引入通用鉴权平台或诊所逐人审核。

证据边界：文档契约冲突的静态核验，不是当前代码运行故障。

## R3 / P2：WP0.1 的对象裁定与首流锁协议仍缺可审核产物

来源：Sol 独立复审。位置：[补充契约第 68–82 行](../docs/superpowers/specs/2026-10-09-dental-business-contract.md:68)、[第一条流第 28 行](../docs/superpowers/plans/2026-10-09-dental-first-flow.md:28)。

当前逻辑模型列出记录及模块归属，尚未逐项判定个人计划、联系记录、兑换申请等相对原七对象是既有对象、业态扩展还是新增通用对象，也未给出对原内核 §6 判据的有限模型裁定。第 82 行自己要求 WP0 完成这一项。第一条流第 28 行还把推荐图的诊所级串行载体及其与现有身份/租户锁的全序留待 WP0.1，当前材料无法审核具体交错是否成立。

最小补件：一张对象与不变量裁定表，给出原对象归类、必要新增项、原 §6 判据影响与本期验证结论；再补第一条流实际消费的推荐串行载体及完整锁顺序。无需提前设计后续全部表、DDL 或 DTO，也不能用旧按摩候选材料宣告原门禁已过。

这项是文件如实标明的门槛尚未完成，不是额外一处自称通过的矛盾。[路线第 20 行](../docs/superpowers/plans/2026-09-06-business-path-to-gate-one.md:20)要求独立裁定，[第一条流第 11 行](../docs/superpowers/plans/2026-10-09-dental-first-flow.md:11)正确将其设为开工前置；当前复审不能代替缺失产物而签通过。

## 核对一致的部分与当前交接

Sol 确认需求第 9 节的 21 项在路线 C4 逐项映射，历史 T0–T25 仅供追溯，两周试用没有替代原四周第一关。Astra 在本轮重点范围内未新增其他实质发现：稳定患者身份、商户/患者入口分离、老板独占 Point 写权限、本人 DTO 裁剪、Point 原子保存及提交后发送的方向合理。这些评价不等于尚未落地功能已经通过测试。

有患者资料时暂拒身份合并，可作为本期明确的保守边界；实施时须在原合并双身份锁内检查，与建档交错核验，保留无业务资料合并正例。这是 R3 锁协议应纳入的实施约束，不额外计问题。

下一步由明确的唯一文档写入负责人完成 R1/R2 入口及授权契约修订、R3 门禁补件，再交这两名独立代理定向复核受影响部分。现有身份基线不重开；无需重做整个 UI/UX 或总计划。WP0.1 当前为待修订，不能勾选通过、派发 WP1.1/WP2.1/WP3.1、更新身份计划/M5/dashboard 或宣告生产 GO。

本轮实际完成：独立文档/源码静态复审；根代理核对引用位置、当前材料链接及评审前后文件哈希。未执行 WSL 后端/PG、浏览器、DevTools、真实微信、公众号发送或真机测试。真实手机号授权、消息送达、诊所模板认可、模型配置和试用效果仍在各自任务留证，本次未新增费用、短信或审批前置。

## 2026-10-10：用户授权修订及 v0.2/v0.3 定向复核

用户指派“按照复审报告进行修改”。根代理为唯一文档写入负责人，修订补充契约、路线当前 C1–C5、首流及设计/校准入口；每版完成后停止目标写入，交原两名代理只读复核，双方结束后才更新状态及记录。以下为真实独立结果，不是作者批准。

| 版本 | 修订与独立结果 | 综合状态 |
|---|---|---|
| v0.2 | R1：所有 MEMBER 签发/每请求核验服务端授权依据，失效不复活。R2：authorize 只身份认证，enter-clinic 为唯一受限平台例外，资料/关系/关联/轮换原子。R3：逐对象判据裁定、有限准入及首流锁序/反例。Sol 定向设计复核 PASS；Astra 确认 R1/R2 闭合，但新增操作人锁档位 P2 | 整体仍待修订，不因一个范围 PASS 放行 |
| v0.3 | 复用 actor-only NOKU / patient-target UPDATE；同id去重取目标档、先定档后升序，加入合并审计外键两序反例，首流同步。Astra 最终 PASS，新增实质问题0；Sol 最终 PASS，R3 设计级结论保持 | WP0.1 本期独立设计复核通过，开发未派发、实现未验收 |

v0.2 新 P2：契约 §4.3 第124/128行只写 identity 升序，若操作人 A 一律 UPDATE，A.id<P.id<K.id 且 A 兼老板/管理员，Merge P→K 先锁 P/K，首流持 A UPDATE 等 P，合并尾部审计 operator 外键 KEY SHARE 等 A，会互等。原合并不拿 grant 域，不能靠该域消除。Astra 核对 [MergeService 第194行](../backend/src/main/java/com/loopbase/kernel/identity/service/MergeService.java:194)、[第270行](../backend/src/main/java/com/loopbase/kernel/identity/service/MergeService.java:270)、[V1 审计外键第176行](../backend/src/main/resources/db/migration/V1__identity_tenancy.sql:176)和既有 [PlatformAdminGrantService 第104行](../backend/src/main/java/com/loopbase/kernel/identity/service/PlatformAdminGrantService.java:104)/[第149行](../backend/src/main/java/com/loopbase/kernel/identity/service/PlatformAdminGrantService.java:149)的操作人 NOKU 协议。v0.3 沿用该协议，不改旧合并或新造锁机制。

v0.3 原独立代理的最终结论：

- `/root/contract_review`，Codex `gpt-6-astra` / `xhigh`：**PASS**，新增实质问题0。R3 档位与已有两档 Mapper/授权协议一致，操作人 NOKU 消除上轮 KEY SHARE 等待环，首流与两序反例同步；R1/R2 未受影响。本代理范围可作实施依据，已停止只读复核。
- `/root/plan_review`，Codex `gpt-6-sol` / `high`：**PASS**。v0.3 首流承接档位及 PG 反例，原有限模型、授权入口设计级结论保持。正式实现/真实交错仍须 Task 验收。

两轮实际送审输入 SHA-256（复核期间未变化）：

| 输入 | v0.2 | v0.3 |
|---|---|---|
| 补充契约 | `91F1F731B9F8F36C2644DB684E8290DFF6453B61C871650298E90F6FA4BC9E18` | `825042FD31DA6F75951820271081A3062654CE2C532DA10AE22E046F65657B00` |
| 路线全文 | `ABB9579CFDC0EB88BDFAC6BCEDF7CA1108CDCFDC6DE426529CD635F5A618D005` | `B5CD3C44FB606F0A0076DA453A708319CEF646BDDF2554AA6FA43B05BA3E0BB9` |
| 首流子计划 | `EBA3823957C55329570E42CB01ABBC3E191FB49E647F6D32F0982D2E1BA36186` | `0D4CD7B2510567F3AB2B40030FDD659E0EDC0F9B65F8DFB5226962670485B3CC` |

结论落盘后仅同步首部/入口及正文中的复核状态、WP0.1 实际结果及下一步，没有改变被复核的授权规则、对象归类或锁协议；当前全文哈希因此会随状态同步变化，表中是实际送审输入。历史路线正文 SHA-256 仍为 `0E78B8470313C9321A77AB70967C20B0277EBBD1D55C0CAF60B0E0914ED8D9E2`。

当前可准备 WP1.1 及第一条流的明确执行交接，WP1.1 前置仍需落实，写入者/环境/独立验收者仍须指定。需求、原型、原规格正文、身份计划、协作规则及未知改动保留；本轮未派发代码开发、改迁移、运行后端/DB/浏览器/微信/真机、提交、推送或发布。两名代理只做静态复核，设计 PASS 不替代实现/真实并发/实际微信能力/生产验收；原按摩及通用跨业态冻结仍未通过。
