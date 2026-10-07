# 本轮微信修复的独立技术复审

日期：2026-10-07。固定代码范围：`git diff 1e43e09...e710199`。
提交：`e710199 fix: accept WeChat text/plain JSON in local real mode`；仅 3 个文件。

由与实现作者不同的两个只读 Codex 子代理分别检查；依据 code-review 技能执行双轴复审。两个子代理没有文件写入权，没有读取 AppSecret，也没有运行数据库测试。父代理负责 Windows 回归与归档。

## Standards

复审者：`/root/review_standards`。硬性违规 0，启发式问题 0。

- 按协作规划第 145、151 行核对复用已有依赖及失败边界覆盖。
- 沿 BindingService 两个调用方与 session/bind 认证端点核对：适配器克隆客户端，仅本地配置独立 JSON 转换器；保留原 JSON 类型，接受带 charset 的 text/plain。
- 根据 Spring 6.1.21 源码，畸形 JSON 仍转换为 RestClientException，被适配器包装并沿既有 401/login_failed 契约拒绝。
- Spring Boot 3.3 的原生 optional:file import 与 properties 扩展提示合法，依赖启动工作目录。

## Spec

复审者：`/root/review_spec`。遗漏、越界、错误实现共 0 项。

- 按当前已确认的身份 v19.1 第 87、98 行、内核 v19，以及计划 v3.1/T16 第 746、751–752 行核对 code2session 和拒绝契约。
- 非零 errcode 仍统一拒绝，成功后仍进入既有首绑/重登服务，没有修改商户角色或管理员权限。
- env import 对应用户直接修改本地配置的授权；环境变量优先级保留。
- 来源差异：`1e43e09` 内两份规格首部仍为 v18，当前工作树才为用户已确认的 v19.1/v19。评审代码范围固定，规格按当前获授权版本只读核对，未编辑 dirty 规格文件；来源差异不计为实现缺陷。

参考：[Spring 转换器](https://docs.spring.io/spring-framework/docs/6.1.21/javadoc-api/org/springframework/http/converter/json/MappingJackson2HttpMessageConverter.html)、[客户端克隆源码](https://raw.githubusercontent.com/spring-projects/spring-framework/v6.1.21/spring-web/src/main/java/org/springframework/web/client/DefaultRestClientBuilder.java)、[Boot 配置](https://docs.spring.io/spring-boot/3.3/reference/features/external-config.html)。

## 父代理 Windows 回归

在 `D:\Project\LoopBase\backend` 执行既有 Maven 测试：`mvn.cmd -ntp test -Dloopbase.postgres.enabled=true -Dloopbase.wechat.mode=fake -Dspring.config.import= -DargLine=-Djdk.net.unixdomain.tmpdir=D:\Project\LoopBase\backend\target\windows-real-run\socket-tmp`。

- 只使用已有独立 `loopbase_test` 库；测试进程关闭本机 env 导入并显式 fake，运行中 8090 后端保持 real 模式。
- **178 tests / 0 failures / 0 errors / 0 skipped**。见 [汇总](windows-pg-regression-summary.txt)。
- 按既有 Bash 门控规则，用 [Windows 原生报告检查](check-windows-pg-reports.ps1)检查编译产物，排除 abstract/interface/内部类；15 个具体 IT 类均有新鲜报告、非零执行、未全跳过，全部报告无失败。见 [逐类 GREEN](windows-pg-gate-green.txt)。未执行 WSL Bash 脚本，不把本机记录表述为该脚本通过。
- 报告检查以本次新建日志的 CreationTimeUtc `2026-10-07T04:05:43.1935322Z` 为起点；以未来起点复验时正确拒绝旧报告，见 [失效报告拒绝](windows-pg-gate-stale-rejected.txt)。
- 开发库 identity/credential/tenant/role/grant/invitation 联合数据指纹前后均为 `819770e4c65ee63f4ab2c6d452bf0730`；测试诊所与绑定保留，invitation=4 仍 PENDING，8090 仍为原 Windows 后端 PID 60824。

两路独立技术复审均无 findings；本轮代码修复可交接。真实前台账号、真机、管理员旅程及阶段最终验收尚未完成，不代表 T16/T17、M5、GO 或生产放行。
