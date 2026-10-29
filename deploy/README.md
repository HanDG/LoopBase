# LoopBase 单机隔离部署

持久化NPM增量使用本目录 `npm_route.py`（与 `nginx_route.py` 一起放到本项目目录），运行参数为 `--expected-file-sha256`、`--expected-advanced-sha256`，两者取部署前只读核验。该脚本固定只操作目标域名记录2，先保存受限备份，再事务更新其advanced_config、原子替换生成配置、检查语法并reload。摘要不符/已有本条路由/备份目录已存在即拒绝；语法或reload失败只撤回本次精确增量，若发现并发修改则停止，保留现场供核对。调用前必须完成独立实现验收与后端健康核验；脚本通过本地夹具不等于已在云端执行。

按 WP7.1 已审方案：独立 `/opt/loopbase`、Compose项目 `loopbase`、私有PG与命名卷、仅监听127.0.0.1:18090。不执行SAP项目脚本，不重建或接入其容器/卷/网络，不调用全局prune/down。部署前实际查项目/端口/路径占用，核对既有SSH主机记录和资源余量。当前公网HTTPS/真实角色入口未齐，不对客户开放。

2026-10-29用户明确批准 `https://techspacex.tech/loopbase/`，保留该域名首页及既有三个路由。当前80/443由既有Nginx Proxy Manager使用，LoopBase不会占用它们。接通该容器时，须先实测宿主Docker网桥`172.17.0.1`，仅将本项目18090绑定到该私有接口（`LOOPBASE_BIND_IP=172.17.0.1`），不绑定0.0.0.0或公网IP，不将代理接入LoopBase网络。该选项是已授权共享代理访问独立后台所需的连接调整；需同时确认原回环地址的访问限制与实际Docker规则，不能仅凭变量名称为安全。

`nginx_route.py`只生成新增的单条LoopBase location及无尾斜线跳转，不覆盖既有location。应用前备份原文件并校对原hash未变化、核对唯一目标域名，临时配置先过`nginx -t`，只执行该代理的配置reload，不重启其他服务；失败只撤回本条改动并重新验证原配置，不能删库/删卷回退。必须实际核对域名原首页、既有路由与其他容器身份/启动时间保持，API前缀返回预期401及静态登录页子路径。NPM以后重新生成配置可能覆盖手工增量：部署记录须明确保留本条规则的方法，在管理配置中持久化并验证，不把一次文件reload称为永久配置。

在WSL构建已测试/已验收的提交。将当前打包jar仅复制为私有暂存目录的 `app.jar`，与本目录Dockerfile一起构建 `loopbase-backend:<commit>`；记录镜像摘要，不把整个仓库、env或证据打进镜像。打包镜像后只上传本项目路径，配置另行用受限文件注入，不放命令参数或日志。

Compose启动需受限env文件中的 LOOPBASE_RELEASE、LOOPBASE_DB_PASSWORD、LOOPBASE_WECHAT_APPID、LOOPBASE_WECHAT_SECRET；初次bootstrap另按用户提供的LOOPBASE_BOOTSTRAP_PHONE进行一次性初始化。只读取所需本地配置，不复制LLM Key/其他项目env。不得运行会回显解析后密钥的 `docker compose config` 到证据。以 `config --quiet` 做语法检查。

配置保护在Flyway/数据源实例化前拒绝fake、混合profile和缺失配置。通知/调度/AI默认关闭，启动成功不证明真实发送/授权或可试用。应用内部只提供原有受保护接口；启动核验 `GET /api/me` 应返回401及既有unauthorized错误，并核对数据库Flyway版本。健康/迁移失败退出非零，保留新项目诊断，不报告成功或自动回滚数据库。

发布时只 `up -d` 本项目，不先down共享服务；云主机前后比较其他项目的容器ID/启动时间/运行状态和原监听端口，异常即停止进一步变更。版本化保存旧包和迁移前备份；旧包必须兼容当前schema才能回切，不自动restore覆盖真实库。首次部署没有旧LoopBase服务，不以SAP作为回滚目标。

备份放独立受限路径，离机副本/频率/保留/责任另落实。恢复先在全新隔离库验证、关闭调度和外发、核对全部表/序列和截点后外部结果，再按维护流程使恢复会话失效；不复活旧消息或重置AI费用。未具备这些条件不能声明完整WP7.1或生产GO。
