# B0 最终补充证据（进行中）

本目录使用既有本地 Java FAKE 后端和隔离人工数据；不含真实客户。冻结产品源码为 `3ac8173`，截图来自微信开发者工具最终副本的 320×568 模拟视口。截图为 Sky 原始 JPEG；没有裁剪或改扩展名。此目录不代签 DSH 确认或独立最终审核。

| 文件 | 实际画面 |
| --- | --- |
| 01-dentist-workbench-long-320.jpg | FRONTDESK 工作台，长姓名与 2147483647 分钟 |
| 02-dentist-list-long-320.jpg | FRONTDESK 预约列表，长姓名与时长 |
| 03-dentist-detail-long-320.jpg | FRONTDESK 预约详情，长内容 |
| 04-final-owner-patients-320.jpg | OWNER 客户资料，长姓名与 20 位人工号码 |
| 05-final-owner-notices-320.jpg | OWNER 全部通知，现有人工预约和 18 位 Point 通知 |
| 06-booking-form-320.jpg | 人工客户甲、11 月 9 日 09:00、30 分钟；日期由用户在原生日期选择器人工选定 |
| 07-booking-single-modal-320.jpg | 连续双击确认预约后看到一个原生确认框 |
| 08-booking-result-320.jpg | 实际点击原生确认后的预约详情 |
| 09-final-owner-patients-current-320.jpg | 新增预约后 OWNER 客户资料，供同数据基线对照 |
| booking-before.txt、booking-after.txt | 重复提交前后的隔离人工数据库读回 |
| source-appendix.md | 来源核对、允许覆盖的运行配置漂移和牙医权限依据 |

04、05 是操作前历史画面；如后续新增预约后做前后版本对照，应重新拍摄同数据画面，不能把这两图冒称新增后的同数据对照。390 长内容及先前的业务操作见独立的 DSH 证据和 `supplement-evidence`。DSH 的原 patients 前后角色不一致、notices 为牙医拒绝态，不能作为 OWNER 有数据对照通过证据。

提交过程：Sky 在已选定的表单快速双击“确认预约”，出现一个原生确认框，实际点击一次“确定”后进入预约详情。前后读回仅新增预约 id 3（tenant 1、patient 1、BOOKED、北京时间 2026-11-09 09:00，30 分钟）和对应 OWNER BOOK 操作 id 6；未通过 API 代替提交。该证据不证明所有重复回调情形，相关 Page 脚本证据另见原记录。

尚待：客户本人 320 长 Point、OWNER 同角色同数据的 baseline/final 客户资料与通知画面、DSH 对新图的定向确认及独立最终审核。基线窗口当前位于屏幕外，Sky 的最大化控件点击因目标坐标被其他窗口覆盖而被拒绝；未绕过安全检查。等待用户将两个开发者工具窗口移回主显示器后继续。
