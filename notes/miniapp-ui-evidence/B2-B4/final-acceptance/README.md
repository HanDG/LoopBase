# B2 / B3 / B4 非作者独立最终验收

**最新结论（2026-11-04）：B2、B3、B4均通过本地FAKE UI限定验收。** `716f3e9`之后Terra按本稿最小清单补证，非作者Astra/high两轮复核关闭全部最小余项，见[补证及最终独立回执](../minimum-supplement/README.md)。下文NOT PASS及余项保留为初验历史，不再作为待派发清单。B5、真实能力、真机及部署继续暂停。

2026-11-04。审查起点 `8d761c0`，原产品对照 `d82d4a4..0f53be9`；本轮另有 `miniapp/app.wxss` 禁用态修复。原Copilot作者、DSH及Terra补验者均不是本次验收者。

独立验收者：`/root/b234_final_acceptance`，Codex / gpt-6-astra / high，新建非作者子Agent；实际读源码、原始JSON及关键图片，未操作GUI/数据库。root只负责修复、实操、按子Agent返回结论归档及Git，不兼任独立验收签署人。依据为[交接§5](../../../../docs/2026-11-03-b2-b4-copilot-handoff.md)、[UI-03–07](../../../2026-11-01-miniapp-ui-ux-review.md)及[覆盖表](../terra-closeout/COVERAGE.md)，不是重新验收全部后端业务。

## 分批裁定（初验历史，已由后续补证关闭）

| 批次 | 最终裁定 | 原因 |
|---|---|---|
| B2 | **NOT PASS：证据不足** | 已有核心业务链可复用；代表兑换表单/详情的小屏与长内容、访问关闭/非空经过画面及操作防重等仍未闭合 |
| B3 | **NOT PASS：证据不足** | 部分代表表单/事项区长内容、组件放弃本地核对、牙医组件对照及原申请跳转仍缺证据 |
| B4 | **NOT PASS：证据不足** | 原绑定/员工/换号证据可复用；代表绑定busy、失效恢复、长诊所名及防重等仍未闭合 |

三批未因报告诚实、源码静态通过或没有已知业务缺陷而获PASS。没有新增真实能力门槛；暂停的外部能力不是上述NOT PASS的原因。D-05修复通过只关闭一个视觉缺陷，不替代三批门槛。

## D-05：已发现、修复并独立复核

- 问题：原基座的 `.lb-btn-off { opacity: .45 }` 与实际禁用渲染组合后，忙碌文案接近白色。[原查找图](../terra-closeout/controlled/patients-busy-correct.jpg)、[原退出图](../terra-closeout/controlled/profile-busy.jpg)可见。问题在本批显露，不声称是本批新引入。旧JPEG局部文字/背景近似对比约1.4–1.5:1；原生disabled配色叠透明度是源码和图片推断，不冒称已读旧computed style。
- 修复：只改 `miniapp/app.wxss`，以三类限定选择器为普通按钮、Tab、记录行显式设置深字浅底、opacity 1；边框颜色仅作用普通按钮。WXML、disabled表达式、业务JS、API及数据库均未改。
- 首次静态复核发现仅覆盖普通按钮会漏13处Tab/记录行，修订后独立枚举15个WXML消费者（14页及组件）、98个off节点，覆盖98/98。选择器特异性高于积分记录行局部规则，正常态不匹配，Tab选中底边保留；组件维持自身import及样式隔离。
- 实际渲染：[客户查找](patients-busy-fixed-320.jpg)、[账号退出](profile-busy-fixed-320.jpg)、[积分Tab/按钮](points-busy-fixed-320.jpg)、[积分记录行](points-row-busy-fixed-320.jpg)。子Agent独立查看四图及原图后，返回 **D-05静态＋本次模拟器显示复核PASS**。
- 原始computed结果：`patients-disabled-color.json`为`rgb(34,58,54)`，background为`rgb(238,245,239)`，opacity为1；`points-disabled-tab-underline.json`仍为绿色`rgb(37,105,87)`。这些是本次真实读取，不是仅按CSS推断。
- 全部busy为可追溯受控显示，不证明真实请求防重或业务提交成功；未调用业务handler或伪造成功回调。状态撤销和正常重读按本目录结果文件记录。

## 影响面、测试与环境

全部off消费者：workbench、appointments、member、member-home、member-points、patients、points、exchanges、visit-plans、notices、briefing、index、staff、profile及ai-summary；tenants无off。既有业务成功证据不重做。

