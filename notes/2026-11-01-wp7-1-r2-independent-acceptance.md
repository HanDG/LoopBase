# WP7.1 R2 独立本地验收

日期：2026-11-01。**独立本地限定 PASS；首审三组 P2 验收证据缺口已关闭，无剩余本地阻塞项。** 不代表真实授权、完整 WP7.1 或生产 GO。

## 范围、角色与依据

- 实现范围：`0efd45d..1ade62e9e768dfd725f1418707a8977b71252a0d`；补测范围：`1ade62e..d7261335636eaab67198b03149910c201ce685ca`。最终验收冻结提交为 `d726133`。
- 实现及补测作者：`/root/r2_implementation_complete`，Codex / 委派模型 `gpt-6.1-terra`。独立复审与验收者：全新非作者 `/root/r2_independent_acceptance`，Codex / 委派模型 `gpt-6-astra`；推理等级均未另指定。
- root 仅协调、核对交接并归档实际结论，不兼实现作者或独立验收者。本报告由 root 在作者和复审者停写、停测后归档，不冒称另一代理亲自写入。
- 依据：[G0 最终裁定](2026-11-01-g0-final-technical-decision.md)、[WP7.1 余项计划 §4.2](../docs/superpowers/plans/2026-10-31-dental-real-miniapp-entry.md)、[R2 范围与 80 条用例](../docs/2026-11-01-wp7-1-r2-minimal-scope-and-tests.md)、WP2.2 §3.1–3.3、业务契约及[作者逐项证据](2026-11-01-wp7-1-r2-local.md)。

独立者阅读了全部产品差异、配置与新测试，以及原授权服务、事务/并发用例和相关 Page 脚本。五份产品/配置 SHA-256 与作者冻结表一致；补测只改三个测试文件和证据，产品、端口、数据库、既有内核窗口及页面均无新增变化。

## 独立执行与作者证据核验

独立者核对了 Ubuntu-Hermes、`loopbase-pg` 的 Compose 标签及项目归属，随后在已有 WSL 专用环境串行执行：

```text
cd /mnt/d/Project/LoopBase/backend
mvn -ntp -Dloopbase.postgres.enabled=true -Dtest=WeChatPhoneAuthorizationTest,WeChatPhoneAuthorizationIT,PhoneAuthorizationDisabledIT,RuntimeSafetyTest test
```

- 首审冻结 `1ade62e`：独立执行 **69 项，失败 0、错误 0、跳过 0**，47.693 秒；日志 `/tmp/loopbase-r2-independent.log`。
- 定向复核冻结 `d726133`：独立执行 **71 项，失败 0、错误 0、跳过 0，BUILD SUCCESS**，50.906 秒；完成于 2026-11-01 18:03:54 +08:00。日志 `/tmp/loopbase-r2-independent-supplement.log`。四类分别为关闭配置 PG 2、adapter + PG 4、adapter/socket 40、RuntimeSafety 25 项。
- 首审另在 WSL 亲自执行 `node notes/wp7-1-real-entry-evidence/run-page-checks.cjs`，**13 个既有脚本通过**；执行 `node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp7-1-r2-evidence/phone-errors-check.cjs`，新增拒绝模拟通过。补测未改页面或脚本，不重复此项。
- 独立者实际读取作者 `/tmp/loopbase-r2-pg-final.log`，确认冻结产品源码上的 **997 项、失败 0、错误 0、跳过 0、30 个具体 PG 类及完整门控成功**。此后新增第 31 个具体 PG 类 `PhoneAuthorizationDisabledIT` 已在定向轮实际执行。五份产品/配置在门控启动前已冻结，后续仅补测试和证据。

997 为作者完整门控，非独立者重跑；69、71 为不同版本的定向运行，存在重叠，**不得相加冒充一次全量或去重总数**。当前 31 类也不能倒写为原完整运行的 30 类。命令、冻结哈希及逐项范围保存在作者证据中。

## 首审发现、补测与关闭

首审未发现需修改产品代码的实质缺陷，提出三组 P2 验收证据缺口；Terra 补测提交 `d726133` 后，由原独立者定向核对并实际重跑。

| 用例 | 原缺口 | 独立关闭依据 |
|---|---|---|
| F3/F10 | 未直接断言成功后同操作号换 code 的准确错误及零外呼 | 分别只换 loginCode、只换 phoneAuthorizationCode，均为 409 `operation_conflict`；上游调用数不增加，操作和会话仍各一份 |
| E6 | 已测平台 45011，缺实际 HTTP 5xx | localhost HTTP 503 携人工敏感正文，返回安全 503 `authorization_unknown`；仅一次请求，无 cause、秘密、code 或 URL 泄漏 |
| G8 | 缺关闭 fake 时内核拒绝 FAKE 来源的直接证据 | 注入完整 FAKE Verified 得 401；identity、credential、authorization、operation、session 均零写入 |

## 其余边界裁定

- G4 以通用非零错误安全拒绝等价覆盖，不编造“账号权限未开通”的专用码；G7 已有恶意正文的 HTTP 隔离证据。
- G13 本地只证明未提供隐私 API 的模拟事件仍走既有 handler、无 SDK 版本分叉；不证明旧基础库真实行为。F8 本地分层故障和 Page 恢复路径已验，真实后台中断仍未验。
- E1 连接拒绝已实测，3 秒 connect 配置已核对，完整请求期限及慢体断连已有真实本地 socket 证据；未专项注入连接黑洞，不写成已实测连接超时，不为此另配网络环境。
- G16 完全省略 rid 可接受；现行要求限制允许记录的内容，并不强制记录合法 rid，不新增日志解析器。
- F4 区分上游先拒旧材料的 401 与 stub 再返回 Verified 后数据库防重的 409；F7 为受控 localhost 客户端发完请求后断开并不读响应，再核对提交和重放，不冒充真实网络丢包。
- 默认关闭、早期配置守卫、互斥 Bean、固定上游、服务端 openid 配对传参、号码/双时间校验、token 缓存和比较失效、不重放、完整响应体期限与取消、两阶段事务未发现本轮实质回退。既有 httpclient5 提升作用域已有冻结产品全量回归支持。

独立者明确允许 root 按实际结论机械同步证据表 B6/D8/E8/G10/G14/G15 的静态复核状态、计划、进度及 dashboard 并 commit，无需重审相同技术事实。最终复核时工作树 clean、`git diff --check` 通过；独立者未修改受控文件或索引，已停止测试并交回归档协调权。

未执行真实微信/手机号授权、官方站点取证、私有凭据读取、DevTools、真实 SDK、隐私弹窗、真机、部署或 push。真实字段兼容性、平台配对保证、旧 SDK/key 投递及号码再分配风险仍待外部验收；本次只关闭 R2 隔离工程的本地门槛，不自动开始 R4、WP7.2 或客户开放。
