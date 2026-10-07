# 两个小程序页面补齐

日期：2026-10-07。用户明确授权补齐“我的”退出登录与老板员工页撤销前台权限。代码区间：`fc67c24...2f7cd6f`；仅本地提交，未 push。

## 已实现

- **我的**：新增退出登录，调用既有 `/api/session/logout`；成功或当前会话 401 后清本地会话，回“已退出登录”页。该页等待主动点击“登录”，不立即自动重登。网络失败保留会话并提示重试。
- **员工管理**：仅在已加入的 FRONTDESK 行显示“撤销权限”；微信原生确认框显示目标手机号，取消不发请求，确认后调用既有 `/api/tenant/staff/revoke` 并重新读取员工列表。老板行和待加入邀请没有撤权按钮。
- **必要接口补齐**：员工列表增量返回 `roleId`，供既有撤权接口使用；角色、租户与老板校验仍由原后端负责，没有新增认证、平台管理功能或数据库迁移。
- **异步归属**：退出、隐藏和重新显示使旧流程回包失效；profile/staff 在既有 request 封装内传入流程归属判断，在处理 401 清理前就丢弃旧回包，覆盖“相同 token、不同代次”。邀请、换号与撤权的重复提交均被同步阻止。

## 自动验证

| 检查 | 实际结果 | 证据 |
| --- | --- | --- |
| 新增页面行为及旧回包反例 | 修复前 18 项失败，修复后 18/18 | [RED](page-closeout-red.txt)、[GREEN](page-closeout-green.txt)、[可运行检查](t16-page-closeout-check.js) |
| 员工列表角色编号 | 修复前预期 `[1, 2]`、实际 `[null, null]`；补字段后通过 | [后端 RED](page-closeout-backend-red.txt)、TenantSessionIT 既有员工列表测试增量断言 |
| 全部页面检查脚本 | 9/9 脚本通过，包括 PC 定时轮询与原有登录、换号、管理页 | [回归](page-closeout-regression.txt) |
| Windows 后端全量回归 | 178 tests，0 failures/errors/skipped | [汇总](page-closeout-pg-summary.txt) |
| 新鲜报告门控 | 15 个具体 IT 类均有本次非零执行报告 | [门控](page-closeout-pg-gate-green.txt) |

测试运行在 Windows，使用独立 `loopbase_test`；显式 fake、禁用测试进程的本机 env import。实际命令与现有 Windows 门控一致：

```powershell
# backend 工作目录；不是给用户的必要手动步骤
mvn.cmd -ntp test -Dloopbase.postgres.enabled=true -Dloopbase.wechat.mode=fake -Dspring.config.import= -DargLine=-Djdk.net.unixdomain.tmpdir=D:\Project\LoopBase\backend\target\windows-real-run\socket-tmp
```

新逻辑复用既有 wx/Page 和 Node assert，不新增框架或依赖。页面检查不是开发者工具或真机现场验收。

## 本地现场与保留内容

- 新包构建成功，原本机后端经进程归属核对后更新；新 Windows Java PID=25460，8090，真实微信模式，未调用 WSL。无会话访问 `/api/me` 返回预期 401。
- 更新本地服务前后，identity/wechat_credential/tenant/role/invitation/grant 联合 JSON 指纹均为 `e21af40ce6f2010c892229796954ed7c`；仅检查摘要，不输出微信凭证。此为本次排序聚合算法，不能与旧记录不同算法的指纹作直接比较。
- tenant=3 的 ACTIVE OWNER 仍为 identity=11、role=8；前台邀请 invitation=4 仍 PENDING。当前没有已加入前台，所以当前员工列表不会显示“撤销权限”。未伪造前台加入或消费邀请。
- 仅暂存本任务改动；index.js 原有 fakeIdentity 未选择保护仍留在未提交改动中；其他未知归属改动、批准规格和本机开发者工具配置均保留。env/AppSecret 未进入提交。

## 待现场验收

1. **退出/重新登录已获用户现场确认（2026-10-07）**：用户测试退出后重新登录，不再要求填写手机号，识别既有微信绑定。仅按这次明确回报归档退出/重登录路径，不扩大为手机号修改、前台撤权或真机验收通过。
2. 待第二个微信加入前台后，由老板撤权；确认取消无变化，确认撤销后员工列表更新、前台旧会话失效。
3. 真机网络、真实管理员旅程、T7/M1 最终归档及切片最终验收仍按原缺口处理。

## 独立技术复核

按已应用的 code-review 技能，两名非作者代理仅对固定 `fc67c24...2f7cd6f` 只读检查；主代理仍是唯一写入负责人。没有访问开发库、读取凭据或改动文件。

### Standards

0 findings（硬性违规 0、启发式建议 0）。流程代次、可见性及 token 归属在共享请求的 401 清理前得到核验，符合 AGENTS.md 的异步验收规则；原生确认和增量字段无需新抽象。独立以内存方式读取固定提交快照运行新增检查，18/18 通过，未纳入工作树脏改动。仅恢复旧 request 封装后，3 项迟到 401 反例明确失败：退出后旧 profile 回包、相同 token 的旧 logout、相同 token 的旧 revoke 均错误清 token。

### Spec

0 findings。退出沿既有端点撤本会话（计划第 427 行）；前台按钮、确认及 roleId 请求对应计划第 612、635 行；原有 OWNER/租户/FRONTDESK 检查与身份规格第 214 行的事务撤权保持一致。独立复跑新增页面检查 18/18；未新增平台管理功能或扩大角色权限。

两轴各 0 findings；这是独立技术复核，不替代指定验收工具/模型的阶段最终裁决、真实微信或真机现场。不勾 T16/T17、不更新 dashboard、不宣称 M5/GO/生产；既有平台管理员功能保留冻结。
