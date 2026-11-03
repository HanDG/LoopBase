# Copilot 执行单：B1 客户本人入口与首页

2026-11-03最终状态：本任务已完成联合补验、DSH确认与非作者本地限定PASS，见[联合归档](../notes/miniapp-ui-evidence/T-POINT-B1/README.md)及[最终报告](../notes/miniapp-ui-evidence/T-POINT-B1/final-independent-acceptance.md)。以下为原交接与实施要求，历史“未开始/待验”不是当前状态；真实能力未验，B2本轮未开始。

2026-11-03。产品基线 `3f89442`（T-POINT）；B0 已本地限定通过，[T-POINT技术核验](../notes/miniapp-ui-evidence/T-POINT/technical-gate/README.md)也已通过（484项服务端检查及页面/映射检查，两个既有脚本失败单独记录）。**本单已生效，可交Copilot开发B1；T-POINT与B1的DSH UI实操及Codex最终验收合并安排，分别给结论。** 不把技术核验当作T-POINT最终PASS。

## 1. 接手

先读 `AGENTS.md`、[协作规则](superpowers/plans/2026-09-07-agent-development-workflow.md)、[UI方案§6](../notes/2026-11-01-miniapp-ui-ux-review.md)及[三方交接](2026-11-01-miniapp-ui-copilot-dsh-handoff.md)。开始时核对包含本执行单的提交、实际 HEAD 与干净状态；保留未知改动，不覆盖。Copilot 接手后为唯一代码/交接写入者；产品经理停止写入。

工具为 GitHub Copilot；实际模型/推理由执行者填写，不沿用上批配置。在 `notes/miniapp-ui-evidence/B1/handoff.md` 记录 base/head、实际工具模型、作者与非作者 review、变更及未执行项。当前仅交接，尚未启动 B1。

## 2. 目标与白名单

把 B0 已通过的配色、排版、间距、按钮、表单和提示层级用到三个客户本人页面，保留 T-POINT 的“积分/分”。优先让客户看清下一次来诊、积分余额与申请、当前状态和可执行操作。

| 页面 | 重点 | 可改文件 |
|---|---|---|
| `member` | 入口有效/不可用、FAKE标识、姓名补充、关联中/读取失败/重试、取消退出 | `miniapp/pages/member/member.wxml`、`member.wxss` |
| `member-home` | 下一次来诊与未来计划、积分及申请说明、通知和辅助操作 | `miniapp/pages/member-home/member-home.wxml`、`member-home.wxss` |
| `member-points` | 奖励/变动 Tab、正负数量、历史/当前余额区别、详情与分页 | `miniapp/pages/member-points/member-points.wxml`、`member-points.wxss` |

必要共用样式可最小修改 `miniapp/app.wxss`，先说明现有类不能满足的位置及全部受影响消费者。复用 `lb-` 基座和令牌，页面主动采用；保持事件、数据字段、条件/循环、`disabled`、`aria-*`、原文和交互。新增容器不拆坏 `wx:if/elif/else` 或改变事件节点与 dataset。

本批只改 WXML/WXSS，不改 JS/JSON、API、数据库、注册/路由、权限或异步流程，不新增组件库、图标资源或产品功能；发现行为缺陷另记。B0、T-POINT 技术修复及 `D-G0-17` 等跨任务事项不夹入本批。

## 3. 共用样式的特别约束

当前 `member.wxss` 被 `member-home`、`member-points` 导入，`member-home` 又被 `exchanges`、`notices` 导入，后者被 `appointments`、再被 `visit-plans` 导入。**B1 的样式会有跨批风险，不能只看三页。**

- 保留未迁移消费者依赖的旧规则和导入链；先换本批页面类名，再用 `lb-` 或本页限定类加样式。B5 才统一清理旧规则/跨页导入。
- 不修改旧全局元素/通用类规则来达到本批观感，不写全局 `button::after`。若原规则干扰迁移页，用限定到本批的规则解决，并检查 margin 简写、行分隔和表单宽度，避免 B0 已修复的层叠问题复发。
- WXSS 禁用态用与既有 `disabled` 同表达式的明确类，沿用 B0 模式；不依赖无效的属性选择器。不改变任何业务禁用条件。
- 对 `exchanges`、`notices`、已通过的 `appointments` 和 `visit-plans` 做同角色、同数据的前后对照；提交前列出影响范围，实际渲染由后续 DSH/Codex 在现有环境补验。

## 4. Copilot 完成条件

1. 三页迁移完整，列出各视图/状态和使用的共用类；不为了“每屏一个操作”隐藏已有必要入口或提示。
2. 逐文件 diff 与代码 review 核对作用域/导入消费者、事件/dataset、条件/循环、数字精度和原文均保持；新禁用类与既有 disabled 对应。记录真实 reviewer、模型及是否作者；作者自查不能冒称独立验收。
3. 有现成 Node 环境就执行可跑检查，记录平台、命令与结果；无微信开发者工具/Docker/WSL时不配置新环境，不编造截图、PG或实操结果。T-POINT技术报告中的两项旧脚本失败保留，不靠删断言或改历史夹具变绿。
4. commit 本批代码和交接材料后停写，交 DSH/Codex 联合验收；不改主进度/正式计划/dashboard/历史证据，不启动 B2、不自行 push。

## 5. 合并验收清单

联合验收以 B1 最终冻结提交运行，记录相对 `3f89442` 的差异。B1 保持纯样式时，T-POINT 已通过的技术证据可沿用，仍需跑受影响的页面检查；若出现超范围逻辑变更先退修，不自动扩大本批。

- **B1**：按 UI-03～UI-07 检查三页正常/空/加载/错误/禁用/结果未知及恢复状态；入口取消/退出/重进、姓名保存、首页跳转、积分 Tab/详情/分页与返回。用现有 FAKE 实操，无法自然触发的状态说明设置方式，不用直接调用 handler 冒充点击。
- **T-POINT**：按 PT-01～PT-05 补齐余额100分、其中60分申请中、部分兑现/取消余量、正负和长数量、权限错误、新旧通知标题、用户原文与隐私。本次须检查其余受术语影响的工作台/客户/奖励/兑换/通知/简报页面，不能仅看 B1 三页就宣告 T-POINT 全覆盖。
- **窄屏与回归**：320及390宽度、长姓名/长数量、表单错误保留和重复操作、上述四个导入消费者前后对照；若 `app.wxss` 改动，补 B0 工作台及预约回归。Node/渲染/真实点击分别记录。

DSH只签自己实际看过或操作的范围。Codex在已有WSL/DevTools环境验证后，由非作者分别给出“T-POINT本地结论”和“B1本地结论”；两项均PASS才进入B2。技术核验通过不提前关闭任何UI/实操项。

真实微信、手机号授权、产品真实LLM、真机、上传、部署与WP7.2仍暂停；仅用人工FAKE数据，不读取私有env/密钥、不重置现有UI演示库。
