# B2–B4 首个 DSH 短会话执行卡

本卡是[正式执行单](2026-11-03-b2-b4-dsh-execution.md)的首会话入口，原场景编号、业务规则及最终门槛不变。DSH 第一次尝试仅留下[环境记录](../notes/miniapp-ui-evidence/B2-B4/dsh-evidence/README.md)和截图，未完成任何场景；随后 Codex 的[入口诊断](../notes/miniapp-ui-evidence/B2-B4/codex-preparation/entry-diagnostic/README.md)只选择诊所并读取工作台，未写客户、积分、预约或员工业务数据。不得据此称任何子范围 PASS。

## 本次范围与必要材料

- 仅读本卡、正式单的「现场和职责」「入口核验与短会话接力」「样本与安全恢复」、[场景表](../notes/miniapp-ui-evidence/B2-B4/dsh-scenario-sheet.md)的 B2-01–09、B2-16 与 R-01，以及[准备记录](../notes/miniapp-ui-evidence/B2-B4/codex-preparation/README.md)的版本/样本段；出现分支再按需读相应 coverage，不先重读全部历史。
- 最终版工程 `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b234-final-59bp9h5l`；对照基线 `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b234-baseline-9uwjzxti`。按 manifest 确认实际来源和允许配置漂移，遵守同角色、同数据、同 CSS 视口；记录当前会话环境及已校验项，不覆盖旧清单。
- 仅完成老板入口 B4-03、共享 R-01，及 B2-01–09、B2-16 的可执行内容。先做资料读取、错误/取消、奖励及关联原奖，再做 B2-06 推荐纠正；继续奖励前核对并按正常流程恢复关系。R-01 ai-summary 预期外观变化，只查意外布局/交互回归；320/390 若工具不能切换，登记缺口，交用户处理。
- 写入仅限人工推荐链：客户13 → 直接推荐人12 → 间接推荐人11。初始余额依次0/3/2；种子 operation61、entry59/60 是 API 设置。资料、联系、推荐纠正、奖励、补加扣减的实际 GUI 写入及读回逐项记载；登记新客户若场景确需，使用新人工号码并记录新 ID。不得将 API 设置当 GUI 证明，不重复种子操作。历史 patient1/4 只读；patient10 的100分和已有计划本次只读，不能申请、兑现、取消、更正或用于任何其他业务写入。不要邀请、撤权、换号或修改其他人的账号。
- 当前已在甲诊所 OWNER 工作台；第一步只读核对 route、state、roleType 和 aiScope 的 tenantId。若仍是 workbench、ready、OWNER、租户1即复用当前会话，不必 reLaunch 或重新登录。若不符合，再按既有身份状态判断并记录。角色选择页无需顶层 roleType：在 `tenants` 读取 state/kind/errorMessage 和 merchants 的角色后，实际点击 `button[data-tenant-id='1']`，等待进入 workbench，再核对 OWNER 和租户作用域。CLI 的 selector 用单引号属性值；`&` URL 用 args-file。真正不符时留证停该路径；不反复尝试或假定产品缺陷。
- 受控状态仅证明画面，记录注入和撤销；正常业务保存必须实际操作、正常读回。原生确认无法点击时记录并请用户实际点击，完成其他无依赖项；不用 handler 伪造成功。

## 会话结束与后续接力

证据只写 `notes/miniapp-ui-evidence/B2-B4/dsh-evidence/` 中新建本会话子目录，不覆盖原 README/截图；报告逐编号标实际点击/工具导航/受控/未覆盖、原图和 SHA，记录 baseline/final、视口和具体样本。对每次真实写入记录 ID、操作前后余额/关系/联系状态、是否已恢复，以及未关闭的确认框或 pending；写清 patient10 是否保持100且无申请、专用员工角色是否未变。标注未能完成的内容，结束明确停止 GUI、DB、文件写入后交回；不修改产品、主计划、Git，不签 PASS，不 commit/push。

后续短会话的范围由接手人先看此检查点再执行：① patient10 本人申请60及老板兑现/取消/更正、B3计划与通知简报；② B4 员工多租户、专用员工撤权/恢复和换号/恢复；③ 余下 B2/B3/B4 角色权限、异常、宽度、R-02/R-03 及缺项。顺序可按实际依赖合并或再拆，原场景编号不变；每次留状态后停写。全部覆盖完成后由新的非作者统一独立验收并分别给 B2/B3/B4 结论，全部通过后才安排 B5。

## 可复制给新 DSH 会话

> 请作为 LoopBase 当前唯一实操写入者，先读 AGENTS.md、协作规划，再读 `docs/2026-11-03-b2-b4-dsh-fresh-session.md` 和其中明确指定的正式执行单/场景段。先只读核对当前工作台 route/state/role/租户，符合即复用不重新登录；按本卡只做老板入口、R-01、B2资料及独立推荐链积分，真实操作并读回、保存原图及检查点；不要提前进行 patient10 兑换、员工撤权/换号或其他业务写入。只写新证据子目录，不改产品、主计划或 Git；遇原生确认按卡处理，完成或受阻后明确停 GUI/DB/文件并交回，保留编号和未覆盖项。真实微信、手机号授权、LLM、真机、上传、部署、B5 均不开展，不签最终 PASS。
