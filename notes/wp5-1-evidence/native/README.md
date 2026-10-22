# WP5.1 开发者工具实操证据

**最新实现为 `603357e`。** 当前s4副本对应 [sol-review-manifest.json](sol-review-manifest.json)，本轮独立工具记录为 `sol-review-session.jsonl`（67条成功，非测试数），新截图33–36。下文 `source-manifest.json`、804条及Astra复核描述保留为 `2d36556` 的历史证据，不能视为当前副本仍匹配旧manifest。最新Sol/high独立复核见末节。

这是 Windows 官方微信开发者工具的真实小程序页面实操，后端是 WSL 中本批隔离 fake 服务，非 HTML 原型。作者 root Codex/GPT-6，独立验收另行裁定。

## 环境与证据入口

- 官方 `wechatide-skill` **0.3.11**，会话检查版本 equal、loginExpired=false、CLI token 未要求；使用完整安装路径 `C:/Program Files (x86)/Tencent/微信web开发者工具/wechatide.cmd`。没有读取真实微信 token 或账号文件。
- 首轮项目 `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-wp51-20261022-090d9be8`，窗口 s3；P2 修复续轮最终项目为 `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-wp51-listfix-20261022-3975db0b`，窗口 s4、fullMode，见 [source-list-project.json](source-list-project.json)。最终源/副本 **38 个 .js/.json/.wxml/.wxss 文件** SHA256 对照见 [source-manifest.json](source-manifest.json)，排除 `miniapp/config.js`，不含既有 `business-flow.prototype.html`。副本 config 开启 fake 并连接本轮核验 WSL 地址 `172.19.154.252:18911`，副本根 project 设置关闭 URL 校验；正式配置未改。
- 正常身份页面选择 `sim-boss` / `sim-frontdesk`，经真实会话/诊所接口进入工作台；老板 13900009502、牙医 13900009503，均为本批虚构账号。诊所“Point 隔离验收诊所”，数据库 `loopbase_wp51_20261022`。
- [session.jsonl](session.jsonl) 保存每次官方工具、参数、时间和结构化原始响应；`native-tools.ps1` 是点击、输入、读状态和截图封装。未使用 `setData`、业务 `callMethod`、直写存储或测试 HTTP 替代原生保存。switch 和清空输入用组件标准 change/input 事件；夹具准备和最终 SQL 回读单独声明。
- 首次送审 `c741174` 原始工具响应 **713 条：704 条成功、9 条校准失败**；这不是 704 项业务测试。失败包括五次冷启动/重开时 currentPage 读取、三次选择器/引号问题和一次官方 refresh 后 SDK 超时，均保留原始响应；应用断言失败与工具响应成功是不同层次。P2 修复续轮在同一 session 文件末尾追加，不改变这批历史计数。
- P2 修复完成时官方工具累计 **804 条：791 成功、13 失败**。续轮四次 SDK 探针/点击超时保留；新增记录显式携带 project 路径。直接 Computer Use 的未确认导航不计入这些官方工具响应或业务通过。
- 后续可复用的过程脚本及完整文本日志：`permission-walk.ps1/.log`、`repeat-walk.ps1/.log`、`detail-walk.ps1/.log`、`relogin-walk.ps1/.log`。这些是已经执行的有状态路径，不能对保留夹具整段重复运行。D01/D02 逐步执行及断言在 session 原始记录中。

## 实际流程

