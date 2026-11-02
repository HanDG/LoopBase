# B0 剩余验证交接给 DSH

2026-11-02。用户最新指示：停止 Terra 执行，改用 DSH 完成。Terra 已明确停止 GUI、数据库、文件和 Git 操作。DSH 接手后为唯一执行写入者，Codex 只读跟踪，结束后复核、归档和 commit；不自动 push，不启动 T-POINT/B1。

## 依据与已有结果

先读 `AGENTS.md`、[协作规则](superpowers/plans/2026-09-07-agent-development-workflow.md)、[UI 方案 v0.5 §6](../notes/2026-11-01-miniapp-ui-ux-review.md)及[三方交接](2026-11-01-miniapp-ui-copilot-dsh-handoff.md)。本文件仅变更当前执行人并明确补证范围，不扩大产品需求。

- 产品仍冻结于 `3ac817305e7b583d1304128efe256376d6296ec0`，基线为 `ab330676f75064d43db2bafdf578603d8fd8872c`；后续提交只有证据/文档。当前 HEAD 为 `bd857e2`。已有 16 个 `final-supplement-evidence` 文件暂存，另有已交付的 DSH 补充目录未追踪；保留，不还原、不顺手提交。
- [原审核](../notes/miniapp-ui-evidence/B0/codex-evidence/review.md)仍是历史待补证结论；四组正式 WSL 日志已通过，产品未再改变，不重复整套测试。[首次补验](../notes/miniapp-ui-evidence/B0/supplement-evidence/README.md)完成开放范围保存、输入错误保留、取消返回、预约/改约/客户取消及历史；[DSH 补充确认](../notes/miniapp-ui-evidence/B0/dsh-supplement-confirmation/README.md)已确认相关截图并亲测 390，不重做。
- [最新补证](../notes/miniapp-ui-evidence/B0/final-supplement-evidence/README.md)已完成 320 长姓名/20 位号码/极限分钟、OWNER 通知，以及真实 GUI 重复提交：双击提交只出一个框，确认一次后仅新增预约 id 3 和 OWNER BOOK 操作 id 6，前后库记录见该目录。日期 2026-11-09 由用户手动选择。无需再造预约、再点原生弹窗或重跑这条成功用例。
- 牙医开放范围权限已按[预约子计划](superpowers/plans/2026-10-25-dental-appointments.md)第27行核清：OWNER 与 FRONTDESK 均可维护；无需改为老板专属。生成时间含微秒为既有 P3 改善项，不夹带清理。

## 只补三个缺口

1. 在**最终副本 320×568** 查看客户本人 `member-home` 的 `123456789012345678` Point，保留真实截图，核对未溢出/遮挡。最终副本已配置 B0-320x568；允许用既有自动化通道设置本地 FAKE 会话和导航，但必须来自真实后端上下文及现有余额，不用 setData 假造结果，不记成真实微信授权。
2. 同一当前数据库、同一 OWNER、同一宽度，补 `patients` 和**有数据的 OWNER `notices`** 两版截图。原 DSH patients 角色不同、notices 为牙医拒绝态，不能冒称这两个分支已完成。其他三页已有同数据对照，不重做。当前数据库已有预约 id 3，两版须都包含这次更新后的状态；最新目录的 04/05 为更新前历史截图，不拿来冒充当前同数据对照。
3. 用新图加既有 390/320 证据完成定向 UI 确认，明确亲测/看图/工具设置边界；只确认自己实际看的范围，不代签 Codex 最终 PASS。若恢复不了，记录准确缺口和错误，不凭静态推断补记实测。

## 现有环境和工具问题

- 使用现有 Java FAKE `http://172.19.154.252:18981`、专用库 `loopbase_entry_20261031_v2`，不重置。老板 `entry-owner`、牙医 `entry-dentist`、人工客户 `entry-member-a` / 13800008101；只用这些虚构数据。后端/数据库/脚本按仓库规则在 Ubuntu-Hermes `/mnt/d/Project/LoopBase` 运行。
- baseline：`C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b0-supplement-baseline-h01f29x8`；final：`C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b0-supplement-final-s0teexcn`。来源清单在首次补验目录的 `comparison-manifest.json`；实际 `project.config.json` 的 IDE 默认设置漂移已在最新目录 `source-appendix.md` 明记，产品源文件未变。不要改写旧清单、旧报告或旧 SHA。
- Codex 的 Sky 对 baseline 窄窗定位持续错误（屏幕外坐标/被其他窗口遮挡），用户已手动移动两个窗口，仍未恢复。不要重复这一无效路线，也不要再次要求用户做相同移动。DSH 先用自己此前成功的已有 `wechatide -c Codex` / MCP 通道；可以正常打开上述既有工程，不配置新环境、不新造 fixture 或工程副本，不全局重启 IDE/WSL/Docker。
- 一次有界恢复仍失败就保留具体错误并交回，不反复重试消耗额度。安全/认证/隐私提示须本人处理，禁止绕过。截图注明实际模拟视口，窗口显示缩放不等于视口宽度。

## 交付与停写

只新增 `notes/miniapp-ui-evidence/B0/dsh-completion/README.md`、必要原始截图/运行来源记录及 `SHA256SUMS.txt`。记录实际工具、模型/推理、源版本、视口、角色、操作、结果、未覆盖项及 UI 通过/待确认/需修复。保留所有既有文件和暂存；不改主计划/进度，不 commit/push。

发现可复现的 B0 产品缺陷时，先保留复现和最小修法，可在 B0 原白名单内定向修复，受影响测试在现有 WSL 执行；不能随手重写 JS/业务/权限。确需越界时准确交回，不扩大开发。无具体缺陷就不改产品。

真实微信、手机号授权、产品运行时真实 LLM、真机、上传、部署及 WP7.2 全部不开展；不读取私有 env、密钥或真实客户数据。完成后明确停写交回 Codex，Codex 根据独立结论归档并 commit。

## 收尾结果（2026-11-02）

DSH 已[完成并停写](../notes/miniapp-ui-evidence/B0/dsh-completion/README.md)：320 长余额与同 OWNER 有数据两页对照已补齐，重复提交结果已看图确认，未改产品。全新非作者 Codex 验收者给出 [B0 本地限定 PASS](../notes/miniapp-ui-evidence/B0/final-independent-acceptance.md)，本交接已结束，归档责任交回产品经理；下一项为 T-POINT，尚未开发。DSH 原报告首段链接少一级 `../`，正确交接入口即本文；原文和 SHA 保留，勘误在此登记。
