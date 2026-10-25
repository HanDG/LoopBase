# WP6.1 独立实现验收报告

日期：2026-10-26（检查开始于2026-10-25；中断后沿同一固定提交继续）。
独立执行者：`/root/wp61_implementation_acceptance`，Codex / gpt-6-astra / xhigh，未参与本次实现、修复或计划编写；非产品经理。此次仅审实现及实际证据，不重新做计划审查。

**结论：WP6.1 本地 Task PASS，无未闭合的实质实现问题。** 此结论覆盖本计划的本地实现、测试与作者官方 DevTools 证据；不表示真实公众号、320 原生、真机、诊所试用、WP6.2 或生产放行。没有要求补做用户明确延期的真实发送。

## 固定范围与依据

- Base：`07509f8d416d6e09940f2f1dd13936c968a5ef24`。
- Head：`803d374c15bddd41c8e4b0e3665bb5bc6aa36606`，单提交 `feat: implement WP6.1 appointment flow with local acceptance evidence`。
- 开始、恢复及结束核对 HEAD 一致，工作树干净。未写仓库代码、测试、文档、Git、计划勾选或 dashboard；所有新输出和探针仅在 `/tmp/wp61-independent-20261025`。
- 已读 `AGENTS.md`、协作规划、已审 `2026-10-25-dental-appointments.md v0.1`、其需求/设计/补充契约相关预约段落、主记录末两节及本任务 README；沿当前身份/proof/合并/通知实现复核接缝。
- 范围：V9 开放设置/单次预约/操作记录、两端预约页面与首页/资料入口、同事务安全结果通知、权限/重放/版本/分页与异步所有权。未扩展模板、个人计划或24小时提醒。

## 独立实际执行

环境：WSL `Ubuntu-Hermes`，JDK `17.0.20.1`，Node `v22.22.2`，`loopbase-pg` / `localhost:55432` / `loopbase_test`。所有数据库测试串行；主作者保持停写。本地 Maven 工程复制原 POM，`backend/src` 只读指向固定仓库源码，构建/报告及 HTTP JSON 输出写入 `/tmp`。

| 执行 | 实际结果 | 证据 |
|---|---|---|
| 完整后端首跑 | 769 项，0断言失败、1错误、0跳过；23具体IT都有实际执行 | `backend-full.log`、`surefire-full-first/` |
| 首跑唯一错误的纠正 | 我的隔离工程漏建 `notes/wp5-3-evidence`，NotificationIT 写 HTTP JSON 时 NoSuchFile；补目录后整类重跑46/0/0/0 | `notification-rerun.log` |
| 当前同一 Head 的报告集合 | 保留其他类首跑报告并用该46项本次报告替换原失败类；合计769/0/0/0。按原脚本防漏逻辑核对23具体IT全执行 | `report-gate.log`、`counts.json`、`backend/target/surefire-reports/` |
| 新增独立预约专项 | 19/0/0/0 | `independent-extra.log`、`surefire-extra-19/` |
| 新增真实HTTP大版本专项 | 1/0/0/0 | `unsafe-version-http.log`、`unsafe-version-http.json` |
| 新旧Page/T7/T10及所有权负例 | 全部成功；去owns负例实际exit1，源码未变 | `pages.log`、`ownership-negative.log` |
| 独立HTTP结果喂入预约Page | 用独立首跑产生的相邻大ID/actor/tenant JSON替换读取来源，Page完整检查成功 | `fresh-http-page.log`、`fresh-http-page.cjs` |

**计数说明：不能把首跑769写成一次全绿；46项是重跑其中一个类，不能与769相加。新增专项是互不重叠的19+1项，不是另一轮769。** 附加探针第一次编译因我调用 PointService.adjust 时传入 String 而非 long 失败，尚未执行测试；仅修改 `/tmp` 探针的调用类型后执行通过，保留 `independent-extra-compile-first.log`，不归为产品缺陷。

可复跑主要命令（均在 WSL）：

```bash
bash /tmp/wp61-independent-20261025/scripts/backend-pg-tests.sh
cd /tmp/wp61-independent-20261025/backend
mvn -ntp test -Dloopbase.postgres.enabled=true -Dtest=NotificationIT
bash /tmp/wp61-independent-20261025/scripts/gate-reports-only.sh
cd /tmp/wp61-independent-20261025/extra
mvn -ntp test -Dloopbase.postgres.enabled=true '-Dtest=IndependentAppointmentIT#independent*'
cd /mnt/d/Project/LoopBase
bash /tmp/wp61-independent-20261025/run-pages-readonly.sh
node /tmp/wp61-independent-20261025/fresh-http-page.cjs
```

