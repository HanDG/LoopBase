# 平台管理员密码登录实施与验收

日期：2026-10-29；起点 `d89114a`，本任务主代理为唯一实现/写入者，Codex 执行、模型未指定。范围见[补充计划](../docs/superpowers/plans/2026-10-29-platform-admin-password-login.md)。用户确认用户名 `admin`、初始密码 `123456`、首次必须修改，随后选择“私有入口本人设置新密码”。不公开固定初始凭据，不代替用户设置正式新密码。

## 实现

- V13 新增 `platform_admin_password`，密码为随机盐 PBKDF2-HMAC-SHA256 600000 次哈希；账号绑定已存在的身份和平台授权，初始化不创建授权。已有账号不因配置、重启、换号重置。
- 新登录接口首次仅返回改密状态，无会话；首次改密接口重新校验原密码、首次状态及当前权限，原子保存新哈希并签发既有 PC 会话。账号连续失败 5 次锁 15 分钟，失败次数提交数据库。
- 账号密码登录页、首次改密页、密码显隐、错误/提交反馈、桌面与窄屏布局。表单显式 POST，脚本失效不能把密码提交进 URL；异步回包按流程代次与 token 归属隔离。
- 旧微信确认后端保留兼容，不要求新入口绑定小程序。小程序和诊所业务权限未改变。注册、找回密码、自助再次改密及 MFA 不在本次范围。

## 实际验证

| 项目 | 结果与证据 |
|---|---|
| WSL 完整后端门控 | **927 测试 / 39 报告 / 28 具体 IT，失败/错误/跳过均 0**。[结果](admin-password-evidence/backend-final-reports.json)、[门控末段](admin-password-evidence/backend-final.log)，完整原始日志本机 `/tmp/admin-password-final.log`。含新账号 HTTP 用例 12 条。 |
| 新页面 | WSL `node notes/admin-password-evidence/login-flow-check.cjs`，7 组流程/所有权/重复提交/返回/错误检查及两表单 POST 断言通过。[脚本](admin-password-evidence/login-flow-check.cjs)、[输出](admin-password-evidence/login-flow.log)。 |
| 兼容页面封装 | WSL 既有 `notes/t7-evidence/t7-pc-poll-check.js` 全组及 `notes/wp7-1-evidence/pc-prefix-check.cjs` 4 项通过。前者证明保留的旧脚本，不冒充新版浏览器证据。 |
| 浏览器实际点击 | 隔离人工库 `loopbase_admin_ui_20261029_2230`、18929 测试 JVM，未读取本机真实 env、外发全部关闭。错误密码反馈、初始密码进入首改、返回清空密码、390/320 无横向溢出已实操；正式新密码未由代理在 UI 中填写。[桌面](admin-password-evidence/login-desktop.png)、[首改](admin-password-evidence/first-change-desktop.png)、[窄屏](admin-password-evidence/login-mobile.png)。 |
| 私有发布脚本自检 | WSL `python3 notes/admin-password-evidence/private-release-check.py`：最终远端 payload 语法、6 条正常转发规则/4 条旁路拒绝、无端口发布与固定数据源检查通过。仅脚本自检，不冒充云执行。 |

执行细节：Windows 检查/浏览器；后端、数据库、脚本统一 WSL Ubuntu-Hermes。启动初期 WSL 新命令超时，用户恢复后重启本项目既有 PG。`backend-pg-tests.sh` 的 CRLF 通过同目录临时去 CR 副本运行，完成后删除，未修改正式脚本。首轮全量 926 项有 5 个旧迁移次数断言失败，均随 V13 同步（简报表数 34→35）；最终 927 项完整重跑通过。测试生成的六份历史 HTTP 导出恢复原版，不覆盖旧验收证据。

## 独立复审修复

非作者 `/root/admin_password_review`，Codex / Astra / xhigh，只读复审（初次用量不足，恢复后实际执行）。

1. 首次初始化在等待身份锁期间若发生换号，原实现仍可能为旧定位身份创建凭据。新增真实 `pg_blocking_pids` 屏障，修复前 **预期 401 / 实际 200**；[红例](admin-password-evidence/bootstrap-lock-red.log)。仅首次创建分支锁后重读核对手机号，最终用例通过；已有凭据换号不受影响。
2. 两密码表单默认 GET 的脚本失效分支，改为显式 POST/action；新增静态反例。独立代理在内存移除 POST 后断言失败；移除 owns 后迟到回包反例也失败。
3. 撤权交错测试从“等待 200ms”改为观察 PostgreSQL 实际阻塞，避免超时假证据。
4. 私有候选不使用 Docker localhost published-port（目标 Docker 25），改为无端口发布、SSH 直连本项目内部候选 IP；精确核验数据源/PG/网络/转发规则。远端 Python 模板改 raw 字符串并作实际 AST/正反例自检。

独立代理已核对应用本地 PASS；正式落盘结论及私有执行证据待后续归档。

## 发布边界

已准备[私有候选脚本](admin-password-evidence/prepare-private-release.py)及受信任 SSH 本机隧道；本记录建立时尚未执行云变更。发布顺序为备份本项目 PG → 无公开端口候选 → 本机隧道与本人首改 → 核实首次状态已结束 → 替换原公网 LoopBase 后台。旧公网服务、SAP、共享代理和 PG 容器保持运行。不把私有候选或新表迁移称为公网新版完成。

