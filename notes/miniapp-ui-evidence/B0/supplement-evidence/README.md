# B0 补证与 DSH 画面入口

2026-11-02；执行者 Codex / gpt-6.1-terra / high。本目录是对原 `codex-evidence` 的补充，不修改其截图、哈希或审核历史。产品仍为 `3ac817305e7b583d1304128efe256376d6296ec0`；B0 最终验收、DSH 对补充画面确认仍待完成。

## 本次操作与数据

现有隔离 Java FAKE 后端监听 18981；数据库 `loopbase_entry_20261031_v2`，`loopbase-pg` 的 Compose 标签指向本项目 `backend/docker-compose.yml`。没有清库、重启 WSL/Docker 或调用真实微信。所有客户、号码和操作均为人工数据。[db-readback.txt](db-readback.txt) 为 WSL 数据库读回，时间为补造长内容之后；时间戳为 UTC。

- 原取消现象：过夜现场 UIA 树几乎为空。重新发现并激活原隔离工程，实际点击表单“取消并返回”，画面切换后出现“需要有效会话”，网络记录为预约上下文 401。重新登录后在同一工程、320 宽再次实际点击，返回预约列表，重新发起也可达（[02](02-owner-cancel-return.jpg)）。因此本次确认有效会话可返回；前次为何未观察到跳转尚不能确定，不能直接归因于产品，也不能证明过期会话和 UIA 空树是前次现象的根因。
- 老板在 320 宽通过页面保存甲诊所周一 09:00–17:00、参考 30 分钟，界面提示保存成功（[01](01-owner-schedule-saved.jpg)），库中 `clinic_opening` tenant 1/version 1 与之相符。
- 人工客户甲预约表单中输入 0 后点击提交，页面提示正整数并保留 0（[03](03-owner-invalid-duration.jpg)）；09:00 因已过去被后端 400 拒绝，原日期、时间、时长仍在（[04](04-owner-book-result.jpg)）。更正到 14:00 后实际保存，页面提示成功（[05](05-owner-book-saved.jpg)），库中预约 id 1 当时 BOOKED/version 1。老板在表单勾选模拟沟通同意后改为 15:00（[06](06-owner-rescheduled.jpg)），读回 version 2。
- 客户本人使用本地模拟入口；首次旧授权 code 返回 401 后，点击“重新登录核对”成功进入。首页、列表、详情、展开经过分别见 [07](07-member-home-320.jpg)、[08](08-member-list-320.jpg)、[09](09-member-detail-320.jpg)、[10](10-member-history-320.jpg)。详情仅显示取消入口及联系诊所改期说明，未显示诊所开放设置或员工改约按钮。客户实际取消预约，见 [11](11-member-cancel-form-320.jpg)、[12](12-member-cancelled-320.jpg)；读回同一 id 1 为 CANCELLED/version 3，操作为 OWNER BOOK、OWNER RESCHEDULE、MEMBER CANCEL。再次进入预约表单及开放范围见 [13](13-member-book-form-320.jpg)，返回并查看历史列表见 [14](14-member-history-list-320.jpg)。
- 截图为微信开发者工具实际画面，原始 JPEG，包含当时 DevTools Console 历史警告/预期 401、400；画面不是 HTML 仿制。320 是自定义 320×568；上述记录并不代表真机。运行副本核对原 manifest 79 项，除允许本地覆盖的 `miniapp/config.js` 外，其余 78 项 SHA-256 一致；实际画面使用原隔离工程 `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b0-codex-j_64wdpy`。
- 390 设备切换后，DevTools 曾提示调试器加载错误；原隔离工程单独关闭并重开一次后，商户选择页点击只观察到焦点框，未观察到跳转。具体原因未定位；不改业务代码，不把此轮 Sky 的 390 交互记为通过。此前同类问题的历史记录见 `notes/2026-10-31-wp7-1-real-entry-local.md`。

