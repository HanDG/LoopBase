# B0 DSH 收尾：重复提交看图确认与工具阻塞记录

2026-11-02 19:00 起。执行者：DSH Desktop（DeepSeek Harness）/ 模型 deepseek-flash（会话配置）。依据 [B0 剩余验证交接](../../../docs/2026-11-02-b0-dsh-completion-handoff.md)。产品仍为 `3ac8173`（HEAD `bd857e2`），本目录只新增文档，不改产品、旧证据、旧 SHA 或主计划。

## 1. 本轮范围（按交接）

1. 看图确认 Terra 已完成的真实重复提交结果（判定为只需看，不重做）。
2. 补 final 320×568 客户本人 `member-home` 长 Point 实测。
3. 补同库、同 OWNER、同宽度的 `patients` 与有数据 `notices` 两版（baseline/final）对照。
4. 定向 UI 确认，不代签 Codex 最终 PASS。

## 2. 已完成：重复提交结果（看图确认）

**方式：看图 + 读库读回文本，未亲自执行该操作。**

- `final-supplement-evidence/07-booking-single-modal-320.jpg`：连续双击“确认预约”后**只有一个**原生确认框，内容为“确认预约 2026-11-09 09:00？提交后默认成功”。
- `08-booking-result-320.jpg`：实际点一次“确定”后进入预约详情：2026-11-09 09:00、人工客户甲·待来诊、预计 30 分钟；未见重复结果或错误态。
- `booking-before.txt` / `booking-after.txt`（我逐行读取）：预约表 2 行→3 行，仅新增 id 3（tenant 1、patient 1、2026-11-09 01:00 UTC / 北京 09:00、30 分钟、BOOKED、version 1）；操作表 5 行→6 行，仅新增 id 6（BOOK、OWNER、appointment 3、patient 1）。
- 与交接描述一致：一次确认只产生一笔预约与一笔操作。

**边界**：这是对 Terra 实际 GUI 操作结果的看图确认，不是我亲跑；不证明所有重复回调路径（如网络重试、页面重入）都不重复，Page 脚本证据仍在既有记录中。

## 3. 未能完成：工具阻塞（一次有界恢复已用尽）

### 3.1 现象

接手时 IDE 端口未监听、`wechatide -c Codex check_wechatide_status` 挂起超时（60s，已终止）。按交接做**一次**有界恢复：

```
cli.bat open --project ...loopbase-b0-supplement-final-s0teexcn
→ IDE server has started, listening on http://127.0.0.1:50009
→ open OK
```

恢复后通道仍不可用：

| 通道 | 结果 |
|---|---|
| `wechatide -c Codex automation_runtime_info --project final --action currentPage` | 挂起，>90s 后终止 |
| 同上重试（等待编译 12s 后） | 挂起，>60s 后终止 |
| `wechatide -c Codex simulator_screenshot --project final ...` | 挂起，>45s 后终止 |
| DSH MCP `project_list` / `simulator_screenshot` | 立即 `Bad Request` |
| 窗口枚举 | IDE 进程存在（10 个），但 **MainWindowTitle 全为空**，无可见主窗口 |

### 3.2 用户切换 320×568 后的再次尝试（2026-11-02 19:13 起）

用户已把 DevTools 切到 320×568。再次用既有通道核验：

| 检查 | 结果 |
|---|---|
| 可见窗口枚举 | 仅见 `LoopBase-B0-Supplement-baseline`；**未见 final 工程窗口** |
| `cli.bat open --project final` | 输出 `IDE server has started` 并进入 `preparing`；`automation_runtime_info` 仍 45–60s 挂起 |
| `wechatide -c Codex open_project_window --project final` | 返回 `ok:false, "wait WechatIDE authorization timeout"` |
| DSH MCP `project_list` | `Bad Request` |
| baseline 工程 `automation_runtime_info` | 同样挂起 >40s |

判断：IDE 重启后对新客户端（Codex）的授权处于 pending，CLI 在 `open_project_window` 处等待授权超时；同时 final 工程窗口未出现在可见窗口列表中。授权/安全确认按交接须由本人处理，未绕过。

### 3.3 判定

- 与 Codex 记录的“baseline/窄窗定位异常、窗口在屏幕外或被遮挡”表现一致；按交接**没有**再次要求用户移动窗口，也没有重复该路线。
- 上述三项曾因工具阻塞未取得；用户完成授权并打开 final 工程后已于 §3.4 补齐，不再列为缺口。
- 恢复前未再全局重启 IDE/WSL/Docker、未改配置；未凭静态推断补记实测。

