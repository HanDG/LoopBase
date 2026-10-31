# 平台管理员控制台发布收口

收口日期：2026-10-31（客户端日期）。实际切换记录及首轮公网检查日期：2026-10-30。代码提交 `bba3b5810521f7470b2c4e0e49e4bb47bc4cb6a5`，依据[本地实现与验收](2026-10-30-platform-admin-console.md)。

## 实际发布

- 已沿用既有授权，只重建 `/opt/loopbase` 自有后台，不改共享代理或其他项目。
- 镜像 `loopbase-backend:admin-console-94652e300f66`；jar SHA256 `94652e300f665b5efaa321bf13487c70ec8f4bbf5d31f2ffada7f3510536c199`。全部编译 class 与静态文件在构建时逐字节核对，见[构建记录](admin-console-evidence/build.json)。
- 发布前已备份，dump 为 `/var/backups/loopbase/backup-20261030T050905Z-3280f7db.dump`，159233 字节，固定 PostgreSQL 容器归属验证通过。无恢复覆盖、删库或删卷。
- 原管理员密码只在远端内部比较哈希指纹，结果不变；`must_change=false`。未读取、代设或使用本人真实密码登录。更新不要求重新设置密码。
- PostgreSQL 容器保持原 ID；后台沿用 `172.17.0.1:18090` 私有绑定、非 root、只读文件系统；通知调度与 AI 仍关闭。见[切换记录](admin-console-evidence/cloud-release.json)。

## 公网与邻接服务

[公网核验记录](admin-console-evidence/public-check.json)确认：登录页、工作台、账号、租户、记录页面及新脚本样式均 HTTP 200、字节与源码一致；匿名管理 API 返回 401。四个既有入口 `/`、`/shopcove`、`/suiteshift`、`/visionflow` 状态保持；除后台外其余 26 个容器完整元数据逐项一致，代理配置摘要不变。

独立非作者代理 `admin_web_only_review` 在收口阶段再次只读核对构建、切换、公网和切换前记录，核对提交/镜像/摘要字段、备份归属及原密码保留标志；另实际执行严格 5 次匿名 HTTPS GET，登录页、工作台、新 JS/CSS 为 200 且内容匹配，账号 API 为 401。结论：**有界发布复核 PASS**，见[独立报告续篇](2026-10-30-platform-admin-console-independent-review.md)。

浏览器已打开[正式登录入口](https://techspacex.tech/loopbase/login.html)，保存[公开页面证据](admin-console-evidence/public-login.png)，未替本人登录。后台登录后进入工作台，可从右上角“账号与安全”改密；真实新密码仍由本人输入和提交。

## 保留边界

本地完整 942 项、29 个 PG 集成类及 10 个 Node 脚本通过，沿用已核实的运行证据，未因收口重复执行。真实公众号发送、真实 LLM、真实管理员浏览器改密、诊所老板/客户微信及其他 WP7.1 外部项不由本次放行。

收口时 WSL 返回 `Wsl/Service/0x8007274c`，尚未启动 Python，故独立复核改用 Windows 只读核对及匿名 HTTPS；没有重新读取 WSL `/tmp` 构建归档计算摘要，也未重跑后端测试。此前发布脚本的实际镜像、密码保留断言及执行记录作为云端依据，匿名 GET 只证明公网资源与鉴权边界，不充作本人登录或重新访问云数据库。

同一 WSL 故障导致本地隔离测试进程清理未能执行，存活状态未核实；不重启整个 WSL、不触及其他项目进程，见[清理状态](admin-console-evidence/local-cleanup.json)。该临时服务原仅绑定本机 127.0.0.1，使用人工虚构库，不影响已经发布的云端后台。
