# WP6.1 实现、测试与官方开发者工具证据

2026-10-25开始，2026-10-26独立验收归档。依据[独立通过v0.1子计划](../../docs/superpowers/plans/2026-10-25-dental-appointments.md)，起点`07509f8`，实现提交`803d374`。根Codex为唯一实现/证据写入者，工具Codex、实际模型沿会话（具体ID未取得，不补造），非独立放行者。**全新非作者Codex/gpt-6-astra/xhigh已独立判定WP6.1本地Task PASS，无未闭合实质问题。** [最终独立报告](../2026-10-26-wp6-1-independent-acceptance.md)。

真实公众号发送按用户决定暂不验收：已注册未认证服务号，当前能力、模板、账号收件关联及真实送达均未就绪，无真实适配/发送/认证支出。模板/个人计划及24h提醒归WP6.2，本期未启用，不以结果通知冒充提醒。无临床信息、容量/牙医/床位分配、支付、CRM或生产放行。

## 交付与可重复检查

- V9新增开放范围、单次预约、实际操作/历史三表；扩展业务通知为Point/预约两种受限来源，恰一非空、复合FK和各自唯一键；V1–V8未改，不造Point操作承接预约、不回补老消息。当前27业务表/9迁移。
- 本人及诊所两角色的预约/context/摘要/详情/历史，独立开放设置；默认成功、同人同时间可另约、参考时长快照、沟通同意改约、确认取消、手工实际到诊/未到诊，时间过去不自动迁移。开放变化保留原约并列受影响项。
- grant/有序identity/tenant/proof/patient/opening/appointment/source屏障沿既有协议；当前资格、scope精确字符串、防重原op/版本、最终DB时钟；预约事实/操作/安全事件同事务，provider提交后调用。
- 预约三种结果消息无Point/内部备注，旧文案冻结、最新目标重新鉴权；牙医只看该预约安全发送状态，不获得Point或OWNER通知管理权限。客户首页先下一次来诊，诊所首页当天预约/人数与兑换铃铛分开，历史按需展开。
- [最终完整门禁](backend-final-full.log)实际**769/0失败/0错误/0跳过，23具体IT全部实际执行**，当前AppointmentIT37项。[第一轮门禁](backend-full.log)760项（预约当时28项）及[定向36项](appointment-expanded.log)保留为过程证据，不能相加这些重叠数量。
- [页面执行入口](run-pages.sh)/[最终输出](pages-final.log)：新预约六写表单网络/500/清pending失败、原op恢复、120组同token POST所有权、旧context GET、大ID实际HTTP JSON、选择客户/确认/取消/来源及空栈返回、4xx草稿、历史折叠；两个首页新增摘要36组旧回包边界/当前401；新旧Point/兑换/通知/登录/T7/T10全部回归。预约页无timer；既有T7保留动作前已排timer反例。[去owns负对照](ownership-negative.log)进程内替换确实exit1，共享源码未改。

### 实际失败与修复

1. [首红](first-red.log)：新增HTTP入口缺失，2项/2失败/0错误；[首绿](first-green.log)2项通过。[扩展首轮](core-tests.log)23项、[预约+通知+迁移](core-expanded.log)83项均通过。
2. [旧页面首跑](old-pages-initial.log)暴露首页新增摘要漏导入request，已补全request/config；随后T10/兑换夹具依赖最后请求顺序而失败。仅调整两份可执行夹具按端点/独立队列识别新增摘要GET，不改旧日志、截图或验收结论。[旧页单独通过](old-pages-final.log)及本期最终页面门禁通过。
3. 原生D05发现同一预约通知8与10按文本排序，旧ACCEPTED8排在新UNKNOWN10前。[新增真实HTTP红例](notice-order-red.log)1项失败：expected10/actual8。限定`ORDER BY business_notice.id DESC`用数值列排序，追加回归；新jar重新运行[原生定向续走](native/walk-notification-states-resume.log)实际读到UNKNOWN10在ACCEPTED8之前，无重放已保存业务。
4. Native脚本首用CLI参数`--path`错误，按官方help改`--page`/query；客户副本automator连续timeout/rawPath不可用，[诊断截图](native/00-customer-runtime-diagnosis.png)仅为工具状态。不改产品规避，改用正常工作的本任务owner副本顺序登录所有身份实操，另一个副本仍仅保留源码校准；不宣称两个副本都完成实操。重新编译后恢复流程起初身份不符，改从本人授权重新进入，从未保存处继续，没有重复创建已保存预约。

