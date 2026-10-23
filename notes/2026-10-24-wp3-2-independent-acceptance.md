# WP3.2 独立实现验收

归档日期：2026-10-24。**独立本地 Task PASS，没有需要修复的实质缺陷。**

独立执行者：全新非作者 `/root/wp32_implementation_acceptance`，Codex / `gpt-6-astra` / `xhigh`。用户已授权开发、测试和官方开发者工具实操后交独立子 Agent 验收；根完成实现提交后停写，独立者未实现、修复、改文件或提交。本报告由根在收到完整结论、独立者结束并交回写入权后归档，不把作者自测冒称独立执行。

- Base：`cabc023e575519e27b5aec0d0d1bdb6fb1129c06`
- 实现 HEAD：`16157b025841467035a421fe5b2e10ea84996cf9`
- 独立验收开始、结束均为 `main`、工作区干净。
- 权威：[子计划 v0.2](../docs/superpowers/plans/2026-10-23-dental-member-home.md)、[协作规则](../docs/superpowers/plans/2026-09-07-agent-development-workflow.md)及其中引用规格；作者交接和39组追踪见[证据入口](wp3-2-evidence/README.md)。

## 独立确认

1. 三个 GET 从源会话、当前 proof/link 解析本人，拒绝客户端选账户；SQL 限定同诊所同客户，原奖由 V5 复合外键及既有写入校验保证。
2. 白名单 DTO 不取内部来源 JSON、第三方姓名号码、原因或备注；Point、条目和游标 ID 保持字符串；奖励、调整、历史补加优先级符合 v0.2。
3. 沿用 identity → tenant → proof → session 锁序，没有新增 account/grant 反向锁；三个成功读取路径均有返回前数据库时钟检查。
4. 页面代次/token保护覆盖旧同token401、分页/Tab/重试/返回/原奖/首页栈与诊所重选，WP2.2 原生事件修复保留。
5. 无新增 DDL、依赖、员工权限或申请/兑现/通知/预约；未发现范围扩张。

## 独立实际执行

WSL Ubuntu-Hermes，JDK17、Node22，仅 `loopbase_test` 串行测试；根不同时运行测试。

| 项目 | 独立结果与日志 |
|---|---|
| MemberPointIT | **87项，0失败/错误/跳过**；[431行原始日志](wp3-2-evidence/independent/wp32-independent-member-point.log) |
| 10份正式Page harness | 全通过；首页30/明细60、旧WP2.2原生事件12+旧30及T7/T10；[65行日志](wp3-2-evidence/independent/wp32-independent-pages.log)。正例为保留完整输出复跑一次，计数不累加 |
| 进程内移除共享 owns | **预期exit1**，实际Page断言捕获旧回包修改新页；[75行日志](wp3-2-evidence/independent/wp32-independent-page-negative.log)。未写生产源码 |
| 最终源码与原生证据 | 仓库51运行文件与两副本共102文件哈希一致；恢复服务哈希一致；14表前后快照逐字一致；实际看12/14/15/17/18五张截图 |
| 源码差异检查 | `git diff --check` 限 backend/src、miniapp通过；全范围仅原始Maven日志尾空格告警，保留原始证据 |

关键正反例：三个入口未过期可读、读取期间真实自然过期401；跨客户/跨诊所详情404；合法本人严格DTO、大整数及分页通过。正式Page正例通过，缺归属守卫反例失败。作者全量447/20具体IT已核对，**独立者没有重跑全量，不把作者结果计为独立执行**。

精确命令（原输出已复制归档，`/tmp`为当时独立输出位置）：

```bash
cd /mnt/d/Project/LoopBase/backend
mvn -ntp test -Dloopbase.postgres.enabled=true -Dtest=MemberPointIT \
  > /tmp/wp32-independent-member-point.log 2>&1

cd /mnt/d/Project/LoopBase
{
  node notes/wp3-2-evidence/member-home-page-check.cjs &&
  node notes/wp3-2-evidence/member-points-page-check.cjs &&
  node notes/wp3-2-evidence/entry-home-check.cjs &&
  node notes/wp2-2-evidence/member-page-check.cjs &&
  node notes/wp2-2-evidence/phone-event-check.cjs &&
  node notes/wp2-2-evidence/owner-access-page-check.cjs &&
  node notes/first-flow-evidence/patient-page-check.cjs &&
  node notes/wp5-1-evidence/point-page-check.cjs &&
  node notes/t10-evidence/t10-miniapp-page-state-check.js &&
  node notes/t7-evidence/t7-miniapp-state-check.js
} > /tmp/wp32-independent-pages.log 2>&1

MEMBER_READ_UNSAFE=1 node notes/wp3-2-evidence/member-home-page-check.cjs \
  > /tmp/wp32-independent-page-negative.log 2>&1
# 最后一条预期exit1；仅当前进程替换模块
```

## 验收边界

独立者本轮未重做原生窗口操作/重启，未碰两套原生库、进程或窗口；作者三个后端缺防护反例仅核验归档，不运行会改源码的脚本。未推送、发布或部署。

独立未执行全量447复跑；D02保留320原生视口/有效scrollWidth测量缺口，E01真实微信手机号材料、同意及真机保持外部未就绪。**本地PASS不代表身份M5、诊所试用或生产GO。** 无需因既定外部边界重开本期设计；后续现场验证按各自条件补齐。
