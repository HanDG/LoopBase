#!/usr/bin/env bash
# LoopBase PG 集成测试门控脚本（实施计划 v3.1 D10/§10.1——按具体 *IT 类逐一核对）。
#
# 前置：backend/docker-compose.yml 的 loopbase-pg 已启动：
#   docker compose -f backend/docker-compose.yml up -d
# 未启动时本脚本立即失败退出（防静默跳过），不会替开发者启动容器。
#
# 行为：
#   1. 预检：loopbase-pg 容器在运行、PostgreSQL 就绪、loopbase_test 库可连、宿主 55432 端口可通；
#   2. 在 backend/ 执行 mvn test -Dloopbase.postgres.enabled=true（集成测试经
#      @EnabledIfSystemProperty 门控放行）；
#   3. 防漏跑门控（v3.1）：枚举 target/test-classes 下的具体 *IT 类——
#      javap 检测并排除抽象基类/接口（AbstractPostgresIT 不进入预期集合）、内部类一律排除——
#      逐类核对 surefire 报告「已执行且 Tests run > 0、跳过数 < 执行数」；
#      任一预期类无报告 / 零执行 / 全部跳过 → 失败退出；
#      全部报告合并 Tests run > 0 仅作最低兜底（防零测试误判）。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKEND="$ROOT/backend"
cd "$BACKEND"

fail() {
  echo "backend-pg-tests: 失败：$*" >&2
  exit 1
}

xmlattr() { # <报告文件> <属性名> —— 提取 testsuite 元素属性值
  sed -n "s/.*<testsuite[^>]*[[:space:]]$2=\"\([0-9][0-9]*\)\".*/\1/p" "$1" | head -n1
}

# --- 1. PostgreSQL 预检（任一不满足即失败，防静默跳过） ---
if ! docker ps --format '{{.Names}}' | grep -qx loopbase-pg; then
  fail "PostgreSQL 不可用：loopbase-pg 容器未运行。先执行 docker compose -f backend/docker-compose.yml up -d"
fi
if ! docker exec loopbase-pg pg_isready -q -U loopbase; then
  fail "PostgreSQL 不可用：loopbase-pg 未就绪（pg_isready 失败）"
fi
if ! docker exec loopbase-pg psql -U loopbase -d loopbase_test -qAtc 'SELECT 1' >/dev/null 2>&1; then
  fail "PostgreSQL 不可用：loopbase_test 库不可连接（首次初始化需 docker/init/01-create-test-db.sql 生效）"
fi
if ! (exec 3<>/dev/tcp/127.0.0.1/55432) 2>/dev/null; then
  fail "PostgreSQL 不可用：宿主 55432 端口不通（compose 端口映射未生效）"
fi
echo "backend-pg-tests: PostgreSQL 预检通过（loopbase-pg 运行中 / loopbase_test 可连 / 55432 可通）"

# --- 2. 运行测试（带门控属性） ---
# 先清掉上次运行的残留报告——否则某类若因配置漂移本次未执行，其陈旧报告会被误认作
# 「已执行」而掩盖漏跑；逐类核对必须只针对本次运行产生的报告
rm -rf target/surefire-reports
mvn -ntp test -Dloopbase.postgres.enabled=true

# --- 3. 防漏跑门控（按类核对） ---
REPORTS="target/surefire-reports"
[[ -d "$REPORTS" ]] || fail "缺少 $REPORTS——测试未运行"

# 3a. 预期集合 = 可独立执行的具体 *IT 类（排除抽象基类/接口与内部类）
expected=()
while IFS= read -r classfile; do
  rel="${classfile#target/test-classes/}"
  rel="${rel%.class}"
  cn="${rel//\//.}"
  # javap 首行是「Compiled from ...」，类声明在第 2 行——取前两行判定；
  # 若声明行意外缺失则不排除 → 该类会被要求出具报告而显式失败（fail-closed，不静默跳过）
  if javap -classpath target/test-classes "$cn" 2>/dev/null | head -n2 | grep -qEw 'abstract|interface'; then
    echo "backend-pg-tests: 排除抽象基类/接口（不进入预期集合）: $cn"
    continue
  fi
  expected+=("$cn")
done < <(find target/test-classes -type f -name '*IT.class' ! -name '*$*' | sort)

if (( ${#expected[@]} > 0 )); then
  echo "backend-pg-tests: 预期集成测试类 ${#expected[@]} 个（逐类核对 surefire 报告）"
else
  echo "backend-pg-tests: 本次构建无可独立执行的具体 *IT 类（预期集合为空）"
fi

# 3b. 逐类核对：已执行且 Tests run > 0、跳过数 < 执行数
violations=()
for cn in "${expected[@]}"; do
  report="$REPORTS/TEST-${cn}.xml"
  if [[ ! -f "$report" ]]; then
    violations+=("预期集成测试类无 surefire 报告（未执行）: $cn")
    continue
  fi
  tests="$(xmlattr "$report" tests)"
  skipped="$(xmlattr "$report" skipped)"
  if [[ -z "$tests" || "$tests" -le 0 ]]; then
    violations+=("预期集成测试类零执行: $cn (tests=$tests)")
  elif [[ -n "$skipped" && "$skipped" -ge "$tests" ]]; then
    violations+=("预期集成测试类全部被跳过: $cn (tests=$tests, skipped=$skipped)")
  fi
done

# 3c. 最低兜底：全部报告合并 Tests run > 0
total=0
for report in "$REPORTS"/TEST-*.xml; do
  [[ -f "$report" ]] || continue
  n="$(xmlattr "$report" tests)"
  [[ -n "$n" ]] || n=0
  total=$(( total + n ))
done
if (( total <= 0 )); then
  fail "合并 Tests run = 0——没有任何测试实际执行"
fi

if (( ${#violations[@]} > 0 )); then
  echo "backend-pg-tests: 失败：防漏跑门控发现 ${#violations[@]} 处违规：" >&2
  for v in "${violations[@]}"; do
    echo "  - $v" >&2
  done
  exit 1
fi

echo "backend-pg-tests: 通过——预期 ${#expected[@]} 个集成测试类全部实际执行（跳过数均小于执行数），合并 Tests run = $total"
