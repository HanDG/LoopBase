# B2–B4 短会话 11：奖励登记完成，C/D 受阻

2026-11-04 11:03 起。执行者：DSH Desktop / deepseek-flash。依据 [会话11执行卡](../../../docs/2026-11-04-b2-b4-dsh-session-11.md)。只写本目录；未改产品/旧证据/主计划/Git。

## A. 起始与读取（部分）

| 项 | 读回 |
|---|---|
| 身份 | 甲诊所 **OWNER**（工作台 `roleType=OWNER`） |
| patient13 | `state=ready`、`balance=0`；source Tab 截图 `12-01-source-13.jpg`（关系数据字段未按 `source` 返回，未强判） |
| patient12 | `balance=3`（历史起点） |
| patient11 | `balance=2`（历史起点） |

错误输入/扣减 999 未执行（时间用于 B 段）。

## B. 一笔 7/4 奖励（完成）

- 路径：points?patientId=13 → `data-tab='source'` → `button[aria-label='新增本次奖励']`，`view=form`。
- context：consumer 13、direct 12、indirect 11，关系符合。
- 输入 `directPoints=7`、`indirectPoints=4`、说明“B2人工UI验收：新奖励一次”，实际点“保存积分”。

结果读回 `view=result`：

| 字段 | 值 |
|---|---|
| operation id | **68**（kind=REWARD，actor OWNER 尾号 8100，2026-11-04 11:04:49） |
| entry 63 | patient 12，delta +7，balanceBefore 3 → balanceAfter **10** |
| entry 64 | patient 11，delta +4，balanceBefore 2 → balanceAfter **6** |
| patient13 | 未获奖励，余额仍 0 |

截图 `12-02-reward-form.jpg`、`12-03-reward-saved.jpg`。

## C. 关联原奖补加/扣减（未完成，附失败）

- 尝试工具导航 `/pages/points/points?patientId=12&entryId=59`：`&` 被 cmd 拆开，报 `'entryId' is not recognized...`，URL 未完整传入；页面停在 account。
- 随后误点 `关联原奖补加`（该按钮不在 account 视图），`view` 仍 account，未产生任何保存；`12` 余额保持 **10**。
- 未输入/未保存 2 或 1，未做原奖往返。

## D. 历史补录（未完成）

未执行（额度用于 B 与 C 排障）。

## E. 可选 B2-15（未执行）

## 状态（截至停写）

| 样本 | 余额 | 说明 |
|---|---|---|
| 13 | 0 | 未变 |
| 12 | **10** | 仅 B 奖励 +7（operation68/entry63） |
| 11 | **6** | 仅 B 奖励 +4（entry64） |

无 pending/unknown 业务操作；除 operation 68 外无其他写入；未动兑换/推荐关系/权限/员工/743/role19。

## 结论

- **B2-08 部分**（奖励登记成功，错误/扣减未做）；**B2-09 未覆盖**；**B2-16 未覆盖**。
- 不代签 PASS；未发现产品缺陷；C 段失败为工具 URL 传参与视图误点，不是产品问题。

## 停写

已停止 GUI/DB/文件写入；未 commit/push；未改产品/计划/Git。后续接手：用 JSON args-file 传多参数 URL，重新从 entry59 详情做补加/扣减，不要重复 B 的 7/4。