## 官方DevTools原生实操

使用安装的官方`wechatide -c Codex` CLI真实tap/input/picker/checkbox change/navigation/getData/screenshot。未setData/callMethod/注入token，未用API脚本创建预约、设置或伪造业务成功。起始fake staff为隔离SQL fixture；两份甲诊所资料由[真实API](native/seed.py)准备，乙诊所第三份资料由原生自行补姓名创建。所有预约/开放设置/状态操作均为原生页面；没有SQL修改预约时间，未到诊用真实时间已过的预约演练。

确认弹窗mock确认后finally恢复；可控500只mock阻断原HTTP，明确不伪称“服务端已存但回包丢失”，实际业务原op回放由HTTP/PG测。后端有限fake拒绝/UNKNOWN/disabled语义和真实公众号分开。

| 计划组 | 原生证据及实际结果 |
|---|---|
| D01/D02 | [初始设置](native/walk-first-rerun.log)及[续走](native/walk-first-resume.log)：老板首次设置，客户两笔同时间、首页最近/通知最新目标，牙医明确选客户代约45分钟。01–05截图；初始`walk-first.log`是参数失败，不当成功证据 |
| D03/D04到诊 | [改约/取消/到诊](native/walk-changes.log)：缺同意先拒绝、同意后13点、客户无内部电话；本人/诊所分别取消；人工补记实际日期与登记日分开。为未到诊测试原生延长今天开放至23:59，再原生预约2分钟后的来诊。06–09截图 |
| D04未到诊/D05 | [恢复/关闭/权限](native/walk-recovery-rerun.log)：当前页500原op核对实际可点且保存一次；停诊保留原BOOKED/影响列表；时间已过仍BOOKED，再人工NO_SHOW；关闭日新建拒绝保留输入；错客户/跨诊所拒绝，乙诊所真实自建资料。10–16截图；初跑`walk-recovery.log`的身份不符未产生业务 |
| D05通知状态 | [BLOCKED及UNKNOWN保存](native/walk-notification-states.log)和[数值排序修复续走](native/walk-notification-states-resume.log)：disabled下BOOKED不回滚/牙医读该约状态但禁OWNER管理，真实fake UNKNOWN不撤销取消；老板2笔需联系。17–20截图。原脚本等待UNKNOWN因排序缺陷失败，不抹掉该记录 |
| D06 | [同库新jar重启/新登录](native/walk-restarted.log)：首页下一次为6、Point0；终态1经过按需展开；旧BOOKED正文保留而最新读CANCELLED；返回原通知；当天待来诊0、兑换铃铛0，两个失败跟进仍在。21–25截图；[前](native/snapshot-before.json)/[后](native/snapshot-after.json)15张业务表SHA及数量/预约状态/V9逐字相同 |

最终业务：3客户资料（含乙诊所自建一份）、1开放设置v3、6预约/15预约操作、10notice/9attempt/0notice_action；预约1/2/5取消，3到诊（实际2026-10-24）、4未到诊、6待来诊。Point/兑换相关表全空，余额展示0不代表产生账。UNKNOWN/BLOCKED各1条仍需另行联系；模拟受理不等于真实送达。

### 资源、源码及视觉证据边界

