# B2–B4 短会话 09：专用员工换号与恢复 + 真实员工入口

2026-11-04 10:30 起。执行者：DSH Desktop / deepseek-flash。依据 [会话09执行卡](../../../docs/2026-11-04-b2-b4-dsh-session-09.md)。只写本目录；未改产品/旧证据/主计划/Git。表单提交均由用户实际点击（CLI tap 对 form submit 无效，见 staff-submit-diagnostic）。

## A. B4-11 错误输入（未改号）

| 输入 | 读回 | 图 |
|---|---|---|
| 123 → 用户点“更新手机号” | `errorMessage=请输入正确的手机号`、`phoneTail=9742`、`submitting=false` | `10-02-invalid-short.jpg` |
| 13800009742（同号）→ 用户点 | `errorMessage=新手机号与当前手机号相同`、`phoneTail=9742`、`submitting=false` | `10-03-same-number.jpg` |

## B. B4-11 换号闭环（742 → 744 → 742）

| 步骤 | 结果 | 图 |
|---|---|---|
| 用户填 13800009744 并点“更新手机号” | 用户反馈“手机号已更新”；**中间态 9744 未在本轮单独截图/读回** | — |
| 用户立即填 13800009742 并点“更新手机号” | 用户反馈“手机号已更新”；我读回 `phoneTail=9742`、`successMessage=手机号已更新`、`submitting=false` | `10-04-back-742.jpg` |

说明：744 的成功提示由用户实际点击产生，我未在其停留窗口读回；回到 742 后的状态已读回。**不把 744 中途态写成有读回证据**；最终以 742 与 OWNER staff 列表为准。

## C. 恢复后角色与老板入口

| 项 | 结果 | 图 |
|---|---|---|
| 专用员工工作台 | `roleType=FRONTDESK`、`tenantName=入口演示甲诊所` | `10-05`（`merchants` 读回 `{}`，未强判；当次为已在甲的直接落页） |
| 切回 OWNER | 退出 → entry-owner → 甲，`roleType=OWNER` | `10-06-owner-workbench.jpg` |
| B4-06 真实入口 | **用户实际点击“员工管理”**；`currentPage=pages/staff/staff`、`state=ready` | `10-07-staff-entry.jpg` |
| 员工列表 | roleId **1**（8100 OWNER）、**3**（8109 FRONTDESK）、**19**（9742 FRONTDESK） | 同图 |
| 待加入 | 仅 **743**（FRONTDESK），742 未被重新邀请 | 同图 |

## D. 状态与结论

- 结束：甲诊所 OWNER、`pages/staff/staff`；`staff=[1,3,19]`；`pendingInvitations=[743]`。
- 未撤权、未邀请新号、未改权限、未动客户/积分/计划/预约；`entry-owner`/`entry-dentist` 未触碰；乙 role15 未动。
- **B4-11：通过**（短号/同号错误 + 换 744 + 换回 742，中间态按实际标注）。
- **B4-10：通过（账号页显示）**；**B4-06：通过（真实入口点击）**。
- 未读私有 env；未真实微信/手机号/LLM/真机/上传/部署；不代签 PASS，未发现产品缺陷。

## E. 停写

已停止 GUI/DB/文件写入；未 commit/push；未改产品/计划/Git。
