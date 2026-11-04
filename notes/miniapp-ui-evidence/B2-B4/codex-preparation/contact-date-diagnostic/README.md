# 会话13同值保存判定与非法日期补验

2026-11-04，Codex接手已停写的DSH会话13；工具为现有微信开发者工具CLI，模型具体标识未由本轮工具返回，不推断。本次是定向异常核验，不是B2/B3/B4独立验收。未改产品、运行副本、配置或数据库历史。

## 保留的实际写入

DSH交回新增patient14（人工749、备注空）及patient13一次同值联系保存，contactDate仍2026-11-04、contactVersion1→2。保留两类实际记录；**不回滚版本、不覆盖历史**。当前机制新操作ID的合法同值保存可留下新版本，前一操作并未输入非法值，因此不是“非法日期被接受”的证据。备注本来选填，14可保留空，不安排补写来满足样本文字。

DSH原报告前段的“唯一写入749”已被其后附偏差更新替代；原件10项SHA均核对，原文/原图不改。其15-06错误图在报告中被引用但目录未提供，不补称已有该图；15-10文件名含invalid也不能替代非法输入证据。原报告到执行卡相对链接不通，正确见[会话13卡](../../../../../docs/2026-11-04-b2-b4-dsh-session-13.md)。

## 正确控件与守卫

联系日期是文本input，不是picker；源码与本次实际输入均使用 `input[aria-label='下次联系日期']`。根代理先正常读取13的id/日期/版本/note/OWNER/unknown，见before.json：版本2、日期2026-11-04、原备注两行保留Point。

实际tap `button[aria-label='记录联系情况']`、input上述文本框，**先读回**view=form、mode=contact、form.contactDate=非日期、form.expectedContactVersion=2、unknown=false（guard-before-save.json）。只在这几个守卫全部满足后，实际tap保存一次，不调用handler/trigger/setData或直接API造状态。

## 实际拒绝与正常重读

保存后见rejected.json及invalid-date-rejected.jpg：errorMessage=请填写有效日期（年-月-日）、非法原值仍在、view=form、unknown=false、busy=false。随后实际点工具栏返回，正常loadDetail重读；after-cancel.json的id/日期/note/contactVersion与before完全相同，仍为版本2，无未知提交。不是回滚，是取消未保存的错误草稿并正常读取。

本次补齐非法日期拒绝/草稿保留/取消，未新增成功联系版本。未独立SQL核验审计行，也未修改14备注、推荐关系、积分或其他业务。用户同值保存的版本2作为下一轮原值，不能用旧1继续校验。根代理已停GUI/业务操作，当前甲OWNER、13详情。

下一轮仅推荐关系12→11→12，原日期/备注/版本保护，按更新会话13卡写session-13-resume；先看完完整恢复窗口再开始。搜索、部分Tab/访问态、备注及其他原任务未完成项按实际范围保留，不用本次拒绝验证覆盖。真实能力/部署/B5仍暂停。