- 仅DB`loopbase_wp61_20261025`、端口18961；PID文件`/tmp/loopbase-wp61-native.pid`，重启脚本先核对cmdline同时匹配本任务jar/properties后才停进程。旧WP2.2/WP3.2/WP5.2/WP5.3运行资源未操作。
- 最终jar `/tmp/loopbase-wp61-build-20261025/target/loopbase-backend-0.0.1-SNAPSHOT.jar`；[比对](native/jar-verified.log)178编译类/迁移逐字匹配当前输出，SHA256 `ebf35702dd9b777b6bffbce80ade6a74155d176a8f770b88f768276deed9552b`；`package-final.log`为排序修复重打包，旧package为首轮历史材料。
- [项目](native/projects.json)/[最终manifest](native/source-manifest.json)/[只读核对](native/source-verified.log)：64当前源码+192副本匹配，config仅副本开启隔离fake。完整业务实操使用owner副本顺序切换身份；customer副本自动化未能工作，不能称两项目均实操通过。历史折叠、首页标题分行之后D05/D06完成；最后将员工角色标签中文化，owner刷新后automator也断连，另建本任务verification第三副本，仅从原生授权进入、查看预约3并点击展开历史，核对三条“牙医”标签，没有重做整轮业务。[最终标签核对](native/final-role-verification.log)及26截图；[只读核对后的业务快照](native/snapshot-final-ui.json)与D06后逐字相等，[核对结果](native/snapshot-verified.log)。
- 原生systemInfo与[页面size](native/page-size.json)确认390逻辑宽度；[scrollWidth结果null](native/page-scroll-width.json)不能当无横向溢出测量。320原生、有效scrollWidth及真机仍未验证。28张截图为两张00诊断+01–26，根实际查看两张00及03/04/07/10/21/23/26，未逐像素检查全部。21是最终首页，03保留初始版本，不冒称全部旧截图代表最后样式。

## 55组追踪定位

下表索引测试/源码及原生证据，不把多个行为集合当JUnit计数或所有组合穷尽性声明。共享权限/派发/崩溃机制由原Point/Notification/身份IT共同回归；新预约范围/状态并发有本任务真实PG等待及版本竞争。独立验收仍须沿实际调用链核对缺口。

| 编号 | 主要证据 |
|---|---|
| H01/H02/H03/H07 | AppointmentIT context/unconfigured/distinctSingleVisits/clinicDuration；开放输入白名单/服务端规范化；D01/D02设置与代约 |
| H04/H05/H06 | invalidOpeningTimes/calendar/staleOpeningVersion/distinctSingleVisits；D01同时间多笔及D05关闭拒绝；原op重放/异载荷409 |
| H08/H09 | rescheduleRequiresConsent/eitherSideCancels；D03真实同意/双方取消/来源历史 |
| H10/H11/H12 | onlyClinicRecordsActualDate/noShowIsManual；D04实际/登记日期、时间过不自动迁移、NO_SHOW、新旧回看 |
| H13 | closingPreservesExisting/closingBeforeBook/bookBeforeClosing；D05影响旧约及关闭后仍可取消 |
| H14/H15/H20 | privateScopeAndDentistPermissions/currentMemberQualification；D02/D05D权限、错人跨诊所及仅预约状态 |
| H16/H17/H18/H19 | rescheduleRequiresConsent/notificationFailure/finalSourceExpiry/providerFailure；V9/NoticeEvents typed source；D01/03/05/06冻结正文与最新目标 |
| H21/H22 | paginationUsesExactAdjacentIds/nextSummary/actualUnsafeScopeJson；actualHTTP id-http/scope-http→Page；稳定游标及分页筛选绑定 |
| H23 | v8UpgradePreservesPointNotices；IdentityMigrationIT当前27表/9迁移；原NotificationIT/PointExchangeIT升级前历史与防重保持 |
| H24 | field whitelist/query/no-store控制器及filter，calendar/memberFields、privateScope；Page字段错误及500恢复；所有业务失败不产消息 |
| C01/C02/C03 | closingBeforeBook/bookBeforeClosing真实PG等待；twoCancelPages/operation唯一及同op重放；单次新op不去重 |
| C04/C05 | 原NotificationIT pendingInvisible/crashAfterClaim/acceptedResultCommitFailure/interruptedAttempt/旧结果CAS，当前全量回归；D06预约事实同库重启及UNKNOWN不重发 |
| C06/C07/C08 | 新finalSourceExpiry、currentMemberQualification/disabledMemberBlocks；原NotificationIT实际停恢复/领取两序、当前资格SQL及最终屏障；D05身份切换/停用通道 |
| C09/C10/C11/C12 | 当前AppointmentService有序身份/tenant/opening/appointment/source锁前缀，原PatientMergeGuard/角色转让/并发及通知压力IT回归；本任务真实设置两序/双取消/失败与最终屏障；新增源接缝由独立者沿链核对 |
| U01/U02/U03 | appointment Page真实WXML/确认/选择客户/草稿及来源返回；D01–04及最终首页21/历史23 |
| U04/U05/U06 | 六写网络/500/清pending可见原op、120同token POST/旧context GET，两个首页摘要36边界；T7/T10既有timer/在途；去owns确实失败 |
| U07/U08/U09 | actualUnsafeScopeJson及Page真实JSON、scope分区/身份切换；notice-entry旧登录回跳、APPOINTMENT latest；D05错人/D管理及D06返回原通知 |
| U10 | 390systemInfo/size与已查看截图；scrollWidth null、320原生/真机未验，保留边界 |
| D01–D06/R01 | 原生表、运行包/副本/快照及完整门禁、最新页面/T7/T10输出；没有独立结论前不自报Task PASS |
| E01/E02 | 用户明确暂不验收真实发送，外部未就绪，无真实通道/认证支出/真机证据 |