- WSL Ubuntu-Hermes原生工作树 `/tmp/loopbase-b234-final-review-20261104`，Node v22.22.2；运行B2–B4 structure-check（11单位）、booked-label-check、B1 structure-check（三页），均退出0。最终修订后的日志见 `wsl-checks.log`。没有产品JS/后端变化，不重跑后端全套或变异检查。
- 修复用独立副本路径见 `runtime-path.txt`，来源与差异见 `runtime-manifest.json`；原baseline/final两个冻结副本保持不变。接手核对407项原证据SHA全部匹配、两副本各80项无不符。
- 本次 `runtime-systeminfo.json` 实际为320 CSS、B0-320x568模拟设备、SDK3.17.6。Terra旧图为SDK3.17.5，不能称同基础库严格前后实验；不冒称本次已重做390或真机。
- 对共用样式的追加检查：B0工作台与预约列表正常画面，B1本人入口、本人首页、积分列表正常画面及入口/首页受控busy画面，均留320图。本人入口先读`member-fake-guard.json`确认人工材料具备FAKE重新登录码，再实际点“重新登录核对”，未重新授权/建档/申请，首页余额读回85。原五页源码未改；这不是重跑B0/B1全部业务链。R-03只按这次三页抽看范围裁定。
- 追加B2-08只读检查：客户13实际点received、source两Tab，received读回entry67，source读回奖励operation68/61；`points13-source-tab.json`及`points13-source-data.json`、`points13-received-data.json`、`points13-source-320.jpg`保留原始结果。本次不是重做奖励；客户12读回余额11、客户13为1、本人客户10为85，仅限所读字段，不扩成全面保护样本核验。
- 最终客户/账号均重新进入并正常读到ready，busy/loggingOut为false；最后工作台重新进入OWNER，scope与state见`final-owner-scope.json`、`final-workbench-state.json`。所有原冻结副本未被改写。
- Windows源码复制到WSL时初次`diff --check`因CRLF报尾部空白、退出2，见`wsl-line-endings-failure.log`；源码及修复副本统一LF后再跑，最终三组检查退出0。CSS声明未再改变，最终LF副本另留`patients-busy-final-lf-320.jpg`，最终app字节与`runtime-manifest.json`一致。没有降低检查规则掩盖失败。
- 早期新副本以Windows短路径开窗造成automation超时，改用同一副本长路径重开后恢复；没有改产品去适配工具。`patients-busy-inject.json`是JSON参数解析失败，随后改用参数文件的evaluate成功；失败调用保留、不计成功。元素style工具返回标量，本轮包装校验曾误报color失败，原JSON实际`ok=true`并返回深色，后续按真实结果格式读取。

## 余项按原门槛收敛（原最小清单，现已关闭）

1. **B2**：补兑换代表详情/表单320及长原因、正负长数记录/结果的代表布局；访问关闭/非空历史可受控展示并恢复，无须改业务访问状态。客户13两个Tab的读回本轮已补，不再派发同项。补代表禁用点击阻断与实际重复点击结果，不强制特定网络日志格式；D-05图只证明禁用可读，不证明点击阻断。
2. **B3**：补计划代表步骤/表单、通知非成功状态/处理表单、简报事项区的小屏和长内容；组件unknown须保留status才能检验“放弃本地核对”；补牙医工作台组件代表对照。简报原申请跳转可受控导航检查，不能重建已结束申请。无自然可处理通知不要求制造真实发送。
3. **B4**：补index/tenants代表窄屏、长诊所名、绑定busy、失效恢复及正常读取；D-04可实际观察按压说明，不强制抓瞬间截图。9745已绑定，不重复首次绑定或员工撤权/换号链。
4. **不追加全排列**：W-01不是所有角色×Tab×宽度全组合；R-02现有预约列表/表单闭合picker对照已足够本项可见范围，不追加原生picker弹层；R-03按原表抽看一次，不要求三页双宽双版本。旧证据能证明的具体范围直接复用。

临时推荐关系期间旧奖励/人数、744换号中间态仍为历史证据限制，不伪称已补齐，也不要求重做成功链。未重新读取的保护样本不得说成全面核验。

真实微信、真实手机号授权、真实LLM、真机、上传、部署及B5继续暂停。本记录不放行B5或生产，不push。

## 非作者最终复核回执

同一非作者Astra/high在修复、原始systemInfo、恢复状态和WSL最终日志齐备后再次只读复核本稿及新增图片/关键JSON，确认本记录可归档：**D-05关闭；B0/B1五页可见范围影响抽查通过，R-03按原要求抽看一次关闭；B2-08客户13两个Tab缺口关闭；B2、B3、B4整体仍分别NOT PASS。** 没有要求新增全排列、真实能力或重做成功业务链。root没有提升独立返回结论；后续只按本稿最小余项补证，再交非作者复核。
