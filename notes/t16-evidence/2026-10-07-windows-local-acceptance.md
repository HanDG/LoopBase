# Windows 本地微信收尾记录

日期：2026-10-07。范围：本地开发者工具与真实微信换码；不是完整 T16/T17 或生产验收。

账号状态补充（用户 2026-10-07 确认）：公众号已注册、未认证；小程序尚未正式注册，以下小程序现场结果来自测试 AppID。市场未确认前不办理认证、不付费；不将正式注册、认证或体验版发布作为本轮本地测试前置。真实微信换码证据仍有效，但不代表公众号接入或正式小程序上线已完成。三端测试边界见 [当前阶段裁定](../2026-10-07-business-route-calibration.md)。

用户确认暂时没有第二个微信账号，选择先收尾已有结果；本轮停止追加人工测试，PENDING 前台邀请保留供后续验收。

代码交接范围：`1e43e09...e710199`，仅微信适配器、既有定向回归文件和本机 env import；后续双轴独立技术复审均为 0 findings，详见 [复审与 Windows 回归补证](2026-10-07-independent-fix-review.md)，未推送远端。

## 当前结果

| 路径 | 结论 | 证据 |
| --- | --- | --- |
| 微信换码 → 未绑定表单 | 通过 | [截图](wechat-unbound-devtools-2026-10-07.png) |
| 首次手机号声明绑定 → 普通登录 | 通过 | [截图](wechat-first-bind-empty-tenants-2026-10-07.png)，绑定凭证与会话只读核对 |
| 我的账号尾号 9001 | 通过 | [截图](wechat-profile-9001-2026-10-07.png) |
| 同一微信重新编译后自动登录，无需再绑定 | 通过 | 用户明确回复「是的」；主记录归档 |
| 老板自动进入单商户工作台 | 通过 | [截图](wechat-owner-workbench-2026-10-07.png)，TENANT / tenant=3 / OWNER 会话 |
| 老板员工列表与前台邀请 | 通过 | [截图](wechat-owner-invite-pending-2026-10-07.png)，invitation=4 / FRONTDESK / PENDING |
| 普通测试账号登录管理员 PC 后台 | 按契约拒绝 | [截图](pc-login-nonadmin-rejected-2026-10-07.png)，测试账号 ACTIVE grant=0，接口复现 401 |

## 已处理的问题

- 根项目缺少小程序目录设置：补 `miniprogramRoot: miniapp/`；本地私有配置关闭域名校验。
- Windows Java 默认 socket 临时目录导致启动失败：指定项目内 socket 临时目录，最小 Selector 检查通过。
- 微信 code2session 返回 JSON 内容但标记为 text/plain：仅真实适配器补 Spring 原生 JSON 转换器对该媒体类型的支持。
- 响应解析回归修复前两项失败，修复后新增两项及既有两项全部通过：见 [RED](wechat-text-plain-red.txt) / [GREEN](wechat-text-plain-green.txt)。

## 本地测试数据

- 用户明确选择无真实管理员账号时先准备商户测试数据。
- 老板：声明手机号 `13800009001`，identity=11；诊所：`T16 本地测试诊所`，tenant=3；ACTIVE OWNER 角色。
- 前台邀请：`13800009002`，invitation=4，PENDING，尚未消费。
- [初始化脚本](setup-local-owner-fixture.sql)仅用于本机现有库；[验证记录](local-owner-fixture-verification.txt)证明既有诊所、角色及管理员授权保持原样。
- 测试数据初始化不计为真实管理员开通诊所，不伪记管理员操作审计。测试账号没有平台管理员授权。

## 尚待验证

- 第二微信账号首绑 9002、消费邀请、显示前台角色，且没有员工管理入口；前台调用老板接口被拒绝。
- 另一微信绑定老板手机号的冲突拒绝。
- 返回商户选择、商户切换、撤权后失效及真机网络/权限旅程。
- 真实平台管理员登录与开通路径；现无可用真实管理员账号。
- 阶段最终复审，以及既有 T7/M1 最终归档缺口。响应解析修复的双轴独立技术检查已完成。

本轮使用 Windows Java/Maven 和 Windows Docker CLI，未调用 WSL。后续在已有独立 loopbase_test 库完成 **178/178** 后端回归，15 个具体 IT 类逐类核对均通过，零跳过；开发库测试诊所、绑定和待消费邀请未变。
平台管理员既有功能保留并冻结，后续重点为商户/用户权限与业务。工作台业务仍为占位。
根目录开发者工具配置保留为本机文件，本次提交不包含它们或其他既有未知归属改动；AppSecret 所在 env 保持忽略。
不勾 T16/T17，不更新 dashboard，不宣称 M5/GO/生产通过。权威进度见 [主记录](../implementation-progress.md)。
