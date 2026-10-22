# WP5.1 第二路独立代码复审：Sol / high

日期：2026-10-22。用户明确要求使用 Sol/high 对 WP5.1 做第二路独立代码复审，发现问题修复并复核后同步验收记录、提交。首轮两轴各发现一项 P2；根补出真实失败回归并修复后，两位原独立审查者已分别定向复核 **PASS**，SOL-S1、SOL-F1 均关闭。当前复核实现提交为 `603357eff21ae249e3168c25aed0532fd1292669`。

## 对象与职责

- 固定比较：`git diff 41af202de2fbc314e5ae2662bf254b35d3797989...179f004802004c7e9eb72bad9274d95f2e372eff`。对应 `c741174` 实现、`2d36556` 原列表修复、`179f004` Astra 独立验收归档。起始工作区干净。
- 业务依据：[WP5.1 v0.2](../docs/superpowers/plans/2026-10-22-dental-point-rewards.md)、[补充契约 v0.3](../docs/superpowers/specs/2026-10-09-dental-business-contract.md)及已确认需求；规范依据为 AGENTS.md、CLAUDE.md、协作规划和当前架构/身份调用约束。沿用已确认取舍，不扩大为患者授权、兑换申请/兑现、通知或 CRM。
- 按 code-review 双轴独立派发：`/root/wp51_sol_standards` 与 `/root/wp51_sol_spec`，均为 `gpt-6-sol` / `high`，`fork_turns=none`，未参与本次实现或修复。两者只读，根在首轮冻结写入；根是后续修复/测试唯一写入者，不代替复审者作独立结论。
- Standards 首轮没有运行 PG，新幂等反例来自明确源码路径，不能将推演说成实测。Spec 首轮实际在 WSL 跑 Point 11 组、患者 11 组、T10/T7，全部通过；未跑 PG/DevTools。首轮均未修改文件，HEAD 仍为 `179f004`。

## Standards

**SOL-S1 / P2：相同有效载荷因原始表单差异误报幂等冲突。** `PointService.text()` 修剪 note/reason/direction，历史标记缺省与 false 同效，但 `payload/replay` 比较未经规范化的原表单。同一操作先用 `note=" 本次核对 "` 保存，再用 `note="本次核对"` 重试返回 409；原因、默认选项及修剪后的操作编号有同型问题。违反计划 §3.2 的“相同规范化载荷返回原结果”。未发现其他明确标准违例或值得单独提出的 Fowler smell；候选推荐人变化疑点已因 PatientService 与 PointService 共用 grant 域锁而排除。

根新增真实 HTTP/PG 回归，旧实现实际返回 **409，预期 200**，见 [sol-review-idempotency-red.log](wp5-1-evidence/sol-review-idempotency-red.log)。修复在比较时对双方有效字段规范化，仍保存原始表单和原响应，兼容已有原始 payload、不迁移旧数据。回归包含 note/reason/direction 的修剪、缺省/false 历史标记、null/省略可选字段、操作编号修剪；实际不同原因仍 409，账目不增加，原始表单保持。定向绿灯见 [sol-review-idempotency-green.log](wp5-1-evidence/sol-review-idempotency-green.log)。

## Spec

**SOL-F1 / P2：消费者奖励详情缺精确原奖及关联调整入口。** 计划接口行要求奖励事项可进入关联调整，原奖调整须可回看；旧页面每位领取人只链接账户，老板必须分页寻找原奖，丢失精确事项上下文。后端已有 `entry.id` 和单笔 adjustments，不需要新表或接口。

根新增正式 Page handler 回归，旧入口实际仅跳到患者账户，缺 `entryId`，见 [sol-review-ui-red.log](wp5-1-evidence/sol-review-ui-red.log)。修复复用现有 Point 页，以领取人 `patientId + entryId` 打开精确单笔；详情显示该领取人，调整读其余额，取消回原奖、返回恢复原消费者的同一奖励事项。新增不一致 patient/entry 拒显检查，未知提交恢复优先于入口参数。最终页面 13 组通过，见 [sol-review-ui-green.log](wp5-1-evidence/sol-review-ui-green.log)；患者/T10/T7 回归单列。未以同页直接 loadEntry 的方式沿用消费者上下文，避免对错误患者发起调整。

## 测试与环境边界

