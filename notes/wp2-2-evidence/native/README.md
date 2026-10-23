# WP2.2 官方微信开发者工具实操

日期：2026-10-23。作者根Codex，独立验收前的实施证据。使用本机官方wechatide-skill **0.3.11**，门禁equal、loginExpired=false、cliTokenRequired=false。未获取/输出CLI令牌、真实微信授权code、session_key或Bearer；不调用公众号发送、预览、上传、云操作。

## 环境与版本

- 后端在WSL运行，独立`loopbase_wp22_20261023_0938`/18922；仅本任务fake。原WP5.1 PID5492经命令/库名/端口核验后停止，旧库保留。新运行PID13331→重启后的17436；[准备](start-runtime.sh)、[重启](restart-runtime.sh)及package日志完整保留。
- 当前jar SHA256 `8af8b0b48ba9bb17d2a91a5f1dcf1ce690a9bec42411310d2dd7152f1669808e`，见[jar-current-sha256.txt](jar-current-sha256.txt)。V1–V6由空库真实执行，重启同库不seed、不改业务事实。
- [prepare.ps1](prepare.ps1)创建新Temp副本；仓库正式config仍默认关闭模拟授权。只有隔离config设置WSL地址、fake双材料及fake身份，项目关闭URL校验。AppID沿原项目，不读取secret。
- [最终project](project-final.json)/窗口s10与[当前manifest](source-manifest.json)中**42个运行源文件**逐一匹配。D01–D05使用s7/s8，[源manifest](source-at-d01-d05.json)当时匹配；随后只补不可用提示和工作台角色门。首遍D06 [manifest](source-at-first-d06.json)尚未加工作台门，故明确保留失败，最终s10重跑相关流程。没有把旧截图伪称最终全部文件已复跑。

## 原生操作

| 组 | 实际动作与核对 |
|---|---|
| D01 | [walk-customer](walk-customer.ps1)/[log](walk-customer.log)：预建张三授权/复用，显示张三/尾号2201/诊所/模拟；DTO六字段，无内部情况或Point。重登复用有效依据 |
| D02 | 授权前取消、缺姓名、空姓名错误、填写后取消；新材料重来补姓名李四，保存、退出重登不重建。截图[错误](02-name-validation.png)、[保存](03-new-customer.png) |
| D03 | 已登录牙医没有手机号授权时仍要求授权；独立授权后本人建档“牙医本人”。[最终walk](walk-final.ps1)/[log](walk-final.log)又走其他scene、只含scene/tenantName的“我的诊所”、选回自己的诊所、直达staff路由拒绝及返回 |
| D04 | 隔离DB [慢提交夹具](slow-enter.sql)令实际enter在途6秒，先读busy=true再重复点击，只有一份客户/来源/关系，随后正常回显；finally [清除](remove-slow-enter.sql)，最终SQL为0临时触发器。**真实断回包没有native实测**，未知结果由HTTP/Node证据验证 |
| D05 | [双窗口walk](walk-access.ps1)/[log](walk-access.log)：老板写原因；确认取消一次，状态不变；确认停止，客户另一窗口旧会话GET立即401、清空原本人视图，普通重登不能恢复；同人FRONTDESK仍可工作，且无访问管理tab；老板明确恢复，原有效依据新进入成功。截图[停止](07-owner-stopped.png)、[旧会话拒绝](08-old-member-rejected.png)、[牙医仍可用](09-dentist-still-works.png)、[恢复](10-owner-restored.png) |
| D06 | 390px iPhone12/13(Pro)模拟器；客户与老板长历史滚到底并看截图；错误、取消、返回、缺scene、权限失效、退出重登；重启当前jar同库后新会话重入。最终[不可用提示](13-current-unavailable.png)、[客户不能进员工台](15-member-not-staff.png)、[当前本人页到底](17-current-member-bottom.png) |

元素交互使用官方tap/input/标准picker change；没有setData、调用业务handler或写token存储来替代操作。**平台确认结果通过官方wx.showModal mock分别控制取消/确认，授权不可用视图通过官方wx.request受控503**；这些明确是平台边界模拟，业务API/持久化均实际执行，不称真实弹窗按钮或真实微信授权。全部mock在finally恢复，最终审计再次检查无残留。

作者实际看过02/03/05/07/08/10/13/15/17截图；390px实际页面宽390，未见视觉横向挤出。SDK的scrollWidth返回null，**没有将其算成DOM无溢出断言**；未测320px或真机。

## 持久化与审计

[新会话重启前](persistence-before.log)/[重启后](persistence-after-restart.log)均通过真实HTTP验证FRONTDESK商户清单与独立clinic元数据、有效依据复用、最小本人回显。三个受库名保护的SQL快照[前](db-before-restart.json)/[后](db-after-restart.json)/[最终](db-final.json)完全相等：3客户、3依据/关联、真实创建来源、MEMBER停止/恢复版本及完整经过、原Point余额12和条目不变，临时触发器0。会话和enter操作按新进入正常增加，不把这些认证记录误说成零变化。

[final-audit.ps1](final-audit.ps1)/[结果](final-audit.json)核验当前42文件、三份业务事实快照相等、mock恢复及390px。当前归档337个官方响应：330成功、7工具错误，**不是337项测试**。后续新增操作应重跑该审计，避免沿用计数。

## 校准、失败与边界

- s6热重载后SDK读页面超时、初始rawPath为空、双导航成功但ack超时等原响应留在[session.jsonl](session.jsonl)。只关闭本任务s6，换完整源码新路径s7后完成；未退出整个IDE或清缓存。
- 两次选择器校准：page/button[data-id]没有命中实际view；读WXML后用.sim-item。另一次假定热重载仍停客户页，实际已到index，核对currentPage后重进。未删除错误响应。
- 工具把null data表示为{}，最初取消断言失配；[原log](walk-customer-null-calibration.log)保留，改核对无patientId后整段重跑；没有改产品迎合工具。
- [首遍D06失败](walk-final-member-route-failure.log)实际发现MEMBER旧工作台入口问题。修复前正式Page负例失败，修复后所有相关Page回归和最终native staff路由拒绝通过。
- E01真实手机号平台能力/配对/应用归属/真实账号授权、真机、通知、生产未验证。当前真实模式明确不可用，隔离fake本地验收不能作为真实放行。