| 用例 | 初始数据、操作及结果 | 关键记录 |
|---|---|---|
| D01 | 王五 1→张三 2→李四 3，余额均 0；老板正常登录，查李四，奖励空态→10.5 拒绝保留→同次 20/10→明确新增相同 20/10；张三 40、王五 20、李四来源两事项，冻结来源可回看；重开/返回后仍两笔 | `03-source-empty.png`、`04-invalid-reward.png`、`05-first-reward.png`、`06-reward-detail.png`、`07-reward-history.png`，session 原始响应 |
| D02 | 独立患者 8 张三（调整验收）/来源 9，HTTP 夹具原奖 20，开始无其他变动；原奖关联扣 5→15；10.5、**确认字段确已清空**的空原因、扣 16 均拒绝；另填扣 3 后取消，仍 15；补历史未兑现 40→55；最终原奖 20、扣减 -5、补加 40 三条，原奖未改 | `11-d02-insufficient.png`、`12-d02-final-history.png`；最终互查见 `detail-walk.log`、`21-original-with-adjustment.png`、`22-historical-reason.png` |
| D03 | 正常退出→牙医登录，默认 Point 拒绝；老板正常登录打开，牙医重新登录看余额 55 和三条记录，无编辑入口；老板关闭，牙医重新进入拒绝且条目缓存为空，原患者资料仍能打开；开关历史两条 | `permission-walk.log`、`13-dentist-default-denied.png`、`14-owner-permission-on.png`、`15-dentist-read-only.png`、`16-owner-permission-off.png`、`17-dentist-closed-denied.png`；伪造写的真实 HTTP 403 见 `../runtime-dentist-write.log`，不冒充 UI 点击 |
| D04 | 独立来源赵九 7→胡八 6，开始零奖励；仅该来源的真实 INSERT 注入 8 秒延迟，第一次保存后实际读到 busy=true，再点同一保存按钮；结果一条 +1，历史一事项，胡八余额 1；延迟函数/触发器 finally 清理。服务实际重启后，双方再经正常 UI 退出/全新登录回看 | `repeat-walk.log`、`19-repeat-result.png`、`20-repeat-source-history.png`；`relogin-walk.log`；`25-post-restart-owner.png`、`26-post-restart-dentist.png` |
| D05 | 消费者历史/领取人分区、空态、错误、取消、原奖↔扣减、历史补录原因、奖励/调整筛选、返回原资料/列表/工作台均实际走查；重复新增后返回曾困住，修复并保留 handler 红绿回归；最终新源码重新开窗后核对原奖 20、关联扣减 -5、余额 55、调整两条/奖励一条筛选。实际调用滚动到底部，保存/取消可见 | `detail-walk.log`、`18-form-bottom.png`、`21-original-with-adjustment.png`、`22-historical-reason.png`、`23-reward-filter.png`、`24-final-owner-workbench.png`，最终正常登录返回 `27-final-owner-workbench.png` |

首轮 lite 模拟器截图约 306×660，P2 fullMode 截图为 648×1402；两者不是两种真机覆盖。作者实际查看了奖励表单、余额/历史、牙医只读、表单底部及修复后两级/单级列表截图；白底卡片和分区留白、Tab、主按钮、底部取消可读可达。没有将此描述为真机适配或所有设备像素验收。

## 真实库回读与重启

受保护 [readback.sql](readback.sql) 只读本批指定数据库，[db-readback.json](db-readback.json) 是实际 SQL 结果：9 份患者资料、5 个账户、5 个奖励事项、4 个调整事项、2 个设置事项、11 个条目。账户余额为王五 20、张三 40、调整演练张三 10、胡八 1、调整验收张三 55；**守恒违规 0，D04 来源奖励数 1，延迟函数/触发器均 0，牙医权限 false**。

4 笔调整包含下述校准夹具两次扣减和正式 D02 的扣减/历史补加，不能将全库计数当 D02 三条。`../runtime-fixture.json` 明确区分 `calibrationZhang/calibrationLi` 和 `correctionZhang/correctionLi`。

`../runtime-snapshot.json` 保留全部患者/余额/条目/消费者奖励/设置历史；旧 JVM 15421 经端口、命令和数据库验证后停止，新 JVM 19052 使用原库，`../runtime-verify.log` 的全新会话深比较通过。正常 UI 的再次退出/重登及回看单列在 `relogin-walk.log`，与 Node HTTP 互不替代。

## 保留的校准与真实修复

1. 官方 SDK 冷启动 currentPage 曾返回空路径，先获取 state 后恢复；错误 CSS（Windows cmd 引号丢失）和不存在的 bindtap 选择器造成工具失败，改为标准单引号属性和页面现有 selector。缺少 busy 字段的工作台不等于 busy=true。未用增加超长等待掩盖失败。
2. 原 D02 校准患者 4/5：CLI `--value ''` 实际没有清空 textarea，原非空原因仍在，额外一次合法扣减 5 被保存，余额为 10。**这不是空原因能保存的产品缺陷。所有记录保留，没有删账或 SQL 改余额。** 改用标准 input 事件 `{value:""}` 并读模型确认空后，重新通过正式 HTTP 建独立患者 8/9、单笔 20 原奖，完整重跑 D02。校准截图 `10-empty-input-calibration.png` 和原始响应均保留。
3. 第一次历史补加后的断言误读了 result 视图不展示的旧 `balance` 字段 15；实际保存结果 `entries[0].balanceAfter=55`。未重复保存，返回账户重新读取为 55 且三条后通过；原始断言失败如实保留。
4. 真正产品问题：重复新增奖励积累中间 result 返回路线，修复为不将临时 result 压栈；未知提交进入另一患者时抬头归属先恢复原患者；未提交调整恢复前台时显示清零余额，修复为重新读当前余额并重算预览。这三者各有正式 handler 失败→修复后通过日志；最后一项未声称已在原生注入后台生命周期。
5. 最后 JS 修复复制到隔离项目，官方 refresh 后 automator 超时；按已知方式仅关闭/重新打开本项目，重启服务期间间隔后返回 newopen s3、实际页面恢复。新源码下重新完成 D05 与服务重启后正常登录回看；最终源/副本 hash 再核对，未用旧副本冒称新源码。
6. 独立首轮 P2：旧列表 07 只有完整推荐链，没有实际数量。修复后按事项实际条目显示领取人和 Point。s3 SDK 再次 getData/点击超时，独立者只读建议新路径 fullMode，不参与实现；新 s4 仍一次探针超时，随后仅一次官方 `simulator_open_page pages/index/index` 重建页面栈后恢复。恢复前曾用 Computer Use 观察窗口并尝试隔离 lite 导航，未确认业务效果，未用它作为验收；观察到另一旧主窗口后未操作其业务，未关闭旧主窗口、退出整个 IDE 或清缓存。全程没有重建或改写账目。

