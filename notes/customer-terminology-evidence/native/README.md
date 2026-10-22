# “客户”称呼：开发者工具定向实操

日期：2026-10-22。已验证源码固定为 `de84ea5a1374117b530e9be3eefbea611f022c68`，**本轮原生定向实操通过**；只新增实操证据和同步主记录，未改产品代码。作者为当前根Codex，未声称新增独立复审或全WP验收。

## 环境及真实性

- 官方wechatide-skill 0.3.11，门禁实际返回版本equal、loginExpired=false、cliTokenRequired=false。使用本机官方 `wechatide.cmd -c Codex`，不上传、预览或调用真实微信发送。
- [project.json](project.json)记录最终隔离副本/fullMode窗口s5；38个运行文件与当前源码逐一匹配，见 [source-manifest.json](source-manifest.json)。仅隔离config启用fake身份及WSL18911，禁用URL校验；仓库正式config未变，未运行HTML原型。
- 后端为当前源码重新打包的jar，仍连接原 `loopbase_wp51_20261022`。旧PID2829经命令、端口及库名核对后停止，新PID5492启动；见 `runtime-stop.log`、`runtime-start.log`、`package-after-stop.log`。新jar SHA256：`266A1047FCB3EE53648D3B3E1398A60B8414589C85B83F9B292284142C894834`。没有seed、重置或改写旧账。
- 通过正常模拟老板/牙医入口登录、官方元素tap/input、页面数据读取、渲染文字和截图断言验证；未setData、调用业务方法或直写存储来替代操作。过程为 [walk.ps1](walk.ps1) / [walk.log](walk.log)，官方工具原始响应单独保存于 [session.jsonl](session.jsonl)。

## 实际操作范围

| 项目 | 操作与核对 | 截图 |
|---|---|---|
| 老板工作台 | 正常老板登录，读取实际渲染文字，确认“客户资料与推荐登记”“登记客户”“查找客户” | [01](01-owner-workbench.png) |
| 登记校验 | 打开“登记客户”；空输入保存、手机号12保存均拒绝，错误及输入保留 | [02](02-registration-validation.png) |
| 重复资料 | 填不同姓名与已有号码13900009609后保存；真实后端拒绝覆盖，实际点击“打开已有资料”，原姓名仍为李四（调整验收） | [03](03-duplicate-customer.png) |
| 取消与查找 | 填取消登记测试/13900009791，使用顶部返回放弃草稿；回列表后搜索该号码为0；按“客户姓名或手机号”查原资料成功 | [04](04-customer-search.png) |
| 奖励来源与错误 | 客户资料→带来的奖励→新奖励，渲染“由这位客户带来的奖励”“来源客户”；10.5拒绝，取消后仍仅原一笔奖励；打开详情核对来源客户 | [05](05-reward-form-validation.png)、[06](06-reward-source.png) |
| 原奖及调整返回 | 同次奖励→领取人8原奖8；原奖20/已有调整-5；关联扣减读取余额55，输入3与原因后取消；回原奖，再返回原消费者同笔奖励，最后工作台 | [07](07-original-and-adjustment.png) |
| 牙医与结束状态 | 正常退出老板→牙医登录，查客户及“客户 Point”入口，核对关闭权限拒读、无记录及写能力；再正常退出→老板登录 | [08](08-dentist-denied.png)、[09](09-final-owner-workbench.png) |

完整walk退出0，32条过程断言通过，末尾PASS；不将这些断言或工具调用数量换算为WP验收用例数。新建成功、新奖励保存、开关写入等已有完整业务用例本轮未重复；本轮的登记及Point操作均为拒绝、读取或取消。

## 最终核对

[final-audit.json](final-audit.json)重新计算38个源/实际副本/manifest哈希全部相同，产品源码相对de84ea5没有改动。`session.jsonl`归档245个官方响应：241成功、4失败（窗口未开1、SDK超时2、旧选择器等待1），**不是245项测试**；初次手动关窗失败及门禁查询未计入该文件，失败经过仍在下节说明，不隐藏或计作通过。

实际查看截图00、02、03、04、06、07、08、09，核对“客户资料”“登记客户”“查找客户”“来源客户”、错误展示、原奖/调整和最终老板工作台。截图为648×1402的模拟器图，不当成真机适配。

原进程停止前、当前jar重启后及实操后均以新会话回读，见 `persistence-before.log`、`persistence-after-restart.log`、[persistence-final.log](persistence-final.log)。最终受库名保护的SQL [db-readback.json](db-readback.json)与保留的旧回读逐项完全相等：9客户、5奖励事项、4调整事项、2设置事项、11条目，余额保持20/40/10/1/55、守恒违规0、牙医查看仍false、延迟函数/触发器仍0。没有新客户、奖励、调整或权限变更；4调整仍含旧校准记录，没有删改历史事实。

## 校准与失败保留

1. 第一遍打包因运行中的jar文件占用在repackage失败，原日志保留于 `package.log`；核验后停止本任务fake进程再打包成功，未clean目录或修改其他进程。
2. 旧副本初次关窗失败；运行时随后确认找不到该项目窗口，按原副本开窗后页面可见新称呼，但getData/querySelectorAll连续超时。保留运行时、两次超时、截图 [00](00-initial-window.png)及再次关闭成功记录；只关闭本任务窗口。新路径/fullMode副本连接恢复，未退出整个IDE、清缓存或改AppID。
3. 作者实操脚本误用PowerShell只读变量HOME，在正常老板登录后中止；改为任务变量，原过程保留 `walk-script-variable-failure.log`。此时没有提交业务数据。
4. 脚本把bindtap当作可查询属性，元素等待超时；保留 `walk-selector-failure.log`及原始失败响应。读取实际outerWxml核对后改用已有primary/class选择器；顶部返回用于取消登记草稿。探测:last-child未实现预期筛选，仅读取文字，未用其点击。未修改生产页面来迁就测试。

这些均为工具/脚本校准，未将其当作产品失败或业务通过，也没有删除旧验收证据。

## 证据边界

本轮是当前称呼的原生定向验证，非重跑全套WP5.1 D01–D05。现有244项WSL测试、11/13组Page回归及原型自检见[上层记录](../README.md)，不冒称本次重复执行。客户本人授权入口、真实微信、真机、通知及生产未验证。
