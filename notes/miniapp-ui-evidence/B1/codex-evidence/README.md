# B1 / T-POINT 联合验收：Codex准备及技术证据

2026-11-03。产品冻结`72a11c117d72891f821351b9ae97a7384cce6f2c`，B1对照基线`3f89442161568cba03adcb6f2dba4f25d74a5dec`。Codex主代理准备，未修改产品，未签最终PASS。联合实操见[DSH执行单](../../../../docs/2026-11-03-t-point-b1-dsh-joint-acceptance.md)，DSH停写后另交全新非作者子Agent最终复核。

## 1. 正式本地检查

[validation-results.json](validation-results.json)记录实际WSL命令、开始时间、耗时和退出码：B1结构检查、13个变异、13脚本入口（含148组件）、R2拒绝模拟、旧系统标题映射、积分/通知/预约/计划Page检查，九组均退出0。变异检查后小程序源码已恢复。Node/结构检查不代替真实渲染或GUI点击；本轮不重跑已通过的T-POINT 484项服务端定向测试。

第一次在Windows挂载目录运行结构检查，Git行尾统计误报`member.js changed`，原失败日志保留为`b1-structure-mounted-directory-failure.log`。实际产品JS未变；随后在既有WSL环境建立同提交的临时LF源码worktree，路径见结果JSON，完整检查通过，不安装依赖、不修改原脚本或工作树行尾。WSL原生副本与Windows运行截图分别记录，不互相代签。

## 2. 运行来源

[comparison-manifest.json](comparison-manifest.json)分别记录两份Windows临时工程的80项Git原字节与运行哈希；只覆盖`miniapp/config.js`（现有人工FAKE地址、模拟材料和独立storage）及`project.config.json`（本地项目名及urlCheck）。其他源文件与冻结源码字节一致。IDE后续允许配置变动须另记来源附录，不能重写本清单或旧哈希。

原18981隔离后端仍用旧类目录，不能证明T-POINT新提示/通知。因此本轮执行`mvn -ntp -DskipTests package`，当前源码构建成功（跳过测试仅用于打包，不当作测试PASS），将产物复制到新的`/tmp/loopbase-b1-joint-20261103-*`目录，只停止已核验的旧FAKE PID5459，启动本轮隔离进程。未动其他服务、Docker/WSL全局或云环境。

[backend-runtime.json](backend-runtime.json)记录新后端源码、JAR SHA、PID46695、端口18981、原人工库`loopbase_entry_20261031_v2`、`/api/me`返回401的就绪结果。沿用现有FAKE配置，明确关闭真实手机号、通知定时发送及AI，空配置导入；私有运行配置不入Git或报告。数据库未重置，前后端均含T-POINT，B1后端源码与其技术核验版本一致。

## 3. 当前边界

此目录只证明技术检查与运行准备；T-POINT/B1联合UI实操及两项最终结论仍待完成。后续DSH只用人工数据和现有工具，按执行单覆盖320/390、数量/状态、错误/取消/返回/重复操作及四个导入消费者前后对照，再交非作者独立复核。

真实微信、真实手机号授权、产品真实LLM、真机、上传和部署未执行；未开展B2或自动push。本轮曾遇到DSH窗口绑定失效，重置控制会话后恢复，未绕过窗口安全检查。
