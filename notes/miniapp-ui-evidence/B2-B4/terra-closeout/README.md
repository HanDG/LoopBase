# B2–B4 本地收尾：执行检查点

2026-11-04；执行者 Codex，本轮唯一执行者；起始 HEAD `19dd8fe0f769e043b61473a5a9afbbf5456bfc5a`，工作区干净。不是独立最终验收。既有证据及未覆盖边界以[进度确认](../codex-preparation/session-13-progress-confirmation.md)和[总执行单](../../../../docs/2026-11-03-b2-b4-dsh-execution.md)为基础；客户13推荐历史补证已完成，本轮未重读、未修改关系。此文件仅列本轮补项及续接缺口，不把旧报告变成本轮亲测。

## 本轮证据及状态

- B2-01 **亲测**：OWNER 甲诊所客户列表，输入号码尾号9749、点查找，`patients` 恰一条 id14；再输入不存在的关键词，结果空数组，空态截图 `B2/search-empty.jpg`；原生 Ctrl+A/Backspace 清空、再点查找，query为空、列表12条，`B2/clear-native-*`。姓名完整查询也命中id14。第一次 CLI 空字符串输入被参数校验拒绝，`clear-input.json` 的 outer ok 不代表成功，随后未改变查询的截图 `search-clear.jpg` 与空态图同字节，不能计为清空证据。
- B2-05 **亲测部分**：客户13访问页显示 ACTIVE、未关联、history空（`B2/access-data.json`、`access13.jpg`）；工具导航客户10、实际点击访问Tab，ACTIVE、已关联、history空（`B2/access10-data.json`、`access10.jpg`）。未见已关闭或非空历史。13的概览/登记经过既有只读补证，本轮未再读其登记经过；不能将该两种ACTIVE状态当作开启/关闭全覆盖。
- B4-01/03/05 **亲测部分**：原 OWNER profile 实际退出到 index signed-out；选专用 `entry-b234-unbound` 正常得到 unbound，输入预留 `13800009745` 并点击绑定，进入 tenants empty，截图 `B4/unbound.jpg` 和 `B4/bound.jpg`。**该身份及号码现已绑定，不能再当未使用样本。** 随后从空态进入我的、退出、选择 `entry-owner`，进入甲诊所，scope `1:1:OWNER`。这是本轮唯一成功业务写入；没有对其他受保护样本进行业务修改。
- B4-02 **受控**：index signed-out 时仅 setData 为 failed 和统一提示，截图后实际点重试，正常到 tenants ready，进入甲OWNER；`B4/failure-*`、`retry-*`。画面注入不证明真实登录失败，重试正常链有实际读回。未测真实失效、绑定忙碌或错误态的全部变体。
- B3-09 **受控部分**：通知首屏50项均 PENDING、canManage=false；通知77详情本来 PENDING、needsContact=false。仅改页面内 detail 的 canManage/needsContact/state 为可处理/true/UNKNOWN，点击重试表单、拍图、实际取消；刷新后正常读取恢复 PENDING/false/false。`B3/controlled-*`、`retry-form-*`、`cancel-*`、`after-restore.json`。未提交通知操作，状态注入只证明展示和取消，不证明真实发送、处理或校验。
- B3 跳转 **亲测**：通知77的“查看最新记录”实际进入 `points?entryId=67&patientId=13&noticeId=77`，见 `B3/latest-*`；并不替代已结束申请2从简报到申请的缺失截图。
- B3-14 **受控及亲测部分**：工作台组件正常读取 UNAVAILABLE/PRIVACY，受控注入带模拟标记的 READY 内容，CLI不能命中组件内部按钮，原生点击展开依据、看到示例原话与来源，再原生点来源进入客户14；返回后组件正常重读 UNAVAILABLE。`B3/component-*`；没有调用真实模型或伪造业务成功。首次 CLI 组件选择器未命中，首次 evaluate 引号解析失败，均保留原始结果；这些是工具问题，不定为产品缺陷。
- 视口：本轮 `system-info.json` 为390 CSS、SDK 3.17.5，截图592×1280；截图仅供查看，不当作CSS尺寸。设备菜单已观察，尚未取得320 CSS；没有宣称跨版本同数据对照。16张截图中 `B2/search-clear.jpg` 和 `B2/search-empty.jpg` 字节相同，仅计一张；详见 `image-inventory.json`。

## 环境与检查点

开始时隔离 WSL 进程 PID51997 在18981监听，地址172.19.154.252；两份 manifest 运行副本各80项开始及本轮后均匹配，后值见 `manifest-after.json`。未重启服务、清库、清storage、修改冻结副本或产品代码；没运行后端全套。当前最后正常位于 final 甲 OWNER 工作台，受控通知已刷新恢复，组件已退出并正常重读。未对积分、推荐链、员工角色、权限等重新全面读库；沿用交接快照，不能将其说成本轮独立核验。真实微信、手机号授权、真实LLM、真机、上传、部署及B5均未进行。

## 未完成 / 续接

- B2：关闭态及非空本人访问历史的自然样本；详情各Tab与其余错误、unknown、长文本等逐项覆盖；推荐关系临时期旧奖励/人数仍是历史限制，勿重做关系链。不得重复登记749或奖励、兑换、关系写入。
- B4：失败/重试以外的受控加载、忙碌、失效恢复及适用空态，逐编号对照；9745已绑定，不能重复首次绑定。
- B3：通知自然可处理分支（首屏50项不可处理，不代表全部历史）；受控提交校验及其他状态、组件等待/停止/unknown/放弃核对等；简报到已结束申请的缺图不得重建申请。
- 横切：320/390同角色同数据、baseline/final 对照、长数/长文本、禁用与重复点击、D-01–07与R-01–03仍需按场景表及旧证据逐项裁定；不得用本次单张390图替代。设备菜单和工具能力须继续核查，不擅称320不可用。
- 不自签B2/B3/B4整批PASS；完成可执行项或真正受阻后交原Codex对话安排非作者验收。当前日志中错误 `B2/clear-input.json`、`B3/controlled-patch.json`、`B3/component-expand.json` 和首次component读取均不能按 outer ok 计成功。
