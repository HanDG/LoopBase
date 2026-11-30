# 小诊所分批实施：开发自测记录

日期：2026-11-30。分支：`codex/small-clinic-implementation-20261130`。

本目录记录本地开发自测，不是非作者评审、微信真机验收、目标服务器验证或诊所试点结果。

| 批次 | 已实现内容 | 实际开发验证 |
|---|---|---|
| P1 | 无身份客户、家属联系人及已有业务兼容 | PostgreSQL/HTTP、旧库升级、租户隔离与页面迟到响应 |
| P2 | 回访任务、多次结果、今天工作台 | 版本与防重、两人并发、新建预约与结果原子提交 |
| P3 | 本地文字草稿、编辑确认及 provider 门控 | 生成与确认分别防重、来源变化拒绝、预算及未知调用；真实模型零外发 |
| P4 | 逐客户授权、本人/家属选择及会话轮换 | 共享电话不授权、代理范围、撤权与旧请求、原客户 ID 保留 |
| P5 本地范围 | 通知未就绪原因、人工联系与恢复 | 禁用通道零 attempt、拒绝无效重发、5 项备份保护检查、真实本地 PostgreSQL 恢复 |

[backend-tests.json](backend-tests.json)保存最终全量 Surefire 的逐类统计：**1033 项、51 份报告，0 失败、0 错误、0 跳过**，37 个具体集成测试类均实际执行。源码路径和 SHA-256 单独列在 [source-sha256.json](source-sha256.json)。这些是本轮实际产物的统计与摘要，没有提交含运行环境和会话信息的原始 XML。

后端使用隔离 Linux、JDK 21.0.13.1（编译目标 17）及 PostgreSQL 17.12 的专用 `loopbase_test`，执行 `mvn test -Dloopbase.postgres.enabled=true`；测试 JVM 因动态 attach 不可用而通过 `argLine` 预加载现有 Byte Buddy agent 1.14.19。目标数据库版本仍以部署模板 PostgreSQL 16 为准，本轮没有升级目标服务器。

本轮也实际运行以下命令并全部通过：

```bash
node scripts/small-clinic-page-check.cjs
node scripts/followup-page-check.cjs
node scripts/patient-subject-page-check.cjs
python3 -m unittest discover -s scripts -p test_backup_guards.py
```

另对 `miniapp/**/*.js` 与 `scripts/*.cjs` 共 30 个文件执行 `node --check`，并通过 `git diff --check`。页面检查是 Node harness，未替代开发者工具编译和真实版式检查。

[recovery-drill.json](recovery-drill.json)来自 `scripts/small-clinic-recovery-drill.py`：两个新建本地 PostgreSQL 实例实际执行 `pg_dump`、`createdb`、`pg_restore` 和逐表核对。43 张业务表及 Flyway 历史、序列一致，原库未变；未知发送结果、已撤对象授权及原操作记录保留。新客户序列正确。Docker CLI 使用测试适配器，真实服务器和 Docker 引擎未测试，应用未启动，无外部调用。所有业务为人工夹具。

重现恢复演练的输入及步骤见[本地联调与发布说明](../../docs/superpowers/plans/2026-11-30-small-clinic-release-readiness.md)。真实公众号账号、模板、可信收件绑定、实收与回跳、真实模型的数据使用条件、服务器和试点仍待实际条件，不计入本次通过范围。
