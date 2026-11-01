# B0 Codex 本地补证与审核入口

记录日期：2026-11-02。产品冻结：`3ac8173`，比较起点：`ab33067`；当前HEAD `b602f87`只增加术语任务文档，未改变小程序。执行者为本会话Codex主代理，负责调度、补验和归档；最终结论由非作者子Agent裁定。

## 1. 运行来源

从`git archive 3ac8173 miniapp project.config.json`创建已有开发者工具可打开的临时工程，不在工作区改变产品配置。[runtime-source.json](runtime-source.json)保留79个小程序文件的冻结SHA-256、临时目录及允许的本地配置差异。已复查除`config.js`外78文件字节哈希一致；该配置仅使用本地FAKE后端、模拟身份和专用storage，真实手机号能力关闭。临时工程另改项目名及本地urlCheck，不上传或部署。

开发者工具：2.02.2609231 RC，基础库3.17.5。本轮补验使用既有Java FAKE后端`18981`及既有专用数据库`loopbase_entry_20261031_v2`，核对了`loopbase-pg`的LoopBase Compose归属，未重置数据库、启动新后端或写入业务数据。该后台不同于DSH的Node fixture；两类证据不能互相替代。

此manifest只证明Codex运行副本的来源，不能追溯证明DSH当时的运行副本。DSH原记录及其43项证据哈希已由Astra核验，但未提供其运行源码逐项manifest；原始材料保留，补充画面仍需按交接规则取得DSH确认。

## 2. 实际画面与操作

通过`computer-use`的`@oai/sky`观察/点击开发者工具，未用HTML仿制图。2026-11-01实际选择FAKE老板、选择甲诊所、进入工作台、点击预约入口、选择人工客户并打开单次预约表单。模拟器改为320×568后自动重载，重新选诊所；此重载不等于业务数据变化。配套UIA文本按工具原样保存，包含空文本节点的尾空格；局部属性仅为这些原始dump关闭空白格式检查，不改截图、源代码或普通文档规则。

| 文件 | 所证明的范围 |
|---|---|
| [01-workbench-owner-390.jpg](01-workbench-owner-390.jpg) / [UIA](01-workbench-owner-390.txt) | 390宽、老板、实际FAKE后端、工作台首屏；基础库和警告可见 |
| [02-tenant-selection-320.jpg](02-tenant-selection-320.jpg) / [UIA](02-tenant-selection-320.txt) | 改设备后重载至商户选择，不能称为工作台截图 |
| [03-workbench-owner-320.jpg](03-workbench-owner-320.jpg) / [UIA](03-workbench-owner-320.txt) | 320宽工作台首屏，标题及说明换行 |
| [04-workbench-actions-320.jpg](04-workbench-actions-320.jpg) / [UIA](04-workbench-actions-320.txt) | 320宽工作台滚动后主操作、申请按钮分行 |
| [05-appointments-empty-320.jpg](05-appointments-empty-320.jpg) / [UIA](05-appointments-empty-320.txt) | 320宽员工预约空列表、Tab、返回/首页/登记入口 |
| [06-choose-customer-320.jpg](06-choose-customer-320.jpg) / [UIA](06-choose-customer-320.txt) | 320宽选择人工客户，姓名和人工手机号可见，不是真实客户数据 |
| [07-appointment-form-unconfigured-320.jpg](07-appointment-form-unconfigured-320.jpg) | 320宽员工表单及“尚未设置可预约时间”提示；2026-11-02恢复现场，未提交，日期仍是前日草稿 |

2026-11-02恢复窗口后，截图可读但UIA树未返回，实际点击“取消并返回”后未观察到页面变化。本轮不能据此宣告取消成功，也未定位为产品缺陷；需在当前隔离工程恢复可操作状态后复核。不得把未确认的输入工具/模拟器状态归因于B0，也不能用调用handler代签真实点击。

编译后可渲染真实FAKE工作台与预约页，观察到的Console警告为本地合法域名校验关闭、微信预加载资源和worker报表不支持；未见本批产品编译错误。上述画面没有覆盖客户端、成功保存、全部长文本、全部错误及重复操作，不作为UI-01至UI-07全部通过证明。

## 3. WSL正式回归

2026-11-01已执行相同范围检查；跨日继续时为形成可复核完整日志，2026-11-02重新执行并归档，未扩大测试范围。[validation-results.json](validation-results.json)记录命令、开始时间、耗时、退出码及日志；四组均退出0。

| 命令 | 实际结果与日志 |
|---|---|
| `node notes/wp7-1-real-entry-evidence/run-page-checks.cjs` | 13个脚本通过，其中包含148项组件检查；[完整日志](13-page-checks.log) |
| `node -r ./notes/wp7-1-real-entry-evidence/page-fixture-config.cjs notes/wp7-1-r2-evidence/phone-errors-check.cjs` | 模拟额度/隐私拒绝通过，无真实SDK调用；[日志](r2-phone-errors.log) |
| `node notes/wp6-1-evidence/appointment-page-check.cjs` | 六类写入恢复、120项同token在途边界、确认/取消/选择客户/409草稿等Page自检通过；[日志](appointment-page.log) |
| `node notes/wp6-2-evidence/plan-page-check.cjs` | 五类写入恢复、125项同token边界、计划关联预约及结果核对通过；[日志](plan-page.log) |

这些是Node/Page/配置模拟证据，不是DevTools写操作或真机证明。未重跑997项后端全量门控，未进行真实微信、手机号、LLM、真机、上传或部署。

## 4. 审核与后续

独立审核见[review.md](review.md)：Sol/high负责Standards，Astra/high完成Spec首轮后在补证复核遇到额度限制，Terra/high接续非作者最终证据审核。产品经理只归档结论。

当前不能据此放行T-POINT或B1。优先在已有FAKE环境补客户预约各视图、实际保存与错误保留/取消/返回/重复、320长文本，以及同一FAKE数据下旧页迁移前后对照；恢复操作异常只限本隔离工程，不重启全局WSL/Docker或改产品。补完同来源画面后取得DSH确认，再交非作者定向复核。
