# WP7.1真实入口余项：本地子范围独立验收

日期：2026-10-31。当前：**首审待修复，1项P2、1项P3，无P1；作者已修复并准备交原独立者定向复核，尚无最终PASS。** 认证、真实手机号/商户微信、G0与真机均外部未就绪，不因本报告消除门槛。

## 身份、冻结点与实际检查

- 独立者 `/root/real_entry_local_acceptance`，工具Codex，委派模型`gpt-6-astra`、推理`xhigh`；非实现/修复作者，不兼任产品经理。root为唯一写入者，收到实际报告后归档本文，独立者未写文件或提交。
- 首审冻结`d8c0a90..d63419dceeaa89bda056a36817ff0f3da18360ca`，实现提交`4b2755e`，日志格式规范化及原始摘要提交`d63419d`。审查前后main/clean。
- 范围依据[已审子计划](../docs/superpowers/plans/2026-10-31-dental-real-miniapp-entry.md)及用户新增“先做不依赖真实账号部分”授权；本地R1/R3/R5，R2/G0及R4不在本次通过范围。不是全部30组、完整WP7.1或生产GO。
- 独立者在WSL实际重跑12份Node脚本全部通过（148组件检查），独立解析41份现存XML并逐份比对摘要：947项/29PG类、失败错误跳过均0；核对完整/定向/打包原始日志及规范化摘要一致，jar/当前target/classes/原生副本245资源一致，无test launcher/env。
- 独立者核对最终App源与隔离工程摘要；先核容器归属，以`BEGIN READ ONLY`读指定人工库：两资料、两关联、两FAKE依据，无自动推荐/Point/申请/计划/预约。读journal及工程/运行来源，抽查客户甲首页、暖入口切换、新客户首页、能力关闭四截图；这些只证明所述FAKE本地旅程。
- 两项反例由独立者在实际模块及/tmp隔离夹具实测，不改本仓、不写共享库。未重跑Maven或覆盖947报告，未亲自重做DevTools，未调用真实微信/LLM、上传或部署。

## P2：index中转的两次导航均失败后没有可操作恢复

冻结版位置App第21/30行、index第50/56行。实际index `onLoad(clinic-a)`发首个reLaunch、loading；未结束时App暖入clinic-b，onHide使首个回调失效，再发第二次；两次均fail后第二个调用owner.onShow，但index的_memberEntry分支直接return。终态loading、空errorMessage、无待请求和重试卡，仅toast。

独立建议：保留旧回包失效及不回退staff，恢复可见失败/重试，并保留客户目标。作者以[双发现反例](wp7-1-real-entry-evidence/independent-findings-check.cjs)复现[修复前失败](wp7-1-real-entry-evidence/independent-findings-red.log)，新增index窄恢复方法，App仅在页面/代次/token归属仍匹配时传入最新标准化目标；重试指向clinic-b，旧失败不能覆盖新重试。修复后13脚本通过，待原独立者复核。

## P3：输出父目录符号链接绕过源工程隔离

冻结版builder第14行只做path.resolve词法比较。独立/tmp夹具alias→miniapp，output=alias/candidate，实际collector/writer把候选写入源目录；只stub两次Git元数据读取，无覆盖既有文件或上传，定级P3。

作者同一红例在独立临时夹具重现后，改为realpath source及已存在输出父目录，基于真实target检查并写入；拒绝alias→source，允许alias→合法外部目录。没有在本仓源码中制造候选。修复后正常构建与符号链接反例通过，待原独立者复核。

## 历史harness与边界校准

三份历史失败由独立者重跑确认不是本轮回归：WP2.2 owner-access使用旧/api/me形状，当前已改briefing-context的actorId/role；T10首个失败是新增简报请求后的固定requests[1]下标，后段还含已移除管理员入口；WP4.2调用已移除goLoginConfirm。patients/workbench源码与base完全一致。作者已按建议更正legacy-probes说明，不改历史文件；当前组件副本只去掉已移除动作，148通过有效。

其余已查scene校验、默认关闭、单请求timeout、日志掩码、候选配置和既有回归未发现新实质问题。R2完整provider/token/响应体期限与限制、同一外部启动包与普通恢复的真实区别、系统授权弹窗、G0–G3、R4/真机及完整原生组合仍未验证。修复后按独立建议只复核两个反例及相关页面/构建回归；后端未改，不覆盖已核实947报告。