### 3.4 授权恢复后的实测（2026-11-02 19:23–19:29）

用户完成 DevTools 授权并打开 final 工程后，`wechatide -c Codex` 通道恢复。两工程 `systemInfo` 实测均为 `model=B0-320x568`、`windowWidth=320`、`windowHeight=500`、SDK 3.17.6（final）/3.17.5（baseline）。

| 项 | 操作（真实点击/导航） | 结果 | 证据 |
|---|---|---|---|
| final 客户本人长 Point | 客户入口 `entry-member-a` 模拟授权 → 重新登录核对 → 我的诊所 | `123456789012345678` 一行显示、无溢出/遮挡；“下一次来诊 2026-11-09 09:00”（新增 id 3） | `F-member-home-320.jpg` |
| final OWNER `patients` | 退出本人 → entry-owner → 甲诊所 → 客户资料 | 26 字长姓名两行、20 位号码完整 | `F-patients-320.jpg` |
| baseline OWNER `patients` | 同上（baseline 工程） | 同数据同布局 | `B-patients-320.jpg`、`cmp-patients-320.png` |
| final OWNER `notices` | 通知情况 → 全部通知 | 有数据：预约成功 2026-11-09 09:00、预约成功 2026-11-02 16:00 长姓名、Point 补加 | `F-notices-all-320.jpg` |
| baseline OWNER `notices` | 同上 | 三条记录、布局与 final 一致 | `B-notices-all-320.jpg`、`cmp-notices-all-320.png` |

说明：
- 默认“需另行联系”页签为空，未用作对照证据；对照取“全部通知”。
- baseline 截图为 372×660（窗口缩放较小），final 为 704×1250，但两者 CSS 视口均为 320×500（systemInfo 实测），属同视口比较。
- 客户授权走既有 FAKE fixture（`entry-member-a`），非真实微信；未使用 `setData` 造数。
- 两个版本在同一 18981 后端、同一人工数据上先后串行拍摄，均包含新增 id 3 对应的通知。

## 4. 版本与数据状态（只读核对）

- 产品 `3ac8173`，HEAD `bd857e2`；两份临时副本未变（抽检：final `app.wxss`=7C1A97F5…、`workbench.wxml`=5D17978E…、`config.js`=973835D6…；baseline `workbench.wxml`=2371A243…、`config.js`=973835D6…，与 `comparison-manifest.json` 一致）。
- 后端/数据库未重置、未写入；本轮没有新增预约或任何数据变更。
- 未读取私有 env/密钥；未调用真实微信、手机号授权、产品 LLM；未上传或部署。

## 5. 既有覆盖（未重做，引用）

- 我此前交付的 [dsh-supplement-confirmation](../dsh-supplement-confirmation/README.md)：390 实机模拟的工作台/预约/客户资料/客户首页/牙医入口、长姓名/20 位号码/极限分钟/长 Point，以及 `visit-plans`、`notices`（牙医拒绝态）、`patients`（角色不一致）、`member`、`member-home` 五页前后对照。
- Terra 的 [supplement-evidence](../supplement-evidence/README.md)：320 老板开放设置、错误保留、预约/改约、客户取消等实际点击。
- Terra 的 [final-supplement-evidence](../final-supplement-evidence/README.md)：320 长内容、OWNER 通知（操作前）、重复提交。

上述旧报告和 SHA 均未改动。

## 6. 结论

**UI 确认：通过（覆盖范围内）。**

- 通过（看图）：重复提交只弹一个确认框、只新增预约 id 3 与操作 id 6；结果页状态正常。
- 通过（亲测，320×568）：客户本人长 Point 一行显示不溢出；OWNER `patients` 长姓名两行、20 位号码完整；OWNER `notices`“全部通知”有数据且两版本一致。
- 通过（对照，同库/同 OWNER/同 320 视口）：`patients`、`notices`（有数据）final 与 baseline 布局、字号、间距、按钮与文案一致，无 `lb-` 样式泄漏。
- 未覆盖：真机、真实微信/手机号授权、产品真实 LLM、上传与部署（按用户暂停）。
- 未发现可复现的 B0 产品缺陷，**未改产品**；不代签 Codex 最终 PASS。

## 7. 停写

已完成本轮范围并停止 GUI 与文件写入；未 commit、未 push、未改暂存区、未改旧报告/旧 SHA。等待 Codex 只读复核、归档并 commit。
