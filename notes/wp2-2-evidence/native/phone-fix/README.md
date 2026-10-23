# P2 修复后的开发者工具定向补证

2026-10-23，根作者执行，独立者仅事后只读复核。本目录是 `9cd3da7` 之后两份 member 页面文件修订的新增证据，原 s10、337 条响应及原 manifest 保持原样。

- 官方 wechatide-skill 0.3.11；本轮门禁 equal、loginExpired=false、cliTokenRequired=false。未获取或归档登录账号/凭证。
- [walk.ps1](walk.ps1) 将当前两文件复制到独立临时副本。fake 副本正常点击“重新登录核对”，通过真实隔离后端返回张三本人六字段，见[恢复日志](walk-resume.log)及[截图18](18-fixed-member-ready.png)。没有使用已消费材料重新授权。
- 第二副本仅关闭本地 `fakeMemberAuthorization`，不接真实 provider；原生按钮实际编译/渲染，读取 `data-phone-attempt`，实际点取消后属性变为新值。随后[原生 tap/cancel](tap.ps1)实际点击 `open-type=getPhoneNumber` 按钮，进入 working 并更新下次渲染 key，点取消返回 entry，[日志](tap.log)通过。见[截图19](19-fixed-native-button.png)。该模拟器没有交付实际手机号回调，因此未声称真实同意/拒绝成功或原生重现迟到事件。
- 精确旧事件交错由正式 handler [12种 Node 回归](../../phone-event-check.cjs)验证。没有 setData、callMethod、业务存储注入或新增 wx mock。
- [审计](audit.json)：两份最终副本各 42 个运行文件与[当前源码清单](source-manifest.json)相同，正式 config 不改；新会话进入后及原生 tap 前后业务快照均与原最终快照一致，3客户/3关联、角色/历史、Point12、临时触发器0不变。
- 本目录[会话记录](session.jsonl)共 **45 个官方响应，40成功、5工具错误**，不是测试项数。首次窗口冷启动导致1次选择器超时、4次 rawPath 元数据暂不可用；原[首次日志](walk.log)、[第二次日志](walk-rerun.log)及[恢复日志](walk-resume.log)/[最终按钮恢复](walk-button-resume.log)全部保留。核对实际页面后恢复，没有改变产品来迁就工具。
- 初次复用 screenshot helper 时，两张截图写到了旧 WP5.1 目录的新增文件名；随后仅将这两个本轮新文件移动到本目录，未覆盖任何旧证据。原工具返回路径保留可追溯，walk 内已改为当前目录 helper。

未运行真实手机号授权/真机/320px或生产，未重做旧D01–D06全部路径。后端代码未变化，不重复无依据扩测；原独立360项及Sol116项保留各自固定范围。旧窗口/联调库未重置，临时新窗口仅为本任务。

后续：Astra/xhigh与Sol/high已只读核对本目录当前源码哈希、快照、响应计数和截图，确认取证边界一致；未参与本轮UI操作。固定`8b19df0`的本地Task验收及P2关闭见[正式报告](../../../2026-10-23-wp2-2-independent-acceptance.md)。
