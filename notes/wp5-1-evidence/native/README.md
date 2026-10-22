# WP5.1 开发者工具实操证据

这是 Windows 官方微信开发者工具的真实小程序页面实操，后端是 WSL 中本批隔离 fake 服务，非 HTML 原型。作者 root Codex/GPT-6，独立验收另行裁定。

## 环境与证据入口

- 官方 `wechatide-skill` **0.3.11**，会话检查版本 equal、loginExpired=false、CLI token 未要求；使用完整安装路径 `C:/Program Files (x86)/Tencent/微信web开发者工具/wechatide.cmd`。没有读取真实微信 token 或账号文件。
- 项目 `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-wp51-20261022-090d9be8`，仅操作本项目窗口 s3。源/副本 **38 个文件** SHA256 对照见 [source-manifest.json](source-manifest.json)；只排除 `miniapp/config.js`。副本 config 开启 fake 并连接本轮核验 WSL 地址 `172.19.154.252:18911`，副本根 project 设置关闭 URL 校验；正式配置未改。
- 正常身份页面选择 `sim-boss` / `sim-frontdesk`，经真实会话/诊所接口进入工作台；老板 13900009502、牙医 13900009503，均为本批虚构账号。诊所“Point 隔离验收诊所”，数据库 `loopbase_wp51_20261022`。
- [session.jsonl](session.jsonl) 保存每次官方工具、参数、时间和结构化原始响应；`native-tools.ps1` 是点击、输入、读状态和截图封装。未使用 `setData`、业务 `callMethod`、直写存储或测试 HTTP 替代原生保存。switch 和清空输入用组件标准 change/input 事件；夹具准备和最终 SQL 回读单独声明。
- 完成时原始工具响应 **713 条：704 条成功、9 条校准失败**；这不是 704 项业务测试。失败包括五次冷启动/重开时 currentPage 读取、三次选择器/引号问题和一次官方 refresh 后 SDK 超时，均保留原始响应；应用断言失败与工具响应成功是不同层次。
- 后续可复用的过程脚本及完整文本日志：`permission-walk.ps1/.log`、`repeat-walk.ps1/.log`、`detail-walk.ps1/.log`、`relogin-walk.ps1/.log`。这些是已经执行的有状态路径，不能对保留夹具整段重复运行。D01/D02 逐步执行及断言在 session 原始记录中。

## 实际流程

| 用例 | 初始数据、操作及结果 | 关键记录 |
|---|---|---|
| D01 | 王五 1→张三 2→李四 3，余额均 0；老板正常登录，查李四，奖励空态→10.5 拒绝保留→同次 20/10→明确新增相同 20/10；张三 40、王五 20、李四来源两事项，冻结来源可回看；重开/返回后仍两笔 | `03-source-empty.png`、`04-invalid-reward.png`、`05-first-reward.png`、`06-reward-detail.png`、`07-reward-history.png`，session 原始响应 |
| D02 | 独立患者 8 张三（调整验收）/来源 9，HTTP 夹具原奖 20，开始无其他变动；原奖关联扣 5→15；10.5、**确认字段确已清空**的空原因、扣 16 均拒绝；另填扣 3 后取消，仍 15；补历史未兑现 40→55；最终原奖 20、扣减 -5、补加 40 三条，原奖未改 | `11-d02-insufficient.png`、`12-d02-final-history.png`；最终互查见 `detail-walk.log`、`21-original-with-adjustment.png`、`22-historical-reason.png` |
| D03 | 正常退出→牙医登录，默认 Point 拒绝；老板正常登录打开，牙医重新登录看余额 55 和三条记录，无编辑入口；老板关闭，牙医重新进入拒绝且条目缓存为空，原患者资料仍能打开；开关历史两条 | `permission-walk.log`、`13-dentist-default-denied.png`、`14-owner-permission-on.png`、`15-dentist-read-only.png`、`16-owner-permission-off.png`、`17-dentist-closed-denied.png`；伪造写的真实 HTTP 403 见 `../runtime-dentist-write.log`，不冒充 UI 点击 |
| D04 | 独立来源赵九 7→胡八 6，开始零奖励；仅该来源的真实 INSERT 注入 8 秒延迟，第一次保存后实际读到 busy=true，再点同一保存按钮；结果一条 +1，历史一事项，胡八余额 1；延迟函数/触发器 finally 清理。服务实际重启后，双方再经正常 UI 退出/全新登录回看 | `repeat-walk.log`、`19-repeat-result.png`、`20-repeat-source-history.png`；`relogin-walk.log`；`25-post-restart-owner.png`、`26-post-restart-dentist.png` |
| D05 | 消费者历史/领取人分区、空态、错误、取消、原奖↔扣减、历史补录原因、奖励/调整筛选、返回原资料/列表/工作台均实际走查；重复新增后返回曾困住，修复并保留 handler 红绿回归；最终新源码重新开窗后核对原奖 20、关联扣减 -5、余额 55、调整两条/奖励一条筛选。实际调用滚动到底部，保存/取消可见 | `detail-walk.log`、`18-form-bottom.png`、`21-original-with-adjustment.png`、`22-historical-reason.png`、`23-reward-filter.png`、`24-final-owner-workbench.png`，最终正常登录返回 `27-final-owner-workbench.png` |

屏幕为模拟器约 306×660 图像。作者实际查看了奖励表单、余额/历史、牙医只读和表单底部截图；白底卡片和分区留白、Tab、主按钮、底部取消可读可达。没有将此描述为真机适配或所有设备像素验收。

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

原生没有实际注入关系变更冲突、网络断回包或未知保存恢复；这些在真实 HTTP/PG 与正式 Page handler 中测试并标注，原生不冒称覆盖。真实微信授权、患者本人入口、真机、公众号推送、兑现/申请及生产不在本轮范围。
