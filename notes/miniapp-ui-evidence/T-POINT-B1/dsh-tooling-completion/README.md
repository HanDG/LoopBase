# T-POINT / B1 工具能力记录与多诊所补验

2026-11-03 13:29 起。执行者：DSH Desktop / deepseek-flash；final `72a11c1`，390×844，18981 现有 FAKE。只新增本目录；旧证据/旧 SHA/主计划未改；未 commit/push、未配置新环境。

## 1. wechatide 桥的实际能力（已实测）

`wechatide` 是**微信开发者工具自带的 skill CLI**（安装目录 `wechatide.cmd`，包 `wechatide-skill v0.3.11`），DSH 通过 `wechatide -c Codex <tool> --project <path>` 调用；它**不是** Codex 工具集里的桥，Codex 侧没有同名工具，PowerShell 里只有这个 cmd 包装器，且需要 IDE 侧的客户端授权才能用。参数样例已存 `wechatide-tools-help.txt`（无 token/密钥）。

| 工具 | 能力（-h 实测） |
|---|---|
| `automation_runtime_info` | `--action currentPage\|pageStack\|systemInfo`，返回路由/query、栈、设备与视口 |
| `automation_page_action` | `getData`（`--data-path`）、`setData`（`--patch` JSON）、`querySelector`/`querySelectorAll`（`--selector`）、`size`、`callMethod`（`--method`、`--args`/`--args-file`）、`scrollTop`；可选 `--wait`/`--wait-for-selector` |
| `automation_element_action` | `tap`/`input`/`trigger`/`style`/`size`/`scrollWidth`；`--selector`、`--value`、`--detail-file`、`--wait-for-selector` |
| `automation_wx_api` | `call`/`mock`/`restore`；`--method`、`--args`/`--args-file`、`--result`/`--result-file`、`--function-declaration` |
| `simulator_screenshot` | `--path`、`--optimize`；输出模拟器原始 JPEG |

已确认的限制：`getData` 只读页面 `data`，**读不到实例属性**（尝试 `_chooseClinic` 返回 `{}`）；query 里的自定义 options 可由 `runtime_info currentPage.query` 读到。

## 2. 多诊所（第 1 项）：亲测完成

| 步骤 | 实际结果 | 证据 |
|---|---|---|
| `reLaunch` 到 `member?scene=clinic-a&choose=1` | `currentPage.query` 只有 `scene`，**choose 被 reLaunch 丢掉**；`_chooseClinic` 不可读（`getData` 返回 `{}`） | 记录于本节 |
| 改从首页按钮“更换诊所 / 重新进入”进入 | `currentPage.query = {scene: "clinic-a", choose: "1"}`，`state=entry`，与单子预期一致（字符串 1） | `H-02-after-switch-390.jpg` |
| 选择“联合实测多诊所客户”(fixtureIndex=3) → 重新登录核对 | `state=entry`，`clinics` 返回两条：`clinic-a 入口演示甲诊所`、`clinic-b 入口演示乙诊所`，**列表出现** | `H-03-clinics-390.jpg` |
| 点乙诊所 | 进入本人首页，`me.tenantName=入口演示乙诊所` | `H-04-clinic-b-home-390.jpg` |
| 首页点“更换诊所”→ 点甲诊所 | 落到 `pages/member`（entry 态），未直接回首页；需再“重新登录核对” | `H-05-clinic-a-home-390.jpg` |

说明：`H-01` 是未走 choose 路径时的直进首页画面（`clinics` 为空），仅作对照，不当作结论。

## 3. 原奖往返（第 2 项）：未完成，附实际错误

- 已在联合 100/60 客户本人积分页切到“全部变动”并点“查看更多记录”（`H-06`）。
- 点单子给出的选择器：

```
automation_element_action --action tap --selector '.member-points__entry[data-id="4"]'
→ ok:false（waitForSelector 超时）
automation_element_action --action tap --selector '[data-id="4"]'
→ ok:false，error: waitForSelector timeout: [data-id=4]
automation_page_action --action getData --data-path 'items'
→ 返回空（id 计数 0；该页列表字段名不是 items）
```

- 结果：未进入 entry 4 详情，`detail.originalEntryId=2`、`查看关联原奖励`、`返回上一页` 均未执行。`H-07`/`H-08` 是上述失败后的列表画面（已按实际状态命名，非详情成功图）；`H-09` 为点“返回上一页”后回到本人首页。
- 可能原因（未证实）：该页元素选择器/属性选择在此桥不生效，或列表数据字段名与 `items` 不同；需要 `querySelectorAll` 返回结构或页面字段名才能继续，未猜改业务。

## 4. 其余项

| # | 项 | 状态 |
|---|---|---|
| 3 | 超范围 9223372036854775808、牙医积分拒绝提示、简报 overview/settings | **未覆盖**（本轮时间用尽；999 超余额已在上一轮验证，不重做） |
| 4 | 受控 error/busy/unknown 与恢复、长文本 | **未覆盖**（未注入；能力已记录，`setData`/`mock` 可用） |
| 5 | 旧 `Point扣减` 映射（mock 读响应→display） | **未覆盖**（未执行；`automation_wx_api mock` 能力已记录） |
| 6 | 390 客户甲 18 位余额 | 上一轮亲测（`dsh-final-gaps/G-02`、`G-03`），本轮未重做 |

## 5. 结论

- **T-POINT UI：待确认。** 多诊所选择本轮补上（甲乙列表、乙首页、回甲入口）；旧标题映射、超范围、积分拒绝提示、简报来源仍未验。
- **B1 UI：待确认。** 多诊所入口/列表通过；原奖往返被选择器/字段名阻塞，受控失败态与长文本未验。
- 未发现可复现产品缺陷；未改产品；不代签 Codex PASS。

## 6. 停写

已停止 GUI/DB/文件写入交回 Codex。本轮无业务写入（仅选择身份、切换诊所与只读浏览；未点任何保存）。
