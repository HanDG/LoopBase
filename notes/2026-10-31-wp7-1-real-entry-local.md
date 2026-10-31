# WP7.1余项：不依赖真实账号部分的实施与验收

日期：2026-10-31。起点`d8c0a90` / main / clean。用户明确授权先开发不依赖真实账号/权限部分，完成测试与DevTools后独立验收。root为本轮唯一代码、测试、证据和归档写入者；工具Codex，实际模型ID未指定，不补造。当前状态：**本地限定R1/R3/R5独立PASS；实现、测试、DevTools、首审问题修复及定向复核完成。** 下文待验收措辞保留历史截点，最终结论见末节；不代表完整WP7.1/真实微信/生产GO。

依据：[已审余项子计划](../docs/superpowers/plans/2026-10-31-dental-real-miniapp-entry.md)。本轮范围为R1、R3本地接缝及R5本地独立验收；R0账号/官方协议缺口保留，R2真实provider/令牌兑换和R4真实联调不实施。认证、真实商户/客户授权、真机、公众号发送单列外部未就绪，未上传/部署/修改微信账号或调用真实LLM。

## 到达面与实际边界

- 小程序增加一次解码/限长/合法scene字符校验，客户入口不回退工作人员登录；App冷热入口衔接，先同步调用当前页面栈已有离开逻辑，停止旧请求/组件/既有timer，再导航。普通前台恢复重复启动包不重复启动授权；不同入口、失败重入及迟到导航错误分别守代次。完全相同外部启动包与普通恢复的真实平台区别仍须R4核验，不能由harness推定真机通过。
- 授权请求单独30秒timeout，其他业务/AI默认timeout不变。前端真实手机号能力默认关闭时显示尚未开通且不发起授权，后端开关默认false，当前无real provider，任何profile设true在数据源/迁移前明确失败；显式local的既有FAKE夹具仍独立可用，无声明号回退。Page测试仅在测试子进程内显式开启前端handler并提供mock回包，不修改产品默认关闭配置。
- 已有code2session去掉原始上游errmsg及传输异常链，告警只留事件/身份ID/分类/手机号尾号；本地stub验证。现有登录传输补连接3秒/响应等待5秒且不跟随重定向；这不是R2手机号provider完整请求期限/响应体限制的实现或真实网络验收，相关严格边界留在R2，不据此开放真实入口。
- 新构建脚本使用新目录、显式AppID/scene，固定批准HTTPS、开启域名校验、清模拟数据与私有工程配置，记录源码提交/是否有改动/逐文件摘要及产物摘要。生成始终标记账号未验证/未上传/未真机通过；格式通过不证明归属、scene登记或权限。原开发工程保持。

## 测试与DevTools记录（持续更新）

证据位于[本轮目录](wp7-1-real-entry-evidence/)。后端/数据库/仓库脚本在WSL Ubuntu-Hermes；Windows仅文档检查和微信开发者工具。WSL首个最小探针因Service/0x8007274c失败，用户恢复后重新核对JDK17/Node22及LoopBase专用PG归属，启动此前停止的本项目PG，未重启整个WSL或操作其他项目容器。

