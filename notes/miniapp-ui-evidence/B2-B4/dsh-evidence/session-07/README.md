# B2–B4 短会话 07：分页结构与员工只读

2026-11-04 09:44 起。执行者：DSH Desktop / deepseek-flash。依据 [会话07执行卡](../../../docs/2026-11-04-b2-b4-dsh-session-07.md)。只读；只写本目录；未改产品/旧证据/主计划/Git。

## A1. 通知分页（结构化）

命令统一 `-c Codex`；原始读回存 `before-raw.json` / `after-raw.json`，解析后数组 id 存 `before-ids.txt` / `after-ids.txt`。

| 项 | 值 |
|---|---|
| filter | `ALL` |
| before 数组长度 | **50**（首 72、末 23） |
| after 数组长度 | **72** |
| 追加数量 | **22** |
| 前缀保留 | **True**（after 前 50 项 id 与 before 完全一致） |
| 顶层 id 唯一 | **True** |
| after `hasMore` / `nextCursor` | `false` / `{}`（null 未强转） |
| 截图 | `07-01-notices-after-more.jpg`、`07-02-notices-bottom.jpg`（滚动后底部） |

说明：before 的 `hasMore` 本轮未单独读回；通过“更多通知”可点且追加 22 条证明当时仍有下一页。未用正则计数，长度来自 `result.data` 数组。

## A2. 统计刷新与计数

从工作台实际点 `button[aria-label='推荐统计与来源']` 进 briefing；点 `statistics`、`indirect`，日期为空，点 `button[aria-label='刷新统计']`。

读回 `detail`：

- `start=null`、`end=null`、`level=indirect`、`root=null`、`itemsCount=4`、`itemsHasMore=false`、`nextCursor=null`
- `coverageText`：“仅依据本诊所系统已有记录；未知推荐日期只计累计。历史奖励与兑现未必全量补录，未登记不等于未发生；不含消费或收入数据。”
- 每行（id / directCount / indirectCount / referrerId / referralDate）：
  - 4 人工Point联合客户：1 / 1 / null / null
  - 11 B234人工间接推荐人：1 / 1 / null / null
  - 5 人工联合推荐来源：1 / 0 / 4 / 2026-11-03
  - 12 B234人工直接推荐人：1 / 0 / 11 / 2026-11-03
- 截图：`07-03-stats-refreshed.jpg`（含统计卡片与覆盖说明）

## B. B4 只读

| 编号 | 实际动作 | 结果 |
|---|---|---|
| B4-06 员工列表 | 工作台点 `button[aria-label='员工管理']` | **未导航**：`currentPage` 仍 `workbench`，`staff`/`pendingInvitations`/`members`/`invites` 均读回 `{}`；`07-04-staff-list.jpg` 为工作台画面。未填邀请、未撤销。 |
| B4-04 专用员工双诊所 | 工作台→我的账号→退出登录→`index?loggedOut=1`→点 `[data-id='entry-b234-staff']` | `merchants` 返回两条：`tenantId=1 甲 FRONTDESK`、`tenantId=2 乙 FRONTDESK`；`07-05-staff-tenants.jpg` |
| 甲工作台 | 点 `button[data-tenant-id='1']` | `roleType=FRONTDESK`；`07-06-staff-clinic-a.jpg`（`me.tenantName` 读回 `{}`，未强判） |
| 乙工作台 | 点 `button[aria-label='返回商户选择']` → `button[data-tenant-id='2']` | `roleType=FRONTDESK`；`07-07-staff-clinic-b.jpg` |
| B4-09 非老板拒绝 | 未执行 | 未进入 staff 页；缺口 |
| B4-10 账号页 | 员工工作台点“我的账号” | `phoneTail=9742`；`07-08-account.jpg`（`me.phone` 读回 `{}`）；未填新号、未提交 |
| 恢复 OWNER | 退出 → `[data-id='entry-owner']` → `tenant1` | `roleType=OWNER`；`07-09-owner-restored.jpg` |

## C. 结论

- **B3-07 分页：通过（结构断言）**；B3-12 刷新/计数：通过（图与字段齐全）。
- **B4-04：通过**（甲乙双 FRONTDESK 与两工作台）；**B4-10：部分**（手机尾号）；**B4-06/B4-09：未覆盖**。
- 不代签 PASS；未发现产品缺陷。
- 本轮无业务提交；未改权限/邀请/角色/手机号；结束身份甲诊所 OWNER（已读回）。

## D. 停写

已停止 GUI/DB/文件写入；未 commit/push；未改产品/计划/Git。
