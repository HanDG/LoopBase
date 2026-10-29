# 平台管理员网页登录补充：独立复核

日期：2026-10-29。复核代理：非作者 `/root/admin_web_only_review`，Codex / Sol / high。实现主代理在 `5ae2978` 提交后停止写入、测试和构建，明确交接本报告的单文件写入权；本代理只提交本文件，随后停止写入。

**结论：`00bb180..5ae2978` 的本地 web-only 补充 PASS，未发现影响当前授权、数据或业务可达性的实质阻塞点。此结论不是生产放行，也不表示当前限制已经部署到云端。**

## 复核范围与独立性

已读取仓库 AGENTS、[协作规划](../docs/superpowers/plans/2026-09-07-agent-development-workflow.md)、[当前补充计划](../docs/superpowers/plans/2026-10-29-platform-admin-password-login.md)，以及最终源代码、前端变更和证据。以用户同日确认的“本期平台管理只用网页，小程序暂不开放平台管理员入口”为本次增量依据。

本次沿小程序绑定/重登 → 会话签发/校验 → 管理接口 → 诊所身份切换/返回 → 续期 → 旧 PC/小程序确认入口检查外部调用链，并核对默认配置、测试兼容开关与部署启动保护。复核期间未修改产品代码，未运行 PostgreSQL 测试，未执行 SSH 或云端变更，未操作用户页面，也未读取或设置真实密码。

`00bb180` 主实现此前的 Astra / xhigh、927 项本地 PASS，是 root 提供的原独立代理聊天结论；当时尚未交接报告写入权，随后 Astra 用量不可用，没有 Astra 自写的落盘报告。本文件不冒称 Astra 重审，不用 Sol 的增量结论替换或扩大那份结论。

## 授权链核查结果

| 路径 | 核查结果 |
|---|---|
| 小程序绑定、已绑定重登 | 两入口共用 `BindingService.issueBindingResult`。默认关闭时，有 active grant 的身份也只取得 MINIAPP `PLATFORM`；授权表仍是平台权限来源，诊所角色保留。 |
| 签发与旧 token | `SessionService.issue` 拒绝 MINIAPP `PLATFORM_ADMIN`；`validateRow` 拒绝已存在的该类会话。因此旧 token 不能访问管理接口，也不能通过认证过滤器进入续期或换发端点。 |
| 管理接口 | `AuthTokenFilter` 先校验会话，`AdminGuard` 再核对 `PLATFORM_ADMIN` 与 active grant。普通小程序会话或诊所角色不构成平台权限。 |
| 选择诊所、返回平台 | 通道从源会话继承；MINIAPP 兼任老板可进入现有诊所角色，但返回只取得 `PLATFORM`。PC 密码会话原有的管理员/诊所往返能力保留。 |
| 旧微信确认 | `LoginConfirmationService.initiatePcLogin` 在关闭时拒绝旧手机号发起；过滤器对六个旧确认端点统一拒绝，已有受限尝试不能经 complete 换出 PC 管理员会话。六端点统一分支为源码核查，HTTP 新例实测包含 pending 与旧 PC 发起。 |
| 小程序入口 | `app.json` 取消确认页注册，index/tenants/workbench 的入口、handler 和管理员提示移除；已有诊所/会员页面仍注册。未增加小程序账号密码入口。 |
| 默认值与兼容开关 | 注入默认值及 `application.yml` 均为 false；true 仅在显式 local 兼容测试中使用。`RuntimeSafety` 在非 local 开启时于数据源/迁移前拒绝，local 与 deployment 同启也拒绝。当前 `AdminPasswordIT` 明确覆盖为 false。 |

以上实现与本次有界要求一致；未发现可从当前小程序入口经签发、续期、诊所返回或旧确认流程取得平台管理员权限的外部旁路。

## 实际证据与本代理执行

主执行者的 WSL 完整门控最终为 **930 项 / 39 份报告 / 28 个具体 IT，失败、错误、跳过均为 0**。其中 `AdminPasswordIT` 14 条使用当前 web-only 配置，`RuntimeSafetyTest` 14 条含非 local 禁止开启旧能力。证据：[门控末段](admin-password-evidence/web-only-final.log)、[逐类结果](admin-password-evidence/web-only-final-reports.json)；完整原始日志在本机 `/tmp/admin-web-only-final.log`。本代理重新计算 JSON 合计，并逐类对比本机 `backend/target/surefire-reports/TEST-*.xml` 的 tests/failures/errors/skipped，39 份均一致。

