# WP7.1 本地验收与隔离后台部署记录

日期：2026-10-29。**本地就绪子范围独立PASS；已授权的隔离基础后台部署及目标验证完成。完整WP7.1、真实角色开放、诊所试用和生产GO仍未放行。** 用户授权使用指定云主机凭据，并明确批准`https://techspacex.tech/loopbase/`单路由；未重复索取一般部署许可。

## 1. 审查及版本

- 实现起点`300e7a3`，原生/完整恢复冻结`08e4c06`。全新非作者Astra/xhigh首轮报告`7582ca9`发现NPM回退P2及发布origin检查P3；修复`1b82483`，原反例红→绿。独立定向复核`bfb1e21`闭合两项及恢复诊断，**剩余实质P1/P2/P3为0**。[独立报告](2026-10-29-wp7-1-implementation-independent-review.md)明确可按既有授权执行隔离后台部署。
- [24组/需求21行交接](2026-10-29-wp7-1-implementation-handoff.md)区分本轮原生、R1–R9复用及外部未齐。作者最终完整后端915项/38报告/27具体IT，0失败错误跳过；独立另跑27项及C02 30s/61s探针，不与915混加。后续修复只改部署/发布检查，未改Java/产品小程序，无需重跑整套或GUI。
- Native O/D/M实操、原op断回包/进程恢复及完整人工数据隔离恢复已完成；原生390×753，未测320/真机。76个源/配置文件、195个生产class和当前jar逐项匹配，原生源后端已停。
- 云端镜像`loopbase-backend:wp71-1ef450f7f6a2`，Jar SHA256 `1ef450f7f6a2285483906bb3d3b01af01e08c1f2d4c8f50b6fa985ea2f23fec2`，image ID见[部署摘要](wp7-1-evidence/cloud-deployment-summary.json)。构建时`release-manifest.deployed=false`是历史截点；实际云结果以本记录和cloud-*为准。

## 2. 实际部署与验证

| 项目 | 执行及证据 |
|---|---|
| 立即预检 | [before](wp7-1-evidence/cloud-before-deployment.json)：路径/18090/LoopBase资源未占用，资源余量足够；既有NPM记录2/生成文件摘要与已审基线一致，nginx语法及原HTTPS入口正常。固定SSH目标、严格既有known_hosts。 |
| 传输 | [upload](wp7-1-evidence/cloud-upload.json)：仅已审应用镜像，压缩包115961447字节，接收摘要一致；只新增`/opt/loopbase`及其版本目录。PG复用云主机既有PostgreSQL16镜像，不拉取/重打共享标签、不触碰SAP镜像。 |
| 配置 | 仅注入本项目DB随机密码、微信必要配置、用户指定的一次性bootstrap手机号及镜像/私有绑定；远端env0600，目录0700；值不入报告、argv或Git，不转移LLM Key。脚本摘要见[deployed sources](wp7-1-evidence/cloud-deployed-sources.json)。 |
| 启动 | [startup](wp7-1-evidence/cloud-startup.json)：独立Compose项目`loopbase`，仅`up -d --pull never`，没有down/prune、共享网络接入或旧服务重建。应用和PG仅在`loopbase_default`；PG不发布端口，应用只绑定已核验私有网桥172.17.0.1:18090。 |
| 目标健康 | [health](wp7-1-evidence/cloud-health.json)：未登录`GET /api/me`为401/unauthorized，私有登录页200，Flyway V12/34业务表。deployment/real身份模式，通知/调度/AI关闭，应用用户10001、只读根文件系统；没有人工客户夹具。 |
| 初始化 | 首位平台管理员只执行一次bootstrap，数据库活动grant=1。未用fixture模拟真实登录，没有创建诊所/客户业务资料或冒充老板诊所角色验收；平台管理员不自动等于诊所OWNER。 |
| 目标备份 | [backup](wp7-1-evidence/cloud-backup.json)：部署后手动备份155991字节，目录0700、dump/manifest0600，非空与摘要核对。含实际初始化资料的dump只留云端`/var/backups/loopbase`，不下载/入Git。 |
| 单条路由 | [applied](wp7-1-evidence/cloud-route-applied.json)：先核对既有服务不变，再执行已审`npm_route.py`，对唯一记录2持久更新advanced_config及生成文件，受限备份原值，nginx语法及reload成功；没有改其他代理记录。 |
| HTTPS与影响 | [after](wp7-1-evidence/cloud-after-deployment.json)：TLS验证开启；`/loopbase`308，`/loopbase/`302，`/loopbase/login.html`200，`/loopbase/api/me`401；线上`api.js`逐字匹配已审源码。全部26个既有容器（含8个SAP前缀容器，原有状态照旧）ID/StartedAt/status一致；原首页及`/shopcove`、`/suiteshift`、`/visionflow`状态码均与before一致。 |
| 持久化核对 | 生成文件去掉唯一LoopBase块后等于备份原文；NPM记录2等于备份advanced_config加同一块。NPM容器未重启，既有路由保留。共享PG镜像标签及运行中原容器未改变。 |