## 独立最终验收（2026-10-26）

- 全新非作者`/root/wp61_implementation_acceptance`，Codex/gpt-6-astra/xhigh，固定审查`07509f8..803d374c15bddd41c8e4b0e3665bb5bc6aa36606`；未参与实现、修复或本子计划编写，**本地Task PASS，无未闭合实质问题**。独立者结束并交回共享DB后，根仅接回归档。[原报告](independent/report.md)与[主入口](../2026-10-26-wp6-1-independent-acceptance.md)逐字相同。
- 独立完整首跑769/0失败/1错误/0跳过：临时隔离工程缺少旧HTTP证据输出目录，未产生产品断言失败。补目录后NotificationIT46/0/0/0；保留首跑原报告，用本次通知类报告替换同一Head对应类后，报告集合769/0/0/0，原防漏逻辑核对23具体IT全执行。**不是一次全绿，46项不能另加**。[计数](independent/counts.json)/[防漏核对](independent/report-gate.log)。
- 独立新增19+1项全部通过：同op并发、6对状态竞争、撤牙医/转老板×代约/设置8种两序、最终source锁等待后实际登出/过期回滚、54条历史/影响分页、预约/设置/Point/派发混合压力，以及真实HTTP大版本往返。临时探针首编译类型错误与纠正后执行分别保留，不伪称产品红例。
- 新旧Page/T7/T10及去owns负例通过，另外将独立HTTP大ID/scope JSON喂给Page实际代码。独立编译178类/迁移与现场jar一致，64/192源码比对、15表重启与当天只读快照相等。实际查看14/21/23/26截图；原生完整操作仍为作者完成，独立者没有重新点击DevTools。
- [复跑说明及独立源码](independent/REPRODUCE.md)；接收包SHA256`35b7e188ecdfae225cca21e9c03c74f6e39dbfe5e084dd8cfc4c97a9f3a3e5ba`，解包归档168项，原始日志/报告不改写。未验边界仍为真实公众号、320原生/有效横向测量、真机、诊所试用与生产；WP6.2未开展。

作者全量/定向/红例与独立首跑/补跑/专项分别列计数，不相加。不改旧计划/dashboard，不push、发布、部署或进入WP6.2。