已核对[修复前红例](admin-password-evidence/web-only-red.log)及原始 `/tmp/admin-web-only-red.log`：两项新例在旧实现真实失败，分别为绑定预期 `PLATFORM` 却取得 `PLATFORM_ADMIN`、旧 MINIAPP 管理员 token 预期 401 却返回 200；最终报告中两例均通过。旧身份契约 IT 的兼容模式仅证明历史契约，不冒充当前 web-only 覆盖。

本代理另在 WSL 独立执行并通过：

- `python3 notes/admin-password-evidence/private-release-check.py`：实际占位替换后的远端 Python AST、6 条正常转发规则、4 条旁路拒绝、无端口发布及固定数据源检查。
- `node notes/admin-password-evidence/web-only-miniapp-check.cjs`：确认页取消注册、三个页面入口移除、六个诊所/会员路由保留。
- 修改的 index、tenants、workbench 三份 JS 的 `node --check`。

上述纯静态/脚本检查由本代理执行；数据库门控由主执行者运行，本代理核验证据，没有重复执行共享数据库测试。启动保护测试中的预期配置异常不构成测试失败。

## 私有候选记录与发布边界

对[私有候选记录](admin-password-evidence/private-candidate.json)独立重算确认：备份 `containerId` 对应原 LoopBase PostgreSQL，原有所有运行容器的名称、ID、启动时间和状态在 before/after 一致；候选记录为无 published ports，公网应用未替换。脚本绑定固定数据库、PG 容器、项目网络并检查转发规则；唯一占位符及实际替换链检查修复了此前 `TAG` 误替换 `DOCKER-ISOLATION-STAGE` 的问题。本代理验证最终脚本语法和断言，不将自检称为再次执行云变更。

本代理读取本机 `/tmp/loopbase-admin-login-87e7f2f378c6/app.jar`，其 SHA-256 与候选记录一致；该包的 `SessionService.class` 没有 `miniapp-enabled`，配置也没有 web-only 默认项，确认它是补充之前的 `00bb180` 首改专用候选。其历史云执行记录不能证明 `5ae2978` 已部署。

[隧道记录](admin-password-evidence/private-tunnel.json)记录 localhost 限制及监听归属；[最新入口只读记录](admin-password-evidence/private-entry-check.json)在 `2026-10-29T15:36:41Z` 记录公网仍旧版、未完成本人首改、web-only 补充未部署。这些是主执行者保存的时间截点，本代理未重新连接云端或用户页面，不将其描述为持续监测的当前状态。

尚待完成的发布/现场事项：用户本人设置新密码并核实首次状态结束；为当前补充另行构建、核对实际新包/镜像；按授权进行公网切换并保存实际证据；真实微信、DevTools、真机与小程序发布仍需分别记录。本次没有放行公开固定初始凭据，也不代表已完成公网新版或真实微信验收。未实现的小程序密码、MFA、找回密码不属于本次范围。

## 2026-10-30 追加：实际公网更新与清理复核

复核者仍为非作者 `/root/admin_web_only_review`，Codex / Sol / high。root 将实际发布与收尾记录提交为 `6cdbbb8`，停止写入、测试和构建后，明确交接本报告的单文件续写权。本节更新上述 2026-10-29 的发布状态；此前“尚未本人首改、尚未公网切换”保留为当时的历史截点。

**独立结论：本次网页登录公网更新及私有入口清理的已核对范围 PASS，未发现实质阻塞点。** 运行版本为 `admin-login-5926ad4af008`，与已通过 930 项门控的源码 `5ae2978` 构建对应。本结论不冒称用户本人已在公网完成新密码登录，也不放行 WP7.1 整期、诊所试用或真实微信/真机验收。

### 发布脚本与运行记录

