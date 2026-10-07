# 业务路线入口校准（WP0，2026-10-07）

状态：当前版本、实际接缝与待决项已核对；WP0 推演材料已形成，创始人尚未确认对象冻结，WP1 未开工。

本记录是[既有业务路线](../docs/superpowers/plans/2026-09-06-business-path-to-gate-one.md)的入口校准附件，不另建总计划，不改变 WP0–WP7 / T0–T25 顺序。旧路线原本为未跟踪文件，本轮保留原文，不把未知归属的整份文档代为提交；后续执行须将本记录与旧路线一起读取，旧路线中下列过时引用不作为当前依据。

## 依据与本轮边界

- 起始提交：`65b991c`；执行者/唯一文档写入负责人：当前 Codex 主代理，执行模型未显式指定。
- [协作规则](../docs/superpowers/plans/2026-09-07-agent-development-workflow.md) §1、§6：校准版本、实际接口、待决业务规则；WP0 为创始人 + AI 的设计级推演。
- 当前已批准工作树基线：[内核 v19](../docs/superpowers/specs/2026-09-04-loopbase-kernel-design.md)、[身份 v19.1](../docs/superpowers/specs/2026-09-04-identity-tenancy-design.md)、[身份计划 v3.1](../docs/superpowers/plans/2026-09-06-identity-tenancy-slice-v2.md)。按协作规则，文件头“待复审”不重开已通过基线；不使用 HEAD 中较旧规格替代当前基线。
- 用户授权“进行 No2”：业务准备与 WP0；不包含 WP1 编码、数据库写入、平台管理员扩建、远端推送或发布。环境按本会话用户明确要求使用 Windows，不运行 WSL。
- 身份现场缺口沿用[已有收尾记录](t16-evidence/2026-10-07-windows-local-acceptance.md)：真人前台、真机、真实管理员待补；不妨碍无代码的 WP0，也不因 WP0 材料就绪而自动通过 M5。

## 旧路线与当前入口的差异

| 旧路线位置/说法 | 当前核对结果与执行口径 |
|---|---|
| 首部、§0、§1.3：两份 v18 规格 | 改读内核 v19、身份 v19.1、身份计划 v3.1；v18 修订历史仍可引用，不作为当前整份需求基线 |
| §0：上游 730 行、10 表 | 不以行数判断进度。实际小程序六页；V1 建九表，V2/V3 为已有表变更；当前迁移最高 V3，新增迁移时重新核对编号 |
| §3.1：`IdentityQuery.findActiveByPhone` / `IdentityService.createIdentity` | 实际为 `IdentityService.locateActiveByPhone(String)`、`locateOrCreateByPhone(String)`；后者复用非 MERGED 身份并利用唯一索引处理同号建档竞争 |
| §3.1：`RoleService.grant(tenantId, identityId, MEMBER)` | 实际入口是 `materializeActive(identityId, tenantId, roleType)`，参数顺序不同；这是现有低层物化方法，不是已交付的会员建档业务。WP2 T4 须在身份模块承载身份锁、状态重验、关系幂等与事务语义，不把该方法直接暴露为业务授权端点 |
| §3.1 / T16：`requireOwnerTenantSession` | 没有同名公共守卫。`AuthTokenFilter` 验证会话并注入 kind/tenantId/identityId/roleType；`TenantRoleController` 校验 TENANT + OWNER，服务层重验在位老板。后续按这个已实现模式接入；不得把控制器示例当成通用业务端点已经受保护 |
| §3.1：identity 含 `pending_confirmation` | 当前身份枚举/DDL 仅 ACTIVE、MERGED；受限是 session 标记，登录确认状态住 login_confirmation。不得新增或误读身份状态 |
| §3.1：凭证展示 | 复用 `CredentialService.findActiveByIdentityAndApp(identityId, application)`，仅表示指定应用 active 凭证事实；MINIAPP 凭证不等于服务号/H5 已激活，更不等于可代发 |
| §3.1：8080/55432 | 本项目现为后端 8090、PostgreSQL 55432；运行开发库 loopbase，测试库 loopbase_test，后续测试仍需隔离 |
| §3.1、§5.1：新增八个小程序页面 | 既有六页，工作台后续承接简报；所列表中实际新增独立路由为 conversation/backlog/approvals/tasks/member/points 六页，任务详情是同页标签；按可见用户路径交付，不为凑页数增页 |
| §3.1：SmsSender 不触碰 | 当前已删除短信及 SmsSender；不恢复验证码、短信适配器或预留机制。业务出站与身份通知仍按不同职责处理 |
| §10.4：Q1–Q5 全部挂起 | 按身份计划 §4.2 的裁决更新理解，见下表；不是五项重新待决 |
| §5.2 / D1 / T21：新增平台管理员 Excel 导入页 | 仍是旧路线建议，尚未进入身份封闭授权清单。又受到本会话“保留平台功能、后续不大量投入平台”的约束；到 WP6 前单独裁定最小导入入口，当前不默认批准平台扩建或商户 PC 端 |

