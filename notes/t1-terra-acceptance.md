# M0 / T1 Terra 最终验收归档

日期：2026-09-09  
验收者：Codex / Terra（独立最终验收；结论由用户手工转交）  
验收对象：`6dfd93c → 8a2ed6e → 2fcb8b2 → c998aa3`

## 结论

**T1 最终验收通过。** `c998aa3` 已关闭 invitation `role_type` 值域及 `INVALIDATED`/失效原因双向绑定两项阻塞。

## 验收依据

- `ck_invitation_role_type` 仅允许 `FRONTDESK`。
- `ck_invitation_reason_binding` 双向约束 `INVALIDATED` 与非空失效原因。
- WSL 独立复跑：`mvn -f backend/pom.xml -ntp test` 为 15 run、9 skipped；`./scripts/backend-pg-tests.sh` 为 15/15 全绿，具体 IT 实际执行。
- psql 实测约束定义与修复一致；复跑未引入新工作树改动，既有未交接文件保持未触碰。

## 边界

此结论只放行 T1；M0 仍需独立 Codex/Astra 基础复审，不构成正式 GO。
