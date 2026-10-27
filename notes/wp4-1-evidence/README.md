# WP4.1 实施证据

2026-10-27，起点 `2a8df3891505e48dc2e48b0a6c00e3f410e7c17e`。依据已独立通过的 WP4.1 v0.2 子计划。根 Codex 为唯一实现/写入者，具体模型 ID 未知。**独立最终本地 Task PASS，首审唯一 P2 已修复并复核闭合**。产品提交`c39d487`及修复`0d6d005`，最终归档提交见Git。

测试接缝沿已批准计划：真实 HTTP/PostgreSQL、Page/WXML、官方开发者工具。后端/数据库/脚本只在 Ubuntu-Hermes 执行。

- 实现/作者验证见 [交接记录](../2026-10-27-wp4-1-implementation-verification.md)，[独立实现验收](../2026-10-27-wp4-1-independent-acceptance.md)保留首审反例及后续结论，计划 PASS 不等于实现 PASS。
- 后端最终集合：845项、25个IT类、33份报告集，失败/错误/跳过均0；首段执行通道中断，按未完成类续跑，未冒称一次连续全套。见 `backend-full-final.log`、`backend-full-resume.log` 和 `backend-final-report-index.json`。较早完整837项为前序证据，不是最新计数。
- Page：`page-check.cjs`/`page-check.log` 116项所有权组合及其他功能断言；`page-regressions.sh`/`.log` 检查全部受影响member-read调用页和T7/T10。旧exchange/T10仅用本期wrapper适配工作台接口fixture，不修改历史harness或删业务断言。
- red：`red-http-*.log` 是实现前HTTP反例；`scope-switch-red.log` 记录旧pending借新身份token发第二次PUT的真实Page反例，已补已验证scope/固定原token与存储读失败守卫；`negative-version*.log`、`negative-ownership.log` 为隔离失效对照，预期失败不计成正式测试失败。
- 原生：`native/session.jsonl` 保留官方工具原始请求/结果，截图是隔离假身份的真实原生界面；`runtime-proof.json` 核对当前编译字节/运行Jar、当前UI/副本、V11/33表及独立PID/DB；`snapshot-before/after.json` 核对14表重启回读，保留较早snapshot作过程证据。有效逻辑宽390；320/真机未执行。
- 外部未就绪：真实公众号服务号未认证，真实发送不纳入本次验收；不调用真实模型，不部署/推送远端。

首审P2定向修复：登记已有备注/日期不再误报“尚未记录联系情况”，只改汇总SQL的表达优先级，不补写CONTACT。`contact-register-red.log`为原SQL下4种组合3失败；修复后`contact-register-green.log`为BriefingIT **31项全通过**（原27项+4组合），`contact-fix-page.log`为116项Page复核，不与旧845全套相加冒称新全套。`independent-contact-counterexample.log`保留独立原反例，`independent/initial-*.log`保留独立49项后端、Page及调用页/T7/T10输出。

官方DevTools在旧运行包实际登记第4位测试客户，保存原话及当天联系日期，截图31复现误报；换入修复包后只读同一客户，截图32–34证实日期正确、原话/版本1保留、历史仅REGISTER。最新`native/runtime-proof.json`为修复包/当前源码核对；最新14表`snapshot-before/after.json`含这笔真实UI登记，重启只读前后相同。修复前一轮的运行证明/快照/打包日志另存`native/pre-contact-fix-*`，不覆盖历史结论。复建命令见`contact-fix-native-update.sh`（仅本轮自有DB/PID）；原始工具调用仍在同一`native/session.jsonl`。320、真机及真实公众号边界不变。

最终独立定向证据见`independent/final-check.py`、`final-focused-tests.log`、`final-check.log`及`final-runtime-and-db-proof.json`：原独立反例+四组合共5项全绿；独立重新编译并核对7个Jar条目、72个UI文件及环境配置差异、14表before/after/当前只读DB一致，亲看31–34。未重复整套845或整段DevTools旅程；首审及增量证据共同支持最终本地Task PASS，真实发送/真机/生产不在该结论内。

复跑（后端/Node仅Ubuntu-Hermes）：`mvn -f backend/pom.xml test -Dtest=BriefingIT,ClinicPatientIT -Dloopbase.postgres.enabled=true`；`node notes/wp4-1-evidence/page-check.cjs`；`bash notes/wp4-1-evidence/page-regressions.sh`。完整门控沿 `scripts/backend-pg-tests.sh`，本环境原脚本CRLF须在临时副本仅标准化换行并固定ROOT，见最终集合日志；`resume-full.sh` 只为本次中断补齐/逐类核对，不代替新一轮从空报告开始的完整门控。