首次 PG 用例因 Docker/PG 未运行而失败，是环境错误，不是业务红灯，日志保留为 `sol-review-pg-unavailable.log`。启动已有 Docker Desktop，核验 `loopbase-pg` 的 compose 标签为 loopbase/pg 后仅启动该容器；专用测试库可用后才取得上述真实 409 反例。没有重置开发库、旧演示库或其他项目资源，也未修改 WSL 配置。

根在 WSL 执行 [sol-review-full-gate.log](wp5-1-evidence/sol-review-full-gate.log)：**244 项，失败/错误/跳过均 0，17 个具体 IT 实际执行，Point 44 项**。`sol-review-package.log` 仅证明跳过测试的打包成功，不另计测试。页面最终 13 组、患者 11 组、T10/T7 通过；内存去掉归属守卫仍在迟到 401 断言失败，见 `sol-review-unsafe-page.log`。

当前 jar 在原隔离库/18911 重新启动，PID 2829；`sol-review-runtime-verify.log` 以新会话深比较原快照，账目、原奖关联、原因和权限完全一致。原隔离库九份资料保持，未 seed。新 PointService SHA256 为 `F7A9805635BF68282E006686387DBB4A0453534867909969A295DCCC945DB77C`，不能继续把旧后端哈希说成当前源码。

最终源码的官方 DevTools 实操见 [native/sol-review-walk.log](wp5-1-evidence/native/sol-review-walk.log)。原 D02 消费者 9→本次奖励→精确原奖 8（领取人患者 8，标题也一致）→已有 -5 关联调整；打开扣减表单读到领取人当前 55，输入 3 后取消→原奖→原消费者同一奖励事项→工作台。全程未新增账目。作者实际查看截图 33/34；截图 35/36 保留返回路径。独立 `sol-review-session.jsonl` 共 67 个官方响应，均成功，**不是 67 项测试**；38 个运行文件当前源/副本相同，见 `sol-review-manifest.json`。原 804 个响应和旧 manifest 均保留不改。

根将修复、回归及取证单独提交为 `603357e` 后停止写入，再交原两位 Sol/high 定向复核。原 Astra 报告的结论范围仍是 `2d36556`，不能自动延伸为它复核了本次修复；新的验收状态以本报告和主记录为准。

## 独立定向复核结论

两位审查者均对 `179f004..603357e` 只读复核，确认 HEAD 为上述完整提交、工作区干净，没有参与修复或写入演示库。共享 PG 测试仅由 Standards 执行；Spec 的 Node 回归不写数据库。

- **Standards：PASS，SOL-S1 / P2 关闭。** 独立检查双方有效字段规范化、原始 payload/result 保留、旧格式兼容、真实不同原因仍 409；重放的权限及会话校验未改变。实际在 WSL 专用 `loopbase_test` 运行 `mvn -ntp test -Dloopbase.postgres.enabled=true -Dtest=ClinicPointIT`：**44 项，失败/错误/跳过均 0**，退出 0。见 [sol-independent-standards-point.log](wp5-1-evidence/sol-independent-standards-point.log)。未重跑 244 项全量，未操作演示库。
- **Spec：PASS，SOL-F1 / P2 关闭。** 独立核对每个真实 entry 的 patientId/id 路由、子页精确读取、患者不匹配拒显、pending 恢复优先及父页返回同次奖励。实际 WSL 运行 [Point 页 13 组](wp5-1-evidence/sol-independent-spec-point.log)、[患者页 11 组](wp5-1-evidence/sol-independent-spec-patient.log)、[T10](wp5-1-evidence/sol-independent-spec-t10.log)、[T7](wp5-1-evidence/sol-independent-spec-t7.log)，全部通过；查看截图 33/34/35 并核对原生点击记录，确认源码与证据一致。未运行 PG 或重新操作 DevTools。

本次第二路代码复审及修复复核通过，无未关闭实际发现；全量 244 项和 DevTools 走查来自修复作者，独立 44 项及页面回归来自上述审查者，不相加、不混称。现有 ID 沿用项目 JS Number 处理是继承的实现边界，不因本轮提及而扩大为全项目 ID 改造。

双方停止后，根仅接回本次文档与独立日志归档写入权；归档提交以 Git 为准。未修改计划 checkbox/dashboard，未 push、发布、部署或开始下一任务。真实微信、真机及生产不在本次复审放行范围。