- WSL定向首轮23项通过；最终完整 `scripts/backend-pg-tests.sh`（同目录LF临时副本，完成即删除）实跑**947项、41报告、29个具体PG集成类，失败/错误/跳过均0**。[计数及XML摘要](wp7-1-real-entry-evidence/backend-reports.json)、[末段日志](wp7-1-real-entry-evidence/backend-full.log)。完整日志按SHA归档到WSL本地私有证据目录，路径与摘要在计数文件内。打包通过，不含test launcher/env；原生运行采用当前主类/依赖的隔离副本，245份已编译资源与最终jar逐字节一致，[打包核验](wp7-1-real-entry-evidence/package-manifest.json)。未上传/部署该jar。
- 新入口反例以`ENTRY_BASELINE=1`加载`d8c0a90:miniapp/app.js`，旧版在“热入口应先路由并失效旧授权”断言失败；当前通过。实际Page与已排定timer反例、新构建及11份相关/兼容脚本合计12脚本通过，详见[页面回归日志](wp7-1-real-entry-evidence/page-regression.log)。
- 旧WP2.2 owner-access脚本因后续scope/页面结构变化失败；旧T10及WP4.2组件脚本仍调用已由管理员仅网页策略移除的入口，原样执行失败。未改这些历史证据或产品迁就旧脚本；本轮组件副本仅去掉已移除的`goLoginConfirm`调用，当前148项通过，保留当前所有首页动作。旧页面源码本轮未变；不把旧失败冒称本次产品回归已修复。
- DevTools游客AppID首次尝试被工具拒绝；改为独立临时复制工程，借用现有工程标识仅本地编译，人工数据、私有WSL地址18981。不是选定的新LoopBase账号，未改原工程或账号；Windows到WSL localhost拒绝而私有IP401，故只调整隔离工程地址，未改系统网络设置。常规两个fake开关true；最后仅此副本关闭手机号模拟、保留真实能力false核对关闭提示，未触发真实wx.login/手机号事件。合法域名校验关闭仅限此隔离工程，不能当真实候选或发布证据。

DevTools版本2.02.2609231 RC、基础库3.17.5、iPhone 12/13模拟器（不是iOS真机）。已走：非法入口/返回、老板登录与诊所选择、客户甲取消后FAKE授权复用、本人Point空历史、Console人工调用App.onShow热切乙诊所、客户乙补名空值错误/双击保存、再次登录复用、牙医默认权限、能力关闭无授权按钮。实际[逐步记录及截图](wp7-1-real-entry-evidence/native-journal.json)、[本地工程来源](wp7-1-real-entry-evidence/native-project.json)、[实例及编译来源](wp7-1-real-entry-evidence/native-runtime.json)。上午执行后会话暂停，用户下午“继续”后重新绑定窗口并完成剩余动作；未操作出现的其他应用认证框/推荐弹窗。

最后新增失败反例发现：App暖入口提前失效旧页后，导航失败仅toast会留下不可操作旧页。[修复前失败](wp7-1-real-entry-evidence/navigation-red.log)后，补齐当前页面/代次/token三重核对，仅仍归属的失败恢复旧页onShow；App切后台即使迟到失败失效。12脚本完整重跑通过，新增换token/切后台/旧失败不能回写反例；本次只改App，未重复运行已通过且源码不变的947后端。最终App文件同步隔离工程，并在工程来源记录此前/最终摘要；早先原生业务旅程与最后失败分支修复分开留证，不冒称原生注入过所有异常。

初次测试造数漏填identity_id，被约束拒绝且事务回滚；核验PID/路径后仅停止该失败夹具JVM，不重置原库，改用新v2隔离库及正确最小身份种子。最终[实际读库](wp7-1-real-entry-evidence/native-db-readback.json)：客户甲原id/身份/姓名/OWNER来源保持，客户乙仅一份MEMBER来源；两个独立关联、依据均FAKE；推荐/账条/申请/计划/预约均0。空名时资料仍1份，成功及再进后2份。后端回归生成的六份旧HTTP导出按执行前干净基线恢复，未改历史验收证据。

[30组逐项分层结果](wp7-1-real-entry-evidence/case-results.md)说明实际P/J/D及未执行部分；不把30组或R2/R4整体标PASS。尤其完全相同外部包与普通恢复的区分、真实系统授权弹窗及手机号provider完整网络约束仍待R4/G0/R2，原生实操没有冒称这些通过。

## 外部未就绪与交接

《店汇客》后续认证、独立小程序注册/AppID及权限、G0官方精确接口/材料关联策略、真实微信/手机号与真机均未就绪。真实候选格式检查可用人工AppID本地验证，但禁止凭此上传；原AppID真实绑定清点及切换只在以后目标明确时只读开展，不改云env或迁移身份。

