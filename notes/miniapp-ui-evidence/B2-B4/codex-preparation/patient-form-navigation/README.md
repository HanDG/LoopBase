# 客户资料导航参数（会话13）

2026-11-04，Codex准备。四份文件均为当前桥要求的单参数数组，URL指向app.json已注册的patients页；本轮仅静态JSON/路由校验，**未新做GUI导航或登记**。完整调用模式沿用[已实测的point导航](../point-entry-navigation/README.md)，只改args-file路径。

```powershell
& 'C:/Program Files (x86)/Tencent/微信web开发者工具/wechatide.cmd' -c Codex automation_wx_api --project 'C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b234-final-59bp9h5l' --action call --method reLaunch --args-file 'D:/Project/LoopBase/notes/miniapp-ui-evidence/B2-B4/codex-preparation/patient-form-navigation/open-list.json'
```

open-list为客户列表，open-customer13/10为对应资料详情，open-registration为新资料表单。优先正常UI入口，工具导航须记录；核result.success和实际route/view，不只看outer ok。不要改产品路由或用setData制造页面，不带token/私有环境变量。

新增登记仅允许人工号码13800009749，须先查存在与否；实际创建由DSH按[会话13卡](../../../../../docs/2026-11-04-b2-b4-dsh-session-13.md)执行，不是本准备阶段已发生。既有13/12/11余额1/11/6，角色19、待加入743和权限双false保持。根代理未启动DSH或真实能力。
