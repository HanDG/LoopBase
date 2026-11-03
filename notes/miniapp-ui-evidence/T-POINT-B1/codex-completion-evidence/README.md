# Codex 接管剩余补验（本地 FAKE，无产品改动）

2026-11-03 13:37–13:49。DSH在[dsh-tooling-completion](../dsh-tooling-completion/README.md)明确停GUI/DB/文件后，root接回执行权。执行工具为现有微信开发者工具安装的wechatide-skill v0.3.11，实际绝对入口 `C:/Program Files (x86)/Tencent/微信web开发者工具/wechatide.cmd -c Codex`；没有安装新依赖或新环境。IDE 2.02.2609240 Stable，SDK3.17.5，设备390×844、CSS window390×753（见system-info.json）。产品冻结72a11c1，后端仍18981 Java FAKE，真实微信/手机号/LLM/真机/部署均未执行。

## 工具障碍与操作归属

CLI未在PowerShell PATH上，不等于Codex不可调用。`.cmd`参数传递会使未经保护的URL中的`&`以及选择器双引号丢失；采用wx API的JSON **args-file** 保持完整URL，并用CSS单引号属性选择器，实际工具导航读回choose字符串1。原奖选择器 `.member-points__entry[data-id='4']` 进入详情成功。未改JS、WXML、WXSS或权限。

- `automation_element_action tap/input`是桥触发的元素操作；picker选择用工具trigger/change事件，区别于手动点原生选择器，未直接调用业务handler。工具导航与元素点击均在calls.log逐次留原输出，不将工具导航写为点首页入口。
- `automation_evaluate + setData`及wx mock只用于明确标注的受控画面/读取响应；不伪造业务保存、余额或付款成功。正常API数据设置另列，操作证据不混用。
- calls.log保留失败：首个“本人首页”aria-label拼错，按源码改为“回本人首页”；member read-error分支的bindtap不是可选DOM属性，改点当前唯一首个button；牙医只有一个诊所时已自动进工作台，无商户选择按钮，核对当前页后继续。均是测试操作定位问题，不是产品修复。

## 已补验的闭环

| 项目 | 方法与结果 | 证据 |
|---|---|---|
| 分页与原奖 | 正常本人会话：全部变动50条→实际点加载更多54条、hasMore=false（后面的额外奖励尚未追加）。点entry4：DEDUCT -1，originalEntryId=2；点关联原奖→id2；点返回→id4 | 01–03、calls.log |
| 申请历史 | 实际点击申请历史→已结束→申请1，保留兑现20/取消40经过；返回首页余额仍80 | 04–06 |
| 首页读取错误/恢复 | 先保存数据；受控state=error/busy=false、明确人工错误→实际点重新读取→正常Java读回ready/80；busy样式另设后恢复 | 07–09、home-before-visual.json |
| 首页来诊和长文本 | 受控长姓名/长诊所、18位余额、长预计时长、未来计划与过期提示，仅证明换行与布局；恢复原me/balance/visitSummary后正常读取 | 10、原始保存数据 |
| 本人积分错误/长数 | 受控读取错误→实际重试→ready；受控±123456789012345678及长名称用于布局，恢复原items/me/hasMore；后补busy禁用态并撤销 | 11–13、35、points-before-visual.json |
| 入口状态 | 实际更换诊所、取消/退出；unknown/busy/未开通用受控data显示，未调用真实手机号授权；非法scene通过正常入口URL校验；unknown后实际重新登录/选诊所恢复 | 14–18、calls.log |
| 入口read-error恢复 | wx.redirectTo mock令已关联入口停留ready（19）。mock函数未触发fail回调，**不称真实导航失败**；随后受控设置read-error提示（19b），撤销mock，实际点首个“重新读取本人资料”→正常Java me和首页80 | 19、19b、20 |
| 旧标题映射 | 通知页面正常fetch/display路径消费wx.request受控响应，原始content.title=Point扣减，读回及界面为“扣减积分”；同响应的直接/额外奖励只为显示样例。撤销request mock再刷新，恢复50条真实FAKE通知 | 21–23、notices-controlled-response.json、notices-original.json |
| 真实直接奖励隐私 | 正常通知加载下一页，实际打开原始通知id7：推荐奖励、100分和余额，无第三方姓名/手机号/消费金额 | 24、calls.log中的正常detail |
| 上界和权限 | 老板补加填9223372036854775808与原因，提交被拦、数量/原因保留、余额80；取消表单。老板实际看积分概况/权限，未保存权限；牙医正常登录后canView/canWrite=false，显示老板尚未开放积分查看权限 | 25–27、29 |
| 简报来源标签 | 真实简报今日事项下，AI关闭；仅在原ai-summary组件受控设置人工READY/expanded样例，显示“积分计算依据”，不调用模型或假称生成摘要。离开页面后组件销毁；不是后端生成或来源跳转实测 | 28 |
| 多诊所 | 重新进入保留choose=1、picker选择多诊所身份后实际重新登录，读回甲乙两项；分别实际点击乙首页→更换诊所/重选材料→甲首页 | 30–32 |
| 真实额外奖励隐私 | 正常业务API人工样本设置后，实际本人通知列表打开“推荐带来的额外奖励”详情，content仅title/delta/balance等允许字段，无第三方资料 | 33、real-extra-reward-notice.json |
| 恢复和重复 | 积分页同一个ALL Tab连续两次tap仍为ALL；busy显示后撤销；长姓名入口ready受控样例恢复原me，再实际重读到正常首页。request/redirectTo mock均restore；正常最终余额85 | 34–37、final-normal-read.json |

### 关于80与85及API样本设置

原DSH已经闭合的100/60→兑现20→80/40→取消余量后80，保持原证据不变。本轮为避免只用虚构响应检查额外奖励隐私，在**原人工库**通过正常API新建patient9（人工号码13800008321，直接推荐人5、二级推荐人4）并登记direct1/indirect5，reward operation59，entries56/57；patient4另收到5分，余额80→85。这是额外样本设置，**不是GUI奖励登记/真实消费证明**，没有兑付或微信发送。原已结束申请1不重开，其取消历史仍在。只用标准库的两份Python是本次一次性设置记录，已执行，不应无条件重复运行；结果见extra-notice-setup.json，令牌只在进程内存，未归档。

### 模拟边界和残余观察

旧标题受控响应仅证明正常映射和渲染，原人工库未新增旧Point扣减记录；模拟奖励通知不证明后端隐私，另由实际直接/额外奖励详情和既有服务端技术测试支持。来源标签受控样例仅证明原组件可见术语，不替代真实LLM、实际依据生成或来源跳转。首页/明细/入口的受控长文本、busy/unknown/错误画面不代表真实网络曾发生那些故障；恢复动作是实际元素点击与正常读取。13的受控列表画面还保留空态卡片，作为非自然注入画面原样留存；正常API列表、原奖往返均正常，未据此认定产品回归。

## 来源与结束

source-recheck.json重算两工程各78个非覆盖源码，共156个全部匹配原提交；config.js仍与setup附录一致。IDE允许覆盖project.config.json的当前哈希另记，原清单不重写。所有CLI输入只在隔离final工程，未修改产品源码、原DSH证据/历史SHA或主计划。没有因纯样式/术语再跑484或997项后端全量；已通过技术证据沿用。

本轮已停止GUI/DB及本目录写入，交同一独立非作者对子增证据定向复核。本报告记录执行事实，**不代签最终T-POINT/B1 PASS**。真实能力、D-G0-17及B2范围不变，不push。