## P2 定向实操闭合

最终 s4 重新正常选择 sim-boss 登录，查原 D01 李四，实际读取两个 reward card 的**渲染文字**，每个都含“张三 · 推荐奖励：20 Point”和“王五 · 推荐带来的额外奖励：10 Point”；DOM 恰有四行实际领取人。再查独立 D02 来源患者 9，单笔卡片只有张三（调整验收）20 Point、恰好一行领取人，进入详情仍为一条原奖 20。正常返回患者/列表/工作台。

实际断言与过程见 [source-list-walk.log](source-list-walk.log) / [脚本](source-list-walk.ps1)；最终截图 [30 双级两笔](30-fixed-source-two-rewards.png)、[31 单级一笔](31-fixed-source-single-reward.png)、[32 返回工作台](32-fix-final-workbench.png)。作者实际查看 30/31 像素，列表数量可见。`../source-list-persistence.log` 全新会话再深比较原重启快照一致，证明定向只读走查没有新增奖励、改余额或权限。最终 38 文件 manifest 对应 source-list-project.json 的 s4 副本。

原生没有实际注入关系变更冲突、网络断回包或未知保存恢复；这些在真实 HTTP/PG 与正式 Page handler 中测试并标注，原生不冒称覆盖。真实微信授权、患者本人入口、真机、公众号推送、兑现/申请及生产不在本轮范围。

## 独立复核结论（2026-10-22）

`/root/wp51_acceptance` 对最终 `2d36556` 复核通过；[正式本地 Task 验收报告](../../2026-10-22-wp5-1-acceptance.md)已落盘。验收者未重新操作 UI，实际检查首轮关键截图 05/07/12/15/18/21/25/26 和最终 30/31/32，核对渲染文字及原始响应：758/759 行两张卡片分别显示张三20/王五10，760 行四个领取人元素；783/784 行单级张三20及一个元素，与当前源码一致。

最终 38 个运行文件源/实际 s4 副本/manifest 哈希匹配；804 个官方响应为 791 成功、13 校准失败，首 713 条原记录完整保留。验收者两轮 WSL 只读 SQL 回读均与本目录 `db-readback.json` 完全一致，未改账务或设置；详见 [independent-final-artifact-audit.json](../independent-final-artifact-audit.json)。原生 P2 已关闭，HTTP/PG/Node 与 DevTools 的已测及未测边界仍按上文保留。

## Sol/high 第二路修复后的原生走查与独立复核

作者将当前points.js/wxml复制到同一s4隔离项目，核对38个运行文件源/副本哈希一致，记录于 [sol-review-manifest.json](sol-review-manifest.json)。使用官方工具正常老板登录，完成消费者9→同次奖励→领取人8的精确原奖8（20 Point）及已有-5关联调整→关联扣减表单显示余额55、填3后取消→原奖→原消费者同次奖励→工作台；无新账目或权限变更。实操脚本/断言见 [sol-review-walk.ps1](sol-review-walk.ps1) / [sol-review-walk.log](sol-review-walk.log)。

截图：[33消费者精确原奖入口](33-sol-source-entry-link.png)、[34领取人原奖及调整](34-sol-exact-entry-and-adjustment.png)、[35返回同次奖励](35-sol-back-to-source-reward.png)、[36工作台](36-sol-final-workbench.png)。作者实际查看33/34，Spec审查者独立查看33/34/35并核对原生记录。新 [sol-review-session.jsonl](sol-review-session.jsonl) 67个官方响应全部成功，与旧804分文件保留，不累加为测试数。新会话 [sol-review-runtime-verify.log](../sol-review-runtime-verify.log) 深比较原快照一致。

非实现者 `/root/wp51_sol_spec`（gpt-6-sol/high）对固定 `603357e` 的源代码、上述证据及独立Node回归复核PASS，SOL-F1关闭；没有自己重跑UI。Standards独立PG44项通过、SOL-S1关闭。完整结论见[第二路报告](../../2026-10-22-wp5-1-sol-review.md)。本轮只定向重走新入口，未重跑全部D01–D05，未验证真实微信、真机或生产；旧未覆盖边界继续保留。