发布前只读检查了[单次发布脚本](admin-password-evidence/publish-web-only.py)、固定受信任 SSH 封装、Compose 配置及构建记录。本代理独立执行纯本地检查：真实 spec 替换后的远端 payload AST、镜像归档 SHA-256、manifest 单镜像/唯一 LoopBase tag、多行合成环境仅替换 release，均通过。脚本只执行 `up -d --no-deps --pull never backend`，没有全局 down、restore、PG 重建或共享代理写入；失败路径保留现场和受限日志，没有自动恢复数据库。

[切换前状态](admin-password-evidence/cutover-before.json)记录用户报告“已设置”后的 `mustChange=false`、身份 ACTIVE、active grant 及修改时间晚于创建。脚本在远端再次检查身份/授权/首改状态；密码哈希指纹只在该远端进程内比较，不打印或传出主机。[切换记录](admin-password-evidence/cutover-release.json)显示 `passwordPreserved=true`、`mustChange=false`。本代理核验这些断言和输出的对应关系，没有连接数据库或使用用户密码。

本代理独立重算构建、切换、容器和静态资源记录，确认：

- [构建记录](admin-password-evidence/web-only-build.json)与切换记录的 sourceCommit、Jar SHA、归档 SHA、tag、imageId 相同；新运行容器 imageId 对应这一构建。构建记录的 `deployed=false` 是打包时截点，实际部署由后续切换记录证明。
- 更新前备份的数据库为 LoopBase，备份 containerId 对应原 PG；[备份权限记录](admin-password-evidence/cutover-backup-permissions.json)为目录 0700、dump 与 manifest 0600。本代理只读取记录，没有下载备份或读取其中数据。
- 从切换前 28 个运行容器到[切换后快照](admin-password-evidence/cutover-public-check.json)，只有 `loopbase-backend-1` 的容器 ID/镜像变化，其余 27 条 name/id/startedAt/status/imageId 完整字典逐项相同，包括 PG、SAP 和当时尚在运行的私有首改候选。
- 新后台仍绑定私有 `172.17.0.1:18090`，部署模式及 AI/通知关闭约束由发布脚本检查；没有公开旧初始凭据或重设用户密码。

### 公网独立检查与证据时间

本代理在 WSL 使用不携带凭据且不跟随重定向的 HTTPS GET，独立检查九个路径：四个既有入口、登录 HTML、admin-login.js、admin-login.css、api.js 和未登录 `/api/me`。九项状态码与响应 SHA-256 均与保存的[实际公网检查](admin-password-evidence/cutover-public-check.json)一致；四份新静态文件的摘要也与当前本地源码一致。未登录 API 返回 401。没有 POST、SSH、数据库查询或用户页面操作。

原名为 routes-before 的采样时间晚于后台启动，经复核已更名为 [post-start 记录](admin-password-evidence/cutover-routes-post-start.json)，保留真实 `checkedAtUtc`，明确不能作为新鲜的切换前基线。四个既有入口状态码改与真正更早的 [15:36Z 记录](admin-password-evidence/private-entry-check.json)比较；当前代理配置 SHA 则与 [WP7.1 归档](wp7-1-evidence/cloud-route-applied.json)的 `afterSha256` 比较。本代理核对该归档早已提交于 `84c821c`（2026-10-29 17:34+08），早于本次切换，且当前摘要、post-start 摘要与归档一致。修正后的来源和时间描述准确，不把两个后置采样称为前后对照，也不声称连续监测。

### 私有入口清理与完成边界

独立重算[清理记录](admin-password-evidence/cutover-cleanup.json)：只从切换后 28 个容器中移除旧 `loopbase-admin-setup`；余下 27 条完整容器记录与公开检查快照逐项相同，包括新后台和 PG。记录还确认临时 runtime 文件已删除、对应隧道已停、本机 18930 无监听。本代理不重新执行清理或访问云端。

清理后本代理另行独立执行两个无凭据 HTTPS GET：正式登录页返回 200、未登录 `/api/me` 返回 401，响应摘要仍与先前公网检查相同。主执行者的[发布记录](2026-10-30-admin-password-public-deployment.md)与已核对证据、旧归档基线及后置采样边界一致。

至此可确认本次已核对的网页登录公网更新和临时入口清理完成；用户本人公网新密码登录仍未由本代理代做。真实微信、DevTools、真机、小程序发布及原 WP7.1 其他外部条件继续分别记录。此处没有重新执行不受影响的共享 PostgreSQL 测试，也没有扩大为整期 GO。
