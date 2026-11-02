# T-POINT 技术核验与 B1 接续门槛

2026-11-03。产品范围 `f34b703..3f89442`。执行者：Codex 主代理，工具 Codex/WSL Ubuntu-Hermes，本轮未另指定模型或推理级别、未新启子Agent。Copilot交付的非作者Sol代码review作为既有材料引用；本记录是允许B1开发的技术检查，**不是T-POINT最终验收或UI确认**。

结论：**技术核验通过，可以交Copilot开发B1。** 服务端定向484项通过、无失败/错误/跳过；必要页面与映射检查通过，两项旧脚本失败已在修改前基线复现并定位其夹具不适配。T-POINT的UI和非作者最终验收仍待与B1合并完成，不能将本结论记为T-POINT最终PASS。

## 1. 实际环境与范围

- 现有WSL `/mnt/d/Project/LoopBase`、Java17/Maven；`loopbase-pg`的Compose工作目录已核对为本项目`backend`，端口55432，目标仅为隔离测试库`loopbase_test`。
- 普通集成测试会重置上述测试库；未重置或修改现有UI人工演示库。AI用例使用测试注入的`SyntheticOrganizer`，通知用例使用FAKE通道，不调用真实模型或公众号。
- 本轮未修改产品、既有测试代码、Copilot原报告或B0证据。现有测试会导出三份历史`id-http.json`，结束后恢复原字节，避免把自动生成的旧夹具夹入提交。

## 2. 页面与映射检查

逐条命令、时间、退出码、日志见[node-results.json](node-results.json)。本轮在WSL执行，不能把结果写成DevTools实操。

| 检查 | 实际结果 |
|---|---|
| 新增`legacy-title-check.cjs` | 通过；OWNER/MEMBER列表及详情，12类标题，旧系统标题精确映射、新/未知/原型链键/用户原文保持，原对象不变，大整数保持精确字符串 |
| 现有13脚本入口 | 通过，含组件检查 |
| R2手机号错误模拟 | 通过；仅本地模拟，非真实微信 |
| 积分页、通知页定向检查 | 两项通过 |
| `exchange-page-check.cjs` | 本轮失败于`assert.ok(bell)`；修改前`f34b703`同样失败，同一断言。前面的兑换表单、恢复、100组边界等检查已输出PASS，整脚本不记为PASS |
| `id-page-check.cjs` | 本轮失败于`assert.ok(selected)`；修改前`f34b703`同样失败，同一断言。不将其记为ID完整性全部已验 |

基线通过`git archive f34b703`在临时目录运行同一命令及既有预载，不改变工作树。两个失败的原因可定位到旧夹具与当前页面接线不一致：工作台现在先读取`briefing-context`/简报而非旧脚本假定的立即`exchange-context`；客户资料入口也先读取`briefing-context`，旧脚本仍按`staffMe`及旧列表准备响应。相关产品JS在T-POINT无行为改动。它们属于既有测试缺口，不因本轮归档自动关闭；未重写历史脚本或删断言。

## 3. 服务端与静态检查

实际命令为`mvn -ntp -Dloopbase.postgres.enabled=true -Dtest=ClinicPointIT,MemberPointIT,PointExchangeIT,BriefingIT,AiSummaryIT,AiGenerationIT,NotificationIT,SummaryOutputTest test`。每个指定类均实际执行、非零且无跳过；[完整日志](backend-targeted.log)、[逐类结果与时间](backend-results.json)已保存，耗时486.677秒，退出0，编译及构建成功，未重跑997项全量门控。

| 类 | 执行数 | 失败 / 错误 / 跳过 |
|---|---:|---|
| ClinicPointIT | 44 | 0 / 0 / 0 |
| MemberPointIT | 87 | 0 / 0 / 0 |
| PointExchangeIT | 238 | 0 / 0 / 0 |
| BriefingIT | 31 | 0 / 0 / 0 |
| AiSummaryIT | 3 | 0 / 0 / 0 |
| AiGenerationIT | 21 | 0 / 0 / 0 |
| NotificationIT | 46 | 0 / 0 / 0 |
| SummaryOutputTest | 14 | 0 / 0 / 0 |
| 合计 | 484 | 0 / 0 / 0 |

三份测试自动导出的历史`id-http.json`已在测试结束后恢复为HEAD原件，不纳入本次改动；UI人工演示库没有参与这些测试。

已阅读服务端及JS差异：六个服务端来源只改可见标签/错误文案；除通知旧标题白名单映射外，JS只改展示字符串。Map只改展示对象的系统title，不改原始载荷或用户字段。SQL、权限、错误码、数量计算/精度、API和异步所有权逻辑保持。该静态检查与行为脚本互相补充，不替代UI或完整独立最终复审。

## 4. 联合验收边界

用户确认采用“技术核验通过→B1开发→T-POINT+B1统一UI实操及独立最终验收”，[B1执行单](../../../../docs/2026-11-03-b1-copilot-handoff.md)在技术门槛通过后生效。T-POINT保持“技术通过/联合UI与最终验收待完成”的独立状态，两项分别给结论，均PASS后进入B2。

未来仍须覆盖PT-01至PT-05的UI/操作，尤其100分含60分申请、部分兑现/取消余量、新旧通知和用户原文、正负/长数量及320/390；不能只验B1三页就宣布T-POINT全部通过。技术证据仅在后续纯样式范围内沿用；若行为或服务端来源改变，定向重测。

真实微信、真实手机号授权、产品真实LLM、真机、上传和部署未开展；本次不签T-POINT最终PASS，不开展B1产品实现，不关闭跨任务遗留。