### 私有入口实际就绪与同日新增网页范围

- 实现首批提交 `00bb180`。目标库完成受限备份后，私有候选 `admin-login-87e7f2f378c6` 启动，V12→V13，候选无 published ports，只有本项目网络；完整 FORWARD/DOCKER-USER/DOCKER 规则按预期通过。所有原运行容器的 ID/启动时间/状态保持，包括原公网 LoopBase、PG 与 SAP。[实际候选](admin-password-evidence/private-candidate.json)。
- 首次准备在最终 payload AST 检查处发现 `TAG` 误替换 `DOCKER-ISOLATION-STAGE`，当时只新增受限应用归档/备份，未启动候选、数据库仍 V12；改用唯一占位符并让自检执行真实替换链后重试成功。没有覆盖未知目录，重试须匹配已有 Jar/归档摘要且未建立 runtime 文件。
- SSH 绑定本机 `127.0.0.1:18930`，核验 SSH 子进程与 sshpass 父进程归属、监听、隧道页面摘要及 Windows HTTP 200。浏览器真实进入“设置你的登录密码”后交用户本人填写，代理不读取或填写新密码。[隧道](admin-password-evidence/private-tunnel.json)、[实际首改页](admin-password-evidence/private-first-change.png)。SSH 子进程另建进程组，最初“进程组相同”的检查被拒，改为核对实际父子归属后才交付链接。
- 用户新增确认“本期平台管理只用网页”。已移除小程序管理员入口和页面注册，后端默认禁止 MINIAPP 管理员签发/续期/旧确认及租户返回提权，保留本人原有诊所角色。两条新 HTTP 反例修复前真实失败（新绑定错误取得 PA，旧 PA 仍可访问），当前 14 条账号用例全部通过。
- 当前旧身份 IT 显式 local 兼容模式、新账号 IT 明确关闭，生产开启兼容开关会在数据源/迁移前失败。新增部署保护参数测试、导航静态检查；补充后的完整门控正在重跑。非作者 Sol/high 已独立复核补充限制与私有记录，无新增阻塞；主实现 Astra/xhigh 的 927 项本地 PASS 保留，未冒称 Astra 重审了后补限制（其后用量不可用）。
- **私有候选是新增 web-only 限制之前的首改专用版本**；其执行记录不能证明后补限制已上云。公网仍旧版，必须在本人首改结束、当前补充完成测试/新包核对后单独切换并留证。此前 927 结果与新门控分别归档，不能混用。

补充最终门控：**930 项 / 39 报告 / 28 具体 IT，失败/错误/跳过均 0**，其中当前 web-only 配置的账号用例 14 条、RuntimeSafety 14 条（含非 local 禁止恢复旧管理员小程序能力）；[逐类报告](admin-password-evidence/web-only-final-reports.json)、[实际门控](admin-password-evidence/web-only-final.log)、[两项修复前失败](admin-password-evidence/web-only-red.log)、[当前小程序导航自检](admin-password-evidence/web-only-miniapp-check.log)。完整原始日志本机 `/tmp/admin-web-only-final.log`。旧身份契约仅在显式 local 兼容配置下验证，不能冒充当前 web-only 规则；当前规则另由上述 14 条 HTTP 用例及启动保护验证。未重做真实微信/真机或发布小程序。

最新私有入口只读校验见[结果](admin-password-evidence/private-entry-check.json)：原四个域名入口保持既有状态码，公网 LoopBase 仍旧登录页/API 401；首改状态未完成，不读取密码。私有隧道的 Windows 监听也实测仅 `127.0.0.1:18930`。当前不能报告公网新版完成。

### 本地交付收口

- 补充实现提交 `5ae2978`；Sol/high 独立报告提交 `9ab5159`，[正式报告](2026-10-29-admin-password-independent-review.md)明确本地 PASS、930 项逐类证据一致及未放行公网的边界。
- 当前 web-only 版本已另行构建为 `admin-login-5926ad4af008`，Jar SHA、镜像/归档摘要及源码提交见[新构建记录](admin-password-evidence/web-only-build.json)。核对 Jar 的默认配置为 false，SessionService/BindingService/RuntimeSafety 的字节与最终已测 class 一致；无测试夹具或 env。此包仅本机构建，尚未上传/运行或替换旧私有候选。
- 最后只读查询仍为 `admin|t`，本人首改未完成；Windows 本机私有入口仍 HTTP 200。已把实际首改页交给用户，不查看密码、不代填。下一步由用户在该页设置新密码，随后只读确认状态为 false，再使用新包更新自有公网后台并核对其他服务不变。不能将“本地完成＋私有入口就绪”称为公网登录新版完成。
- 原管理员微信确认不再是本期要求，老板/客户真实微信、诊所试用及原 WP7.1 外部边界仍独立保留。未重做真机、未发布小程序、不push；临时本机人工 UI JVM 与静态服务器已停止，必要的私有 SSH 隧道和云候选保留供本人设密。

### 2026-10-30 本人设密后正式切换

用户已完成首次设密，云只读状态核实为 false。当前5926新包已替换公网后台，密码保持，公网页面/静态字节/API401与其他服务连续性核验通过；一次性私有候选及隧道已关闭。此前的“尚未切换/待本人设密”段落为历史截点，当前状态以[实际发布记录](2026-10-30-admin-password-public-deployment.md)为准。未读取或代用本人密码，不把公网匿名验证冒充本人认证登录实录。