本记录后续补实际完整测试、原生步骤及读库结果、冻结提交、非作者独立验收/修复/复核；本轮不会将原30组全部勾通过、启动WP7.2或宣告完整WP7.1/生产GO。

## 独立首审与修复（待定向复核）

首轮实现`4b2755e`，证据格式整理`d63419d`。新非作者Astra/xhigh独立首审给出待修复：P2为index中转两次导航均失败后onShow被_memberEntry短路、卡loading；P3为输出父目录symlink绕过词法目录隔离。[正式归档](2026-10-31-wp7-1-real-entry-independent-acceptance.md)。独立者实际复跑12脚本、逐份XML/原始日志/jar/245资源核验、只读指定人工库及四张截图，均与作者证据一致；没有把未亲做的DevTools或947执行冒称亲跑。

作者将两反例写成独立临时夹具测试，修复前均实际失败；index新增窄恢复方法保存App最新客户URL并显示failed/retry，旧fail不得覆盖新重试。构建先realpath source与已有输出父目录，按真实target检查和写入，拒绝alias→source、允许合法外部alias。修复后**13脚本通过**，包含原12及双发现新回归；未改后端、未覆盖947证据。T10历史失败说明按独立者补成“先固定requests[1]下标失配，后还有旧管理员入口”，原文件不动。

修复后的App/index已同步隔离工程，工程来源记录改前/改后摘要。DevTools以Console临时拦截wx.reLaunch，调用实际index/App并失败两个回调，在finally恢复wx API：看到持久重试卡、返回queued=2/state=failed/target=clinic-b。[失败后界面](wp7-1-real-entry-evidence/12-index-double-navigation-failure.png)、[当次未响应界面](wp7-1-real-entry-evidence/13-retry-latest-member-entry.png)均保留；后续Console直接调用handler成功只作为逻辑诊断，不算鼠标点击验收。旧实例全新普通登录按钮也无响应，用户手动点击确认同样现象，不能据此认定业务或SDK生命周期缺陷。

20:58–21:00重新打开仅本轮临时工程后，[普通鼠标按钮](wp7-1-real-entry-evidence/16-restarted-ordinary-button.png)从工作台进入“我的”。再通过本地Console打开全新signed-out index（不重复调用onLoad），只注入一次App暖入口导航失败并finally恢复wx API：[可操作失败卡](wp7-1-real-entry-evidence/17-restarted-navigation-failed.png)保留最新clinic-b；实际鼠标点击“重试”[成功进入客户入口](wp7-1-real-entry-evidence/18-restarted-retry-click-success.png)，[只读路由核对](wp7-1-real-entry-evidence/19-retry-route-readback.png)为pages/member/member及clinic-b。真实手机号能力仍关闭。此次只证明明确的本地故障注入及重试，不是微信平台真实故障/扫码或授权验收；旧实例无响应根因未定，不进行无证据的15页生命周期重构。Page show恢复红绿反例及13脚本通过，等待原独立者最终定向复核，不自记PASS。

## 最终独立收口

修复冻结`50ec485a2400c3b1e604e800d9f0437eeee4a309`，原非作者Astra/xhigh最终定向复核**本地限定R1/R3/R5 PASS**，P2/P3关闭，无新增实质P1/P2/P3。[独立报告末节](2026-10-31-wp7-1-real-entry-independent-acceptance.md)分别记录亲跑13脚本与扩展反例、源码/副本摘要、四张新增原生图核对及未执行项。Windows Git clean；WSL换行配置差异经独立完整ignore-space-at-eol比较为0，未改配置或批量重写。

本次947后端/13脚本及FAKE DevTools证据成立，旧harness失配仍单列，未改后端重跑或清空任何业务库。原临时工程重开解决了本次点击校准障碍，但不声称确定旧实例异常根因。G0、R2、R4、认证/独立小程序与真实权限、真实手机号/微信/真机及公众号发送继续外部未就绪；不上传/部署、不开真实能力、不push、不启动WP7.2，不更新历史checkbox/dashboard。
