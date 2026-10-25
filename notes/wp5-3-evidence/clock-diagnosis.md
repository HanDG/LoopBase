# 旧登录过期用例的定向诊断与取证

2026-10-25。根实现WP5.3时，全量回归旧`LoginConfirmationIT.expiryAnchorIsExecutionTimeNotStatementStart`两次失败，单独定向运行通过。首轮`backend-full-initial.log`为错码fail_count=1；第二轮`backend-full-rerun.log`为reject=true。未将不同断言说成同一失败。

只读诊断者`/root/wp53_clock_diagnosis`（Codex/gpt-6-astra/xhigh）首次用量限制未产结论，用户继续后完成静态诊断，未写文件、连接DB、运行测试或操作原生工具，不担任最终WP5.3验收者。

结论是固定Java睡眠没有实际证明数据库已越过expires_at；两次Surefire墙钟耗时12.89/13.22秒还低于三个4.5秒睡眠之和，但这只是时钟异常线索，不能据此认定具体时钟故障或SQL业务缺陷。三条业务更新已有clock_timestamp()谓词，没有证据支持prepared-plan冻结volatile函数。

根仅修测试夹具：保留实际行锁等待，保持原期限不变；仅该用例在放锁前以同连接轮询本次pc_attempt_id的数据库clock_timestamp()/expires_at/是否过期，确认过期才提交；行缺失或nanoTime超过30秒明确失败，打印逐段DB时间和单调耗时。其余锁夹具调用语义及原HTTP/状态/失败计数/审计断言保留，未改登录业务源码。

第一次加强取证的三段DB时间及期限见`clock-and-notices.log`的CLOCK_BOUNDARY；该次clock用例通过，运行整体失败是新增私有claim探针误对Spring代理调用导致NPE，已改为对AOP实际target调用，不伪称产品失败。

最终全量及复制源码负对照结果以README索引与实际日志为准；负对照只修改/tmp独立副本中的三个登录更新谓词为冻结Java时刻，不触碰仓库源码，须由原HTTP断言捕获错误，不能将编译失败算反例通过。

诊断参考：[Surefire 3.2.5耗时取值源码](https://raw.githubusercontent.com/apache/maven-surefire/surefire-3.2.5/surefire-providers/surefire-junit-platform/src/main/java/org/apache/maven/surefire/junitplatform/RunListenerAdapter.java)、[PostgreSQL事务隔离](https://www.postgresql.org/docs/16/transaction-iso.html)、[函数易变性](https://www.postgresql.org/docs/16/xfunc-volatility.html)。当前没有确认宿主/WSL时钟异常的具体成因。
