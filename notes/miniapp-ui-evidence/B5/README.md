# B5 全量UI收口（本地FAKE限定PASS）

2026-11-05，非作者 `/root/b5_final_acceptance`（Codex / gpt-6-astra / high）完成源码审查及最终验收：**P3静态审查、UI-08、UI-09、UI-10均PASS；全量UI本地PASS（FAKE限定）**。见[独立验收记录](final-independent-acceptance.md)。下文保留Terra交回时的范围、失败与限制；不是由作者自行升级结论。

2026-11-05；执行者 `/root/b5_implementation_terra`，Codex / gpt-6.1-terra / high，执行期间唯一写入者；起点 HEAD `6e44b0b477d0d21f742e94eaa70f1ad14cc0ac77`，起始干净。**产品零修改；实现/修复作者不签独立验收。** 注册表15页与组件清点、旧证据可复用范围和保留理由见 [覆盖及审计](COVERAGE.md)，模板条件逐条枚举见 [template-branches.json](template-branches.json)。本轮未创建业务数据或执行保存成功链。

## 来源和环境

`git diff 716f3e9 HEAD -- miniapp` 空；[当次清单](runtime-manifest.json) 将旧副本80项逐个与 HEAD Git blob 的 SHA256比较，非配置项全匹配；`miniapp/config.js`、根 `project.config.json` 为现有本地配置覆盖，哈希在清单。未覆盖旧两份冻结清单。开发者工具现有工程在旧 runtime-path，SDK 3.17.6，CSS 320×568/window 320×500，见 [systeminfo.json](systeminfo.json)。实际工作台截图 [owner-320.jpg](owner-320.jpg)。WSL 现有 Java PID 51997 监听18981，未重启。WSL checkout HEAD `8d761c0` 加 app.wxss 修复，并非6e；title定向脚本及其 notices.js、config.js、request.js 等所需文件 blob核对一致；[日志](wsl-legacy-title.log) 退出0，旧标题精确映射/用户原文保留通过。`git diff --check` 无输出。旧SDK 3.17.5 与当前3.17.6不当作相同环境。

## 本轮操作与状态

- N01 从甲 OWNER [实际返回商户选择](n01-return2.json)，选乙后 [乙 1:2:OWNER](n01-b2.json)、[界面](n01-b-wxml.json)，再返回选甲 [1:1:OWNER](n01-a-restored.json)。初次 selector 不存在见 `n01-return.json`；重试后的首次选择得到甲，不能记为选乙，第二次才成功。经客户列表实际进13、积分、来源奖励及原奖，再逐级返回（`n01-patient13.json`、`n01-points.json`、`n01-source.json`、`n01-reward.json`、`n01-original.json`、`n01-original-back-state.json`、`n01-back-state-1/2.json`）。第三次误用积分返回selector在客户页失败（`n01-back-3.json`），后用客户工具栏返回。铃铛→已结束→申请2详情并返回，`n01-ended-detail.json` 读到 ENDED/CANCELLED、pending 0、实际15。预约正常空列表→计划列表含计划3与预约4，返回后通知及简报（对应 `n01-visits*.json`、`n01-plans*.json`、`n01-notices*.json`、`n01-briefing*.json`）；本轮没有打开老板计划3详情和通知详情，旧证见覆盖表。
- N02 profile真实退出至 `loggedOut=1`，选择现有牙医，唯一诊所自动进入；[工作台](n02-workbench-wait.json) FRONTDESK、scope `2:1:FRONTDESK`、briefingAllowed=false；经客户13实际进入 [积分拒绝](n02-points.json)，查看预约并返回；没有改开关。本轮未直接读取两个权限设置的服务端值，积分拒绝及简报关闭分别是可见结果。
- N03 本人入口是工具直接导航 `member?scene=clinic-a`（不是点击二维码）；[guard](n03-guard.json) 显示模拟身份且有relogin，点重新登录读得本人10余额85与两个计划。积分全部变动详情、申请历史→结束申请2、预约列表→计划1详情、通知72详情均有 `n03-*` 实际点击/读回及返回记录。未点手机号授权或建立绑定。注意 `n03-fixture.json` 为本地FAKE固定材料，非真实凭据。
- 本人退出、选员工身份并恢复甲，最终 [OWNER ready、scope 1:1:OWNER，hook=false](restore-owner.json)。本轮没有安装受控注入/请求钩子。13推荐日11-03、备注原文两行及联系版本2从 `n01-patients.json` 读回；14存在、10余额85、计划3当前step8及预约4从本轮数据读回。其余保护样本未全面核验，不能称本轮复核通过。

既有临时关系期旧奖励/人数、744换号中间态、未全面重核样本等限制保留。真实微信、真实手机号授权、真实LLM、真机、上传、部署均未执行；旧业务成功及受控证据仅在原范围复用。原始JSON的内层结果和route为准，不以点击返回的外层ok代替后续路由读回。文件SHA见 [SHA256SUMS.txt](SHA256SUMS.txt)。Terra停写后由非作者完成审查/验收，root仅修正文档索引及整合进度、统一提交；不push。旧原图和失败记录未重写。
