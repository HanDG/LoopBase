# B2–B4 会话13 续：推荐关系 12→11→12（完成）

2026-11-04 13:07 起。执行者：DSH Desktop / deepseek-flash。依据更新后的 [会话13卡](../../../docs/2026-11-04-b2-b4-dsh-session-13.md) 仅做 D 段。只写本目录；未改产品/旧证据/主计划/Git。推荐人选择由用户实际操作，保存为正常 bindtap。

## D. 临时纠正与恢复

| 步骤 | 读回 | 图 |
|---|---|---|
| 13 详情原值 | `referrerId=12`、`referrerName=B234人工直接推荐人`、`referralDate=2026-11-03`、`contactVersion=2` | — |
| 点“修改推荐关系” | `view=form`、`form.referrerId=12`、`referralDate=2026-11-03`、`expectedContactVersion=2` | `16-01-referral-form.jpg` |
| 查 13800009746 | `referrerOptions=[暂不登记, 11·9746, 12·9747]`、`referrerIndex=2`（当前 12） | `16-02-search-11.jpg` |
| 用户选 11 + 保存 | `patient.referrerId=11`、`referrerName=B234人工间接推荐人`、尾号 9746；`referralDate` 仍 2026-11-03 | `16-03-changed-to-11.jpg` |
| 恢复：查 13800009747 | `referrerOptions=[暂不登记, 12·9747, 11·9746]`、`referrerIndex=2`（当前 11） | — |
| 用户选 12 + 保存 | `patient.referrerId=12`、`referrerName=B234人工直接推荐人`、尾号 9747；`referralDate` 仍 2026-11-03 | `16-04-restored-12.jpg` |

说明：修改说明分别为“B2人工临时纠正，随后恢复”“B2人工验收恢复原推荐关系”；两次保存均由用户点击。取消表单一步未单独执行（额度），未影响最终关系。

## 状态

| 样本 | 余额 |
|---|---|
| 13 | 1 |
| 12 | 11 |
| 11 | 6 |

- 13 最终关系 **12**（恢复）；`contactVersion` 保持 **2**，`contactDate` 2026-11-04 未变，note 未变。
- patient14 保留（749，备注空）；未保存联系、未新增资料。
- 未动积分账本/奖励（op68 等未重读，未修改）、兑换/预约/员工/权限/743/role19。
- 结束：`points?patientId=11`（account），OWNER。
- 未读私有 env；未真实微信/手机号/LLM/真机/上传/部署。

## 结论

- **B2-06 推荐关系纠正/恢复：通过**（12→11→12，日期保留，最终恢复）。
- **B2-16/旧奖励未被覆盖**：本段未修改奖励，未重读旧 entry（不声称已复核）。
- 不代签 PASS；未发现产品缺陷。

## 停写

已停止 GUI/DB/文件写入；未 commit/push；未改产品/计划/Git。
