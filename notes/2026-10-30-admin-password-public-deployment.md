# 平台管理员网页登录：公网更新完成

日期：2026-10-30。范围：用户本人完成私有首次改密后，更新已授权 LoopBase 后台，保持原 SAP、PostgreSQL 与共享代理。主执行者为 root，Codex 执行、模型未指定；独立复核为非作者 Sol/high。原本地实现/930 项门控见[任务记录](2026-10-29-admin-password-login.md)，独立报告见[报告](2026-10-29-admin-password-independent-review.md)。本次没有修改产品源码，也没有重复执行不受影响的后端全套测试。

正式入口：[平台登录](https://techspacex.tech/loopbase/login.html)。用户名 `admin`，使用用户本人刚设置的新密码。平台管理仅限网页；部署包默认关闭管理员小程序能力，非 local 不允许开启旧兼容路径。诊所/客户小程序不因此改为账号密码登录。

## 实际执行与核验

| 项目 | 实际结果 |
|---|---|
| 本人设密前置 | 用户明确回复“已设置”；[切换前只读核验](admin-password-evidence/cutover-before.json)确认 `mustChange=false`、身份 ACTIVE、管理授权在位、修改时间晚于创建。未读取明文密码。 |
| 部署版本 | `admin-login-5926ad4af008`；源码 `5ae2978`，Jar SHA `5926ad4af00811fd71022b3782e26f41a32f6ed18a90df9ebdd87a96e111c5be`。运行镜像与[已测构建](admin-password-evidence/web-only-build.json)一致。[切换结果](admin-password-evidence/cutover-release.json)。 |
| 备份 | 更新前新做本项目 PG dump，留在云 `/var/backups/loopbase`；未下载数据库。目录0700、dump/manifest0600已实查。[权限](admin-password-evidence/cutover-backup-permissions.json)。 |
| 操作范围 | 仅加载单个 LoopBase 应用 tag；原 env 只替换 release，再执行 `up -d --no-deps --pull never backend`。不升级/重建 PG，不运行 down、prune 或恢复，不修改共享代理。监听仍为私有 `172.17.0.1:18090`；deployment/real，AI与通知外发仍关闭。 |
| 密码保持 | 发布前后仅在远端进程内部比较密码哈希指纹，结果一致，首次改密状态仍 false；哈希及指纹均未传出主机。没有重置或代设密码。 |
| HTTPS实际检查 | 登录HTML、admin-login.js、admin-login.css、api.js均200，响应原始字节与当前源码相同；未登录 `/api/me` 为401/unauthorized。实际浏览器已打开公网页面，账号和密码表单正常。[结果](admin-password-evidence/cutover-public-check.json)、[截图](admin-password-evidence/public-login-2026-10-30.png)。截图中密码保持遮蔽，未读取或提交用户密码。 |
| 其他服务 | 切换前后28个容器中仅后台被替换，其余27条完整name/ID/启动时间/状态/镜像逐项一致，包含PG、SAP及首改临时候选。独立复核另发9次无凭据TLS GET，状态和摘要相同。 |
| 入口/代理证据边界 | 四个旧入口码与真正切换前的[旧采样](admin-password-evidence/private-entry-check.json)一致：200/302/200/301。代理当前摘要与更早WP7.1归档 `cloud-route-applied.json.afterSha256` 一致。`cutover-routes-post-start.json`实际采样晚于后台启动，明确只是后置采样，不能把文件名或两个后置采样冒充新鲜的切换前证据，也不声称连续监测。 |

## 私有入口收尾

核对候选固定ID/镜像/项目/无端口后，仅停止并移除旧 `loopbase-admin-setup`，删除它的临时0600 runtime文件；本机仅终止已核对命令归属的SSH隧道，WSL 18930不再监听。[清理记录](admin-password-evidence/cutover-cleanup.json)确认其余全部容器仍逐项相同；清理后正式登录页200/API401复核通过。保留原包和备份供维护，不自动回退到旧权限策略。

当前网页登录发布已完成。用户本人在公网使用新密码的登录没有由代理代做；真实老板/客户微信、真机、小程序发布、诊所试用及原 WP7.1 其他外部条件仍独立记录，不据此宣告整期或试用 GO。

独立收口：非作者 Sol/high 续篇提交 `f0b8ce5`，核对本次发布、清理与权限记录范围 PASS；独立重算全部保留容器记录、核对备份权限，并另做清理后登录200/API401两次无凭据TLS GET。完整结论及未执行边界见[独立报告续篇](2026-10-29-admin-password-independent-review.md)。
