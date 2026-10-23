# WP3.2 实施与本地验收证据

归档日期：2026-10-24。起点 `cabc023`，实施依据为已独立通过的[子计划 v0.2](../../docs/superpowers/plans/2026-10-23-dental-member-home.md)。根 Codex 为唯一实现及证据写入者；作者自测及实现提交 `16157b0` 后，全新非作者 Astra/xhigh 已给出**独立本地 Task PASS，无实质缺陷**，见[独立报告及复跑日志](../2026-10-24-wp3-2-independent-acceptance.md)。这里不是生产 GO。原始测试、CLI、截图时间按实际生成时间保留，不为归档日期重写。

## 实现范围

- 新增本人余额、明细列表及详情三个 GET，从有效 MEMBER 源会话及 proof/link 解析本人。继承 identity → tenant → proof → session 锁序，锁后重验、返回前数据库时钟屏障；普通 SELECT 不锁/创建账户。
- SQL 白名单投影八字段；Point/ID 全程十进制字符串。固定安全事项名称，不返回第三方姓名、号码、推荐链、自由原因或内部操作对象；历史补加优先命名，同账户原奖仍可查看。
- 本人首页、奖励/全部变动 Tab、详情/原奖及来源返回、分页、刷新和退出。授权成功的当前 me 接首页，跳转失败仅重读；已有跨诊所资格可从本人入口选择，不把 scene 当账户权限。
- 页面读取捕获 token 与代次，隐藏/退出/切换立即失效并清敏感视图。没有新增 timer、后台轮询或持久业务缓存。
- 新读路由的错误 HTTP 方法原先落全局 500，补通用 405 翻译。未修改旧员工 Point 鉴权、白名单、V1–V6、依赖或账本写入。旧 WP2.2 harness 仅补 `redirectTo` mock，原历史验收证据保留。
- 未实现兑换申请/兑现、通知、预约、统计或诊疗信息。

## WSL 自动验证

运行环境：Ubuntu-Hermes，`/mnt/d/Project/LoopBase`，JDK17、Node22.22.2，既有 `loopbase-pg` / 55432；所有 IT 仅 `loopbase_test`，串行运行。

```bash
bash scripts/backend-pg-tests.sh
bash notes/wp3-2-evidence/run-pages.sh
```

| 证据 | 本轮实际结果 |
|---|---|
| [backend-current.log](backend-current.log) | 447 项，0 失败/错误/跳过；20 个具体 IT 全部实际执行，含身份、架构墙、原业务及新增 MemberPointIT。原 360 + 新 87，不叠加各次定向日志 |
| [point-final.log](point-final.log) | MemberPointIT 定向 87 项全部通过；包含参数化及方法内矩阵，不把每个断言另计测试 |
| [pages-current.log](pages-current.log) | 新首页、明细、原入口及 WP2.2 手机号事件/老板管理、资料、员工 Point、T7/T10 全部通过；最后日期展示修改后重跑 |
| [negative-controls.log](negative-controls.log) | 分别移除本人 SQL scope、污染 DTO、移除三处返回前时钟屏障，真实回归均失败，逐次按原字节恢复；随后才跑全量 447 |
| [member-read-unsafe-negative.log](member-read-unsafe-negative.log) | 仅 harness 替换共享 owns 为不安全实现，真实 Page 回归失败；生产源码未因该项改写 |

新增 MemberPointIT 的权限夹具通过真实 fake authorize → enter-clinic HTTP 产生本人会话，不拿手工造的无 proof MEMBER 冒充合法本人。源服务恢复 SHA256：`a43f4f15d5ecc5c62a170c4ecb2a65b7c5253f0788801c0f19487143713e3bcf`。

安全关键交错用真实事务、闩锁及 `pg_blocking_pids` 核对等待：三种本人读 × ADD/DEDUCT/双领取人奖励 × 两序；停止/停诊/换号/解绑/logout/proof 两序；本人兼管理员启用审计两序；并发新增与旧游标；员工开关关闭与已开始读。员工既有普通 MVCC 读取用查询屏障捕获，未伪称其必然阻塞。自然过期覆盖锁前排队和锁后读取期间真实数据库时钟到期，后者明确是服务集成路径，不冒称 HTTP 过滤器未续期。

