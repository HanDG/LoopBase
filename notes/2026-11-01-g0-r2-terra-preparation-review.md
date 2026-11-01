# G0 / R2 交接：Terra 定向复审记录

日期：2026-11-01。当前结论：**Terra完成修订，非修订作者root对本次文档一致性复核通过；G0未最终放行，R2不开发。** 下文首审“待修订”和原范围保留历史截点，最新结果见末节。本记录不是新实施计划，不修改已审契约或产品代码。

## 冻结范围与分工

- 用户要求拉取远端、读取交接并把合适工作交给6.1 Terra子Agent。root从`c42f3af`快进拉取至`50e8dd57b19a9373b4c0b2e5d5eda4a85d2cc386`，main / clean，与当次origin/main一致。
- 新增/更新五份文档：[交接说明](../docs/2026-10-31-g0-report-handoff-to-codex.md)、[G0报告](2026-10-31-wp7-1-g0-protocol-verification.md)、[来源索引](wp7-1-real-entry-evidence/provider-contract/sources.md)、[R2准备稿](../docs/2026-11-01-wp7-1-r2-minimal-scope-and-tests.md)和进度主记录。没有产品代码变更。
- root实际派发`/root/terra_r2_preparation_review`，工具Codex，委派模型`gpt-6.1-terra`，推理等级未另指定；非文档作者，只读审查R2准备稿与源码/现有用例的一致性，不承担G0最终协议放行。root并行核对G0证据声明、契约边界和相关接缝；只有root拥有归档写入权。
- 依据：[协作规则](../docs/superpowers/plans/2026-09-07-agent-development-workflow.md)、[WP7.1余项计划](../docs/superpowers/plans/2026-10-31-dental-real-miniapp-entry.md)、[WP2.2计划](../docs/superpowers/plans/2026-10-22-dental-member-access.md)和[业务补充契约](../docs/superpowers/specs/2026-10-09-dental-business-contract.md)。沿用户既定“不配新环境、不开发R2”边界，不因读到准备稿而自动开工。

## Terra实际返回的发现

以下行号均对应冻结`50e8dd5`，是文档问题/未证实风险，不是已发生的生产故障。

1. **外部条件被写成本地开发阻塞。** 准备稿38行标题将P5–P9等账号、域名、白名单与隐私条件纳入“不得开发”的总前置；已审余项计划59行允许G0核准后、G1–G3未齐时开展隔离实现/HTTP stub，不启用真实客户。最小修订是分开隔离开发门槛和真实联调/部署门槛。“P4定稿”也须与实际裁定状态区分。
2. **令牌失效识别与缓存失效要求矛盾。** 准备稿99/103行及G14禁止按码识别失效，已审计划85/126行和准备稿D7（308行）却要求明确失效时使本地缓存失效。应允许安全识别已确认的失效响应、清除对应缓存；当前授权安全失败，仍不得自动重放旧phoneCode。主动提前过期不能替代已明确失效后的处理，识别错误也不等于自动重试。
3. **F8/F10不符合当前事务语义。** F8（343行）仍要求未落库时原样重放旧材料、再次请求上游，与稿内183–185行和已审计划85行不自动重放相反。F10（345行）要求明确失败后旧operationId配新code必冲突，但MemberAuthorizationService的completed只读已保存操作，provider失败或事务回滚不一定留下操作记录。应限定“原操作已成功落库后换载荷”才按对应409断言，删除未落库时自动重放要求；不能把后端能拒绝某些重放当成授权未知时可重放的依据。
4. **页面用例遗漏结果未知及主动操作例外。** F13（348行）笼统把409归入明确失败，遗漏operation_completed_reauthenticate需进入结果未确认态等业务语义。F16（351行）及198行把“任何跳转已禁止”写得过宽，页面仍有主动取消、退出、工作人员入口。需区分主动放弃/切换后的同步失效，与无关自动跳转/已排定timer不得接管旧授权；不能用HTTP传输成功直接推出业务事实已确定。
5. **F18未实测，不能认定为已证实P0或预先确定修法。** member.js:87确实在点击后轮换key，并以旧attempt核对事件。但phone-event-check已有旧同意/拒绝事件失效、当前事件只处理一次的模拟断言，entry-page-check也调用实际Page handler；“只有fake分支被测试”不准确。它们均不能证明SDK真实投递及dataset取值。应保留真实环境验证项，移除已证实P0/真实首次必踩中的定性；不能未经反例验证就移动key，导致旧事件重新接管新流程。

Terra确认：Bean互斥方案静态可行，关闭态现有fake Bean仍可按配置返回503；真实开启需以合法配置校验替换现有无条件守卫，并验证注入/启动及fake回归。此为代码阅读判断，不是容器测试通过。实际表格为**8组80条**，与第六次更新一致；不是通过数量。

## root核对与补充边界

