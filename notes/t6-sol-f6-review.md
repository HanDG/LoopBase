# T6 F6 微修 Sol 定向复核归档

日期：2026-09-10
复审者：Codex / Sol（独立复审；结论由用户手工转交）
审查对象：`2aeae1c`（基线 `2c13aec`）

## 结论

**GO（仅 F6 微修轮）。** API 应用层的相关路径均以 UPDATE 产生行版本，`clock_timestamp()` 在等待期间行版本变化后的 EPQ 重评估中以执行时刻判定；定向回归及父提交对照均有效。

纯 `SELECT ... FOR UPDATE` 持锁者不产生新行版本时，谓词仍锚定语句扫描时刻；该构造仅 DB 层行动者可造，现有 API 面不可达，维持 P3 非阻塞。它不构成 T6 Task acceptance、M1 批准或正式 GO。

## 已复核证据

- 三处 `expires_at > clock_timestamp()` 均为常量 SQL，无用户输入插值；未发现其他冻结参数式过期谓词残留。
- 新用例以三条被测 UPDATE 全部在 `pg_locks` 中阻塞为同步点，空 UPDATE 持锁跨过 expiry 后提交；修复树拒绝，而父提交 `2c13aec` 运行同一新版用例为 17 例中 1 failure（正码期望 400、实际 200）。
- 独立重跑结果：plain Maven 83 total（23 run、60 skipped）；PostgreSQL 门禁 83/83，LoginConfirmationIT 17/17，六个具体 IT 均实际执行。
- 对照实测：纯锁持锁者跨 expiry 后 confirm 仍 200；空 UPDATE 持锁者跨 expiry 后 400 且保持 PENDING。这界定了 EPQ 生效前提，未把纯锁路径误报为已修复。

## 后续建议（非本轮阻断）

将 `LoginConfirmationService` 与该回归用例的注释如实限定为“等待期间行版本被并发更新时的 EPQ 重评估”；后续可增纯 FOR UPDATE 持锁用例以记录该已知 DB 层残留，或明确它不属于 API 承诺面。
