# B2–B4 短会话 08：员工列表与邀请尝试（邀请未确认）

2026-11-04 09:54 起。执行者：DSH Desktop / deepseek-flash。依据 [会话08执行卡](../../../docs/2026-11-04-b2-b4-dsh-session-08.md)。只写本目录；未改产品/旧证据/主计划/Git。

## 1. 入口校准

- 现场：甲诊所 OWNER，`state=ready`、`roleType=OWNER`、`tenantName=入口演示甲诊所`。
- `querySelectorAll 'view.lb-card > button:first-child'` 返回 **10 个 button（elementId 5–14）**，不唯一；未敢用该选择器点击，也未调用 `openStaff`。
- 改用**工具导航** `/pages/staff/staff` 打开员工页（入口按钮点击仍待补，不能算 B4-06 入口通过）。

## 2. B4-06 员工列表（部分）

`pages/staff/staff`、`state=ready`，结构化读回：

| roleId | phone | roleType |
|---|---|---|
| 1 | 13800008100 | OWNER |
| 3 | 13800008109 | FRONTDESK |
| 14 | 13800009742 | FRONTDESK |

`pendingInvitations=[]`。截图 `08-01-staff-list.jpg`。

## 3. B4-07 邀请（未成功）

| 尝试 | 读回 |
|---|---|
| 输入短号 `123` → 点发送邀请 | `phone` 仍为 `123`、`pendingInvitations=[]`；`errorMessage=""`（提示可能为 toast，未捕获到文案）；`08-02-invite-short.jpg` |
| 输入 `13800009743` → 发送 | `pendingInvitations=[]`；`08-03-invite-743.jpg` |
| 同号再次发送 | `pendingInvitations=[]`；`08-04-invite-retry.jpg` |

结论：**邀请未产生**（待加入列表始终为空），未出现“邀请已发送”提示的持久字段；**不能记 B4-07 通过**。运行态：表单保留 743，待加入 0 条，`08-05-staff-current.jpg` 可见。

失败原因未定（可能为 toast 校验/后端拒绝/提交未触发）；按卡同一步最多再试一次，已停止，不重复提交。

## 4. B4-09 非老板拒绝 / B4-08 撤权恢复

- **未执行**。会话额度接近上限，按卡“不要开始撤权链”；未切换专用员工、未做拒绝页、未撤销任何角色。
- 专用员工甲 role14、乙 role15 均保持未动；`entry-owner`、`entry-dentist` 未触碰。

## 5. 状态

- 结束身份：甲诊所 OWNER，页面 `staff`。
- 业务写入：**无**（无邀请、无撤权、无改号、无权限变更）。
- 数据：员工列表 3 人（1/3/14）；待加入 0；客户/积分/计划/预约未触碰。
- 未读私有 env；未真实微信/手机号/LLM/真机/上传/部署。

## 6. 结论

- **B4-06：部分**（列表读回；入口按钮未唯一匹配）。
- **B4-07：未通过**（三次提交均未产生待加入邀请）。
- **B4-09、B4-08：未覆盖**。
- 不代签 PASS；邀请失败为**待查异常**，需下一会话先核对提示/网络与提交路径，再决定是否重试；本轮未留下任何邀请记录。

## 7. 停写

已停止 GUI/DB/文件写入；未 commit/push；未改产品/计划/Git。