页面新增 30 个首页及 60 个明细同 token 在途边界组合，含成功/401/500/网络失败；另跑原 WP2.2 12 个同 token 同 scene 原生事件及旧 30 组合。恢复仅当前 GET、已加载页数/Tab/滚动返回、隐藏动作、主页栈收敛都有断言；旧 T7/T10 已排 timer/retry 反例本轮实际运行，无新 timer 不等于省略旧 timer 回归。

## 官方开发者工具实操

使用本机官方 wechatide-skill 0.3.11 / `wechatide.cmd -c Codex`，既有登录门禁通过；正常 tap/input、picker/switch 标准 change 事件及只读页面断言。未用 setData、callMethod、存储注入代替业务入口。没有调用真实微信支付、发送通知或上传发布。

隔离后端：18932，库 `loopbase_wp32_20261023`；源码构建在 `/tmp/loopbase-wp32-build-20261023`，避免覆盖仍运行的 WP2.2 jar。原 WP2.2 PID17436 / 18922 / 旧库未动。正式 fake 身份/诊所/员工角色为显式测试准备，客户由实际接口建档；多出的分页记录由既有老板 API 准备，不算 56 次 UI 表单实操。

| 脚本与原始日志 | 实际通过内容 |
|---|---|
| `native/walk-start.ps1`、[续段日志](native/walk-start-owner-resume.log) | 授权取消、A 关联已有资料、零余额/空列表；老板正常表单发直接奖励20，A 刷新及安全详情 |
| [walk-current.log](native/walk-current.log) | 老板给 B5/A10，A 补加7/关联原奖扣3/历史补加40；A74、两奖励/五变动、原奖、返回 Tab/页数、主页栈收敛 |
| [walk-access.log](native/walk-access.log) | 老板停止（含取消确认）、旧页401/普通重登不恢复、明确恢复再进入；同人 FRONTDESK 保持独立；A 在乙补姓名建独立资料、余额0、选回甲74 |
| [walk-permissions-pagination-resume.log](native/walk-permissions-pagination-resume.log) | 牙医员工默认拒读、老板开启后只读、关闭后重新进入清记录；B 新授权只见本人，大整数余额、真实 50+7 分页、原 Tab57 条返回、大数详情 |
| [walk-read-errors.log](native/walk-read-errors.log) | B 直达 A 条目无内容；回本人首页空栈可达；受控读失败显示“—”，重试真实 GET 恢复当前余额 |
| [final-source.log](native/final-source.log) | 新建最终源码客户窗口、普通重新登录进入 B；最终分钟时间格式及大数详情；两份项目各51文件哈希一致 |
| [restart.log](native/restart.log)、[前](native/snapshot-before.json)/[后](native/snapshot-after.json) | 只重启已核验归属的 WP3.2 PID23961→28767，同 jar 同库，普通新登录回读；14 张业务表行数与完整行哈希逐项相同 |

最终 A74、B9007199254741053；4份客户资料、2个 Point 账户、62条账、63个 Point 操作、3份本人依据/关联。乙客户无 Point 账户。业务指纹含资料/来源历史/授权/关联/角色/开关，排除正常登录会变的 session/member_operation；不把正常登录/续期宣称完全零基础设施写入。

截图已逐张核对关键状态：01空首页、05余额74、06变动、08撤权、10乙诊所0、12大数首页、13大数详情、14越权、15读取失败及17/18最终格式。`native/session.jsonl` 保留官方调用/结果，全部虚构本地数据；不读取 token 存储。只 mock `showModal` 确认/取消与一次 `wx.request` 500，脚本 finally 恢复；其余后端读取/写入真实运行隔离服务。

### 源码与截图阶段

`projects-at-start/source-at-start` 对应首次入口；`projects-at-main-flow/source-at-main-flow` 对应主页栈修复后；`projects-at-permissions/source-at-permissions` 对应导航恢复/隐藏动作/诊所选择已修版本。最后仅 `member-points.js/.wxml` 将原始微秒时间展示为分钟，17/18 截图及 `projects.json/source-manifest.json` 对应最终 51 个运行文件。环境 `config.js`、官方项目配置与仓库不同，属于声明的隔离 fake 配置，未改仓库配置。旧截图不冒充最终格式。

### 工具失败及修复前证据