其中独立首次19项执行时尚未加入大版本方法；之后单独以 `-Dtest=IndependentAppointmentIT#independentUnsafeVersionsRoundTripHttp` 执行1项。当前源码中的 `independent*` 合计20项。`gate-reports-only.sh`保留原脚本预检和具体IT防漏段、跳过重复Maven运行；它核对的是上述合并报告集合。`run-pages-readonly.sh`仅将原入口的cwd固定到仓库、负例日志重定向到/tmp，其他检查保持原样。

## 实现与独立反例结论

1. **权限与当前资格**：clinic仅OWNER/FRONTDESK，member仅当前MINIAPP本人；平台/受限身份不能取得普通业务权。本人patient由当前proof/link导出，appointment-context的actor/tenant/role使用规范字符串，患者与租户参数不能变成越权入口。当前identity/role/tenant/credential/proof/phone/link失效的HTTP用例实际执行。牙医不因预约获得Point读取或OWNER通知管理；本人历史不含内部备注、操作者身份及他人姓名。
2. **开放/业务规则**：未设置与全关闭可区分；新建/改约在锁内重读当前version及范围；服务端Asia/Shanghai时间判断，半开时段仅校验起点；时长快照不作为容量限制。同人同时间不同op可新增，关闭保留旧约并计算受影响列表；取消、到诊、未到诊不依赖当前开放。到诊实际日期与登记时间分离，时间流逝不自动改为未到诊，终态不可再次处理。
3. **锁序与并发**：按当前grant、升序identity、tenant、patient/proof、opening、appointment、最终source顺序核对；首次开放缺行由已有tenant载体承接，不依赖空行锁。无从appointment/notice反取identity/account/request的新路径。独立真实PG补测：同op两worker只生成一次业务/事件，不同op保留两笔；RESCHEDULE/CANCEL/ARRIVE/NO_SHOW的6对并发，每对仅一个成功、另一个409，版本/操作/消息计数准确。
4. **生命周期**：独立8个真实PG交错覆盖牙医撤权或老板转让，分别与代约/开放设置竞争、两种提交先后顺序。角色变更先提交时旧source写拒绝且零业务新增；业务先提交时保留已提交结果，后旧source失效。独立2个探针只持source session锁，让预约写进入最后屏障等待，再实际登出或以DB时钟过期；预约/op/notice全部回滚，零provider调用。
5. **通知事务与重放**：V9保留Point来源，新增受限预约来源；恰一非空、同租户复合FK、各自唯一约束与枚举正常。没有伪造Point操作/补发历史通知。预约/操作/BOOK-RESCHEDULE-CANCEL事件在一个事务，事件失败和最终资格失败整体回滚；外部provider在提交后独立派发。当前权限先复核，原op同载荷返回保存结果，异载荷409，expectedVersion防止旧页面变更；通知旧正文冻结、最新目标重新鉴权。UNKNOWN/晚结果CAS/人工联系重试复用原通知机制，其全量测试已执行；不在派发领取中反锁预约。
6. **分页与精度**：列表按时间+ID稳定分页并绑定scope/filter；独立验证54条历史和54条受影响预约跨50条边界无重复/遗漏，影响游标不能串普通列表。原测试实际HTTP输出相邻大ID及大actor/tenant，独立再喂给真实Page代码；另将开放与预约version真实设为9007199254740993，GET返回字符串，POST精确递增至9007199254740994，旧版本重新发起409。
7. **混合压力**：独立4worker同时执行两人预约、开放修改、Point调整及通知扫描；8笔预约、4笔Point操作及12条通知/12次发送均准确，有界完成，无死锁、丢记录或重复派发。未把此有限样本解释成全规模性能验收。
8. **页面及恢复**：六类写表单的网络/500/本地清pending失败保留当前页原op恢复入口；已知POST成功后GET失败只重GET。120组同token旧POST响应边界及两个首页36组旧摘要响应边界通过，另含当前401；T7既有已排timer和在途反例正常。新预约页无timer；页面所有权负对照确实失败。来源返回/空栈回首页、选客户、同意/确认、草稿保留、历史折叠及当前scope pending均已检查。

**发现列表：无需要作者修复的实质问题。** 不以代码紧凑排版、增加抽象或更多通用功能作为阻塞；`git diff --check -- backend miniapp`通过。完整diff内原始Maven日志带空白字符，不把原日志格式当产品缺陷或要求重写历史证据。

## 55组计划对账与证据限制