为接续同数据视觉核对，在隔离库通过本地 Java API 添加：客户 id 3 为 29 字人工长姓名、20 位人工号码；预约 id 2 为 2026-11-02 16:00、2147483647 分钟的极限显示样本，状态 BOOKED。客户甲 id 1 经正常 Point 调整 API 增加 123456789012345678 Point，账本 delta 与余额一致。它们仅用于人工 UI 测试，不代表真实预约或建议的业务数值。添加后两份版本须保持同一数据状态对照；避免再次写入或改变数据。

## DSH 使用的两份源码与只读入口

| 用途 | 本地临时工程 | 来源 |
|---|---|---|
| 迁移前对照 | `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b0-supplement-baseline-h01f29x8` | `ab330676f75064d43db2bafdf578603d8fd8872c` |
| B0 冻结版 | `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b0-supplement-final-s0teexcn` | `3ac817305e7b583d1304128efe256376d6296ec0` |

[comparison-manifest.json](comparison-manifest.json) 逐文件列出源码和运行副本 SHA-256：baseline 79 项、final 80 项。唯一允许的文件覆盖为 `miniapp/config.js`（本地 FAKE 后端、模拟身份及 storage）和 `project.config.json`（本地项目名与关闭本地域名校验）；不上传、预览或部署。两副本共享同一个人工后端和数据，应**串行**打开并观察同一角色、视口、页面及状态。首次打开后请再次核对副本哈希；工具自行生成的私有配置不作为源码。

老板入口：常规启动选 `entry-owner` → 甲诊所 → 工作台。工作台“查看预约 / 登记单次来诊”进入预约列表，预约 id 2 行可检查长姓名和长时长；工作台下方“查找客户”打开资料页，“公共来诊模板”进入 `visit-plans`，老板“通知情况”进入 `notices`。牙医以 `entry-dentist` 进入甲诊所，核对既有权限与相同预约展示。两个版本按相同入口和同数据做对照，记录日期和角色；比较期间只读，不改预约/开放设置。

客户入口：编译模式启动 `pages/index/index`，参数 `scene=clinic-a`；选择人工客户甲，使用本地模拟入口，旧一次性模拟 code 如失效使用“重新登录核对”，不调用真实手机号授权。入口是 `member`，成功后的“我的诊所”为 `member-home`；“查看未来计划”进入 `visit-plans`，“通知”进入 `notices`，“全部预约”进入本人预约列表及历史。客户 id 1 已取消的预约和长 Point 现可用于比较；以截图标注取消状态，勿以取消前画面冒称当前状态。

## 交 DSH 看图确认及剩余实证清单

DSH 可先看本目录 01–14：老板开放设置、错误与保存/改约，以及客户本人列表、详情、经过、表单、范围与历史；请标明为“看图确认”，不冒称亲自操作。新增截图需注明运行版本、角色、逻辑宽度、页面、状态和时间，保持原始格式，并与上述 manifest 对应。DSH 可使用其既有微信开发者工具 MCP；不要自建 Node fixture 代替 Java FAKE。

1. 在最终版实测 320 和 390：长姓名、20 位号码、2147483647 分钟、客户长 Point；检查换行、遮挡、按钮命中、提示与禁用状态。已存 320 基本状态不等于长文本已验。
2. 以相同 FAKE 数据、角色及视口，对照两个源码版本的 `visit-plans`、`member`、`member-home`、`patients` 客户资料及 `notices`；每页保留前后对应截图与具体对照结论，不能用样式静态检查替代。
3. 实测重复点击及实际结果，核对老板/牙医权限和必要加载、结果未知等适用状态；本轮未完成重复点击、牙医及 390 交互。不要用注入 busy 或调用 handler 假称真实写入；无法自然触发的状态标明方式和边界。
4. DSH 针对实际看到的同版本画面报告 UI 确认、问题与未覆盖项；之后另交非作者独立最终审核。当前不签 DSH 或 B0 PASS，不进入 T-POINT/B1。

已有 WSL 四组脚本通过证据仍见原 `codex-evidence/README.md`，本次没有产品代码改动，未重跑。真实微信、手机号授权、真实模型、真机、上传和部署均未执行。
