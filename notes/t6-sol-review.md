# T6 修复轮 Sol 独立复审归档

日期：2026-09-10  
复审者：Codex / Sol（独立复审；结论由用户手工转交）  
审查对象：`2c13aec`（T6 Sol 复审修复；父提交 `5816f5e` T6 交付）

## 结论

**GO（修复轮复核）。** 六 findings：5 条结构性闭合；F6（过期 TOCTOU 同根项）部分闭合，残留判定锚偏差（P3、非阻塞）。全部实测反例除该偏差外与预期一致。此结论仅放行本轮修复复核；T6 仍待 Terra 最终验收，M1 未完成，不构成正式 GO。

## 逐项裁定

| # | finding | 裁定 | 要点 |
|---|---|---|---|
| F1 | [Standards P1] complete 非原子消费 | 结构性闭合 | 64 并发同一受限 token：恰 1×200 / 16×400（CAS 败者）/ 47×401（过滤器见 revoked）；distinct token = 1；DB 恰 1 条有效 PC 全权会话 + 1 条换发审计（原实现同并发 37 枚）。换发原子性挂受限会话行持久状态，CONFIRMED 事务保留供状态查询，重放保护由会话撤销承载 |
| F2 | [Standards P1] complete 未与 grant 授权域串行化 | 结构性闭合 | 域锁交错实测：持 advisory 920501 置 REVOKED 未提交期间 complete 排队 4.617s → 400、零签发、尝试未消费（保持 CONFIRMED）、受限会话仍可轮询；重授权后同事务 complete 200 恰 1 枚、RT4 复用即 401。「重授权后同一 CONFIRMED 事务可重新 complete」裁定为规格允许（§8a 只定义放行条件，失败路径不消费尝试且零残留） |
| F3 | [Standards P2] 并发确认测试不足 | 结构性闭合 | pg_locks 两形态等待者钉死（同表 tuple 等待链 ∨ transactionid 等待）取代 barrier——时序前提从「线程同步」升级为「DB 锁图事实」 |
| F4 | [Standards P2] 发起复用锁前手机号定位结果 | 结构性闭合 | 锁内 selectById 重载整行核对 phone 等值（协议 v3.1，同 T5 bind 修复） |
| F5 | [Spec P1] 确认未绑定调用会话微信凭证 | 结构性闭合 | openid 冻结链全程服务端（code2session → IssueSpec.openid → session 行 → ATTR_OPENID → confirm/reject 解析）；对抗面逐项核过：请求体无 openid 不可注入、V2 前存量会话 openid NULL → fail-closed、换绑后旧会话解析为空拒绝、PC 全权会话 openid=null 且被白名单双闸。reject 与 confirm 同门同段，v19.1 字面与意图均满足 |
| F6 | [Spec P1] 过期检查 TOCTOU + complete 并发重放（同根项） | 部分闭合，残留 P3 非阻塞 | 重放半侧由 F1 门闩闭合；过期半侧主缺陷闭合（CAS 并入未过期谓词），但**判定锚残留偏差**：绑定参数 now() 冻结于语句发出时刻，READ COMMITTED 阻塞 UPDATE 锁释放后经 EPQ 重评估 WHERE 谓词但不重绑参数——实测外部事务持行锁跨 expires_at，正码 confirm 阻塞 6.462s 后 200（无竞争基线 400/EXPIRED 正确，判定锚钉死在语句启动时绑定）。定级推理：构造前提需秒级跨过期行锁，应用层相关 UPDATE 均毫秒级，API 面不可达，DB 直连行动者无需此窗口 → P3 非阻塞；但修复代码注释「TOCTOU 闭合：阻塞跨过 expires_at 的事务不再放行」被证伪。最小修复建议：三处谓词时间锚改 SQL 侧 clock_timestamp()（EPQ 重评估时重新求值，执行时点判定）——**已按此微修闭合，见进度记录「F6 微修」节** |
| F7 | [P2→P3] cancel/status 无未过期谓词 | 维持 P3 非阻塞 | cancel 置 CANCELLED 而非 EXPIRED——同属终态拒绝面，complete 仅放行 CONFIRMED，无放行放大（失败方向更严格非更宽松）；statusOf 惰性过期正确。另核：全库无任何把 CONFIRMED 改回/删除的路径（仅一处 SET CONFIRMED 且在 eq(PENDING) 守卫下）——complete 锁外读旧快照至多保守 400 |

## 证据复跑

- 双态独立重放：plain `mvn -ntp test` = 82 total（23 run + 59 skipped，LoginConfirmationIT 16 skipped）；门控 `./scripts/backend-pg-tests.sh` = 82/82 全绿，六 IT 类全部实际执行（AdminGrantIT 9/9、LoginConfirmationIT 16/16、MiniappAuthIT 14/14、IdentityMigrationIT 9/9、AuthTokenFilterIT 7/7、IdentityCredentialServiceIT 4/4）——与证据 03/04 一致。
- 反例复跑点名：①64 并发 complete（1/16/47、distinct token=1、恰 1 有效全权会话+1 审计）；②撤权域锁交错（排队 4.617s → 400 零签发，重授权后 200 恰 1 枚、RT4 复用 401）；③行锁跨过期正码 confirm（实测 200，预期 400，机制 = 绑定参数冻结，定级 P3）+ 无竞争基线 400/EXPIRED 对照。
- V2 migration 幂等断言与 9 处 fixture 补 null 不弱化覆盖（生产路径 openid 必值/必 null 均被语义覆盖）。
- 瞬态异常如实记录：attempt 6 同流程 confirm 一次性 401（1.2ms，过滤器路径，DB 状态与日志均无对应解释；attempt 7 全同流程复现正确 400，同一 token 即时恢复）——判定环境瞬态，不影响定级。

## 边界

反例①②在 8090 域内 live 后端对 loopbase_test 全流程实跑；后端已停止（PID 141455/141389，8090 确认关闭，未触碰 8080/ShopCove）；loopbase_test 数据表已 TRUNCATE（0 数据行，flyway 历史保留）；仓库无新增改动（git status 与入场快照一致）。复审者未写入、暂存、提交、改计划或启动 T7。
