# 小程序 UI：B0 / B1 的实施与验收注意点

2026-11-03。供后续 UI 批次按需查阅；当前基线为5f75818。本文整理已证实的经验，不改业务规则，不将历史报告中的推测升级为新门槛。B0产品3ac8173、T-POINT产品3f89442、B1产品72a11c1，均已本地限定PASS；当前结论见[B0最终报告](../notes/miniapp-ui-evidence/B0/final-independent-acceptance.md)及[T-POINT/B1归档](../notes/miniapp-ui-evidence/T-POINT-B1/README.md)。

## 1. 实施与代码 review

| 注意点 | 已发生的问题 / 后续做法 |
|---|---|
| 导入链是实际影响面 | `visit-plans → appointments → notices → member-home → member`；`exchanges → member-home`；`member-points → member`；`points / briefing → patients`。动上游就查全部消费者，不只查修改页。保留旧规则和导入，B5再清理。 |
| 类特异性不保护未声明的属性 | B0的新类缺margin/width/height时，旧`button`、`input`、`textarea`、`text`规则仍穿透。逐属性查最终声明，不能用“新类优先级高”一句代替。 |
| CSS简写会重置分量 | `border:none`曾清掉列表分隔；margin等也会重置先前声明。复用已有`.lb-row + .lb-row`、`.lb-inline`、表单与行按钮规则，检查同特异性和加载顺序。 |
| 换类名会让旧后代规则失效 | `.row picker`、`.tabs button`等依赖旧类。更换祖先类后同时核对控件flex/min-width/边距；保留已有有用断点，B0的520px头部折行不能被340px兜底替代。 |
| WXSS按本平台审 | B0的`[disabled]`样式实际无效，采用与原disabled表达式一致的`.lb-btn-off`。平台特殊性单列review，不拿Web语义代替；原生input/textarea、label/picker和hover反馈的真机差异保留外部边界。CSS选择器限制不等于自动化工具不能用属性选择器。 |
| WXML看结构，不只数标签 | 保持事件及data-*同节点、顺序、条件/循环祖先、wx:key、if/elif/else相邻链、裸wx:else、动态Tab分支、disabled与aria。B1的独立review发现原结构检查会漏裸else、条件范围和Tab反转，后补变异才堵住。 |
| 视觉顺序和读屏顺序分开 | B1通知入口保持原DOM顺序，以局部布局调整视觉位置；不能为好看改变事件节点、交互和读屏顺序。 |
| 组件不等于页面 | ai-summary保持JSON样式隔离及接口；在组件本地落实视觉规则，不能假定app.wxss的类会自动进入隔离组件。 |
| 保持文字与精度 | 可见术语“积分/分”、数量精确字符串，技术名及用户原文中的Point保留。用主次样式和分区解决堆积，保留说明/原操作，不靠删除内容或新增Tab、功能实现。 |

自查之后安排非作者、不同模型的定向代码review，至少覆盖行为等价、WXSS层叠/消费者、微信平台差异三个角度。作者自查通过不等于独立或视觉通过，不必复制B0的多轮全仓审查。

## 2. 测试与交接效率

- **先建覆盖表**：每页列实际view/state、角色、正常/空/加载/错误/禁用/未知和恢复；清点模板全部分支，逐项注明静态、亲测、看图、受控或未覆盖。不能只验首页，更不能写“已覆盖范围通过”就关闭余项。
- **检查要能拦反例**：复用B1结构检查的思路，给新范围增加最小定向检查；用会破坏事件、条件链、禁用、Tab、导入作用域的少量变异证明检查有效。变异在隔离副本执行或可靠恢复，结束核对源码，保留历史测试文件。
- **环境诚实分层**：Copilot现有Node能跑就记录平台/命令/退出码；没有DevTools、Docker、WSL就不安装或自称跑过。后续由既有WSL跑正式脚本，Windows工具做FAKE。纯样式不重跑997项服务端全量。
- **基线失败保留**：exchange-page/id-page旧脚本在T-POINT前后均同断言失败，见[技术说明](../notes/miniapp-ui-evidence/T-POINT/technical-gate/README.md)。新批如遇失败先比对冻结基线，区分既有夹具、CRLF误报和真实回归，不删断言、改历史夹具或笼统报全绿。
- **运行版本核验**：按提交准备新baseline/final副本及manifest，不复用过夜旧B0工程。非配置文件核对Git原字节，只有明确列出的本地config/project配置可覆盖；IDE漂移单独追加，不能覆盖旧清单。Windows/WSL行尾差异可在原生LF副本复核，不格式化整库。
- **同条件对照**：旧页/已验页前后使用同角色、同数据、同CSS视口。320与390、长文本和正负长数分别留证；空态不等于有数据、截图像素不等于CSS宽度，真机未做就明确未做。
- **操作与设置分开**：人工样本通过正常业务API准备只算设置；核心业务路径保留实际按钮/输入/确认及保存后读回。无法自然触发的画面可受控注入、标注并恢复，不直接调handler冒充点击，不把模拟余额/通知当业务成功或送达。

## 3. 后续现场执行时才读的工具经验

Copilot开发阶段无需使用或安装这些工具。DSH/Codex补验时可参考[root执行记录](../notes/miniapp-ui-evidence/T-POINT-B1/codex-completion-evidence/README.md)和[工具帮助](../notes/miniapp-ui-evidence/T-POINT-B1/dsh-tooling-completion/wechatide-tools-help.txt)。

- wechatide.cmd是现有微信开发者工具安装内容，可能未在PATH；以本机安装路径和帮助为准，不把“没有MCP命名空间”当作没有CLI。沿用已授权客户端，不绕过工具授权。
- Windows cmd包装器可能吞URL的`&`或选择器双引号：wx导航用JSON args-file，属性选择器用可正确传递的引号，读回实际query。B1多诊所曾因choose=1丢失被误当业务问题。
- 当前原奖entry4→2只是旧样本；下一批按实际数据读id。不要硬编码旧临时目录、PID、数量或患者id作为新批恒定前提；该样本最终余额85，是取消后80另加人工奖励5，不是取消回滚。
- 原生wx.showModal若工具不能点击，交用户完成明确的一次实际动作；保留原编号和结果读回。其他可执行项继续推进，不重复重启或调用确认回调冒充人工点击。
- 原图、格式、SHA及报告保留；根索引记录勘误而不重写旧证据。相同详情的返回图可能同字节，导航还需中间图及调用日志证明；局部原字节保护不扩大到产品目录。

真实微信、手机号授权、真实LLM、真机、上传、部署和D-G0-17不由UI批次顺手关闭。已批准的外部能力延期保持原口径。
