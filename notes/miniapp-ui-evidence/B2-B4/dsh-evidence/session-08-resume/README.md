# B2–B4 短会话 08 续：邀请、拒绝与撤权恢复（完成）

2026-11-04 10:07 起。执行者：DSH Desktop / deepseek-flash。依据更新后的 [会话08执行卡](../../../docs/2026-11-04-b2-b4-dsh-session-08.md) 与 [提交通道诊断](../../../notes/miniapp-ui-evidence/B2-B4/codex-preparation/staff-submit-diagnostic/README.md)。只写本目录；未改产品/旧证据/主计划/Git。

## 0. 通道结论（按诊断执行）

诊断表明 CLI `tap` 对 `form` submit 不触发，原生鼠标/用户点击才有效。本轮**所有邀请提交均由用户实际点击**，我只用 `input` 写字段并读回结果；未用 CLI tap 判定提交成功。

## 1. B4-07 邀请 743（成功 + 重复拒绝）

| 动作 | 读回 | 图 |
|---|---|---|
| 填 13800009743，用户点“发送邀请” | `pendingInvitations=[{phone:13800009743,FRONTDESK}]`、`successMessage=邀请已发送`、`errorMessage=""` | `09-01-invite-743-ok.jpg` |
| 同号再点一次 | `errorMessage=已有待消费邀请（该手机号在本租户已有待消费邀请）`，待加入仍 **1 条** | `09-02-invite-duplicate.jpg` |

## 2. B4-09 非老板拒绝

- 切到专用员工（`entry-b234-staff`）进甲，`roleType=FRONTDESK`；工作台截图 `09-03-staff-workbench.jpg`（未在该页断言“入口隐藏”，仅留画面）。
- 工具导航 `/pages/staff/staff`（非点击）：`state=error`、`errorMessage=仅老板可管理员工`；截图 `09-04-staff-denied.jpg`。

## 3. B4-08 撤甲 + 恢复（全部完成）

| 步骤 | 结果 | 图 |
|---|---|---|
| OWNER staff 列表 | roleId 1/3/**14**（9742 FRONTDESK） | `08-01`（前轮）/本轮读回 |
| 撤销确认框 → **用户点取消** | role14 仍在、`submitting=false` | `09-05`、`09-06-after-cancel.jpg` |
| 再次撤销 → **用户点确定** | 甲列表变为 1、3，9742 移除 | `09-07`、`09-08-after-revoke.jpg` |
| 专用员工重新登录 | **直接进入乙**：`tenantName=入口演示乙诊所`、`roleType=FRONTDESK`；甲不可访问 | `09-09-staff-after-revoke-tenants.jpg` |
| OWNER 邀请 742（用户点击） | 待加入变为 743+742 | `09-10`、`09-11-invite-742-ok.jpg` |
| 专用员工重新登录 | tenants 返回甲/乙两条 FRONTDESK；进甲成功 | `09-12`、`09-13-staff-restored-a.jpg` |
| OWNER 最终列表 | roleId 1、3、**19**（9742 FRONTDESK，新 ID）；其他甲员工未误撤 | `09-14-owner-final-list.jpg` |
| 待加入 | 仅 **743** 保留（按卡允许，未绑定、未消费） | `09-15-final-state.jpg` |

乙 role15 自始至终未动；`entry-owner`、`entry-dentist` 未触碰。

## 4. 状态与结论

- 结束身份：甲诊所 OWNER，页面 `staff`；`staff=[1,3,19]`；`pendingInvitations=[743]`。
- 本轮业务变更：743 待加入邀请（保留）、742 邀请→员工消费→甲 FRONTDESK 重建（新 roleId 19）、甲 role14 撤销。**未换号、未改权限、未动客户/积分/计划/预约。**
- 未读私有 env；未真实微信/手机号/LLM/真机/上传/部署。
- **B4-06：部分**（入口按钮未唯一匹配，列表读回）；**B4-07：通过**（合法/重复）；**B4-09：通过**（拒绝页）；**B4-08：通过**（取消/撤销/恢复，含新 roleId 19）。
- 不代签 PASS；未发现产品缺陷。

## 5. 停写

已停止 GUI/DB/文件写入；未 commit/push；未改产品/计划/Git。