本期实际命令骨架（WSL经固定SSH传输器执行，敏感输入走stdin，不示例凭据）：

```bash
docker compose --env-file /opt/loopbase/loopbase.env -p loopbase -f /opt/loopbase/compose.yml config --quiet
docker compose --env-file /opt/loopbase/loopbase.env -p loopbase -f /opt/loopbase/compose.yml up -d --pull never
python3 /opt/loopbase/loopbase-backup.py backup --container loopbase-postgres-1 --database loopbase --directory /var/backups/loopbase
python3 /opt/loopbase/npm_route.py --expected-file-sha256 <fresh-verified-sha256> --expected-advanced-sha256 <fresh-verified-sha256>
curl --silent --show-error --output /dev/null --write-out '%{http_code}' https://techspacex.tech/loopbase/login.html
```

首次bootstrap在路由开放前通过私有接口执行，响应仅在内存核对，未输出手机号。它是一次性动作，不能把本段作为重跑bootstrap指令。部署/镜像日志保留在本项目受限目录，不导出其他服务环境。所有目标检查成功，无回退动作发生；失败回退路径的隔离反例/复核证据保留，未对源库做restore或删卷。

## 3. 当前开放边界与剩余前置

- 当前只完成基础后台部署。真实老板微信登录/绑定/诊所角色、客户手机号授权及真机未验；服务号尚未认证，真实通知适配未就绪，未验公众号真实送达。链接可达不代表真实角色业务已放行。
- 系统未接入真实客户，不新增LLM调用；AI和通知调度继续关闭。诊所开放时间/模板认可、人工联系责任仍待现场确认，不能把人工验收样例当作诊所设置。
- 已有一次部署备份及本地全数据新库恢复证明；**尚无定时备份、离机副本与频率/保留/负责人确认**，不能称主机级灾难恢复就绪。云源库未被覆盖恢复。
- WP7.2两周观察仅有空模板，尚未开始；不以915测试/页面可达代表经营效果。未上传小程序、未push远端、未改SAP项目资源及旧任务checkbox/dashboard。

后续先补真实入口/角色与现场前置，再对拟开放角色单独验收并决定试用；本记录不替用户作该决定。

## 4. 最终独立云证据复核

原非作者Astra/xhigh有界复核提交`52702be`，结论：**本地PASS＋已授权隔离基础后台目标证据通过，新增实质P1/P2/P3为0**。见[独立报告第7节](2026-10-29-wp7-1-implementation-independent-review.md)及[independent cloud结果](wp7-1-evidence/independent-cloud-check.json)。逐项核对26旧容器/8个SAP记录相同、只新增2个LoopBase，原4入口状态与脚本/镜像/健康/备份链匹配；另独立执行3次有效TLS公开GET，登录页200且字节同、未登录API401/unauthorized、api.js与源码及线上摘要同。

审查者没有SSH、POST、真实登录、数据库/备份重做或GUI；这些仍是作者实际执行证据，未冒称独立重做。外部真实入口/现场及定时/离机备份责任边界保持，本次不据此开启完整WP7.1或试用/生产。独立者提交后已停止写入与检查，根仅同步本最终归档，不改产品。
