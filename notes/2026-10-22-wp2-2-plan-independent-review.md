# WP2.2子计划及验收用例：独立复审

日期：2026-10-22。范围为计划级复审，非实现/测试/真实微信验收。用户目标为先展开计划及用例，独立复审通过后再编码。

**最终结论：WP2.2子计划v0.3通过Astra/xhigh独立计划复审，R1/R2/R3三项P2及两项建议全部闭合，无未关闭计划问题。** 48组用例仍待实施执行，不扩为实现或真实授权通过。

## 固定对象与独立性

- 根计划作者先提交停写，独立审查者 `/root/wp22_plan_independent`，工具Codex、模型 `gpt-6-astra`、推理 `xhigh`，`fork_turns=none`，未参与计划编写或任何本次实现。按协作规划的身份/权限/事务高风险独立审查分工执行。
- 首轮对象：[WP2.2计划v0.1](../docs/superpowers/plans/2026-10-22-dental-member-access.md)，固定提交 `719d0f90df4b1c6f0e6ddc49001291d519dd825f`；初始基线 `b05562584ecc9ec15aaa76185926b579ac81f391`。
- 首轮目标文件SHA256：`02774E7A4BB74FECC1DFDD4125ED85A536C864E029EADCEE789C5B7A32C53F6E`。审查者开始/结束核对同HEAD、干净工作区及同哈希。
- 依据补充契约v0.3 §3.1–3.3/4.3、身份v19.1、当前业务需求/设计/协作规则；只读核对Binding/Session/Filter/Patient/Role/PhoneChange/Unbind/Merge及迁移，确认48组用例计数。未运行DB、测试、DevTools或真实微信，以下影响来自文档及源码推断。

## 首轮：待修订，两项P2

| ID | 独立发现及依据（位置为v0.1） | 作者v0.2修订与复核范围 |
|---|---|---|
| R1 / P2 | 计划L90、112、114把材料置换放在持操作锁事务内，违背补充契约L123“外部网络调用一律不在持锁区”；同ID并发的provider调用/材料消费/DB提交语义不明确 | §3.2/3.3/4.2/4.4改为无锁完成记录探测→外部置换→独立DB事务锁内防重/重验/整体提交；明确provider调用可并发、材料消费不可随DB回滚、只保证DB一次提交。H08/H09/C01/C02覆盖等待后已提交/未提交及provider不同返回，失败不伪称DB没保存；没有长期IN_PROGRESS队列 |
| R2 / P2 | 计划L69、H13/U03以普通wx.login重登为恢复，但BindingService对有grant身份发PLATFORM_ADMIN、back-to-platform亦然；计划又只准普通PLATFORM进入，管理员兼客户恢复会被循环拒绝 | §3.3/5明确按kind分支：普通PLATFORM检查有效依据再enter，PLATFORM_ADMIN返回手机号授权获得普通PLATFORM；H13/U03补管理员兼客户组合。保持enter原许可范围，不凭管理员身份进入业务 |

独立非阻塞建议两项也已纳入v0.2：

- H20/§3.3明确老板访问管理采用原patient_operation的“诊所+实际操作者+operationId”作用域或等价键；规范化载荷包括patientId/action/reason，同ID换人/动作/原因409，回放也重验当前OWNER会话。
- §4.3明确恢复MEMBER不能直接调用会插默认版本的materializeActive；保留旧DISABLED行，在现有锁内取历史最大版本+1创建ACTIVE，员工既有物化不改。

作者修订同时把授权阶段的诊所状态重验落在identity侧tenant锁上，明确不查询memory或修改推荐图；H05/H09补既有首次绑定提交后告警与告警失败不回滚，保持原身份机制。以上同交原审查者定向核对，不自行视为已批准。

## 续轮：R1/R2及建议关闭，新增一项P2

原独立者只读复核v0.2固定提交 `6252b8ff78c7e1963604a1c465bda74489a634ac`，哈希 `7878856E15312A388E888A637EA3E20A48F7F451A21ECB4065C456D25F229B0D`；结束HEAD/工作区干净/哈希一致。**R1/R2两项P2均关闭、两项非阻塞建议均闭合**，48组不变；未执行测试/DB/UI。

新增 **R3 / P2**：v0.2新增authorize的identity UPDATE→tenant NOKU，与现有`TenantService.enableTenant`先UPDATE tenant→尾部审计operator身份外键KEY SHARE反向。管理员A兼客户在外部置换期间诊所停用，A另会话启用持tenant锁；authorize持A身份等tenant，启用审计再等A身份，可能形成环。此为源码/计划推导，不冒称实跑复现。

根v0.3只将必要接缝写入计划：enableTenant的审计INSERT先于tenant UPDATE，保持与disable现有次序一致及同事务回滚，版本/旧会话规则不变；§2/4.3/4.4/P4/H22/C02/C09明确修订、两序真实交错及旧序缺保护反例。原独立者继续定向复核该修订，根不自行关闭R3。

## 最终独立定向复核及归档

原独立者对固定 `1cbec4739b36d4ebec435356cdc304893a9e5127` 只读定向复核，计划SHA256 `F519FAB09A2EFA0FBEC0C09EA1DE3EB11110E975EFF84CE30477194CF63FD292`，结束HEAD/干净工作区/哈希一致，四份文档差异及48组待执行场景核验一致。

审查者实际结论：**PASS，v0.3计划级通过；R1/R2/R3及两项建议均闭合。** 启用先审计取得operator identity外键锁、后tenant UPDATE，消除与authorize/本人读/renew反向等待；保留同事务回滚、版本和旧会话失效语义。H22/C02/C09覆盖失败回滚、两种真实交错及旧锁序反例；定向核对未发现实质新冲突，已关闭条款未回退。没有运行测试、DB、UI或真实provider，没有写文件/提交；这是文档及源码核对结论，不是运行实证。

审查者结束后根仅接回文档写入权，同步本报告、计划状态和路线入口及主记录；最终归档只修改状态/链接/结论，不改变上述已审计划正文、接口、用例及锁协议。最终归档提交以Git为准。没有产品代码、DDL或测试实现变化，不改checkbox/dashboard，不push、发布、部署或启动编码。后续按P1–P7实施并取得各项实际证据后，另交未参与实现者独立验收。

官方手机号页面本轮读取失败，真实provider字段/配对/账号能力按E01在实际接通前核验；独立审查者未据此新增本地阻塞项，也未将fake说成真实授权可用。最终固定修订提交、哈希、结论及边界在续轮归档。
