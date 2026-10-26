# WP4.1 非作者独立计划复审（首审）

日期：2026-10-27。结论：**待修订：1项P2，尚不PASS。** 本轮仅计划/接缝核对，不是实现验收。

独立代理：`/root/wp41_plan_independent`，委派工具/模型标记 Codex / gpt-6-astra / xhigh；未参与本次分析、计划或修改。2026-10-26中断未形成结论，本报告为2026-10-27恢复后实际完成的首审。根计划作者具体模型ID未知，不补造。

## 固定范围

- 分支及HEAD：`main` / `3543d135b4fa3f1f85f9ce32ed2eb25f8e5f52be`。
- 审查范围：`47b3d29..3543d135b4fa3f1f85f9ce32ed2eb25f8e5f52be`，4份文档。
- 主计划：`docs/superpowers/plans/2026-10-26-dental-briefing.md` v0.1。
- 原工作字节SHA256：`37D105B79F1A85E206B731BB59741BED633456579025DF308A2CE460A1FF551C`，首尾一致。
- 首尾工作树clean；`git diff --check`无输出。未修改仓库、Git或既有证据。

## P2：补齐旧客户页pending的升级恢复路径

位置：主计划第57行（新scope与原op恢复）、第97行（U03）；相关第44行/H07仅明确服务端兼容。

现有客户页在 `miniapp/pages/patients/patients.js:31` 用 `/api/me` 的数字ID生成 `loopbase_patient_pending_<actor>_<tenant>`，第37行从该key读取；第231–232行将REGISTER、REFERRAL、CONTACT的未确认提交共用这一存储格式，既无role，也无独立精确scope字段。计划要求新表单scope至少精确actor+tenant+role且不从/me浮点数字推算，但未规定旧key、旧payload如何继续找回和核对。

触发：升级前CONTACT请求已经提交、响应丢失，旧key中留有原operationId和无expectedContactVersion的payload；升级后按新scope恢复时找不到这笔pending。服务端虽然保留原op回放能力，页面没有原op核对入口，用户只能另起一次保存或丢失原草稿。相同旧key还承载登记和推荐修改，迁移时不能顺带丢弃这些未确认操作。这与用户已确认的处理反馈§0.2“不破坏已有pending提交和原op恢复”不闭合。

最小修法：在第57行补一条有界兼容规则，明确如何保留/读取旧pending并以新服务端精确context核对归属；原operationId及payload保持原样，不静默补当前version、换新op或直接重发旧意图。能够确认归属的旧已保存CONTACT走原op回放；旧未执行无version的提交明确零写、保留草稿并重读。旧数值key无法证明精确归属（例如不安全整数碰撞）时保持隔离并给出可见说明，不能猜归属后展示、迁移或删除。无需通用迁移平台。

U03补升级场景：旧key中的已保存/未执行CONTACT分别恢复，原payload无version不被改写；保存成功后再次约定新日期，回放旧op不清新日期；同key中的旧REGISTER/REFERRAL pending仍有核对路径；不安全或不同scope不可串读。可扩充现有行为组，不必新增编号或扩大产品范围。

这是计划兼容缺口及基于当前源码的静态反例，**未声称新版已发生故障，未运行页面或数据库测试**。本项补实后仅需定向复核，不重审整套方案。

## 其余定向核对

- 已读AGENTS、协作规划、需求§3/7/9、UI/UX§3、补充契约§3.1/7、更新路线与处理反馈§0；WP6.2独立本地PASS按已归档报告核对，未将旧818项计为本轮执行。
- 当前图按人去重、二级取C的实际推荐日、未知日期仅累计、关系更正与旧Point分离，未发现口径冲突。Point分类/历史补加/实际兑现/当前余额以及先聚合防JOIN放大的规则可在现有表上实现。
- 双独立开关、Point字段/来源裁剪、当前权限重验与最终source、只读MVCC事实查询、两个设置列独立更新均有明确约束；无需额外统计平台或前置全仓重构。
- contact_version、同日重新约定也增版本、CONTACT_PROCESS历史、处理清当前日期、同op先回放及整笔回滚可复用PatientService与现有patient_operation；V11扩字段/历史约束加一张设置审计表的范围合理。
- 定向查看V4/V5/V7、PatientService/Controller、PointService设置/历史补加、VisitAccess、AppointmentService摘要、AuthTokenFilter及客户/工作台页面。现有预约摘要已有预约笔数和去重客户人数，实施应按所引补充契约保留；不因此增加新产品口径。
- 26组唯一编号齐全（H12/C4/U6/D2/R1/E1）、8个本地链接存在；原生、WSL、真实公众号与其他外部边界分开，计划未冒称已实现。

未编码、未执行后端/数据库/Page/DevTools测试、未部署/推送/真实调用。剩余风险为上述旧pending升级路径尚未闭合，以及全部26组仍待实现后实际验证。

---

# WP4.1 非作者独立计划复审（P2定向复核）

日期：2026-10-27。结论：**v0.2独立计划最终PASS；首审唯一P2已闭合，无剩余计划阻塞项。** 这是计划放行，26组用例仍全部待执行，不是实现验收。

独立代理：`/root/wp41_plan_independent`，委派标记 Codex / gpt-6-astra / xhigh。沿首审同一非作者身份只复核P2及直接修订，不重审未影响范围；根具体模型ID未知，不补造。

- 定向范围：`3543d135b4fa3f1f85f9ce32ed2eb25f8e5f52be..f5a865b6f6c125e522aec2416a116237949af575`。
- 当前main/HEAD：`f5a865b6f6c125e522aec2416a116237949af575`，首尾clean；diff检查无问题。
- 主计划原工作字节SHA256：`0A91A07E3852C90CF9E7012FE05BAA9F18042C0F82266127A366A2022A11902F`。
- 首审待修订结论继续保留在`notes/2026-10-26-wp4-1-plan-independent-review.md`；不改写首审为PASS。

## P2闭合依据

主计划第60–62行已明确精确受保护context、旧shared key识别与原op只读核对；不能以/me数字、无role旧key或NOT_FOUND猜归属或断言可重新提交。只有确证当前actor/tenant/role及原操作内容才恢复原允许的method/path、payload与operationId；旧CONTACT不补version、不换op，未执行缺version零写并保留待核对草稿。归属无法确证时保留隔离、可见无PII提示，不自动展示、迁移、发送或清除。

旧REGISTER/REFERRAL及_member_access路径也已纳入保留约束；搬移先保存校验新项再清对应旧项，存储失败或双key仍以同一原op核对。context在简报关闭时仍供原客户业务取得自身scope，不借此返回简报事实。迟到核对回包受现有流程所有权约束。

U03第102行加入旧格式升级、已保存/未执行CONTACT、NOT_FOUND、缺role/大ID歧义、其他旧提交、双key/存储失败及跨scope旧回包；C01第96行继续要求旧op回放不清后续新约定。上述规则直接覆盖首审反例，必要的窄只读核对接缝有明确消费者，不要求通用迁移平台或旧页全面升级。

26组编号仍唯一齐全（H12/C4/U6/D2/R1/E1）；本次提交只有5份文档，产品/DDL/测试未变。实现时按这些规则产生真实HTTP/Page证据，再由非实现/修复作者独立验收。

未写仓库、未commit、未运行后端/DB/Page/DevTools或真实调用。尚未验证具体实现及26组行为；计划PASS不代表Task实现完成、WP4.2、试用或生产GO。