- HTTP 初次端点404见 `point-api-red.log`；错误方法500见 `point-functional.log`，后者修复后全量通过。
- 分页缓存、主页栈、入口导航失败、隐藏动作的真实 Page 红例分别保留 `page-cursor-red`、`page-home-stack-red`、`entry-navigation-red`、`hidden-actions-red`。`page-cursor-first-control` 是成功对照，不能算红例。
- `point-extended.log` 是测试编译失误，rerun 中凭证状态夹具错误、`point-current` 中查询屏障误拦 OWNER 都仅属测试修正，不冒称产品缺陷。
- 原生首段 helper 将未定义 busy 当成忙而停；续段只修断言。开关选择器不支持 aria 属性组合，改唯一 `switch`；11a保留校准截图。分页续段导航 URL 的 `&` 被 Windows batch 解释而停，后续使用只含 entryId 的合法直接入口补跑；不重播已提交业务写。
- 最后大数首页按字符换行，所有数字可见，未浮点/截断；这是极端 bigint 样例，不把物理截图宽648冒称逻辑648视口。

## 39组追踪与边界

下面是覆盖入口，不将“有一条证据”偷换为每个细项都在真机测过。

| 子计划组 | 自动证据/原生补充 |
|---|---|
| H01–H03 | MemberPointIT 非本人来源矩阵、13项生命周期/依据变化逐入口、空账户零开户；原 MemberAccess/Authorization/Concurrency 全量回归；D01空态 |
| H04–H05 | 安全文案/五类账、历史同时关联原奖优先级与固定 DTO；原 ClinicPointIT 多笔奖励/调整；D01正常表单 |
| H06–H09 | 双客户/双诊所404、严格查询/ID、固定50+1分页、2^53以上及Long.MAX_VALUE ID；D02的50+7和大数 |
| H10–H11 | 每行精确8键及内部第三方哨兵；me保留六字段；原本人资料/姓名/换号回归；D03切换 |
| H12–H14 | proof/version/link/credential/phone/role/tenant/logout/expiry三入口；员工开关与MEMBER独立、旧员工入口拒绝、无新增写接口；D03/D04 |
| H15–H16 | 只读安全投影、账户/操作不新增；原 ClinicPoint/MemberAccess/Concurrency 历史及恢复不复活；D04停止/恢复 |
| H17 | private,no-store固定在新通道及错误处理，原AuthTokenFilter401；Page无持久业务缓存；生产日志未加打印。日志/截图仅留虚构隔离验收数据 |
| H18 | D05前后14表指纹、余额、最终新登录及详情 |
| C01 | customerReadsAndLedgerWritesUseOnlyLegalOrders：18参数行 |
| C02–C03 | allCustomerReadKindsSerializeWithLifecycle：12参数行内分别summary/list/detail；ownAdminEnableAudit另6行 |
| C04 | queuedRead及expirationWhileReading各3行，真实时钟、当前/过期对照；final-clock缺防护实际失败 |
| C05–C06 | pageCursor并发2行，dentistClose两序2行；D03本人不受员工开关影响 |
| U01–U02 | 新入口/首页/明细 harness＋原手机号/资料回归；D01/D02页面旅程 |
| U03–U06 | 新Page 30+60组合、当前401/旧401、GET-only重试、换scene/身份清理；原WP2.2事件12＋30组；owns缺防护失败 |
| U07–U08 | 无新增timer，旧T7/T10实际运行；safe DTO/Page/大整数与成员/员工隔离；D03/D04 |
| D01 | 已做隔离fake正常UI＋PG回读；不是正式微信 |
| D02 | 正常导航/Tab/原奖/分页/大数/到底已做，逻辑390截图及元素尺寸读取；scrollWidth返回null，不能据此证明DOM无溢出。官方工具无所需设备resize能力，**320原生未做** |
| D03–D05 | 已做，见上表；旧响应交错仅WSL/Node，未冒称DevTools网络控制 |
| R01 | 447/20具体IT防漏跑及全部页面、T7/T10日志 |
| E01 | **外部未就绪**：真实应用手机号能力/材料/同意、真实微信与真机仍独立待验；不以fake替代 |

提交后根停止写入及测试；独立者已结束并交回归档权，独立87项及10份Page正例、进程内owns反例日志另存`independent/`，不覆盖作者原证据。后续复核仅串行使用 loopbase_test，不碰两套原生库、进程和窗口。`negative-controls.py` 会临时改生产源码，仅作者曾执行；只读复审不得执行它。`run-pages.sh` 会落负例日志，复审宜分别运行 Node 命令并把输出写 /tmp。
