# DSH 执行单：T-POINT + B1 联合 UI 实操

2026-11-03。用户已授权：拉取B1、DSH联合实操、非作者子Agent最终复核、必要修复复核及commit。已快进到`72a11c117d72891f821351b9ae97a7384cce6f2c`；Copilot交付后停写。DSH接手后为唯一GUI/业务库/文件执行者，Codex停止对应操作，完成后明确停写交回；本次不push、不开始B2。

## 1. 依据与现成环境

先读 `AGENTS.md`、[协作规则](superpowers/plans/2026-09-07-agent-development-workflow.md)、[B1执行单§5](2026-11-03-b1-copilot-handoff.md)、[B1交接](../notes/miniapp-ui-evidence/B1/handoff.md)和[T-POINT交接](../notes/miniapp-ui-evidence/T-POINT/handoff.md)。验收规则仍为UI-03至UI-07、PT-01至PT-05；两项分别结论，不能合成一句全量PASS。

Codex已准备对应源码的两份临时工程（不使用旧B0副本）：

| 用途 | 源码 | Windows路径 |
|---|---|---|
| B1迁移前 | `3f89442161568cba03adcb6f2dba4f25d74a5dec` | `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b1-joint-baseline-9o6my1bi` |
| 联合验收最终版 | `72a11c117d72891f821351b9ae97a7384cce6f2c` | `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b1-joint-final-kypd1gru` |

各80项原始来源/运行哈希见[comparison-manifest.json](../notes/miniapp-ui-evidence/B1/codex-evidence/comparison-manifest.json)；仅`miniapp/config.js`与`project.config.json`是允许的本地覆盖。先核对非覆盖源文件与清单，再打开工程；IDE改变允许配置时另记新字节/差异，不重写旧清单，不把截图像素宽度当CSS视口。

两份工程共享18981上的现有Java FAKE和`loopbase_entry_20261031_v2`人工数据。Codex已将旧隔离进程更新为当前源码构建，不触碰其他服务/项目，不清库；新运行目录`/tmp/loopbase-b1-joint-20261103-ng292v6n`，PID及JAR哈希/真实能力关闭状态见[backend-runtime.json](../notes/miniapp-ui-evidence/B1/codex-evidence/backend-runtime.json)。配置文件含本地连接资料，不复制到报告或Git、不读私有env；不改其他运行进程。前端baseUrl以本次config为准。

老板`entry-owner`、牙医`entry-dentist`、客户甲`entry-member-a`，本人入口参数`scene=clinic-a`；已有模拟材料及“重新登录核对”可复用。需要姓名补充/多诊所等新人工样本时，可在**现有FAKE运行配置**按已有格式补人工材料并正常建资料，记录设置过程；保持真实手机号能力关闭，不新建环境、不用setData假造成功或余额。既有样本可通过正常业务追加积分/申请/兑现记录，保持审计链；不清库或删除旧记录。导入消费者对照期间两版数据/角色/视口保持相同。

## 2. 本轮只做实际UI和业务操作

优先使用你已有的微信开发者工具MCP/`wechatide -c Codex`通道。先做一次轻量连通检查，失败时仅做一次有界局部恢复；需要本人授权/安全确认时交用户，不绕过，不反复重启或在同一失败操作上消耗额度。不要复用Codex Sky旧窗口句柄，也不要重复要求用户移动同一窗口。

Codex已在WSL原生LF源码副本跑过B1结构与13个变异、13脚本入口、R2拒绝模拟、旧标题及积分/通知/预约/计划定向检查，均通过；日志见[B1 Codex证据](../notes/miniapp-ui-evidence/B1/codex-evidence/validation-results.json)。Windows挂载目录的初次结构检查因Git行尾统计误报JS改动，失败日志保留，LF副本已核清；没有产品修复。T-POINT的[484项服务端技术证据](../notes/miniapp-ui-evidence/T-POINT/technical-gate/README.md)可沿用，不重新跑PG或全套测试、不由Node代替实操。

