# B0 DSH UI 确认证据

本目录是 [B0 交接记录](../handoff.md) §3「DSH UI 确认」的证据包。DSH 于 2026-11-01 写入，等待非作者 Codex 复核；不代替 Codex 最终审核。

## 1. 版本与来源

- 冻结版本：`3ac8173`（B0 代码与交接记录）。
- 写入时 HEAD 为 `b602f87`（仅 T-POINT 文档同步），`git diff 3ac8173..HEAD -- miniapp` 为空，工作区干净。
- 渲染工程：把 `git archive 3ac8173 miniapp` 解到临时目录，79 个文件与提交逐文件哈希比对 **0 差异**；唯一改动的 `config.js` 仅替换 `baseUrl`（指向本地 fixture）并把 `fakeIdentity` 置 true。产品仓库未被修改。

## 2. 数据来源（重要）

页面数据来自本地 Node fixture（`fixture/fixture-server.cjs` + `fixture/scenario-owner.json`），字段按两页 WXML 实际使用反推合成：

- **不是** Codex 维护的 FAKE 后端，**不含**真实客户资料；
- 姓名、Point 数、预约时间均为造数；
- 因此本证据只证明"布局/层级/状态可辨"，不证明接口契约、权限或事务正确。

## 3. 渲染与操作方式

- 微信开发者工具 liteMode 模拟器，基础库 3.17.6，经 DSH 的微信开发者工具 MCP 控制。
- 登录态：`wx.setStorageSync('loopbase_token', ...)` 后 `reLaunch` 到目标页，跳过真实登录。
- **真实点击**：预约列表点行进入详情、展开"预约登记与处理经过"。
- **注入状态**：`busy`（禁用）、`unknown`（结果未知）由 `setData` 注入，不是真实提交产生的状态。
- **未执行**：登记/改约/取消/保存开放范围等写操作、401 失效、分页、推送。

## 4. 截图索引

| 目录 | 数量 | 内容 |
|---|---|---|
| `430/` | 18 | 430×932：工作台老板首/中/底/操作区、预约列表/详情/详情底/经过/表单/开放范围/选择客户/空/未知、牙医、失败、长名、busy |
| `390/` | 13 | 390×844：工作台老板首/中/底、预约列表/详情/表单/开放范围、牙医、长名、空、未知、busy、失败 |
| `327/` | 6 | 327×327（Pura X 外屏，窗口 327×279）：工作台首屏/操作行/长名、预约列表/表单/开放范围 |

文件名为截图当时的编号，未重命名，便于与聊天记录对应。

## 5. 测量与校验

- `measurements.txt`：三台设备的 systemInfo、`.lb-page`/`.lb-card` 实测宽高、断点生效情况、对比度与 rpx→px 换算。
- `SHA256SUMS.txt`：本目录全部文件的 SHA-256，供归档后校验未被替换。

## 6. 复现步骤（供 Codex）

1. `git archive 3ac8173 miniapp | tar -x -C <tmp>`，把 `<tmp>/miniapp` 导入微信开发者工具。
2. 将 `config.js` 的 `baseUrl` 指向 `fixture/fixture-server.cjs` 监听地址（默认 `http://127.0.0.1:18990`）。
3. `node fixture/fixture-server.cjs`（读取同目录 `scenario.json`；本包同时保留 `scenario-owner.json` 作为基准，`scenario.json` 已是其副本，改 `scenario.json` 后重载页面即可切换牙医/失败/空列表）。
4. 设置 storage token 后 `reLaunch` 到 `/pages/workbench/workbench` 或 `/pages/appointments/appointments?member=0`。
5. 切换机型（430 / 390 / 327）后重新截图；`327` 用于覆盖 `@media (max-width:340px)`。

## 7. 边界

- 全部为**模拟器**结果，不是真机；`input/textarea` 原生组件、禁用态、按压节奏按交接 §2.9.4 仍需真机。
- 320 未单独上机（默认机型无 SE；327 更窄并已触发 ≤340 断点，建议按替代证据记录或由 Codex 补 320×568）。
- 合成数据不覆盖真实后端的分页、空字段、超长数值等形态差异。
