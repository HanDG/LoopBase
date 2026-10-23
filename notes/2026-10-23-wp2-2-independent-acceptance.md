# WP2.2 实现独立验收

日期：2026-10-23。作者范围 `a0ddc80fc391e2d960e0850b6051343f57ef9850..9cd3da71c48d8f925706dd12358be967a34227ac`。依据[已通过子计划 v0.3](../docs/superpowers/plans/2026-10-22-dental-member-access.md)。根 Codex 是实现及后续修复作者，不担任独立验收者。以下为独立者返回结论的归档，修复后的独立结论另追加，不用首轮结论提前放行。

**最终状态：WP2.2 本地 Task 独立验收 PASS，唯一 P2 已关闭。** 非修复作者 Astra/xhigh 对固定 `8b19df002b5fd1a0d88a6e8c532345df9149fd83` 给出最终结论，第二路 Sol/high 定向复核 PASS。E01 真实微信/真机及生产不在此放行范围。详见末节。

## 首轮：待修复，一项 P2

- `/root/wp22_implementation_acceptance`，Codex / `gpt-6-astra` / `xhigh`，未参与实现、非产品经理，固定 `9cd3da7` 只读验收。
- `/root/wp22_sol_independent`，Codex / `gpt-6.1-sol` / `high`，无历史继承的第二路独立复核，未参与实现或修复。
- Astra 曾返回用量错误，根误判其尚未开始；恢复后核实此前已完成 Node 及全量后端测试，不把该工作删除或冒称由 Sol 执行。Astra 后端于 10:27:07 +08 完成；Sol 于 12:34:42 开测，无共享测试库重叠。Sol 首轮因协调核对主动中断，未完成结果不计验收，后独占重跑。

### P2：迟到手机号事件借用新流程

位置：`miniapp/pages/member/member.js` 原 73–80 行。保持 scene 与 token 不变：开始 A → 取消 → 开始 B → A 的迟到 `getPhoneNumber` 事件到达。处理器取当前 `_phoneFlow=B`，消费 B 的等待状态，再以 B 的 operationId、新 loginCode 和 A 的 phoneCode 提交。Astra 使用正式 Page handler 在 WSL 实际复现，Sol 亲自执行并确认。

原反例输出：`loginRequestsFromStaleEvent=1`、`newPhoneFlowConsumed=true`、`submittedUnderNewAttempt=true`、`oldPhoneMaterialUsed=true`，断言期望 0 实际 1。见[原反例](wp2-2-evidence/independent-phone-event-baseline.cjs)及[输出](wp2-2-evidence/independent-phone-event-baseline.log)，仅针对固定旧提交；它没有事件 dataset，不能拿原脚本在修订后静默拒绝作为充分修复证据。

反例证明错误消费新流程和发送旧材料，未证明越权授权成功；fake provider 仍核对双材料配对。现有 30 组合都更换 token，掩盖同 token 重开。因此 U05 首轮未通过，不能依据绿色旧测试宣称完整通过。要求将原生按钮事件绑定其原始 attempt，失配不清新 `_phoneFlow`，补迟到同意及拒绝。

### 独立执行与覆盖边界

| 独立者 | 实际执行 | 证据 |
|---|---|---|
| Astra/xhigh | WSL `bash scripts/backend-pg-tests.sh`：360 tests，0 failures/errors/skips，19 个具体 IT 门禁；总时长 03:22，10:27:07 +08 完成 | [全量日志](wp2-2-evidence/independent-astra-backend.log) |
| Astra/xhigh | 六套正式 member/owner/资料/Point/T10/T7 Node 回归通过；随后额外反例失败 | 原输出在代理工具记录，未补造独立日志 |
| Sol/high | WSL Maven 指定 MemberAccessIT、MemberConcurrencyIT、LocalMemberPhoneAuthorizationTest：56+57+3=116 项，0 失败/错误/跳过，12:37:29 完成 | [关键回归](wp2-2-evidence/independent-sol-backend.log)；[中断轮](wp2-2-evidence/independent-sol-interrupted.log)不计通过 |
| Sol/high | 六套 Page/T7/T10 全过；内存移除 `_owns` 后断言实际失败；独立确认手机号反例 | [页面](wp2-2-evidence/independent-sol-pages.log)、[守卫负例](wp2-2-evidence/independent-sol-flow-negative.log) |
| 两位 | 只读核对 42 个源文件与 s10 副本哈希、三份相同业务快照、原生截图；未操作 UI 或联调库 | [作者原生证据](wp2-2-evidence/native/README.md) |

两位均核对两阶段权限/事务、provider 锁外置换、精确白名单、管理员重授权、本人固定 DTO、proof/凭证/号码/角色/诊所动态校验、renew CAS、生命周期失效、恢复 max+1、老板员工权限保留及 enable 审计锁序。未发现第二项实质代码缺陷。

