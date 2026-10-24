# WP5.2 非作者独立验收

日期：2026-10-24。独立者 `/root/wp52_implementation_acceptance`，Codex / gpt-6-astra / xhigh，未参与实现或修复。根是唯一作者及归档写入者，不能代替独立放行。

**最终状态：非作者独立定向复核 PASS，两项P2均闭合；WP5.2本地Task PASS，无剩余实质阻塞。** 实现e7b3203，修订06e2f8e；以下保留首轮及修复经过。

## 首轮：待修订，2项P2

固定审查 `ffa42ca04c8f7e0e718e16e4a311627e117ea0fb → e7b3203b4fb72248ba8dd488a8f2cad763533978`。2026-10-24下午首次派发因usage limit未形成验收，不计作复审完成；用户20:17明确继续后，独立者重新开始。本轮开始/结束均main、HEAD e7b3203、clean，始终只读，没有修改或提交仓库文件。

1. **P2-1：取消未知结果时当前页缺少可见核对入口。** e7b3203的 `exchanges.js` 184/229/240及 `exchanges.wxml` 17/23。MEMBER/OWNER分别取消OPEN申请，POST 500、网络失败、成功后清本地标记失败，6种情况下原pending/body保留，但view仍request、unknown=true、formKind未设。“核对本次保存”嵌在view=form父节点，实际不可见，只能退出重进。违反U06。要求呈现可见的原操作核对区域，沿原kind/body/op，不另建操作，回归必须检查实际WXML祖先条件。
2. **P2-2：员工空栈返回误入客户首页。** e7b3203的 `exchanges.js` 8、`member-read.js` 43、`exchanges.wxml` 26。OWNER单页栈点返回，继承back→goHome实际导航member-home，预期workbench；MEMBER正例通过。错误导航实际运行复现，随后本人接口拒绝由角色契约及权限矩阵支持。违反U03；要求角色感知空栈返回，正常有栈沿原返回。

新增独立反例源码及首轮失败日志原样归档于 [independent/](wp5-2-evidence/independent/)。`wp52-independent-page-probes-20261024.cjs`逐一解析实际WXML标签及祖先wx:if；首轮exit1，6个取消可见性反例+1个OWNER空栈反例。日志把两个返回正例均打印为“MEMBER”，实际循环断言按member/owner分别取不同预期；根不改独立原始探针。

## 独立执行事实

以下全部由独立者实际执行，日志在 [归档目录](wp5-2-evidence/independent/)，不是转述作者计数：

| 运行/检查 | 结果 | 文件前缀 `wp52-independent-` |
|---|---|---|
| `bash scripts/backend-pg-tests.sh` | **684/0失败/0错误/0跳过，21具体IT防漏通过**，06:32，20:24:49完成 | `full-20261024.log` |
| 本次Surefire逐类解析 | PointExchangeIT237，其余447 | `test-counts-20261024.json` |
| 当前兑换Page harness | 80 POST/100 GET、pending/scope/版本等原断言通过，但没有覆盖上述真实可达性反例 | `exchange-page-20261024.log` |
| 归档实际HTTP JSON→Page | 通过 | `id-page-20261024.log` |
| 相同harness内存定向读取本次新生成 `/tmp/wp52-id-http.json` | **当前真实HTTP JSON→Page通过**，未改跟踪JSON | `fresh-id-page-20261024.log` |
| 10份旧Page harness含T7/T10 timer反例 | 全通过 | `page-compat-20261024.log` |
| `EXCHANGE_UNSAFE=1`进程内去owns | 预期exit1 | `page-negative-20261024.log` |
| 原生jar与当前编译输出比较 | 161个类/迁移逐字一致 | `jar-20261024.log` |
| 源码/副本及重启快照核对 | 55源码+110副本全部匹配；16表行哈希、余额、Q/A/P相等 | `artifacts-20261024.log` |

