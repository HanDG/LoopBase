# B2–B4 短会话 06：今日变更、来源、分页与处理边界

2026-11-04 09:29 起。执行者：DSH Desktop / deepseek-flash。依据 [会话06执行卡](../../../docs/2026-11-04-b2-b4-dsh-session-06.md)。只读；只写本目录；未改产品/旧证据/主计划/Git。

## 0. 现场

- `briefing` 页，`state=ready`；`me.role=OWNER`、`me.tenantId=1`（甲诊所），复用未重登。
- `systemInfo` 已保存 `S6-systeminfo.json`（含 CSS 视口/基础库；本报告不把 592×1280 截图当宽度证明）。

## 1. B3-11 今日变更（改变）

| 动作 | 读回 | 图 |
|---|---|---|
| 点 `button[data-tab='facts']`，再点 `button[data-section='changes']` | `section=changes`、`items` 0 条、`hasMore=false` | `S6-01-changes.jpg` |

自然空态，无改约数据；未创建任何变更。

## 2. B3-12 推荐统计 / 来源 / 返回

| 动作 | 读回 | 图 |
|---|---|---|
| 点 `button[data-tab='statistics']` | `level=direct`，`root=""`；`items` 含 id 4“人工Point联合客户”、11“B234人工间接推荐人”、5“人工联合推荐来源”、12“B234人工直接推荐人” | `S6-02-statistics.jpg` |
| 点 `button[aria-label='查看推荐来源'][data-id='12']` | `root=12`（与所选 id 一致） | 数据读回 |
| 点 `button[aria-label='返回简报上页']` | `root=""`，回到统计根列表 | — |
| 点 `button[data-level='indirect']` 后点来源 `[data-id='11']` | `root=11` | `S6-04-source-11.jpg` |
| 返回后点 `button[aria-label='刷新统计']`（start/end 空） | `level=indirect`、`items` 4 条 | 数据读回 |

说明：`items` 字段名正确（未用 `rows`）；`directCount/indirectCount` 未在本次正则中读出，未据此推断计数。刷新后的列表截图因截图命令拼写错误（少了 `-c Codex`）未生成，只有数据读回，已在 §5 记为证据缺口。

## 3. B3-07 通知加载更多

| 动作 | 读回 |
|---|---|
| 工作台点“通知情况” → `data-filter='ALL'` | 首页 ids 从 72 到 18（约 50 条，含嵌套 id），`hasMore=true`、`nextCursor=23` |
| 点 `button[aria-label='更多通知']` | 列表追加；`hasMore=false`、`nextCursor` 读回 `{}` |

说明：`items` 计数用正则会把嵌套 `id` 一起算入（首页 100、追加后 144），不能当通知条数；未发现重复项与丢失前缀（首尾 id 仍在）。加载更多后的列表底部截图同样因截图命令拼写错误未生成，属证据缺口，不等于未加载。

## 4. B3-09 处理入口自然边界（通知 72）

| 字段 | 读回 |
|---|---|
| `detail.id` | 72（“兑现数量更正”） |
| `state` | `PENDING` |
| `canManage` | `false` |
| `needsContact` | `false` |
| `attempts` / `actions` | `[]` / `[]` |
| `statusText` | 待发送 |

结论：PENDING 且 `canManage=false`，无处理表单/动作入口，属**自然不可达**；B3-09 仍待补，不判通过。未点发送、未标联系。截图 `S6-07-notice72-boundary.jpg`。

## 5. 证据缺口（如实）

1. 刷新统计（S6-05 预期）、加载更多底部（S6-06 预期）两张截图因命令拼写错误未生成；对应数据读回已记录在本报告，但**没有原图**，复核时按缺口处理。
2. `items` 条数以嵌套 id 计数，未精确取数组长度；不把该数当通知总数。
3. 未做组件受控、权限开关、本人通知、员工管理、B2 写入。

## 6. 状态与结论

- 结束：`pages/notices/notices` 详情（通知 72），甲诊所 OWNER。
- 无业务写入：未改权限、未发通知、未标联系、未动申请/预约/积分/客户；会话活动仅只读导航。
- **B3-07：部分通过**（ALL、加载更多、hasMore/nextCursor 读回；列表截图缺口）。
- **B3-09：自然边界已记录，仍待补**。
- **B3-11：changes 空态通过**；**B3-12：direct/indirect 来源与返回、刷新通过**（刷新截图缺口）。
- 不代签 PASS；未发现产品缺陷。

## 7. 停写

已停止 GUI/DB/文件写入；未 commit/push；未改产品/计划/Git。