覆盖说明：C02 直接新增证据主要是 enable 锁序，C08 主要是 merge/enter；没有把旧 bind/换号与 authorize、authorize/merge 的所有组合称为已实测。Sol 建议后续补同 operation 不同载荷、旧 bind/authorize 的更直接交错断言；独立者未找到这些组合的可达错误，作为非阻塞补测建议保留。

两位结束时 HEAD 仍 `9cd3da7`、工作树干净，测试进程退出，交回根单写修复。真实微信手机号能力、应用/材料归属、真实同意与真机 E01 维持外部未就绪，不另作本地阻塞；不覆盖生产。

## P2 修复及作者验证

根接回唯一写入后，原生按钮使用不可复用的渲染 attempt、`wx:key` 与事件 dataset；tap 捕获原按钮 attempt，立即准备下次按钮的新 key。手机号回调仅能消费匹配的 `_phoneFlow`，旧同意/拒绝都不改变新流程。拒绝或登录失败后再次尝试也使用新按钮 key，不只在取消时更新。

新[回归](wp2-2-evidence/phone-event-check.cjs)在旧正式实现实际[失败](wp2-2-evidence/phone-event-red.log)，保持同 token/同 scene，覆盖取消、隐藏、诊所往返、身份重选、重新开始及拒绝后重试，分别迟到同意/拒绝，共 12 种；断言不登录、不提交、不消费新 flow、不改页面/存储，新事件仍只执行一次。原 30 组合保留，补真实事件 dataset，而非删除 token 归属检查。[页面回归](wp2-2-evidence/phone-fix-pages.log)全部通过，[移除守卫负例](wp2-2-evidence/phone-fix-unsafe-negative.log)仍失败。

本次修复未改后端、DDL、配置或依赖，后端全量沿用同一代码的独立 360 项，不声称又运行一次。[开发者工具补证](wp2-2-evidence/native/phone-fix/README.md)完成：正常本人重登、原生按钮渲染/tap/cancel及key更新，当前42文件与两份副本一致，业务快照不变；45个官方响应含5个冷启动工具错误，未假称真实手机号回调。已实际查看新截图18/19。提交修复停写后，交原独立者定向复核；当前仍待复核。

## 定向复核：P2 关闭，本地 Task PASS

修复提交 `8b19df002b5fd1a0d88a6e8c532345df9149fd83` 后作者停写。原两位非作者只读定向检查 `9cd3da7..8b19df0`，均确认结束时 HEAD 不变、工作树干净、测试结束；未参与修复，未写报告/提交、未操作窗口或联调库。

**Astra/xhigh 最终结论：P2 已关闭；WP2.2 本地 Task 独立验收 PASS。** 事件绑定原按钮 attempt，迟到事件不能消费新 `_phoneFlow`；拒绝或登录失败后的下一按钮也用新 key。实际在 WSL 依次执行新 `phone-event-check.cjs`、原 member、owner、资料、Point、T10、T7，全部通过，见[独立页面日志](wp2-2-evidence/phone-fix-independent-astra-pages.log)。

独立者使用[进程内替换脚本](wp2-2-evidence/phone-fix-independent-astra-negative.cjs)，分别加载旧提交实现和移除新事件守卫，新回归均以 exit1 在“旧事件不得发起 wx.login”处失败，见[旧实现负例](wp2-2-evidence/phone-fix-independent-astra-baseline-negative.log)、[守卫负例](wp2-2-evidence/phone-fix-independent-astra-guard-negative.log)。新事件正常执行一次，排除了全部拒绝回调的假通过；未修改工作树。

**Sol/high 第二路定向 PASS，P2 关闭，无新实质回归。** 独立运行新12交错及原member30组合、同token迟到401、普通/管理员恢复，见[第二路日志](wp2-2-evidence/phone-fix-independent-sol-pages.log)。独立确认42源码与两份副本全部相同、两份新增快照与原最终快照相同，并实际查看截图18/19。两位都核对了补证边界，未把精准迟到交错冒称真实微信回调。

后端 diff 为空，最终使用 Astra 首轮独立全量 **360项/19具体IT、0失败/错误/跳过**，及 Sol 首轮 **116项、0失败/错误/跳过**作为各自实际结果，不相加、不冒称修复后重跑后端。唯一实质发现已关闭，无未关闭本地阻塞；首轮非阻塞补测建议保留，不声称穷尽所有参数排列。

两位结束后根仅接回本报告、证据及进度主记录的归档写入权，不改被审产品/测试源码、不勾计划checkbox/dashboard、不开展WP3.2。**E01外部未就绪**：真实手机号能力、应用/材料归属、真实授权回调及真机未验收；不代表身份M5、诊所试用或生产GO，未push/发布/部署。
