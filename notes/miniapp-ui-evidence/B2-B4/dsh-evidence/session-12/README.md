# B2–B4 会话12：拒绝路径、过滤与只读往返

2026-11-04 12:30 起。执行者：DSH Desktop / deepseek-flash。依据 [会话12卡](../../../docs/2026-11-04-b2-b4-dsh-session-12.md)。只写本目录；未改产品/旧证据/主计划/Git。导航统一用 `point-entry-navigation` 的数组 args-file。

## A. 账户12 错误输入（余额应保持 11）

起始：`view=account`、`balance=11`、received/all 顶层 entry IDs = 66,65,63,59。

| 输入 | 读回 |
|---|---|
| 数量 1，原因真正为空 | `errorMessage=请填写正整数积分数量和调整原因。`、`points=1`、`reason=""`、`view=form` |
| 数量 1.5，原因已填 | 同提示；`points=1.5` 原文保留 |
| 数量 0 | 同提示；`points=0` |
| 数量 `9223372036854775808`（19 位） | 同提示；`form.points` 仍为完整字符串 |
| 取消表单 | `view=account`、`balance=11` |
| 扣减 999 + 原因“B2人工余额不足校验” | `errorMessage=当前积分余额不足，本次未保存，请另行处理`、`points=999`、`reason` 保留、`unknown=false` |

结论：四次非法输入与超余额扣减均**未入账**；无新 entryId；账户仍 11。图：`14-02`～`14-06`。

## B. Tab 与过滤（部分）

- 12 切 `received`，`data-kind='REWARD'` → `items=[63,59]`；`ADJUSTMENT` → `items=[66,65]`。
- **“全部”空属性过滤与 13 source/received 未执行**（额度）。图 `14-07`、`14-08`。

## C. 66 → 原奖 59 → 返回（完成）

- 导航 entry66（args-file）→ `detail.id=66`、`originalRewardEntryId=59`、adjustments 空。
- 实际点“查看原奖励” → 原奖 59：`delta=3` 未变，`adjustments=[66(-1),65(+2)]` 分开保留。
- 实际点“返回” → `view=entry`（回到 66 视图）。图 `14-09`。

## D. 积分变动 → 兑现记录（完成方向）

- patient10 账户 `balance=85`；items 含 62（REDEEM_CORRECT）、61（REDEEM，均 `redemptionId=2`）。
- 实际点 entry62 → `view=entry`、`operation.redemptionId=2`、`requestId=2`。
- **用户实际点击“查看实际兑现及更正”**（该按钮无 aria）→ `pages/exchanges/exchanges`：
  - `detail.id=2`、`originalPoints=20`、`actualPoints=15`、`request.state=ENDED`、`redeemed=15`、`pending=0`、history 含 65/63。
- 正常 `navigateBack` → `pages/points/points`、`view=entry`。图 `14-10`～`14-13`。

## 状态与结论

- 结束：甲诊所 OWNER、`points` entry 视图（patient10 entry62）。
- 余额：13/12/11=1/11/6 未变；10=85 未变；无新业务记录；只有被拒绝的请求（未入账）。
- **B2-09：通过**（空原因/小数/零/超上限/超余额拒绝、取消、余额不变）。
- **B2-08：部分**（12 的 REWARD/ADJUSTMENT 过滤；全部过滤与 13 两 Tab 未覆盖）。
- **B2-16：通过**（66→59→返回；59 amendments 保留）。
- **B2-15：通过**（积分变动→兑现记录→返回，redemptionId=2/actualPoints=15）。
- 不代签 PASS；未发现产品缺陷。

## 停写

已停止 GUI/DB/文件写入；未 commit/push；未改产品/计划/Git。
