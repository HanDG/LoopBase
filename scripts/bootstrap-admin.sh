#!/usr/bin/env bash
# 首位平台管理员 bootstrap（计划 T4 / 身份规格 §8 ② v5–v8 冻结项）。
#
# POST /api/admin/bootstrap 是 D19 免会话白名单成员；手机号来自后端配置
# loopbase.admin.bootstrap-phone（部署时经环境变量注入，真实凭证纪律：不入仓库）。
# 一次性持久化消费条件：platform_admin_grant 表空才成功，表内任何记录后永久拒绝。
#
# 用法（WSL）：./scripts/bootstrap-admin.sh
# 前置：后端已运行（默认 http://localhost:8090；LOOPBASE_BASE_URL 可覆盖）。
# --fail-with-body：HTTP ≥400 时 curl 以退出码 22 失败（响应体仍打印）——
# 部署自动化凭退出码判断成败，不把 4xx/5xx 误报为成功。
set -euo pipefail
BASE_URL="${LOOPBASE_BASE_URL:-http://localhost:8090}"
curl -sS --fail-with-body -X POST -H 'Content-Type: application/json' \
  "$BASE_URL/api/admin/bootstrap" -w '\nHTTP %{http_code}\n'