核对来源（静态源码，不是本轮执行测试）：`backend/src/main/java/com/loopbase/kernel/identity/service/{IdentityService,RoleService,CredentialService,SessionService}.java`、`channel/shared/AuthTokenFilter.java`、`channel/tenant/TenantRoleController.java`、`kernel/identity/domain/IdentityStatus.java`、`backend/src/main/resources/db/migration/V1..V3`、`application.yml`、`miniapp/app.json`。实际源码路径均在现有工程内，本轮不改变接口。

## 已裁定项与真正待决项

| 项 | 当前状态 / 首次消费时点 |
|---|---|
| Q1 出站分类条目租户级收紧 | 已定随真实出站消费方落地；身份切片无该机制，不预建配置平台；WP5 接入时核对最小授权面 |
| Q2 会员关系解除 | 已定随会员建档切片落地；当前无解除端点。WP2 T4 须承接身份模块补件，不能把“暂不验解除”当完整交付 |
| Q3 WP0 门禁作用域 | 已定仅约束内核通用对象集；身份先行不是豁免。WP1 起编码等待 WP0 冻结生效 |
| Q4 短信供应商 | 整体取消，不列外部缺口 |
| Q5 微信注册/现场条件 | 本地测试 AppID 与 AppSecret 已由用户配置，real 微信绑定及老板路径已有证据；真人前台、真机、管理员仍待补，正式注册/备案与后续通道条件未据此推定完成 |
| P1–P3 积分兑换、推荐奖励条件/点数、提案来源 | 仍待业务裁定，首次消费前处理；推演只演示既有涉账提案/审批纪律，不把推荐成功自动等同奖励成立，不默认兑换扣余额或额外简报栏目 |
| P4/P5 牙科术语与 A 类话术 | WP1/WP5 使用前审阅；示例节奏和文字不是用户真实诊疗规则 |
| P6 Excel 字段及 D1 导入入口 | WP6 前核对现有真实文件与最小入口；本轮不追加页面、依赖或管理员端点 |
| P7 追问落点 / P8 会员搜索范围 | 按当前工作包做最小页面决定；不阻塞 WP0 |
| P9 模型与预算 | 真实 LLM 工序接入前决定，真实 AI 验收仍在 T24；当前不新建密钥或接入模型 |
| F2 牙科真实素材 | WP1 T1 前须有服务目录、由诊所人员确定的复诊节奏、术语及录入话术；当前未发现对应素材文件，不把规格里的例子冒充诊所确认素材 |

P1–P9 保留旧路线编号和业务问题；“草拟/默认”只是候选，不代替用户裁定。尤其 P1 的显示必须服从简报五栏唯一契约，不另加第六栏。

## WP0 与下一步

可审材料：[按摩纸面推演与对象冻结候选记录](2026-10-07-massage-paper-simulation.md)。它包含样例、五栏消费、逐概念判据、反例和签署位，尚不是现场经营事实或运行验证。

当前结论：限定于“经营事实记录、人工核对余次、跟进名单、推荐关系、人工通知”的候选范围，可映射现有七类通用对象，不增加内核或助理机制；但创始人尚未确认该范围是否满足按摩场景。若原子扣次或技师排班资源互斥属于必须需求，则 WP0 证伪，回设计；不得将它们藏进扩展字段并宣称通过。

用户确认范围与冻结后，下一项才是 WP1 T1 的牙科素材核对及当前工作包子计划；仅展开 WP1 所需工作，不铺开 WP2–WP7 编码。现有管理员功能保留，平台扩展继续冻结。