独立静态确认：不冻结、结束不重开、新旧申请隔离、显式无关联上下文、更正净差额、字符串ID链、重放资格及载荷比较、最小DTO、员工只读开关和锁序接缝；V1–V6未改，V7/旧数据升级经独立全量验证。除两项P2外未发现其他实质业务/权限/事务问题。

原生是**独立审阅作者证据**，查看05/12/22等截图并核对副本/jar/快照/脚本日志，未重新操作DevTools。独立者未运行作者改源负对照或一次性原生写脚本，未触碰原生进程、数据库、模拟器副本、token存储。整体diff-check的原始Maven日志尾空格属于证据原样格式；应用目录检查通过。

## 根接回修复，待定向复核

独立者完成全部检查、释放共享测试库并交回后，根才接回写入权。两项仅改兑换Page JS：共用原pending的可见核对呈现；覆盖角色感知goHome供继承back及首页按钮共用，有栈返回不变。后端/DDL/鉴权未改。

原独立探针修后0失败；根补Page断言检查未知结果view/formKind、本地清标记失败及两身份有栈/空栈返回。10份旧Page/ID链及进程内去owns负例通过。官方DevTools补测MEMBER/OWNER取消500后当前页可见按钮实际核对成功、OWNER空栈到工作台、MEMBER正例到本人首页；恰好新增两条正常取消，账/余额/原兑现完整行不变。55源码+110副本匹配；原D06快照未改。这些是根修复证据，[完整索引](wp5-2-evidence/README.md#独立验收首轮及p2修订2017后)；修订提交后再交原独立者定向复核，当前不自行宣称PASS。

320/有效scrollWidth、真实微信手机号/同意/公众号材料、真机E01仍属已知外部缺口；fake/DevTools不代表诊所试用、生产或身份M5。不勾计划/dashboard、不push/部署或开展WP5.3。

## 最终独立定向复核：PASS

原非作者Astra/xhigh检查固定 `e7b3203b4fb72248ba8dd488a8f2cad763533978 → 06e2f8e79bf72185da84a4f3a68df84bd229065e`。首尾main、HEAD06e2f8e、clean，始终未写仓库或提交，结束后明确停止全部工具/测试并交回归档权。

- **P2-1闭合：** showPending统一呈现原pending；双方取消的500/网络/成功后清标记失败时按钮实际可见，原op/载荷不变、数量只读。既有代次、重进恢复和成功后只GET未退化。
- **P2-2闭合：** 两身份空栈分别回工作台/本人首页；有栈仍正常返回。
- 原独立probe原样SHA确认不变，修后**0失败/exit0**；增强Page四表单、80 POST/100 GET、两种栈通过；ID链、10份旧harness/T7/T10通过；EXCHANGE_UNSAFE按预期exit1。
- 独立只读执行p2-check.py确认恰好两次正常取消、账/余额/原兑现全行哈希不变、6/7分别OWNER/MEMBER结束、OPEN0；55源码+110副本匹配，原manifest保留。
- 独立查看23/24/25及walk-p2-fixes脚本/日志，确认实际按钮可见并点击保存原取消，OWNER返回画面为工作台，mock明示且finally恢复。原生写操作由根完成，独立者未重演。
- 后端/DDL/鉴权及D06快照未改，因此沿用本人首轮20:24:49的**684/0/0/0、21具体IT**，本轮未重跑未改全量；代码/harness diff-check通过。

定向复核实际日志均在 [independent/](wp5-2-evidence/independent/)，前缀 `wp52-p2-independent-`：`probes-20261024.log`、`exchange-page-20261024.log`、`id-page-20261024.log`、`page-compat-20261024.log`、`ownership-negative-20261024.log`、`native-facts-20261024.log`、`artifacts-20261024.log`。根只在独立者结束后归档本节、日志和主记录，没有再改实现。

**WP5.2本地完成，不代表诊所试用、身份M5或生产GO。** 320/有效scrollWidth、真实微信材料/同意/真机仍未验证；未push/部署、未开展WP5.3。
