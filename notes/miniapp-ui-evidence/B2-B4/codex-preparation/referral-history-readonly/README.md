# 客户13推荐关系登记经过：Codex只读补证

2026-11-04。执行者 `/root/b234_dsh_preparation`（Codex / gpt-6.1-terra / high），起始 HEAD `2968302`；final 工程 `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b234-final-59bp9h5l`。这是对[DSH续跑记录](../../dsh-evidence/session-13-resume/README.md)的定向补证，不是重做关系修改，也不是B2/B3/B4最终独立验收。

## 实际方式与结果

- 开始 currentPage 为 `pages/points/points?patientId=11`、state=ready。使用既有数组文件 `patient-form-navigation/open-customer13.json` 通过 `automation_wx_api --action call --method reLaunch --args-file` **工具导航**；返回内层 `result.success=true`、`reLaunch:ok`。导航后逐字段读取：patients为甲诊所、isOwner=true、patient.id=13、state=ready、view=detail、busy=false、unknown=false。
- 实际点击 `button[data-tab='history']`，读回tab=history、busy=false，再用 `automation_page_action --action getData --data-path history` 获取 [完整原始返回](07-history-raw.json)。按 `result.data` 结构化筛选 `action=REFERRAL`，数组4条中恰有2条REFERRAL；CONTACT和REGISTER没有计入。
- 记录15：2026-11-04 13:09:49.347254+08，actorId=1、actorRole=OWNER；before.referrerId=12 → after.referrerId=11；原因“B2人工临时纠正，随后恢复”。记录16：2026-11-04 13:10:56.95164+08，同一老板；before.referrerId=11 → after.referrerId=12；原因“B2人工验收恢复原推荐关系”。两笔的before/after推荐日期均为2026-11-03，contactVersion均2、contactDate均2026-11-04，note均为同一两行原文。完整 before/after、form、记录人及时间保留在原始JSON；[结构化断言](assertions.json)逐项检查。
- [登记经过原图](08-history-top.jpg)可同时看到两条修改的推荐人前后名称、时间、日期及说明；它证明这次读取时的画面，不作为两次历史保存当时实际点击的独立视频证据。照片592×1280像素，不当作CSS视口测量。
- 实际点击 `button[data-tab='overview']`，再读回tab=overview、busy=false、unknown=false、isOwner=true及甲诊所；[当前patient原始返回](10-patient-raw.json)为 id13、referrerId12、referralDate2026-11-03、contactVersion2、contactDate2026-11-04，备注与两条历史中的原始两行文本一致。

## 调用留痕与边界

`01-current-page.txt`、`02-current-state.txt`、`03-relaunch.txt`、`04-guard.txt`、`05-history-tap.txt`、`06-history-state.txt`、`08-screenshot.txt`、`09-overview-tap.txt`、`11-overview-state.txt`保留安全字段的原始CLI结果；均使用现成 `wechatide.cmd -c Codex --project <final绝对路径>`。首次批量读取guard时 PowerShell 管道写法触发ParserError，未发出CLI操作；修正语法后成功。原始JSON仅页面业务字段，无token。`SHA256SUMS.txt`覆盖本目录全部证据。

本次没有保存表单、修改关系/联系或版本、访问/改积分、邀请/权限、清storage、调用真实微信/手机号/LLM、真机、上传/部署或B5；未重查临时关系期间旧奖励op68或推荐人数变化，不能将本次历史读取扩大为这些结论。历史保存与原生picker的实际操作归DSH/用户原报告，本次是工具导航、真实Tab点击和页面正常读取。完成后停止GUI/DB/文件写入，不提交/推送。