### B1：三页及恢复路径

- `member`：无效入口、未开通提示（以可追溯本地配置状态查看）、FAKE标识、选择模拟材料、姓名补充/空名错误、关联/读取及重试、取消/退出/重新进入；有样本则核对多诊所选择。保留提示的真实含义。
- `member-home`：有/无下一次来诊、未来计划/过期提示的适用样本，通知入口、积分余额、申请说明、刷新/重进；读取失败及恢复。忙碌/不可用按钮视觉清楚，正常点击/返回/重复点击有结果记录。
- `member-points`：奖励/全部变动Tab、空态、正负/长数量、列表/详情、历史余额说明、关联原奖、分页及返回、兑现/申请历史跳转、失效后的重新进入。只展示确有记录的样本，未到达状态如实列缺口。

### T-POINT：范围不止B1三页

- 现有Java FAKE实际形成余额100分、申请60分，界面仍显示100分和其中60分申请中；部分兑现（例如20分）后余额80分、余量40分，取消余量后余额仍80分且原经过保留。仅积分记账/模拟兑现，不是真实付款。
- 检查奖励登记、补加/扣减、兑换确认、查看权限提示、简报/来源、“积分/分”数量语序和错误保留；检查小数/零/超范围及余额不足等代表错误，数值保持精确字符串。
- 一条旧系统通知`Point补加`/`Point扣减`与本次新产生的中文标题均正常显示；用户姓名/原因/备注中包含Point时原文保留。客户奖励通知仍为“推荐奖励”“推荐带来的额外奖励”，不露第三方姓名、手机号或消费金额。
- 同时覆盖工作台、客户资料、积分/兑换、通知和简报的可见术语，不能只看B1首页就签T-POINT完成。

### 两种宽度与共用样式回归

320与390 CSS宽度，长姓名/诊所名/正负及18位数量；记录实际systemInfo、基础库及显示缩放，检查标题、按钮、换行与点击区域。同角色同数据对比`3f89442`与最终版的`exchanges`、`notices`（有数据）、`appointments`、`visit-plans`；旧样式不应因B1追加规则变化。若无内容可用空态但明确边界，不能将拒绝态当作有权限数据页已验。

无法自然触发的busy/unknown/读取失败可用已有工具的受控模拟，写明注入方式、作用范围和恢复步骤；它只证明该画面，不证明真实网络/写入。实际点击、工具导航、配置设置和看图确认分开记录，不直接调用handler冒充点击，不新造Node fixture替代Java FAKE。

## 3. 问题、交付与停写

只新增`notes/miniapp-ui-evidence/T-POINT-B1/dsh-evidence/`中的报告、原始图片、来源/操作记录及SHA256清单；覆盖矩阵对每项填“亲测/看图/模拟/未覆盖”、步骤和结果，保留关键错误、取消/返回、重复操作、数量及状态读回。原图保持格式和字节，拼图另标明派生。记录实际工具、模型/推理、前后端版本及来源，不携带token/密钥。

发现可复现问题，先留步骤与证据：纯B1样式问题可在原WXML/WXSS白名单定向修复；T-POINT仅按其执行单允许的显示/旧标题边界修复，补必要反例，记录作者身份。修复后更新实际运行副本及新来源附录，复测受影响路径；不在旧manifest/图上冒称新版本。若需超范围行为/权限/注册变动，准确交回Codex裁定，保留其余可做工作。

完成后分别给“T-POINT UI确认”和“B1 UI确认”通过/待确认/需修复，精确列缺口；停止GUI、DB和文件写入交回Codex，由新的非作者子Agent最终复核。不要自签Codex最终PASS，不改主进度/计划/dashboard，不commit/push或开始B2。

真实微信、手机号授权、产品真实LLM、真机、上传、部署、WP7.2继续暂停；只用人工数据和现有隔离环境。