| 计划组 | 独立判断 |
|---|---|
| H01–H07 | 当前配置/时间/时长/多笔/原op规则由源码、AppointmentIT实际执行及D01/D02证据覆盖；另补同op双worker |
| H08–H13 | 改约同意、两端取消、实际到诊/手工未到诊、终态、影响列表成立；新增6对状态竞争及54条影响分页 |
| H14–H20 | 当前资格、本人裁剪、两角色/两诊所隔离、安全同事务通知、旧文案/最新目标、D仅本约通知状态成立；复用通知全量46项已补跑全绿 |
| H21–H24 | 原HTTP大ID/范围隔离/迁移及协议验证通过；独立补历史/影响分页、大version真实HTTP；V1–V8未改 |
| C01–C03 | 作者两序真实设置竞争及双取消已复跑；独立补同op与不同op并发、6对不同状态竞争。首次配置的无空行锁路径另沿tenant载体核对 |
| C04–C05 | 提交前不可见/回滚、claim崩溃、UNKNOWN、旧结果CAS复用未改变的通知服务全量测试；D06提供预约提交后同库重启证据。不是另造预约专用provider |
| C06 | 新独立source锁等待后过期/登出整体回滚通过；角色生命周期专项8个两序同时覆盖 |
| C07–C08 | 预约停用BLOCKED直接测试、当前资格7类直接HTTP测试，加既有真实member-access/领取两序和proof机制回归；不将恢复当自动重发 |
| C09 | PatientMergeGuard仍以clinic_patient作为有业务资料拒绝边界，预约必有patient复合FK；原有业务资料合并拒绝/建档合并并发测试已全量执行，独立沿actor/target有序锁与NOKU/FK兼容关系核对。未声称逐一新跑每种预约×合并排列，未发现guard绕过或新增逆序 |
| C10–C11 | 独立新增8个撤权/转让×代约/设置两序及4worker预约/设置/Point/通知混合压力，填补作者主要依赖机制复用的证据薄处 |
| C12 | 新事件失败回滚/最终时钟测试已全量执行，独立补最后source屏障真实等待后的两项回滚；原owns负例实际失败。未把新专项编译错误冒作产品红例 |
| U01–U09 | 新旧Page全部复跑、120旧POST/36旧摘要响应、原op恢复可达、当前scope和实际HTTP精度、来源返回、同意/确认及权限入口成立 |
| U10 | 已检查390原生size与四张关键截图；scrollWidth=null不能证明无横向溢出，320原生/真机未验。按计划允许的未测边界如实保留，不写全设备PASS |
| D01–D06 | 审阅作者官方工具调用记录、脚本、日志、截图及重启/包/副本/快照链；本独立者未重新操作DevTools，不冒称自己点击 |
| R01 | 固定源码全量首跑+通知类纠正后，同一Head报告集769/0/0/0、23具体IT防漏通过；新旧Page门禁与负例通过 |
| E01–E02 | 用户明确暂不验收真实公众号；未认证服务号能力/模板/收件关联/送达及真机外部未就绪，不新增支出或本地阻塞 |

以上完整对账24H+12C+10U+6D+1R+2E=55组。它是行为集合与证据边界对账，不能改写为55个独立自动测试或55组全部现场PASS。

## 原生证据独立核对

- 64仓库文件与192个任务副本文件逐个SHA256核对一致；config为任务副本隔离fake设置，不在该64文件manifest中。
- 以本独立者 `/tmp` 编译输出核对现场JAR，178个class/迁移逐字一致，SHA256：`ebf35702dd9b777b6bffbce80ade6a74155d176a8f770b88f768276deed9552b`。证据：`jar-verified-independent.log`。
- 归档的重启前/重启后/最终只读核对三份15表快照相等；2026-10-26再只读查询 `loopbase_wp61_20261025`，当前15表哈希/数量、6预约状态/版本及V9仍与归档相等。证据：`snapshot-independent.json`、`native-snapshot-verified.log`。未写该库或调用现场业务POST。
- 本独立者实际看图：14停诊错误保留草稿、21最终本人首页、23最终客户取消历史展开、26最终牙医角色历史。确认下一次来诊在Point前、已有预约仍可另约、历史分区/中文角色及失败草稿可辨；未声称逐像素审全部28图。
- D01–D06完整业务为作者在owner副本顺序登录老板/牙医/客户完成；customer副本automator不可用。最终角色中文标签改动后owner也断连，verification第三副本仅验证授权后展开历史，不是重做全业务。此差异与manifest/日志相符，未发现将旧截图冒作最终全流程的虚假证据。
- 原生500是阻断原HTTP的可控mock，未证明“后端已保存但回包丢失”；服务端原op防重由HTTP/PG证明。fake ACCEPTED不等于真实送达，UNKNOWN/BLOCKED留待另行联系。

## 交接

本地实现验收完成，可由根接回归档本报告和证据，按协作规则后续流转；本报告不自行勾选计划/dashboard，不代替产品经理更新进度。全程未改仓库，未push/发布/部署，未操作旧项目或真实账号服务。共享DB测试已全部结束，交回测试独占权。

未检查：320原生/有效横向测量、真机、真实公众号发送、诊所试用、生产及WP6.2；未逐像素核对全部截图或穷尽所有并发排列。
风险边界：当前本地PASS依赖已验证的固定Head与隔离fake环境；外部通道与设备能力继续单列未就绪，不能据此宣传真实送达或全设备可用。