- root核对上述关键源码与原计划，保留Terra“待修订”结论，不把报告中新增的“已确认/已关闭/定稿”自动视为Codex独立裁定。
- G0报告新增的一手官方读取、计费/隐私/白名单/稳定版令牌等是Copilot作者的证据声明；本轮root/Terra未独立访问微信官方页、未做真实API验证。文档所述外部用户授权与其他工具权限状况，不会自动解除本环境既有站点安全阻断；本轮未尝试绕过。
- D-G0-3仍未裁定。报告§5.10对watermark.timestamp时点写“未明确”，§7.4又将其作为上游操作时间；材料时间与本系统验证时间的映射仍须统一，不能把当前未裁定建议直接转成源码改动或调整已有窗口。
- Terra亲执行只读检索、Git状态与80条计数，未运行产品测试、GUI或数据库，未写仓库。收到其最终结论后，root接回归档工作，并在现有WSL额外执行以下两份既有窄脚本，均exit 0：

```text
wsl -d Ubuntu-Hermes --cd /mnt/d/Project/LoopBase --exec node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp2-2-evidence/phone-event-check.cjs
PASS: 12 same-token/same-scene restarts reject stale consent and denial; keyed fresh callback works once.

wsl -d Ubuntu-Hermes --cd /mnt/d/Project/LoopBase --exec node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp7-1-real-entry-evidence/entry-page-check.cjs
PASS: C05/C06/C07/C09 entry/ownership/recovery, queued timer, current Page/component invalidation, ordinary timeout and closed capability checks.
```

preload仅在测试进程内设置模拟事件handler所需配置，不改产品默认关闭。两脚本的handler/事件夹具通过不代替F18所需SDK投递验证；不重复计算历史947项或13脚本为本轮重跑结果。

## 后续动作与停止点

先按上述五类问题修订准备稿及G0报告中的相关现行结论，保留历史取证记录；统一重试/缓存失效/时间语义和门槛后，再交非修订作者定向复核。G0最终协议放行、R2准备稿通过及另行开发授权分别记录。

本轮只归档本报告和主记录追加，不改Copilot原五份文档中的方案，不修改产品/测试/配置/守卫，不安装环境、不运行Maven/PG/DevTools、不部署、不push，不启动R2/R4/WP7.2。官方协议独立复核、时间语义及SDK/真实授权门槛未被本次定向复审消除。

## Terra修订及root最终定向复核（2026-11-01）

用户随后明确要求6.1 Terra按意见修订G0报告和R2准备稿，root复核通过后commit，不开发R2。起点`233584c0bb62b597cea3c0fff4f1bc63201ac543` / main / clean。root将三份相关文档写权交给原Terra代理后停止写入；Terra此时成为修订作者，不再是该修订稿的独立复审者。它修改G0报告、R2准备稿及必要交接说明，未暂存/commit/push；来源索引未改。

root首轮复核退回了残留旧规则：G0伪代码仍直接映射watermark.timestamp、现行章节仍要求未知重放/失败必冲突、时间语义和跳转定性仍互相矛盾。Terra完成第二轮局部修订后停写；root继续核对三个窄点，统一令牌识别标题、D7下一次新授权取令牌的时机，以及网络配置的证据边界。未把仅静态阅读的网络风险写成已实跑失败。

最终关闭范围：

| 首审事项 | 最终核对结果 |
|---|---|
| 隔离开发与真实条件 | 准备稿§1拆分门槛；G0/设计裁定仍未就绪，外部账号/域名/IP/隐私不阻止获G0批准后的隔离实现。P4为待裁定建议 |
| 令牌失效 | G0§5.11及D-G0-14、准备稿§2.2/D7/D11/G14统一允许识别并清对应缓存；当前请求安全失败，下一次主动新授权才取新令牌，不自动重放旧材料 |
| 防重与未知恢复 | G0§5.4/§5.8、F2/F3/F8/F10明确已提交记录前提；无记录不证明材料未消费，不要求未知时自动重放；stub调用次数不证明实际计费 |
| 页面语义与主动动作 | F13/§2.5保留0、5xx、401、已完成需重登的核对语义和503不可用例外；F16区分主动失效与无关自动跳转/旧timer |
| key轮换风险 | G0§5.14/D-G0-17及F18保留SDK待验证项，移除已证实P0和预定移key修法；已有事件夹具与真实SDK投递分开 |
| 时间及传输边界 | G0§4/§5.10/§7.4和C5/C6/伪代码遵守WP2.2服务端验证时间；上游有效性待裁定，不改现有窗口。E3/§7.6区分配置与实际完整响应体总期限验收，保留≤5秒和大小上限要求 |

**root最终结论：本次文档修订一致性复核通过。** G0最终协议/未决方案裁定、R2实际实现验收及开发授权均不随此通过；材料有效性、P4选型及SDK行为继续按各自门槛处理。

root实际核对三份文档的修订差异、关键现行章节/伪代码/测试断言与相应源码/已审条款；确认准备稿8组80条ID唯一，分布A7/B6/C7/D12/E8/F19/G16/H5；确认本地链接有效、diff检查无错误。此次为纯文档更正，没有再跑产品/传输测试、Maven、PG或DevTools，没有访问官方站点/真实API、配置环境或改变守卫。上一节两份WSL脚本是此前首审截点，未冒称本轮重跑。

Terra停止写入后，root仅同步这三份文档的复核状态、本记录和主记录末尾，再按用户要求提交；不push、不开始R2。
