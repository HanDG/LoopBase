# LoopBase 单机隔离部署

2026-11-30 小诊所实施分支：新增家属联系人、独立回访、草稿确认与逐客户访问，迁移到 V17；本轮只做本地开发验证，未再次连接或更新服务器。发布、恢复及真实微信前置项以[本次联调准备](../docs/superpowers/plans/2026-11-30-small-clinic-release-readiness.md)为准。以下既有部署记录保留为历史截点。Compose 继续关闭真实消息、调度和模型，本地文字整理另明确配置为 `local`，不外发数据。

2026-10-30 更新：用户本人在私有入口完成首改后，正式 `/loopbase/login.html` 已切换为 `admin` 账号密码登录，当前发布 `admin-login-5926ad4af008`。平台管理仅限网页，小程序管理员能力默认关闭且非local不可恢复；诊所/客户的微信入口边界独立保留。仅重建自有backend，PG/SAP/代理不变，临时候选与隧道已关闭。完整版本、备份、HTTPS及前后核对见[本次发布记录](../notes/2026-10-30-admin-password-public-deployment.md)。下文2026-10-29状态为原部署截点，不代表仍待本人首改。

2026-10-29实际状态：本地独立验收通过后，已部署隔离基础后台到`https://techspacex.tech/loopbase/`。本次实际私有绑定`172.17.0.1:18090`（下面127.0.0.1为Compose默认）；PG无公开端口，通知/调度/AI关闭。原有容器/入口前后核对不变、NPM单条规则已持久化，已有一次受限备份；没有定时/离机备份，没有真实角色/客户/公众号/试用放行。命令、版本及完整边界见[部署记录](../notes/2026-10-29-wp7-1-cloud-deployment.md)。

持久化NPM增量使用本目录 `npm_route.py`（与 `nginx_route.py` 一起放到本项目目录），运行参数为 `--expected-file-sha256`、`--expected-advanced-sha256`，两者取部署前只读核验。该脚本固定只操作目标域名记录2，先保存受限备份，再事务更新其advanced_config、原子替换生成配置、检查语法并reload。摘要不符/已有本条路由/备份目录已存在即拒绝；语法或reload失败只撤回本次精确增量，若发现并发修改则停止，保留现场供核对。调用前必须完成独立实现验收与后端健康核验；脚本通过本地夹具不等于已在云端执行。

按 WP7.1 已审方案：独立 `/opt/loopbase`、Compose项目 `loopbase`、私有PG与命名卷、仅监听127.0.0.1:18090。不执行SAP项目脚本，不重建或接入其容器/卷/网络，不调用全局prune/down。部署前实际查项目/端口/路径占用，核对既有SSH主机记录和资源余量。当前公网HTTPS/真实角色入口未齐，不对客户开放。

2026-10-29用户明确批准 `https://techspacex.tech/loopbase/`，保留该域名首页及既有三个路由。当前80/443由既有Nginx Proxy Manager使用，LoopBase不会占用它们。接通该容器时，须先实测宿主Docker网桥`172.17.0.1`，仅将本项目18090绑定到该私有接口（`LOOPBASE_BIND_IP=172.17.0.1`），不绑定0.0.0.0或公网IP，不将代理接入LoopBase网络。该选项是已授权共享代理访问独立后台所需的连接调整；需同时确认原回环地址的访问限制与实际Docker规则，不能仅凭变量名称为安全。

`nginx_route.py`只生成新增的单条LoopBase location及无尾斜线跳转，不覆盖既有location。应用前备份原文件并校对原hash未变化、核对唯一目标域名，临时配置先过`nginx -t`，只执行该代理的配置reload，不重启其他服务；失败只撤回本条改动并重新验证原配置，不能删库/删卷回退。必须实际核对域名原首页、既有路由与其他容器身份/启动时间保持，API前缀返回预期401及静态登录页子路径。NPM以后重新生成配置可能覆盖手工增量：部署记录须明确保留本条规则的方法，在管理配置中持久化并验证，不把一次文件reload称为永久配置。

在WSL构建已测试/已验收的提交。将当前打包jar仅复制为私有暂存目录的 `app.jar`，与本目录Dockerfile一起构建 `loopbase-backend:<commit>`；记录镜像摘要，不把整个仓库、env或证据打进镜像。打包镜像后只上传本项目路径，配置另行用受限文件注入，不放命令参数或日志。

Compose启动需受限env文件中的 LOOPBASE_RELEASE、LOOPBASE_DB_PASSWORD、LOOPBASE_WECHAT_APPID、LOOPBASE_WECHAT_SECRET；初次bootstrap另按用户提供的LOOPBASE_BOOTSTRAP_PHONE进行一次性初始化。只读取所需本地配置，不复制LLM Key/其他项目env。不得运行会回显解析后密钥的 `docker compose config` 到证据。以 `config --quiet` 做语法检查。

配置保护在Flyway/数据源实例化前拒绝fake、混合profile和缺失配置。通知/调度/AI默认关闭，启动成功不证明真实发送/授权或可试用。应用内部只提供原有受保护接口；启动核验 `GET /api/me` 应返回401及既有unauthorized错误，并核对数据库Flyway版本。健康/迁移失败退出非零，保留新项目诊断，不报告成功或自动回滚数据库。

发布时只 `up -d` 本项目，不先down共享服务；云主机前后比较其他项目的容器ID/启动时间/运行状态和原监听端口，异常即停止进一步变更。版本化保存旧包和迁移前备份；旧包必须兼容当前schema才能回切，不自动restore覆盖真实库。首次部署没有旧LoopBase服务，不以SAP作为回滚目标。

备份放独立受限路径，离机副本/频率/保留/责任另落实。恢复先在全新隔离库验证、关闭调度和外发、核对全部表/序列和截点后外部结果，再按维护流程使恢复会话失效；不复活旧消息或重置AI费用。未具备这些条件不能声明完整WP7.1或生产GO。

## 真实小程序候选（账号未就绪时仅本地准备）

在WSL运行 `node scripts/loopbase-miniapp-build.cjs NEW_OUTPUT_DIR APPID SCENE [SCENE...]`，输出必须是不存在的新目录；显式提供已选定的AppID及服务端登记scene，不从旧工程自动继承账号。脚本复制小程序并固定批准HTTPS、开启域名校验、清除模拟入口/夹具和私有工程配置；原开发工程不变。manifest记录源码提交与逐文件摘要、产物摘要、AppID摘要及入口路径；本地有未提交改动时须以源码摘要识别，不能仅凭HEAD声称构建来自该提交。

独立校验命令为 `node scripts/loopbase-release-check.cjs CONFIG_JS PROJECT_JSON EXPECTED_APPID`。格式和一致性检查不能证明AppID归属、scene实际登记、平台权限或域名后台配置。当前生成器始终标记账号未验证、未上传、未真机通过；人工虚构AppID只能做本地检查，禁止上传。正式账号就绪前不生成可放行结论，不修改《随手记》或服务号配置。

`loopbase.member.phone-authorization-enabled` 默认false，Compose也明确关闭；当前真实provider尚未实现，设true在数据源/迁移前拒绝启动。只读“不可用”与显式local的FAKE夹具分别验证，无手填号码回退。G0官方协议/关联策略和账号权限未齐不接真实手机号外呼；认证、真实商户/客户及真机、公众号发送继续单列外部未就绪。
