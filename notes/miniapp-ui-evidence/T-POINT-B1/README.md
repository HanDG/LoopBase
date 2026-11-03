# T-POINT + B1 联合验收归档

2026-11-03，归档起点72a11c1。**T-POINT：本地限定PASS；B1：本地限定PASS。** 依据[独立最终报告](final-independent-acceptance.md)及[DSH最后看图确认](dsh-final-visual-confirmation.md)，两项分别关闭。B2具备接手条件但未开始；本次只commit，不push。真实微信/手机号/产品LLM/真机/上传/部署与WP7.2继续暂停，D-G0-17保留，两批PASS不代表全量UI或生产GO。

产品提交：T-POINT `f34b703..3f89442`；B1 `3f89442..72a11c1`，Copilot仅迁移member/member-home/member-points六个WXML/WXSS。本轮验收没有产品修复。Copilot作者及非作者代码review见[B1交接](../B1/handoff.md)和[T-POINT交接](../T-POINT/handoff.md)，原文保留。

## 事实与来源入口

| 材料 | 范围与方法 |
|---|---|
| [B1技术检查](../B1/codex-evidence/README.md) | WSL九组通过，13变异/13脚本/148组件/R2及定向检查；mounted目录CRLF初次误报保留，LF源码副本通过 |
| [T-POINT技术门槛](../T-POINT/technical-gate/README.md) | 既有484项通过沿用；两项旧脚本基线同失败仍保留，不称全脚本通过 |
| [DSH首轮](dsh-evidence/README.md) | 320基础态、工作台/客户/积分/通知与四个同数据旧消费者对照，历史pending |
| [API样本准备](setup-evidence/samples.json) | 正常业务API准备100/60、姓名、多诊所与53账本行；不是GUI证据 |
| [DSH390补验](dsh-supplement/README.md) | 100/60、Tab与兑现表单，历史原生框暂停 |
| [用户原生确认与root核对](codex-modal-confirmation/README.md) | 用户亲点兑现20分确定，实际80/40，非代理代点 |
| [DSH续验](dsh-resume/README.md) | 用户亲点取消余量，DSH读回结束/余额80；姓名空值/保存，0/小数错误等 |
| [DSH六项补证](dsh-final-gaps/README.md) | 实际加载更多、390长余额、超余额错误保留，未完成项仍pending |
| [DSH工具补证](dsh-tooling-completion/README.md) | 记录IDE自带wechatide能力；多诊所列表与乙首页，原奖选择器受阻，停写交回 |
| [root剩余补验](codex-completion-evidence/README.md) | 用同一现成CLI补原奖往返、两诊所、恢复/错误/权限/简报/新旧通知；区分实际操作、正常API样本和受控画面 |
| [DSH最后看图](dsh-final-visual-confirmation.md) | 只读看关键新增画面，不冒称亲跑；两项UI视觉确认通过 |
| [非作者最终结论](final-independent-acceptance.md) | Terra/high首轮pending、增量PASS及DSH确认后的最终定向复核；保留历史 |

### 数量、环境与证明边界

- 100分余额、60分申请不预冻结；兑现20后80/40，取消余量后余额仍80，兑现/取消经过保留。两次原生确认由用户完成。
- root随后为实际额外奖励通知准备正常API人工样本patient9、direct1/indirect5，patient4另收5分后最终余额85。不是原取消回滚或真实消费/付款；原申请1已结束未重开。详见[设置记录](codex-completion-evidence/extra-notice-setup.json)。
- baseline3f89442/final72a11c1各80项来源；[原清单](../B1/codex-evidence/comparison-manifest.json)、[人工配置附录](setup-evidence/runtime-source-appendix.json)与[最终复核](codex-completion-evidence/source-recheck.json)显示156个非覆盖源码匹配，只有config.js/project.config.json允许本地覆盖。后端Jar同源，局部FAKE材料重载后PID47869；旧runtime文件的46695是历史值。
- IDE2.02.2609240 Stable、SDK3.17.5；320和390分轮证据，390 CSS window为390×753、设备390×844，不将截图像素尺寸当CSS宽度。
- 未自然到达的错误/unknown/busy/未开通、长文本、旧系统标题响应、AI来源标签为受控展示，并有撤销及正常恢复。旧标签经原display映射，不新增历史存储或发消息；AI标签只证渲染，不证真实LLM或来源生成/跳转。细节以root报告为准。

### 原报告勘误（原图、报告与SHA不改）

1. baseline原本已是中文，“积分兑换仅final中文”错误；DSH早期沿用旧2609231 RC版本，后续按实际Stable纠正。
2. dsh-resume§6漏记姓名保存也是业务变更；执行矩阵的姓名保存有效。后续root增加额外奖励样本，数量变为85已独立解释。
3. 三份DSH旧README中的`../../../docs/...`少一级目录；从其子目录应为`../../../../docs/...`，归档使用上表及[当前执行单](../../../docs/2026-11-03-t-point-b1-dsh-final-visual-confirmation.md)。原件保留。
4. 01/03同字节是返回同一更正详情的画面，不能单靠两张图证明导航；02原奖图和calls.log共同支撑往返。受控图13仍有空态卡片，明确是注入局限，不据此认定正常业务回归。
5. DSH最后长文本实际看10/13未看36；36由独立代理查看。DSH结论范围以实际表格为准，不扩大到所有长文本状态。

九包原始材料共149项SHA全部匹配（73项首轮 + 76项增量），本目录根SHA另保护当前索引、两份最终报告及字节属性；Git归档会进一步核对暂存对象。原证据不作换行重写。后续当前状态以本索引/主进度为准，历史pending不再代表最新结论。
