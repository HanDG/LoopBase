# B2–B4 短会话 05：通知筛选/详情与简报分区

2026-11-04 09:29 起。执行者：DSH Desktop / deepseek-flash。依据 [会话05执行卡](../../../docs/2026-11-04-b2-b4-dsh-session-05.md)。只写本目录；未改产品/旧证据/主计划/Git。

## 1. 起点与身份切换（实际点击）

- 起点：`pages/briefing/briefing`、甲诊所牙医 FRONTDESK（会话04末态）。
- 正常路径：`reLaunch` 回工作台 → `button[aria-label='我的账号']` → `button[aria-label='退出登录']` → `pages/index/index`，读回 `loggedOut=1`；
- 在 signed-out 页实际点 `[data-id='entry-owner']` → 多诊所页点 `button[data-tenant-id='1']` → `pages/workbench/workbench`，读回 `roleType=OWNER`（甲诊所）。
- 未清 storage、未点登录按钮、未 reLaunch 无参数 index。

## 2. 通知（B3-07/08）

| 步骤 | 实际结果 | 证据 |
|---|---|---|
| 工作台点“通知情况” | 进入 `pages/notices/notices`，默认 `filter=CONTACT` | — |
| 切 `data-filter='ALL'` | 读回 `filter=ALL`、`hasMore=true` | `S5-01-notices-all.jpg` |
| 打开 `[data-id='72']` | 详情：`id=72`、标题“兑现数量更正”、`state=PENDING`、`statusText=待发送`、`simulated=false` | `S5-02-notice-72.jpg` |
| 返回上一级 | `button[aria-label='返回通知上一级']` 返回，读回 `filter=ALL` 保留 | — |
| 打开 `[data-id='71']` | 详情：`id=71`、标题“兑换申请已取消未兑现部分”、`state=PENDING`（待发送） | `S5-03-notice-71.jpg` |
| CONTACT↔ALL | 实际切 CONTACT 再 ALL，读回 `filter=ALL` 恢复 | `S5-04-notices-toggled.jpg` |

B3-09（处理表单/取消）未做：未验证 `detail.canManage`，未打开任何表单；PENDING 下按规则不制造可操作状态。未点“更多通知”，分页未验证。

## 3. 简报（B3-11/12）

| 步骤 | 实际结果 | 证据 |
|---|---|---|
| 进入简报 | 工具导航 `/pages/briefing/briefing?section=contacts`（未从工作台入口点击，标注） | `S5-05-briefing-contacts.jpg` |
| 今日预约分区 | 实际点 `button[data-section='appointments']` | `S5-06-briefing-appointments.jpg` |
| 待处理申请分区 | 实际点 `button[data-section='requests']`（申请 2 已结束，空态） | — |
| 推荐统计 | 实际点 `button[data-tab='statistics']`，读回 `level=direct` | `S5-07-briefing-statistics.jpg` |
| 返回今日事项 | 实际点 `button[data-tab='facts']` | `S5-08-briefing-back-facts.jpg` |

未做：`changes` 分区、推荐来源详情的点击（`rows` 读回 0，字段名未确认，未冒称有来源）、分页/日期刷新、B3-13 原申请跳转（申请已结束，不重开）。

## 4. 环境与状态

- 截图 592×1280 px；本轮未读 `systemInfo`，未以截图像素替代 CSS 视口（记为缺口）。
- 结束时身份：甲诊所 OWNER，页面 `briefing`（facts）。
- 通知状态：72/71 均 `PENDING`，标题为“待发送”，**不等于已送达**；未点击任何发送/处理动作。
- 无业务写入：未改权限、未标已联系、未发通知、未动申请/预约/积分/客户。

## 5. 数据状态

patient10 85、申请 2 ENDED；patient13 计划 3 + 预约 4；推荐链 0/3/2；员工角色未变；patient1/4 未触碰；未读私有 env；未真实微信/手机号/LLM/真机/上传/部署。

## 6. 结论

- **B3-07/08：部分通过**（筛选、详情 72/71、返回保留、切换恢复）；B3-09 未覆盖；分页未验证。
- **B3-11/12：部分通过**（contacts/appointments/requests、statistics level=direct、返回 facts）；来源详情与 changes 未覆盖。
- 不代签 PASS；未发现产品缺陷。

## 7. 停写

已停止 GUI/DB/文件写入；未 commit/push；未改产品/计划/Git。
