# B2–B4 会话 11 续：原奖补加/扣减与历史补录（完成）

2026-11-04 11:14 起。执行者：DSH Desktop / deepseek-flash。依据更新后的 [会话11卡](../../../docs/2026-11-04-b2-b4-dsh-session-11.md)。只写本目录；未改产品/旧证据/主计划/Git。B 段 operation68 未重复。

## C. 关联原奖 59：补加 2、扣减 1

| 步骤 | 读回 | 图 |
|---|---|---|
| 进入 entry59（多参数 URL 经 wx API args-file） | `view=entry`、`detail.id=59`、`operationId=61`、`delta=3`、`balanceAfter=3`、`adjustments=[]` | `13-01-entry59-detail.jpg` |
| 点“关联原奖补加”，输入 2 + 原因，保存 | operation **69**、entry **65**：patient 12、delta +2、balanceBefore 10 → **12**、`originalRewardEntryId=59`、原因读回“B2人工验收补加”（换行第二行未在 form 读回中出现，如实记录） | `13-02-add2-saved.jpg` |
| “查看本次记录” → 调整详情 | `detail.id=65`、`originalRewardEntryId=59`、operation 69 | 数据读回 |
| 点“查看原奖励” → 原奖 59 | `detail.id=59`、`delta=3` 未变、`adjustments=[{id:65, delta:2}]` 分开保留 | `13-03-original-reward.jpg` |
| 从原奖点“关联原奖扣减”，输入 1 + 原因，保存 | operation **70**、entry **66**：patient 12、delta **-1**、balanceBefore 12 → **11**、`originalRewardEntryId=59` | `13-04-deduct1-saved.jpg` |

## D. 历史补录（13）

- 13 账户点“补录历史未兑现奖励”，输入 1、原因“B2人工样本：核对后补录未兑现积分”，保存。
- 读回 operation **71**、entry **67**：patient 13、delta +1、0 → **1**、`historicalOutstanding=true`、未给 12/11 追加奖励。
- 截图 `13-05-historical-13.jpg`。

## 最终余额（正常 UI 读回）

| 样本 | 余额 |
|---|---|
| 13 | **1**（补录 1） |
| 12 | **11**（3 +7 奖励 − 1 扣减 + 2 补加 = 11） |
| 11 | **6**（2 +4） |

与卡片预期 1/11/6 一致；未做独立 API/DB 核对，仅为 UI 读回。

## A / E

- **A 错误输入（1.5/0/超上限/空原因）与扣减 999、Tab 过滤：未执行**（本轮额度用于 C/D）。
- **E B2-15 只读往返：未执行**。

## 状态与结论

- 结束：甲诊所 OWNER，`points?patientId=13`（account）。
- 本轮新增记录：op69/entry65、op70/entry66、op71/entry67；仅人工推荐链 13/12/11。
- 未动兑换/关系/权限/员工/743/role19；未碰 patient1/4/10；无 pending/unknown。
- **B2-08：通过**（奖励+补加+扣减+历史补录）；**B2-09：未覆盖**；**B2-16：通过**（补加→原奖→返回、扣减关联）。
- 不代签 PASS；未发现产品缺陷。

## 停写

已停止 GUI/DB/文件写入；未 commit/push；未改产品/计划/Git。
