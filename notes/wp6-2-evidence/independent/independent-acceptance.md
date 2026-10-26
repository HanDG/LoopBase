# WP6.2 非作者独立实现验收

2026-10-26。结论：**WP6.2 本地 Task PASS，无未闭合实质问题。**

独立验收代理为 `/root/wp62_implementation_acceptance`（委派标记 Codex / gpt-6-astra / xhigh）。本代理未参与本次计划、实现或产品修复；独立性依据代理身份和实际工作分离，不以模型同名证明。根实现工具为 Codex，具体模型 ID 沿会话未知，不补造。

## 固定范围与当前 HEAD 映射

- 实际审查及全量复跑范围：`e50c523d4d6db944098b6a2ed75e970f9844e511..08521a29403e71f2de6de06f8f5491081707fae3`。
- 续作时当前 HEAD：`abd7fe68686ddb2228d661a430e75c54b9cea879`。独立 `git diff` 确认相对原审查 Head 仅新增根 `README.md`，WP6.2 产品、测试、计划及证据子树均相同，故本结论适用于当前相同产品树。未修改 Git 历史。
- 仓库源码及旧 fixture 始终只读。未知未跟踪 `notes/2026-10-26-direction-review-and-lightweight-route.md` 未读取为任务授权、未修改、未提交。
- 后端/脚本均在 Ubuntu-Hermes、隔离副本 `/tmp/wp62-independent-20261026` 运行；共享 `loopbase_test` 串行独占。原生 `loopbase_wp62_20261026` 仅作 SELECT 核对，未重置或重启，未操作旧 WP 资源。

## 独立执行结果

| 执行 | 实际计数及结果 |
|---|---|
| 完整 `bash scripts/backend-pg-tests.sh` | **818 / 0失败 / 0错误 / 0跳过**，一次全绿；24 个具体 IT 逐类防漏通过。原始日志及完整 Surefire 报告保留 |
| 首版独立补充专项 | **24 / 1失败 / 0错误 / 0跳过**；23 项已通过，唯一失败为独立并发夹具的先行判定错误，原源码/XML/日志保留 |
| 修正补充专项 | **25 / 0 / 0 / 0**：原24项业务专项 + 1项真实 PostgreSQL 认证锁顺序探针 |
| 页面套件 | 19 个正向 Node 调用及 1 个去 owns 负例按预期通过；含新旧页面/T7/T10、125 个同 token 在途 POST 边界 |
| 新生成 HTTP fixture → 计划页 | 使用本次全量生成的大 ID/版本 fixture 再执行 1 次计划页 harness，全部通过 |
| 独立提醒领取负对照 | 临时副本只将 `NoticeService.claim` 的 `reminders.lockForNotice(target)` 改为 `true`，1 项测试实际 **1失败 / 0错误 / 0跳过**；Mockito `NeverWantedButInvoked` 明确指出不应发生的 `outboundSender.send` 调用 |

共实际运行4次 Maven 命令（完整、补充首跑、补充修正、负例），21次 Node 调用（含1次预期失败）。这些是互有覆盖的运行，不相加包装为新的全量。负例结果解析器首版误匹配 `sender.send`，实际 Mockito 名称为 `outboundSender.send`；只修正解析并核对原 XML，未重跑测试，未把解析器错误算产品失败。

补充专项覆盖：完成与预约两序、调整与完成两序；已生成 PENDING 后取消/到诊/改约与领取的6种交错；双扫描单事件；同 op 完成/预约并发；模板52项列表与历史分页；同计划取消/到诊/未到诊与重约6种交错；开放设置与计划预约两序；真实 MEMBER 撤权与领取两序。两种工作事务均通过 `pg_stat_activity` 观察真实锁等待；领取先行另用 provider 屏障证明后续业务可以提交、晚 UNKNOWN 不复活旧提醒待办。

首跑失败原因：独立夹具暂停在 `tenant` 行，MEMBER 的 `SessionService.validate` 会在 HTTP 认证阶段先等待该行，此时尚未进入持有 grant 的业务事务。第二个诊所请求可先进入业务，首版却假设“观察到等待 = 预约业务先行”。修正为暂停 `clinic_opening` 业务行；新增探针实测认证等待时不存在已授予的 grant advisory lock。25项修正后全绿，产品代码未改。

## 实现与63组映射复核

沿页面→Controller→VisitAccess→模板/计划/预约→提醒事件→NoticeService领取/处理→数据库约束审查，确认稳定步骤/中间删步、原始快照、实际完成日期与预计推算、每计划唯一 BOOKED、版本与原 op 回放、权限与私有字段、V10 三来源约束、迁移补齐、事务回滚及最终 session 屏障一致。

锁序为现有身份前缀→patient→template/opening→plan/step→appointment→reminder→notice→最终 source。提醒事件和 provider 领取各自重读当前资格与预约版本；provider 在事务外，UNKNOWN 不自动重发。人员/身份/合并等共享前缀同时结合现有全量身份/通知 IT 和调用链审读，未声称每一种组合都另写专项。

63个编号映射已逐组核对：H01–H28由VisitPlanIT48、Policy1、预约/通知/迁移/身份全量及独立专项支撑；C01–C14结合真实两序、回滚/失效及负例；U01–U11由页面原始日志、真实 HTTP fixture 和原生记录支撑；U12只确认现有390展示/滚动证据，320有效测量和真机明确未验；D01–D06为作者官方DevTools实操的独立证据审核；R01为本次实际完整复跑。E01/E02外部边界保留，不将fake或中性模板视作真实上线。

## 原生证据独立核对

本代理未重新点击 DevTools。审核694条官方工具会话记录、六条操作路径及32张截图的出处；实际逐张查看08、10、18、19、23、30、31、32。18为保留的旧“单次”文案截图，19为修后“来诊安排”；30–32验证当前步及调整预览显示已预约，未以旧27作为修后证据。

独立编译的184个生产class/迁移条目与运行jar逐项一致；jar SHA256为 `1cf459218e9ddefd01ba6dc8a713d26bcccc233b20304c27cf1701d3cf0ff2f7`。68个源码×2个原生副本相同；外置ClockLauncher未打入生产jar，仅替换隔离fake提醒扫描/领取时钟。20张业务表重启前、后与独立只读现场快照逐行SHA一致；包含1模板、2计划、5步骤、8计划操作、7预约、7提醒、13消息、14attempt、2处理，Point/兑换为0。未复制认证凭证或运行配置。

## 交回与边界

所有测试进程已结束，独立查询 `loopbase_test` 的其他客户端连接数为0，**共享测试库已释放**。根可接回证据归档和本地commit；本代理未写仓库notes、未commit/push/发布/部署。

未重新点击官方DevTools；未验诊所模板认可、真实公众号认证/模板/关联/送达、320有效测量、真机及诊所试用。真实发送为用户明确暂不验收项。本地Task PASS不表示身份M5、真实通知送达或生产GO。
