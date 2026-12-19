# LoopBase 实施进度主记录

本文件是唯一进度主记录（协作规划 §3.2）：每个 Task 一节，记录状态与交接；较长日志与审核报告放 `notes/` 下并由本记录链接，聊天消息不作为完成证据。计划 checkbox 与 dashboard 由产品经理在核对证据后更新，实现者不改。

---

## M0 / Task 0：后端骨架与内核墙（2026-09-09）

- **状态**：T0 实现、Sol 独立复审与 Terra 最终验收均**通过**；T0 已放行（T1 实现见下节，尚待复审/验收）。M0 仍未通过（T1 复审验收与 Astra 基础复审均未完成），不构成正式 GO。
- **执行者**：Claude Code（主开发）。规格依据：身份规格 v19.1（§3a 无 SMS 结构不变量）、内核规格 v19（§3 包根与依赖矩阵、两条 v5 冻结通道层规则）、实施计划 v3.1（§8 T0、D10/D11/§10.1）。
- **起始提交**：`0f6dfec`（docs: spec v18 —— T0 全部改动之前的 HEAD）。
- **实现提交**：`5e57a72`（T0 骨架、内核墙与防漏跑门控）与 `5d8bcc2`（Sol P1/P3 最小修复）。

### 产品经理同步（2026-09-09）

- 已核对 `5e57a72` 的 19 个文件、T0 逐项证据与执行者停止写入状态；计划 T0 的五个步骤据此标记为完成，并已在 WSL 刷新 dashboard。
- 该同步仅表示**实现步骤有已归档证据**；独立 Sol 复审与 Terra 最终验收仍待完成，不构成 T0 放行、M0 通过或正式 GO。

### Sol 独立复审归档（2026-09-09）

- 复审结论：**通过**；Standards 0、Spec 0；P1/P3 已关闭。详情见 [t0-sol-review.md](t0-sol-review.md)。
- 复审对象为 `5d8bcc2`（父提交 `2aa2eb2`）；复审者在 WSL 独立复跑 `mvn test` 为 6/6 通过，复跑后工作树无新增改动。
- 该结论不替代 Codex/Terra 最终验收、M0 Astra 基础复审或正式 GO。

### Terra 最终验收归档（2026-09-09）

- 验收结论：**T0 通过**。详情见 [t0-terra-acceptance.md](t0-terra-acceptance.md)。
- 验收核对了完整提交链、`.gitignore` 实际命中、WSL `mvn -f backend/pom.xml -ntp test` 的 6/6 通过、无具体 `*IT` 时门控的空预期集合，以及停 PG 后的 fail-closed 行为。
- 该结论仅放行 T0；M0 仍需 T1 的独立验收及 Astra 基础复审，不构成正式 GO。

### 复审修复（2026-09-09，Sol 复审：待修复 P1/P3）

Sol 独立复审对 `5e57a72` 给出**待修复**结论（复审报告未落盘，结论经主开发者转达，完整文本由产品经理酌情归档）。按复审给定的最小修复路径执行，**独立修复提交**，未混入工作树中任何既有规格改动：

- **P1（`.gitignore` 未进入提交）**：计划 §8 T0 要求仓库新增 `.gitignore`（`target/`、密钥文件规则）。该文件此前为既有未跟踪内容、按主开发者原始指令未并入 `5e57a72`；复审明确交接写入权后，将**审定版本**（即复审时已在工作树、含 `/backend/target/`、`*.env` 及既有 dashboard 产物规则的版本）原样纳入仓库。上文「环境缺口」节中"由产品经理随文档统一提交处理"的说法由本修复提交取代。
- **P3（`.gitkeep` 计划外占位，判断项）**：删除 `backend/src/main/resources/db/migration/.gitkeep` 及空目录——T1 落 `V1__identity_tenancy.sql` 时目录自然创建，占位无承重作用（删除后实测应用仍正常启动，见下）。此处置取代上文改动范围表中"计划外小项"行。
- **修复验证**：[10-t0-fix-verification.txt](t0-evidence/10-t0-fix-verification.txt)——删除后 `spring-boot:run` 正常启动（Flyway 对缺失 location 仅 WARN「No migrations found」并校验 0 迁移；Tomcat 8090、空路由 404、停止后端口释放）；`mvn test` 6/6 全绿。
- **修复提交**：`5d8bcc2`。实现者随后再次停止写入。

### 改动范围（本次提交内容，与计划 §8 T0「模块/文件」逐项对应）

| 文件 | 内容 |
|---|---|
| `backend/pom.xml` | Spring Boot 3.3.13 parent / Java 17；依赖 web、MyBatis Plus 3.5.9（spring-boot3-starter）、flyway-core + flyway-database-postgresql、postgresql(runtime)、spring-boot-starter(test)、archunit-junit5 1.3.0(test)；surefire includes `*Test`/`*Tests`/`*IT`（IT 由 `-Dloopbase.postgres.enabled` 门控） |
| `backend/docker-compose.yml` | 项目名 `loopbase`；服务 pg = postgres:16-alpine，容器 `loopbase-pg`，`55432:5432`，卷 `loopbase_pgdata`，healthcheck pg_isready；`./docker/init` 挂载为 initdb 脚本 |
| `backend/docker/init/01-create-test-db.sql` | `CREATE DATABASE loopbase_test;` |
| `backend/src/main/java/com/loopbase/platform/LoopBaseApplication.java` | `@SpringBootApplication` + `@MapperScan("com.loopbase.kernel.identity.mapper")`（T1 起落 mapper） |
| `backend/src/main/java/com/loopbase/platform/WebConfig.java` | T0 占位空类（T2 落地过滤器注册 + D19 精确白名单） |
| `backend/src/main/resources/application.yml` | `server.port=8090`；数据源 `localhost:55432/loopbase`；Flyway enabled；`loopbase.wechat.mode=fake`、`loopbase.admin.bootstrap-phone=""`（空占位，实参走环境变量）、`loopbase.session.ttl-hours=12`；**无任何 sms 配置键** |
| `backend/src/main/resources/db/migration/.gitkeep` | 计划外小项：git 不收空目录，占位保证 Flyway location 随仓库存在（T1 在此落 `V1__identity_tenancy.sql`） |
| `backend/src/test/java/com/loopbase/architecture/ArchitectureWallTest.java` | 6 用例：kernel 墙（对 channel/assistant/pack/platform 全禁）、channel 墙（→assistant ✗、→channel.conversation ✗ 两条 v5 冻结、→pack ✗、→platform ✗）、无 `Sms*` 类、无 `channel.sms` 包、pom 无短信 SDK 坐标、yml 无 sms 键；kernel/channel 包 T0 无类，规则先立（`allowEmptyShould(true)`） |
| `scripts/backend-pg-tests.sh` | v3.1 防漏跑门控（可执行）：四步 PG 预检（容器运行/pg_isready/loopbase_test 可连/宿主 55432 可通）→ `mvn test -Dloopbase.postgres.enabled=true` → 枚举 `target/test-classes` 具体 `*IT` 类（javap 判定排除抽象基类/接口、排除内部类）→ 逐类核对 surefire 报告（无报告/零执行/全跳过 = 违规）→ 合并 Tests run > 0 兜底 |
| `notes/t0-evidence/01–09` | 全部证据日志（下表链接） |

### 验收要求逐项证据（计划 §8 T0 验收①–⑤，全部对应**最终交付版本**）

| # | 验收要求 | 结果 | 证据 |
|---|---|---|---|
| ① | `mvn test` 通过且 Tests run ≥ 1 | **Tests run: 6, Failures: 0, Errors: 0, Skipped: 0，BUILD SUCCESS**（ArchitectureWallTest 六用例） | [01-mvn-test-green.txt](t0-evidence/01-mvn-test-green.txt) |
| ② | compose up -d 后 psql（经 55432）可连两库 | loopbase-pg healthy；`docker run --network host psql -h 127.0.0.1 -p 55432` 连 `loopbase` 与 `loopbase_test` 均返回正确 `current_database()`；shopcove 5 容器全程未受影响 | [02-compose-and-two-dbs.txt](t0-evidence/02-compose-and-two-dbs.txt) |
| ③ | kernel 类 import channel → ArchUnit 失败 | 临时探针 `TempKernelWallProbe`（kernel.identity）import 并调用 `TempChannelProbe`（channel.shared）→ **EXIT=1**，`kernelMustNotDependOnUpperLayers` 违规 2 次，构造调用与方法调用两条依赖边均被点名；探针删除后复绿 6/6 | [03-archunit-wall-negative.txt](t0-evidence/03-archunit-wall-negative.txt) |
| ④ | 无 PG 时脚本明确失败退出 | `docker stop loopbase-pg` 后运行脚本 → **EXIT=1**「PostgreSQL 不可用：loopbase-pg 容器未运行……」（预检第一步即失败，不静默、不自动起容器；随后 `docker start` 恢复 healthy） | [05-gate-no-pg-fail.txt](t0-evidence/05-gate-no-pg-fail.txt) |
| ⑤ | 门控自验：抽象基类排除正常 + 漏跑明确失败 | Case A（抽象 `AbstractProbeBaseIT` + 具体 `ProbeRunsIT`）：EXIT=0，抽象基类被显式排除、具体 IT 逐类核对通过 → [06](t0-evidence/06-gate-selfcheck-caseA-pass.txt)；Case B（追加 `ProbeSkippedIT` 全跳过 + `ProbeNoReportIT` 无报告，mvn 自身 BUILD SUCCESS 但门控 **EXIT=1**，两违规精确点名）→ [07](t0-evidence/07-gate-selfcheck-caseB-fail.txt)；夹具删除后干净复跑 EXIT=0（预期 0、合并 6）→ [08](t0-evidence/08-gate-clean-pass.txt)。**自验抓到 2 个真实脚本缺陷并已修复**（javap 只看首行 `Compiled from` 漏判抽象类；陈旧 surefire 报告既虚增计数又可能掩盖漏跑）→ [09](t0-evidence/09-gate-selfcheck-bugs-found.txt) |
| 附 | 目标项「应用可启动（空路由）」 | `mvn spring-boot:run` → Tomcat started on 8090、Flyway 建立空 schema history、`Started LoopBaseApplication`；`curl http://localhost:8090/` 与任意未知路径均 404；停止后端口释放、无残留进程 | [04-app-start-8090.txt](t0-evidence/04-app-start-8090.txt) |

### 实际命令与结果（关键序列，工作目录均为 WSL `/mnt/d/Project/LoopBase`）

1. 只读核验：`pwd`；`git status --short --branch`（既有未提交文档改动保留未动）；`git log --oneline -8`（HEAD = `0f6dfec`）；`java -version` 17.0.20、`mvn -version` 3.8.7、`docker` 29.3.0 / Compose v5.1.0；端口实测 8080 被 `shopcove-backend` 占用（→ 用 8090）、55432 空闲——与计划 §11 一致。
2. 首次 `mvn test`：**编译失败**——首版 ArchUnit 用例引用了 1.3.0 不存在的旧 API（`ImportOption.DontIncludeTests`、`doNotResideInAPackage` 等）；用 `javap` 核对实际 jar 后改用 `ImportOption.Predefined.DO_NOT_INCLUDE_TESTS` + `withImportOption()` + `resideOutsideOfPackages` 修正，改为纯 JUnit `rule.check()` 风格。
3. `docker compose -f backend/docker-compose.yml up -d` → loopbase-pg（healthy）；期间 shopcove-mysql/redis/backend/minio/nginx 持续运行未动（02）。
4. 两库连接 + 应用启动演示（02、04）。
5. ArchUnit 反例取证 → 删除探针 → 复绿（03、01）。
6. 门控脚本无 PG 失败取证（05）。
7. 门控自验三轮（旧版抓出 2 缺陷 → 修复 → 最终版 Case A/B/干净复跑全取证，06–09）。

### 未执行项（按主开发者指令与计划排除）

- T1 及以后全部内容：无 DDL、无 9 表、无 AbstractPostgresIT、无服务/控制器/页面/业务接口。
- 未 push、未合并远端、未改计划 checkbox、未运行 dashboard、未宣布 GO——均属产品经理/复审/验收职责。
- 未提交既有工作树内容：`AGENTS.md`、`CLAUDE.md`、`docs/` 改动；它们未混入 T0 或复审修复提交。
- Astra M0 基础复审：按指令待 T0、T1 均独立验收后再安排。

### 环境缺口与偏差记录

- **Docker 启动瞬态**：会话初期 `docker` 短暂不可用（"could not be found in this WSL 2 distro"）——Docker Desktop 启动中，稍后自愈（29.3.0），不影响任何结论。
- **宿主无 psql**：两库连接证据用 `docker run --rm --network host postgres:16-alpine psql`（Docker Desktop 下 WSL 发行版共享网络命名空间，`--network host` 容器可达 `localhost:55432`；需 `PGPASSWORD=loopbase`）；脚本预检用 `docker exec` + `/dev/tcp` 组合。
- **无免密 sudo**：本任务未需要。
- **`.gitignore`**：P1 已由 `5d8bcc2` 关闭；`/backend/target/`、`*.env` 及既有 dashboard 产物规则已入库并经实际命中核对。
- **flyway_schema_history**：应用启动演示在 `loopbase` 库建立了空迁移集的 schema history（预期行为）；`loopbase_test` 仍为空库，T1 迁移验证将使用它。
- **计划外小项**：`db/migration/.gitkeep`（见改动范围表内说明）。

### 交接

T0 已最终验收通过。下一步可明确交接 Claude Code 开始 T1（Flyway 数据库基线与身份切片 9 表）；T1 完成后仍须 Sol 独立复审、Terra 最终验收，之后才能安排 Astra 的 M0 基础复审。

---

## M0 / Task 1：Flyway 数据库基线与身份切片 9 表（2026-09-09）

- **状态**：T1 实现、Sol 独立复审与 Terra 最终验收均**通过**；Astra M0 基础独立审查亦**通过**。M0 本地阶段验收通过，但不构成正式 GO。
- **执行者**：Claude Code（主开发）。规格依据：身份规格 v19.1 §9（9 表字段语义）、实施计划 v3.1（T1 段：字段清单、关键 SQL、验收要求）。
- **起始提交**：`2546572`（T0 Terra 验收归档后的 HEAD）；实现提交 `6dfd93c`；Terra 修复提交见下。

### 产品经理同步（2026-09-09）

- 已核对 `6dfd93c` 为 33 文件的 T1 独立提交，进度主记录与 `notes/t1-evidence/01–05` 均在提交内；既有未提交规格、计划、`AGENTS.md`、`CLAUDE.md` 未混入。
- 计划 T1 的四个实现步骤已据此标记完成，并已在 WSL 刷新 dashboard。
- `uk_session_token_hash` 属实现者已显式登记的计划外 DDL 决策，交由 Sol 在独立复审中判断；本同步不预先认可该偏差，也不构成 T1 放行。

### Sol 独立复审归档（2026-09-09）

- 复审结论：**通过**；Standards 0、Spec 0，无需修复。详情见 [t1-sol-review.md](t1-sol-review.md)。
- `uk_session_token_hash` 被判定为 T2 以 Bearer token 哈希唯一定位会话行所需的最小数据库自然键，未构成提前实现 T2。
- 此结论不替代 Terra 最终验收或 M0 Astra 基础复审。

### Terra 验收修复（2026-09-09，Terra 最终验收：待修复两项）

Terra 最终验收结论**待修复**，两项阻塞（验收者在 WSL 独立复跑与反例验证后给出，验收报告由主开发者转达）。修复前已核对计划 D17 原文（166/207/854 行）：「老板角色的唯一来源 = 管理员直接物化（开租户/老板转让），永不经邀请；邀请的 role_type 值域本切片仅 FRONTDESK」。两项均成立，按最小修复执行，独立提交，未混入既有规格改动：

- **阻塞 1（invitation `role_type` 放行 OWNER/FRONTDESK/MEMBER，违反 D17）**：实现曾复制 role 表值域（计划 T1 字段清单未单列邀请值域，是核对疏漏）。修复：`ck_invitation_role_type` 收紧为 `CHECK (role_type IN ('FRONTDESK'))`（保留 IN 形式便于 c 阶段放开 MEMBER），表头注释与 `Invitation` PO javadoc 补记 D17 语义；IT 新增 `invitationRoleTypeRestrictedToFrontdesk`（PENDING+OWNER / PENDING+MEMBER 均被拒 + FRONTDESK 合法放行）。
- **阻塞 2（`invalidate_reason` 仅枚举 CHECK，未与 status 绑定 → PENDING+MERGED 可插入）**：修复：新增 `ck_invitation_reason_binding` 双向条件 CHECK（`INVALIDATED ⇒ reason 非空`且`非 INVALIDATED ⇒ reason 为空`）；IT 新增 `invitationReasonBoundToInvalidatedStatus`（PENDING+reason / INVALIDATED 无 reason 均被拒 + 两合法形态放行）。
- **库重放**：V1 checksum 变更，先 `DROP SCHEMA public CASCADE; CREATE SCHEMA public` 清空 `loopbase_test`（开发库 `loopbase` 从未应用过 V1，无影响），随后 IT 迁移重建。
- **修复验证**：gate 脚本 **15/15 全绿**（墙 6 + IT 9——含两个新增负例方法）、EXIT=0 → [07](t1-evidence/07-t1-fix-gate-full.txt)；plain `mvn test` 15 run / **9 skipped**（门控保持生效）→ [06](t1-evidence/06-t1-fix-plain-mvn.txt)；psql 独立取证（约束定义 + Terra 两个原始反例 + 关联反例 INVALIDATED 无 reason + 两合法形态）→ [08](t1-evidence/08-t1-fix-psql-negatives.txt)。
- **修复提交**：`c998aa3`。实现者随后再次停止写入。

### Terra 最终验收归档（2026-09-09）

- 验收结论：**T1 通过**。详情见 [t1-terra-acceptance.md](t1-terra-acceptance.md)。
- WSL 独立复跑 `mvn -f backend/pom.xml -ntp test` 为 15 run、9 skipped；`./scripts/backend-pg-tests.sh` 为 15/15 全绿，具体 IT 实际执行；psql 约束定义与修复一致。
- 此结论仅放行 T1；M0 仍需独立“Astra审核官”基础复审，不构成正式 GO。

### Astra M0 基础独立审查归档（2026-09-09）

- 审查结论：**M0 通过**；审查范围 `0f6dfec..2dab494`，未发现需要修复的 M0 阻塞项。详情见 [m0-astra-review.md](m0-astra-review.md)。
- 审查核对 T0/T1 提交链、ArchUnit 架构墙、LoopBase 专用 PostgreSQL 实例与测试库隔离、Flyway V1 校验和及具体 `IdentityMigrationIT` 的实际发现/执行；确认 `AbstractPostgresIT` 正确排除。
- 门控反例覆盖具体 IT 全跳过、零执行和 Docker 不可用，均 fail-closed。普通 Maven 的 15 run／9 skipped 不作为 IT 通过证据。
- 未重新执行会清空共享测试库的完整迁移 IT；结论以已提交日志、当前代码/报告和数据库现场交叉核对为依据。共享测试库后续仍须串行执行。
- 此结论为 M0 本地阶段验收，不构成正式 GO；未启动 T2。

### 改动范围（与计划 §8 T1「模块/文件」对应：`V1__identity_tenancy.sql`、`AbstractPostgresIT.java`、各表 PO/枚举骨架 domain）

| 文件 | 内容 |
|---|---|
| `backend/src/main/resources/db/migration/V1__identity_tenancy.sql` | 9 表 DDL（identity / wechat_credential / tenant / role / invitation / platform_admin_grant / login_confirmation / session / admin_audit），全部 varchar+CHECK 枚举列、`bigint GENERATED BY DEFAULT AS IDENTITY` 主键、FK 引用（无 ON DELETE）、计划 6 条部分唯一索引逐条原文、grantor check（`ck_grant_grantor`）、tenant.version 注释、`uk_session_token_hash`（计划外决策见下） |
| `backend/src/test/java/com/loopbase/kernel/identity/AbstractPostgresIT.java` | PG 门控基类：目标 `loopbase_test`（55432）、`Flyway` 静态实例（cleanDisabled(false) 仅供测试库）、`@BeforeEach` = migrate() + FK 安全序 TRUNCATE（九表单条 TRUNCATE RESTART IDENTITY）、`exec`/`exec(带说明)`/`queryStrings`/`openConnection` 辅助 |
| `backend/src/test/java/com/loopbase/kernel/identity/IdentityMigrationIT.java` | 7 用例迁移断言 IT（见验收证据表）；全部冲突用例为手工 SQL 反例（JDBC 直连，不经任何服务代码） |
| `backend/src/main/java/com/loopbase/kernel/identity/domain/`（24 文件） | 9 表 PO（@TableName/@TableId(IdType.AUTO)、OffsetDateTime、无 Lombok、手写访问器）+ 15 枚举（值域与 DDL CHECK 一一对应：IdentityStatus、WechatApplication、CredentialStatus、TenantStatus、RoleStatus、RoleType、InvitationStatus、InvitationInvalidateReason、GrantorKind、GrantStatus、LoginConfirmationStatus、SessionKind、SessionChannel、AdminOperatorKind、AuditScope） |
| `notes/t1-evidence/01–05` | 全部证据日志（下表链接） |

### 验收要求逐项证据（计划 §8 T1 验收，全部对应用户交接指令的五项验证）

| # | 验收要求 | 结果 | 证据 |
|---|---|---|---|
| ① | 迁移在空库可重放（flyway clean→migrate 幂等） | IT `migrationReplaysOnEmptyDatabase`：clean→migrate 执行 1 → 再 migrate 执行 0（schema history 不新增）→ clean→migrate 再执行 1 | [03](t1-evidence/03-t1-backend-pg-tests-full.txt) |
| ② | 9 表与全部指定索引/check 存在 | IT `nineTablesAndAllSpecifiedObjectsExist`（恰 9 表、7 索引含 WHERE 谓词、`ck_grant_grantor`）+ psql 独立清单（`\dt` 10 行 = 9 表 + flyway_schema_history；7 条 `uk_` 索引定义；check 定义与计划原文一致） | [03](t1-evidence/03-t1-backend-pg-tests-full.txt)、[04](t1-evidence/04-t1-psql-objects.txt) |
| ③ | 两类凭证明文冲突直接违反部分唯一索引被库拒绝（手工 SQL 反例） | IT：同身份同应用第二条 active → 23505 `uk_credential_identity_app_active`；同应用同 openid 绑另一身份 → 23505 `uk_credential_app_openid_active`；另证 UNBOUND 留痕不阻塞重绑、跨应用并存放行 | [03](t1-evidence/03-t1-backend-pg-tests-full.txt) |
| ④ | MERGED 身份的手机号可被新身份占用（部分唯一索引行为断言） | IT `mergedIdentityPhoneIsReleasable`（MERGED→新身份占用→非 MERGED 互斥仍拒→再 MERGED 再释放）+ psql 正例（UPDATE 1 后 INSERT 成功） | [03](t1-evidence/03-t1-backend-pg-tests-full.txt)、[05](t1-evidence/05-t1-psql-negatives.txt) |
| ⑤ | 同一 `(租户, 手机号)` 第二条 PENDING 邀请被唯一索引拒绝 | IT：23505 `uk_invitation_tenant_phone_pending` + CONSUMED 后可再发 + 跨租户并存；psql 反例同命中 | [03](t1-evidence/03-t1-backend-pg-tests-full.txt)、[05](t1-evidence/05-t1-psql-negatives.txt) |
| 附 | grantor 表示空间分离（v7） | IT `grantorRepresentationSpaceCheckEnforced`：NATURAL_IDENTITY 缺 id / SYSTEM_BOOTSTRAP 带 id 均 23514，两合法形态放行；psql 反例同命中 | [05](t1-evidence/05-t1-psql-negatives.txt) |

### 实际命令与结果（工作目录 WSL `/mnt/d/Project/LoopBase`）

1. 只读核验：`git status`（HEAD = `2546572`，既有未提交文档改动保留未动）；loopbase-pg healthy、`loopbase_test` 空库（0 表）。
2. **首跑 plain `mvn -f backend/pom.xml -ntp test`（不带 PG 属性）→ 抓到门控失效**：IdentityMigrationIT 7/7 实跑全绿（13 run, 0 skipped）——`@EnabledIfSystemProperty` 标注在抽象基类上**对子类不生效**（JUnit 条件注解不沿超类查找，与 @ExtendWith 的注册机制不同；本机 PG 恰在运行所以未暴露为连接失败）→ [01](t1-evidence/01-t1-plain-mvn-before-gate-fix.txt)。
3. **修复**：注解移至具体类 `IdentityMigrationIT`，基类 javadoc 记录该限制（后续 IT 类必须逐具体类标注）；复跑 plain `mvn test` → 13 run, **7 skipped**（IT 整体跳过）、BUILD SUCCESS → [02](t1-evidence/02-t1-plain-mvn-after-gate-fix.txt)。
4. `./scripts/backend-pg-tests.sh` → **EXIT=0**：预检通过、13 测试全绿（墙 6 + IT 7）、`AbstractPostgresIT` 被排除（javap 判定）、预期集合 1 个、逐类核对通过 → [03](t1-evidence/03-t1-backend-pg-tests-full.txt)。
5. psql 独立取证（`docker exec loopbase-pg psql -U loopbase -d loopbase_test`）：对象清单 → [04](t1-evidence/04-t1-psql-objects.txt)；三反例 + MERGED 释放正例 → [05](t1-evidence/05-t1-psql-negatives.txt)（首跑反例 1 撞上 IT 末测试遗留数据——`@BeforeEach` 只保证下一用例前清库——清库后重跑，首跑输出未留档）。

### 计划外决策与偏差记录

- **`uk_session_token_hash`（计划外索引）**：`session(token_hash)` 唯一索引。T2 过滤器按 Bearer token 哈希定位会话行的必要自然键；非计划 T1 枚举项，属 DDL 基线的承重唯一键。已在迁移文件内注释说明。
- **grantor check 形式差异**：计划关键 SQL 用 `ALTER TABLE ... ADD CONSTRAINT`，实现为建表内联 `CONSTRAINT ck_grant_grantor CHECK (...)`——同名同谓词，语义等价（psql `pg_get_constraintdef` 输出与计划原文一致）。
- **`admin_audit.affectedTenantIds`（`Long[]`）**：bigint[] 列的骨架占位，T4 审计基座落地写入时补 typeHandler（PO 注释已说明）。
- **session.kind 值域**：DDL CHECK 为三值 `PLATFORM/PLATFORM_ADMIN/TENANT`（计划 D2）；「四类会话」的第四类 = PLATFORM + restricted 标志组合，非 kind 值。
- **门控注解继承性（发现并修复）**：见命令序列第 2/3 条——这是 T1 期间唯一返工，无其他失败测试。
- **psql 反例输出错位**：[05](t1-evidence/05-t1-psql-negatives.txt) 中 `\echo` 标题与 ERROR 行有交错（psql 的 stderr/stdout 合并所致），三个反例的违规输出均完整在档。

### 未执行项（按主开发者指令与计划排除）

- T2+ 全部内容：无服务、无控制器、无页面、无业务接口、无 mapper（`@MapperScan` 指向的 mapper 包暂空，应用启动不受影响——T0 已验证）。
- 无 `sms_code`、无身份级受限字段、无 SMS 结构（`ArchitectureWallTest` 无 SMS 断言持续在跑）。
- 未 push、未合并远端、未改计划 checkbox、未运行 dashboard——均属产品经理/复审/验收职责。
- 未提交既有工作树内容：`AGENTS.md`、`CLAUDE.md`、`docs/` 改动（specs×2、docs/BK/、docs/superpowers/plans/）——未混入 T1 提交。

### 交接

T1 的实现、Sol 独立复审与 Terra 最终验收，以及 Astra 的 M0 基础独立审查均已完成，相关执行者停止写入。M0 已通过本地阶段验收，但不构成正式 GO；未启动 T2。

## M1 / Task 2：会话服务与请求四分类过滤器（2026-09-09）

按主开发者交接指令执行（唯一写入者）；计划依据：身份切片计划 v3.1 T2 段、D2/D19、规格 §1a/§2/§6.2/§6.3/§8；HEAD 起点 `5338541`，既有脏改动（specs×2、AGENTS.md、CLAUDE.md、docs/BK/、docs/superpowers/plans/）全程未触碰。

### 改动范围

| 文件 | 内容 |
|---|---|
| `backend/src/main/java/com/loopbase/kernel/identity/service/TokenGenerator.java` | 32B SecureRandom → Base64URL 无填充明文（仅签发时一次返回）+ SHA-256 hex（64 字符，对齐 `session.token_hash`） |
| `backend/src/main/java/com/loopbase/kernel/identity/mapper/`（5 文件） | Identity/Role/Tenant/PlatformAdminGrant 纯 BaseMapper + SessionMapper（含 `casExtend`：单条带「当前仍有效」条件的 UPDATE） |
| `backend/src/main/java/com/loopbase/kernel/identity/service/SessionService.java` | issue/validate/renew/revoke；校验序（§6.2）撤销 → 过期 → identity ACTIVE（MERGED 全拒）→ kind（PLATFORM_ADMIN 需 active grant；TENANT 需 role ACTIVE + 版本相等 + tenant ACTIVE + 版本相等）；TTL 经 `loopbase.session.ttl-hours` 注入（默认 12h） |
| `backend/src/main/java/com/loopbase/channel/shared/AuthTokenFilter.java` | 免会话白名单（D19 五项，method+path 精确无通配）+ 受限专属白名单（status/cancel/complete）；restricted 会话访问其余端点 403、非受限访问受限三端点同样 403；通过后注入会话上下文请求属性 |
| `backend/src/main/java/com/loopbase/channel/shared/ApiError.java` / `GlobalExceptionHandler.java` | `{error, message}` 契约 + 兜底 500（`NoResourceFoundException` 专门返回 404，见计划外决策） |
| `backend/src/main/java/com/loopbase/channel/auth/SessionController.java` | `GET /api/me`（kind/restricted/phoneTail，TENANT 附 tenantId/roleType）、`POST /api/session/renew`（null → 401）、`POST /api/session/logout`（幂等撤销） |
| `backend/src/main/java/com/loopbase/platform/WebConfig.java` | T0 占位改为注册 AuthTokenFilter（`/*`、HIGHEST_PRECEDENCE、仅 REQUEST 派发） |
| `backend/src/main/java/com/loopbase/platform/LoopBaseApplication.java` | 组件扫描扩为 `com.loopbase` 全根（见计划外决策） |
| `backend/src/test/java/com/loopbase/channel/shared/AuthTokenFilterWhitelistTest.java` | 纯 JUnit 5 用例：白名单恰五项、无通配符、登录确认六端点均需会话、受限白名单恰 status/cancel/complete、两白名单不相交 |
| `backend/src/test/java/com/loopbase/channel/shared/AuthTokenFilterIT.java` | RANDOM_PORT 真实 HTTP 栈 IT 六用例（下表）；跨包继承 `AbstractPostgresIT` |
| `backend/src/test/java/com/loopbase/kernel/identity/AbstractPostgresIT.java` | `resetDatabase` 包私有 → `protected`（跨包继承时 @BeforeEach 可见性，行为不变） |
| `backend/pom.xml` | 增 test-scope `httpclient5`（见计划外决策） |
| `notes/t2-evidence/01–02` | 两态验证全量日志 |

### 验收要求逐项证据（用户交接指令逐条）

| # | 要求 | 结果 | 证据 |
|---|---|---|---|
| ① | 白名单精确 method+path、无通配、`GET /api/auth/login/pc` 必须 401 | WhitelistTest 5 用例（集合相等 + 无 `*?**` + 六确认端点均不在免会话白名单）；IT `whitelistExactMatchAndMethodVariants`：五白名单无 token 放行（404=无 handler 非 401）、GET login/pc / DELETE miniapp/session / PUT / 均 401 | [01](t2-evidence/01-t2-plain-mvn.txt)、[02](t2-evidence/02-t2-gate-full.txt) |
| ② | 四分类校验序 + TENANT 双版本匹配 | IT `fourSessionKindsValidateAndMe`：PLATFORM / PLATFORM_ADMIN / TENANT 全权 me 200（kind 正确、TENANT 含 tenantId/roleType、phoneTail 尾 4 位）；PLATFORM+restricted me 403；`renewExtendsValidAndRejectsInvalid`：(c) 角色版本 bump → 401、(d) 租户停用+版本 bump → 401。**注：「跨租户参数拒绝」不在本项内——T2 无带租户参数端点，该验收项 pending（见计划外决策）** | [02](t2-evidence/02-t2-gate-full.txt) |
| ③ | restricted 会话仅登录确认端点，其余 403 | IT `restrictedSessionOnlyConfirmationEndpoints`：受限会话 status/cancel/complete 放行（404=放行无 handler）、me/renew/pending 403；全权会话反向访问三端点 403、pending 放行 | [02](t2-evidence/02-t2-gate-full.txt) |
| ④ | renew 单条「当前仍有效」UPDATE；撤销/版本不符/MERGED 均 401 | `SessionMapper.casExtend`（`WHERE revoked=false AND expires_at>now()`）；IT：(a) 有效 renew 200 且 DB `expires_at` 实际延展（to_char 微秒比较）、(b) 已撤销 401、(c)(d) 版本/停用 401、(e) 过期 401、(f) grant 撤销 401 | [02](t2-evidence/02-t2-gate-full.txt) |
| ⑤ | MERGED 立即失效 | IT `mergedIdentityInvalidatesAllSessionsImmediately`：同一身份 PLATFORM+TENANT 两会话，identity 置 MERGED 后 me/renew 全 401 | [02](t2-evidence/02-t2-gate-full.txt) |
| ⑥ | logout 撤销本会话 | IT `logoutRevokesCurrentSession`：200 `{ok:true}`、DB `revoked + revoked_at` 留痕（count=1）、随后 me/renew 401 | [02](t2-evidence/02-t2-gate-full.txt) |

### 实际命令与结果（工作目录 WSL `/mnt/d/Project/LoopBase`）

1. 只读核验：`git log`（HEAD = `5338541`）、`git status`（既有脏改动在档未触碰）、loopbase-pg healthy。
2. plain `mvn -f backend/pom.xml -ntp test` → EXIT=0：**26 total = 11 run（墙 6 + 白名单单测 5）+ 15 skipped（IdentityMigrationIT 9 + AuthTokenFilterIT 6）**；跳过类证明以 surefire 报告为准（控制台不回显全跳过类的 per-class 行）→ [01](t2-evidence/01-t2-plain-mvn.txt)。
3. `./scripts/backend-pg-tests.sh` → EXIT=0：**26 run / 0 fail / 0 skipped 全绿**（墙 6 + AuthTokenFilterIT 6 + 白名单单测 5 + IdentityMigrationIT 9）；脚本自检排除 `AbstractPostgresIT`、预期 2 个 IT 类全部实际执行 → [02](t2-evidence/02-t2-gate-full.txt)。
4. 首轮门控跑曾 6 处失败（4 处 500≠404、2 处客户端 I/O 异常、1 处 boolean 文本断言），三类根因与修复见下节——修复后复跑 1/2/3 全绿。

### 计划外决策与偏差记录

- **组件扫描扩根**（`LoopBaseApplication`）：T0 默认只扫 `com.loopbase.platform`；T2 首次向 kernel/channel 落 Spring bean，不扩扫描上下文无法启动。platform 是组合根（内核规格 §3），扫全根合法；ArchUnit 墙（kernel 不依赖上层）不受影响，墙测试 6/6 持续在跑。
- **过滤器仅拦 REQUEST 派发**（`WebConfig` 显式 `setDispatcherTypes`）：Boot 的 `/error` ERROR 派发不得再被过滤器改写成 401（否则放行后的 404 会被覆写）。
- **`GlobalExceptionHandler` 补 `NoResourceFoundException` → 404**：Spring 6.1 起无 handler 路径抛该异常，兜底 Exception handler 会吞成 500（首轮 IT 实测 404 全变 500）。
- **test-scope `httpclient5`**：JDK HttpURLConnection 对「带 Authorization 头的 POST 收到 401」触发重认证且流式不可重试直接抛 `HttpRetryException`（首轮 IT 实测）；Boot 自动探测 Apache HttpClient 5 接管 TestRestTemplate，401 正常返回。仅测试类路径，不入生产制品。
- **`AbstractPostgresIT.resetDatabase` 改 protected**：T2 IT 跨包（channel.shared）继承基类，包私有 @BeforeEach 跨包回调可见性不可靠；行为与 T1 完全一致（T1 同包不受影响，IdentityMigrationIT 9/9 复跑通过）。
- **PG17 boolean 文本**：`boolean::text` 输出 `true`/`false`（非旧版 `t`/`f`）；logout 留痕断言改用 `count(*)`。
- **renew 并发微秒窗口**（复审修复后已闭死，取代本条原「接受」决策）：`casExtend` 谓词并入完整有效性（身份状态 + kind 对应校验 + 双版本等值），`renew` 不再存在前置读校验——延展与有效性判定是同一条原子 UPDATE，无间隙。
- **TENANT 隔离落地口径**（复审修订）：T2 已验收部分 = role/tenant 双版本 + 状态校验（上表②）；**「跨租户参数拒绝」为 pending 验收项，不计入 T2 已验收**——T2 端点集（me/renew/logout）无目标租户参数可构造不一致请求，最小可运行探针不存在承载端点；待 T9/T11 出现带租户参数的真实业务端点时验收。

### 未执行项（按主开发者指令排除）

- 未做 Sol 复审、Terra 验收、Astra 里程碑复审；未勾计划 checkbox、未刷新 dashboard、未启动 T3。
- 白名单路径的端点本体（miniapp session/bind、PC login、admin bootstrap）属 T5/T6；登录确认六端点本体属 T6——T2 只立过滤器规则与白名单。
- 未 push、未合并远端；既有脏改动未触碰、未混入提交。

### 交接

T2 实现与两态验证完成，证据与进度记录在档；停止写入，交回产品经理进入串行复审流程（Sol → Terra → PM 同步）。

### 产品经理同步（2026-09-09）

- 已核对 `08f3872` 为 T2 独立提交（20 个文件），含实现、两态验证日志与本节记录；既有 specs、`AGENTS.md`、`CLAUDE.md`、`docs/BK/`、计划文件未混入。
- 已按提交证据勾选 T2 的四个计划步骤并在 WSL 刷新 dashboard。步骤完成仅表示证据齐全，T2 仍待 Sol 独立复审、Terra 最终验收及 M1 Astra 阶段审查，不构成放行或正式 GO。
- T2 实现者已停止写入；下一步为独立 Codex/Sol 复审，限定审查 `08f3872`、T2 契约及现有测试证据。

### 复审修复（2026-09-09，复审结论：待修复 P1×2 + P2×2）

复审对 `08f3872` 给出**待修复**结论（Standards 0 项、Spec/行为 4 项；复审者独立复跑 plain 26 total/11 run/15 skipped 与门控 26/26 全绿，反例数据与临时服务已清理）。按给定最小修复路径执行，**独立修复提交**，未混入工作树既有规格改动：

- **P1-1（D19 未校验小程序渠道）**：`pending/confirm/reject` 只拦了受限会话，未拦「其他形态」——`PLATFORM_ADMIN + PC + 全权`会话实测放行（404）。修复：`SessionView` 增加 `channel`；过滤器新增 `MINIAPP_FULL_SESSION_WHITELIST`（三端点常量穷举 + 单测），`channel=MINIAPP 且非受限`才放行，其余 403；D19「受限会话与其他形态拒绝」完整落地。回归：IT 补 PC 管理员会话访问三端点 403、小程序全权 TENANT 会话（select-tenant 形态）放行、六端点两专属白名单精确划分单测。
- **P1-2（历史角色行致 500）**：TENANT 校验的 `roleMapper.selectOne` 未限定 `status=ACTIVE`，而部分唯一索引允许同三元组 DISABLED 历史行 + 新 ACTIVE 行并存 → `TooManyResultsException` → me 500。修复：查询加 `ACTIVE` 谓词（版本比较保留——旧会话携带旧版本仍 401，新会话按新 ACTIVE 行 200）。回归：IT 新用例 `roleHistoryRowsDoNotBreakTenantValidation`（撤权留痕 + 重新授权两行并存：旧会话 401 非 500、新会话 200）。
- **P2-3（renew 的 CAS 不含完整有效性）**：`validateRow`（读）与 `casExtend`（写）分离，UPDATE 只查撤销/过期——两步之间身份合并/授权撤销/版本变化时失效会话仍被延展返回 200。修复：`casExtend` 谓词并入完整有效性（`EXISTS` 身份 ACTIVE + `CASE kind` 分支：PLATFORM_ADMIN 需 active grant、TENANT 需 active 角色 + 版本等值 + active 租户 + 版本等值、`ELSE false` fail-closed）；`renew` 删前置读校验，路径上唯一语句即该 CAS UPDATE——**延展与有效性判定是同一条原子 UPDATE，间隙结构性消除**（取代原「微秒窗口接受」决策）。回归：IT 失效子用例（撤销/版本/停用/授权撤销/MERGED）全部补「DB `expires_at` 不变」断言——修复后这些 401 仅由 CAS 谓词承载，谓词缺任一条件即测试失败。
- **P2-4（跨租户参数拒绝无证据）**：复审指出验收表②不能计为已覆盖。修订：该项明确标记 **pending，不计入 T2 已验收**——T2 端点集无目标租户参数，不存在可构造不一致请求的承载端点；待 T9/T11 带租户参数端点落地时验收（验收表②与计划外决策两处同步修订）。
- **修复验证**：plain `mvn test` 29 total = 13 run（墙 6 + 白名单单测 7，新增渠道门两用例）+ 16 skipped → [03](t2-evidence/03-t2-fix-plain-mvn.txt)；`./scripts/backend-pg-tests.sh` EXIT=0 **29/29 全绿**（墙 6 + AuthTokenFilterIT 7 + 白名单单测 7 + IdentityMigrationIT 9，脚本自检排除抽象基类、预期 2 个 IT 类全部实际执行）→ [04](t2-evidence/04-t2-fix-gate-full.txt)。
- **修复提交**：见 git log（T2 修复独立提交）。实现者随后再次停止写入。

### 复验修复（2026-09-09，复验：仍待修复 1 项 P2）

复验确认 P1-1/P1-2/P2-3 三项代码修复成立、P2-4 pending 口径正确、两态验证复跑一致；唯一遗留 P2：**CAS 失效分支测试未实际执行 CAS**——失效场景下 HTTP renew 被过滤器 401 截住，控制器与 `renew()` 不执行，「expires_at 不变」证明的是过滤器拦截而非 CAS 谓词拒绝（删除 casExtend 新增谓词测试仍会通过）；且租户停用分支缺不变断言。修复：

- 每个失效分支在 HTTP 401 断言之外，**直调 `sessionService.renew(sessionId)`**（修复后 renew 是纯 CAS，无前置校验路径），断言返回 `null` 且 DB `expires_at` 不变——六个谓词分支（撤销/角色版本/租户停用+版本/过期/grant 撤销/MERGED）逐一由直调断言独立钉死：删除 casExtend 对应谓词则该分支 `null` 断言失败。租户停用分支补齐缺失的不变断言。
- 修复验证：plain 29 total = 13 run + 16 skipped → [05](t2-evidence/05-t2-reverify-plain-mvn.txt)；门控 EXIT=0 29/29 全绿 → [06](t2-evidence/06-t2-reverify-gate-full.txt)。
- **修复提交**：见 git log（复验修复独立提交，仅测试文件 + 证据 + 本记录）。实现者随后再次停止写入。
- **提交事故与纠正（如实记录）**：首次复验修复提交曾把并行角色暂存未提交的 `docs/superpowers/plans/` 三文件一并带入——本人 `git add` 前未核对暂存区残留。发现后立即 `git reset --soft` 撤销该提交，`git restore --staged` 退出 plans 三文件（工作树内容未动），核对 `git diff --cached --stat` 后重新提交本任务 4 文件。同期并行改动（`.gitignore` 新增 AGENTS/CLAUDE 忽略规则、specs×2、`docs/BK/` 删除）均非本人所动、原样保留未提交。教训：提交前必须核对暂存区全量。

### Sol 独立复审归档（2026-09-09）

- 复审结论：**复验通过**；Standards 0、Spec / Evidence 0。详情见 [t2-sol-review.md](t2-sol-review.md)。
- 复审核对修复链 `09b5907 → d7eed75`、提交范围、CAS 六个失效谓词的直调证明，以及两态测试证据：plain Maven 29 total（13 run、16 skipped）；PG 门禁 29/29 全绿，两个具体 IT 实际执行。
- P1-1、P1-2、P2-3 均已关闭；P2-4 保持 pending，待 T9/T11 出现带租户参数的业务端点后验收，不计入 T2 已验收范围。
- 此结论仅放行 T2 修复复验；T2 仍待 Terra 最终验收，不构成 M1 放行或正式 GO。T3 未启动。

### Terra 最终验收归档（2026-09-09）

- 验收结论：**T2 通过**。详情见 [t2-terra-acceptance.md](t2-terra-acceptance.md)。
- WSL 独立复跑 plain Maven 为 29 total（13 实跑、16 按门控跳过）；PG 门禁 29/29 通过，两个具体 IT 均实际执行。
- D19 精确白名单、登录确认端点的渠道/受限双向限制、fail-closed 校验序、六类失效条件的单条 CAS、ACTIVE 角色查询及 SHA-256 token 存储均已验收。
- P2-4 跨租户参数拒绝保留为 T9/T11 的 pending，不计入 T2 已验收范围。T2 已放行；M1 尚未通过，未启动 T3，且不构成正式 GO。

## M1 / Task 3：身份与凭证内核服务（基座）（2026-09-09）

按主开发者交接指令执行（唯一写入者）；计划依据：身份切片计划 v3.1 T3 段、规格 §2 第二层 / §9 凭证不变量；HEAD 起点 `dec321f`，既有脏改动（`.gitignore`、specs×2、`docs/superpowers/plans/`）全程未触碰。

### 改动范围

| 文件 | 内容 |
|---|---|
| `backend/src/main/java/com/loopbase/kernel/identity/service/IdentityService.java` | `locateActiveByPhone(phone)`（`status <> 'MERGED'`，与 uk_identity_phone_active 同口径）；`locateOrCreateByPhone(phone)`（@Transactional：先定位 → 未命中插入 → 重查归一） |
| `backend/src/main/java/com/loopbase/kernel/identity/service/CredentialService.java` | `findActiveByIdentityAndApp(identityId, application)`、`findActiveByAppAndOpenid(application, openid)`——均限 `status = 'ACTIVE'`（两条 active 部分唯一索引各保证至多一行） |
| `backend/src/main/java/com/loopbase/kernel/identity/mapper/IdentityMapper.java` | 增 `insertActiveIgnoreConflict(phone)`：`INSERT … ON CONFLICT DO NOTHING`（见计划外决策） |
| `backend/src/main/java/com/loopbase/kernel/identity/mapper/WechatCredentialMapper.java` | 新建，纯 BaseMapper（@MapperScan 既有包内，无需改组合根） |
| `backend/src/test/java/com/loopbase/kernel/identity/IdentityCredentialServiceIT.java` | 门控 IT 四用例（下表）；同包继承 `AbstractPostgresIT`，组合根经 classes 显式指定 |
| `notes/t3-evidence/01–02` | 两态验证全量日志 |

### 验收要求逐项证据（用户交接指令逐条）

| # | 要求 | 结果 | 证据 |
|---|---|---|---|
| ① | 两个并发 `locateOrCreateByPhone` 返回同一 identity | IT `concurrentLocateOrCreateSamePhoneYieldsSingleIdentity`：CyclicBarrier 双线程同号并发 → 两结果 id 相等、`failures` 空（冲突未泄露给调用方）、该号 ACTIVE 行 count=1、事后 `locateActiveByPhone` 命中同一 id | [02](t3-evidence/02-t3-gate-full.txt) |
| ② | MERGED 手机号定位为空且重新建档成功 | IT `mergedPhoneNotLocatedAndRecreatedAsNewIdentity`：直插 MERGED 终态行（合并流本体 T12）→ `locateActiveByPhone` empty → `locateOrCreateByPhone` 新建（id ≠ 留痕行、status=ACTIVE、定位命中新行）→ 库内 MERGED 留痕 + 新 ACTIVE 两行并存 | [02](t3-evidence/02-t3-gate-full.txt) |
| ③ | 凭证查询只返回 active 行 | IT `credentialQueriesReturnOnlyActiveRows`：按（身份,应用）命中唯一 ACTIVE、跳过同身份同应用 UNBOUND 留痕、仅剩 UNBOUND 时 empty；按（应用,openid）UNBOUND openid 两处均 empty、MINIAPP openid 不被 OFFICE_ACCOUNT 口径命中 | [02](t3-evidence/02-t3-gate-full.txt) |
| 补 | （非指令项）冲突语句本身的确定性证据 | IT `insertIgnoreConflictReturnsZeroRowsOnExistingActivePhone`：同号 ACTIVE 已存在时 `insertActiveIgnoreConflict` 返回 0 行且不抛 23505——并发用例的线程交错不保证必走冲突路径，此用例把「冲突 → 静默 0 行」钉死 | [02](t3-evidence/02-t3-gate-full.txt) |

### 实际命令与结果（工作目录 WSL `/mnt/d/Project/LoopBase`）

1. 只读核验：`git log`（HEAD = `dec321f`）、`git status`（既有脏改动在档未触碰）、loopbase-pg healthy；AGENTS.md、协作规划、计划 T3 段、规格 §2/§9、进度记录均已读。
2. plain `mvn -f backend/pom.xml -ntp test` → EXIT=0：**33 total = 13 run（墙 6 + 白名单单测 7）+ 20 skipped（IdentityMigrationIT 9 + AuthTokenFilterIT 7 + IdentityCredentialServiceIT 4）**；跳过类证明以 surefire 报告为准 → [01](t3-evidence/01-t3-plain-mvn.txt)。
3. `./scripts/backend-pg-tests.sh` → EXIT=0：**33 run / 0 fail / 0 skipped 全绿**（预期 3 个 IT 类全部实际执行，合并 Tests run = 33）→ [02](t3-evidence/02-t3-gate-full.txt)。
4. 首轮门控曾失败 1 处（测试自身断言笔误：`SELECT status` 列误比 `["1","2"]`，实际 `["MERGED","ACTIVE"]`——被测行为本身正确），修正后终态全绿。

### 计划外决策与偏差记录

- **冲突处理机制 = `ON CONFLICT DO NOTHING`，非「捕获 DuplicateKeyException 后重查」**：计划 T3 事务边界原文「索引冲突 → 单事务内重查并入（不报错给用户）」。PG 事务内语句一旦出错即中止（须 SAVEPOINT / Spring NESTED 才能捕获后继续），「先插入、捕获异常、同事务重查」在 PG 上不能直接成立。`ON CONFLICT DO NOTHING` 让冲突根本不成为错误——事务保持健康，同事务重查自然可行；可观察语义与计划一致：部分唯一索引承载并发、同一事务重查并入、不向调用方泄露冲突。无 SAVEPOINT 复杂度，是 PG 上的更简实现。
- **`locateOrCreateByPhone` 先定位后插入**：已有身份走纯读路径（无写放大）；未命中才插入。并发交错下任何路径收敛到同一身份（①③证据 + 补充用例钉死冲突分支）。
- **`selectOne` 安全性依赖部分唯一索引**：`locateActiveByPhone` 与两条凭证查询的谓词各与一条 active 部分唯一索引同口径（至多一行），与 T2 role 查询同一 reliance 模式。
- **MERGED 终态行直插**：合并流本体是 T12，本任务 IT 以直插终态行验证定位/建档口径（计划 T3 验收原文即此口径，不涉合并过程语义）。

### 未执行项（按主开发者指令与计划排除）

- 未做绑定流（T5 会话端点 / 步骤⑦凭证写入）、PC 登录（T6）、控制器、fake 微信适配器、管理员授权（T4）、解绑（T14）——`CredentialService` 仅查询部分。
- 未做 Sol 复审、Terra 验收、Astra 里程碑复审；未勾计划 checkbox、未刷新 dashboard、未启动 T4。
- 未 push、未合并远端；既有脏改动未触碰、未混入提交。

### 交接

T3 实现与两态验证完成，证据与进度记录在档；停止写入，交回产品经理进入串行复审流程（Sol → Terra → PM 同步）。

### 产品经理同步（2026-09-09）

- 已核对 `7455948` 为 T3 独立提交（8 个文件），含最小实现、IT、两态验证日志与本节记录；既有 `.gitignore`、specs 与计划文件未混入。
- 已按提交证据勾选 T3 的三个计划步骤并在 WSL 刷新 dashboard。步骤完成仅表示证据齐全，T3 仍待 Sol 独立复审、Terra 最终验收及 M1 Astra 阶段审查，不构成放行或正式 GO。
- T3 实现者已停止写入；下一步为独立 Codex/Sol 复审，限定审查 `7455948`、T3 契约与现有测试证据。

### Sol 独立复审归档（2026-09-09）

- 复审结论：**通过**；Standards 0、Spec 0，无需修复。详情见 [t3-sol-review.md](t3-sol-review.md)。
- 手机号定位、`ON CONFLICT DO NOTHING` 后同事务重查、MERGED 号码释放重建及 active 凭证查询均符合 T3 契约；双线程测试与确定性 0-row 冲突测试共同覆盖并发分支。
- 独立验证：plain Maven 33 个测试、0 失败、20 门控跳过；PG 门禁 33/33 通过，3 个具体 IT 类均实际执行。
- 此结论不替代 Terra 最终验收、M1 Astra 审查或正式 GO。T3 仍未放行，未启动 T4。

### Terra 最终验收归档（2026-09-09）

- 验收结论：**T3 通过**。详情见 [t3-terra-acceptance.md](t3-terra-acceptance.md)。
- 身份并发经 PostgreSQL `ON CONFLICT` 后重查收敛为一个 ACTIVE 身份；MERGED 历史不阻塞新 ACTIVE 身份；凭据查询正确限定应用、身份 ACTIVE 和绑定状态。
- WSL 实测：plain Maven 33 项通过（20 项门控跳过）；PG 门禁 33/33、0 失败、0 跳过，3 个具体 IT 均执行。
- T3 已技术放行；M1 与后续任务仍未放行，不构成正式 GO，未启动 T4。

## M1 / Task 4：管理员授权域与管理守卫（2026-09-09）

按主开发者交接指令执行（唯一写入者）；计划依据：身份切片计划 v3.1 T4 段、规格 §8 ② v5–v8 冻结项 / §8 v9 单一权威源 / §4a 平台级第 3 项 / §10 断言组；HEAD 起点 `fd0814b`，既有脏改动（`.gitignore`、specs×2、`docs/superpowers/plans/`）全程未触碰。

### 改动范围

| 文件 | 内容 |
|---|---|
| `kernel/identity/domain/AdminAuditOpCode.java` | op_code 枚举基座：ADMIN_BOOTSTRAP / ADMIN_GRANT / ADMIN_REVOKE |
| `kernel/identity/domain/AdminAudit.java` | `affectedTenantIds` 补 `@TableField(typeHandler = LongArrayTypeHandler)` + `autoResultMap`（T1 骨架注释预示的落地点） |
| `kernel/identity/mapper/LongArrayTypeHandler.java` | PG `bigint[]` ↔ `Long[]`（受影响租户清单写入载体） |
| `kernel/identity/mapper/AdminAuditMapper.java` | 新建，纯 BaseMapper（append-only 纪律在服务层） |
| `kernel/identity/mapper/PlatformAdminGrantMapper.java` | 增 `advisoryXactLock(key)`：`SELECT count(*) FROM (SELECT pg_advisory_xact_lock(?)) locked`（返回 void 列无法映射，count 包裹，见计划外决策） |
| `kernel/identity/service/AdminGrantException.java` | 授权域拒绝（内核不耦合 HTTP；通道层统一翻译 409） |
| `kernel/identity/service/AdminAuditService.java` | append-only 基座：只 INSERT、无 UPDATE/DELETE 入口；平台级必带受影响租户清单 |
| `kernel/identity/service/PlatformAdminGrantService.java` | bootstrap（锁内表空检查+写入，授予人 = SYSTEM_BOOTSTRAP）、grant（locateOrCreate 物化/复用 + DuplicateKeyException→409）、revoke（锁内 active 计数>1 + 置 REVOKED + 同事务撤该身份 PLATFORM/PLATFORM_ADMIN 会话）、hasActiveGrant（守卫/会话共用权威源） |
| `channel/shared/AdminGuard.java` | `/api/admin/*` 守卫：仅 PLATFORM_ADMIN kind + active grant 动态成立；bootstrap 例外（D19 白名单）；role 行不构成任何权限（v9） |
| `channel/admin/AdminIdentityController.java` | POST /api/admin/bootstrap（免会话）、POST /api/admin/grants {phone}、POST /api/admin/grants/{id}/revoke；AdminGrantException→409、缺 phone→400 |
| `platform/WebConfig.java` | 注册 AdminGuard（`/api/admin/*`、order = HIGHEST_PRECEDENCE+1 即 AuthTokenFilter 之后、仅 REQUEST 派发） |
| `channel/shared/GlobalExceptionHandler.java` | 兜底 500 补服务端日志（全栈只进日志、响应仍只回概要——修正静默吞异常，见计划外决策） |
| `backend/src/test/.../AuthTokenFilterIT.java` | T2 白名单用例的一处断言更新（见计划外决策，白名单语义不变） |
| `backend/src/test/.../AdminGrantIT.java` | 门控 IT 七用例（下表）；RANDOM_PORT 真实 HTTP 栈 + 守卫直调用例 |
| `scripts/bootstrap-admin.sh` | bootstrap 脚本（curl POST，LOOPBASE_BASE_URL 可覆盖，默认 8090） |
| `notes/t4-evidence/01–02` | 两态验证全量日志 |

### 验收要求逐项证据（用户交接指令 / 计划 T4 验收，全在 AdminGrantIT）

| # | 要求 | 结果 | 证据 |
|---|---|---|---|
| ① | 首 bootstrap | `bootstrapFirstAdminCreatesGrantOnlyAndAudits`：200；唯一 grant = 被授予人（配置手机号身份）+ ACTIVE + grantor_kind=SYSTEM_BOOTSTRAP + grantor_identity_id NULL（表示空间分离）；审计 ADMIN_BOOTSTRAP / operator=SYSTEM_BOOTSTRAP（无自然 id）/ PLATFORM / 目标=被授予人 | [02](t4-evidence/02-t4-gate-full.txt) |
| ② | 重复拒绝 | `bootstrapRejectedPermanentlyOnceAnyGrantRowExists`：表非空再 bootstrap → 409；唯一 grant 直插 SQL 置 REVOKED（零在位）后仍 409——消费条件是「表空」而非「无 active」，永久性成立 | [02](t4-evidence/02-t4-gate-full.txt) |
| ③ | 并发 bootstrap 至多一个成功 | `concurrentBootstrapAtMostOneSucceeds`：CyclicBarrier 双线程 → 恰一 200 + 一 409、grant count=1、同号身份归一 | [02](t4-evidence/02-t4-gate-full.txt) |
| ④ | 最后一名拒绝撤销 | `revokeLastActiveAdminRejectedAndSessionsRevokedInSameTx`：A 停用 B → 200 + B 会话同事务撤销（me 401、session 行 revoked 留痕）+ ADMIN_REVOKE 审计（操作人=A、目标=B）；A 停用自己（最后一名）→ 409、A 保持 ACTIVE | [02](t4-evidence/02-t4-gate-full.txt) |
| ⑤ | 两名并发互停至多一个提交 | `concurrentMutualRevokeAtMostOneCommits`：A↔B 互撤并发 → 恰一 200、败笔 ∈ {401 同事务会话已撤, 409 在位计数不足}、终态恰一 active + 两行留痕（无删除） | [02](t4-evidence/02-t4-gate-full.txt) |
| ⑥ | bootstrap 不造 role | ①用例内断言 `SELECT count(*) FROM role` = 0 | [02](t4-evidence/02-t4-gate-full.txt) |
| ⑦ | 伪造管理员 role 无权限 | `forgedAdminRoleGrantsNoAdminAccess`：OWNER role 行 + 全权 PLATFORM 会话 → 403；TENANT 会话 → 403；无会话 → 过滤器 401；守卫直调（绕过过滤器）PLATFORM_ADMIN 形态 + 无 active grant → 403 且不达下游，真管理员形态放行 | [02](t4-evidence/02-t4-gate-full.txt) |
| ⑧ | grant 审计受影响租户清单 | `grantAuditRecordsAffectedTenants`：C 预置两租户角色（OWNER+MEMBER）→ A 授予 C → 审计 `PLATFORM\|ADMIN_GRANT\|A\|C\|{1,2}`（平台范围 + 全部角色所在租户）；授予复用既有身份；重复授予同一身份 → 409（uk_grant_grantee_active 冲突翻译） | [02](t4-evidence/02-t4-gate-full.txt) |

### 实际命令与结果（工作目录 WSL `/mnt/d/Project/LoopBase`）

1. 只读核验：`git log`（HEAD = `fd0814b`）、`git status`（既有脏改动在档未触碰）、loopbase-pg healthy；AGENTS.md、协作规划、计划 T4 段、规格 §4a/§8/§10、进度记录均已读。
2. plain `mvn -f backend/pom.xml -ntp test` → EXIT=0：**40 total = 13 run + 27 skipped（+7 = AdminGrantIT）**；跳过类证明以 surefire 报告为准 → [01](t4-evidence/01-t4-plain-mvn.txt)。
3. `./scripts/backend-pg-tests.sh` → EXIT=0：**40/40 全绿（预期 4 个 IT 类全部实际执行，合并 Tests run = 40）** → [02](t4-evidence/02-t4-gate-full.txt)。
4. 开发途中两轮失败（详见计划外决策③④）：首轮门控 AdminGrantIT 7/7 全 500——advisory lock void 列映射缺陷，经一次性诊断测试（已删）定位后 count(*) 包裹修正；次轮 T2 白名单用例一处断言随 T4 端点落地过时（404→非 401），修正后终态全绿。

### 计划外决策与偏差记录

- **advisory lock 语句形态**：`pg_advisory_xact_lock` 返回 PG void 列，MyBatis 无法把 void 映射为方法返回类型（`No constructor found in void`，服务端全 500）。改为 `SELECT count(*) FROM (SELECT pg_advisory_xact_lock(?)) locked`（恒 1 的 bigint）——锁语义不变，仅返回值可映射。
- **撤销会话范围**：revoke 同事务撤销该身份 `kind IN (PLATFORM, PLATFORM_ADMIN)` 的全部未撤销会话（含受限管理员会话）；TENANT 会话是商户角色载体、不随 grant 停用——SPEC/计划未细言，此为最小忠实口径（grant 只授予平台管理权）。
- **`GlobalExceptionHandler` 补服务端日志**：T2 实现静默吞异常（响应 500 但无任何日志），本次诊断被迫写一次性测试才拿到栈。补 `log.error` 全栈（响应仍只回概要）——T2 代码的一处运维缺陷修正，行为面（HTTP 响应）不变。
- **T2 白名单用例断言更新**（`AuthTokenFilterIT.whitelistExactMatchAndMethodVariants`）：原断言「POST /api/admin/bootstrap 无 handler → 404」的前提随 T4 端点落地消失（该测试上下文未配置手机号 → handler 返回 409）。改为断言**非 401**——白名单语义（过滤器放行、不经会话校验）不变，409 同时证明 AdminGuard 对 bootstrap 的例外放行；bootstrap handler 行为由 AdminGrantIT 覆盖。该更新属 T4 端点落地的必然联动，非白名单语义变更。
- **受影响租户清单口径**：目标身份**全部** role 行（含停用留痕行）的所在租户去重升序——§4a「全部商户角色关系所在租户」的字面忠实；清单是爆炸半径记录，超集无害。
- **bootstrap 审计的 operator**：operator_kind=SYSTEM_BOOTSTRAP、operator_identity_id=NULL（ck_grant_grantor 同构的表示空间分离）。
- **重复授予收口**：grant 捕获 `DuplicateKeyException`（uk_grant_grantee_active 冲突）翻译为 409——PG 事务内该语句后无后续写（直接抛出回滚），且冲突 ⇒ 身份既有 ⇒ locateOrCreate 未新建身份，回滚零损失。

### 未执行项（按主开发者指令与计划排除）

- 未做 T5+（小程序会话/绑定流、PC 登录确认、租户级管理操作、审计查询端点）；租户级操作（开/停租户、角色裁决）与平台级合并/换绑裁决不在本任务。
- 管理员授权的授予人撤销自身（自停）未单独设用例——服务层无禁止（两名在位时 A 停 A 合法），已由互停用例的对称性覆盖同一锁路径。
- 未做 Sol 复审、Terra 验收、Astra 里程碑复审；未勾计划 checkbox、未刷新 dashboard、未启动 T5。
- 未 push、未合并远端；既有脏改动未触碰、未混入提交。

### 交接

T4 实现与两态验证完成，证据与进度记录在档；停止写入，交回产品经理进入串行复审流程（Sol → Terra → PM 同步）。

### 产品经理同步（2026-09-09）

- 已核对 `d2e7dd9` 为 T4 独立提交（18 个文件），含实现、IT、两态验证日志与本节记录；既有 `.gitignore`、specs 与计划文件未混入。
- 已按提交证据勾选 T4 的五个计划步骤并在 WSL 刷新 dashboard。步骤完成仅表示证据齐全，T4 仍待 Sol 独立复审、Terra 最终验收及 M1 Astra 阶段审查，不构成放行或正式 GO。
- T4 实现者已停止写入；下一步为独立 Codex/Sol 复审，限定审查 `d2e7dd9`、T4 契约与现有测试证据。

### Sol 复审修复（2026-09-10）

复审结论「待修复」：Spec P1 ×1 + Standards P2 ×2（`0938fcf` 确认为 PM 证据同步、无代码改动）。修复以复审给出的最小闭合点为准，HEAD 起点 `0938fcf`。

- **[Spec P1] 操作人 active grant 校验 TOCTOU**：AdminGuard 在服务事务外校验操作人——Guard 放行后操作人被停用并提交时，在途 `grant()`/`revoke()` 仍可变更。修复：`grant()` 事务首句加入 `pg_advisory_xact_lock(920501)`（与 bootstrap/revoke 同域串行化）；`grant()` 与 `revoke()` 在锁内、任何变更之前经 `requireActiveOperator`（新私有方法，复用 `hasActiveGrant`）重校验操作人在位，失效即抛 `AdminGrantException("操作人管理授权已失效")`（通道层统一 409）。自停语义不变——校验先于变更，操作人自身 grant 此刻仍 ACTIVE。操作人校验置于 `locateOrCreateByPhone` 之前，被授予身份零半途副作用。
- **[Standards P2-①] bootstrap 脚本 HTTP 失败退出 0**：`scripts/bootstrap-admin.sh` curl 加 `--fail-with-body`（本地 501 一次性服务实测退出码 22、响应体仍打印，修复前同场景退出 0）；git mode `git update-index --chmod=+x` 由 100644 修正为 100755（DrvFs chmod 不改 git 记录的 mode）。
- **[Standards P2-②] 无效请求体统一 500**：`GlobalExceptionHandler` 增 `HttpMessageNotReadableException`（空/畸形 JSON，进 controller 方法前抛出）与 `MethodArgumentTypeMismatchException`（非数字 `{id}`）→ 400 处理器；`AdminIdentityController.grant` 删除无效的 `request == null` 死代码（该检查接不住进方法前的异常），保留 phone 非空语义校验。
- **回归用例**（AdminGrantIT，9 = 7 + 2）：`revokedOperatorRejectedInsideGrantDomainLock`——A/B/C 三名在位，SQL 置 B 的 grant REVOKED（模拟「B 已过 Guard、A 停用 B 并提交」，A/C 两名在位使计数检查本可通过），服务层直调断言 B 的在途授予与停用均抛 AdminGrantException且无半途副作用（D 不建档、A/C 保持在位）——确定性覆盖 TOCTOU 闭合点，无需插桩暂停 HTTP 线程；`invalidClientInputTranslatedTo400Not500`——空请求体、畸形 JSON（显式 Content-Type: application/json）、非数字 `{id}` 均断言 400 不落 500。
- **两态验证**：plain `mvn -f backend/pom.xml -ntp test` → EXIT=0：42 total = 13 run + 29 skipped（AdminGrantIT 9 全跳过）→ [03](t4-evidence/03-t4-fix-plain-mvn.txt)；`./scripts/backend-pg-tests.sh` → EXIT=0：**42/42 全绿，预期 4 个 IT 类全部实际执行**（AdminGrantIT 9/9，surefire XML 用例名单含两个新用例核对一致）→ [04](t4-evidence/04-t4-fix-gate-full.txt)；脚本退出码验证 → [05](t4-evidence/05-t4-fix-script-fail-with-body.txt)。
- **既有用例影响核对**：互停用例败笔断言 ∈ {401, 409} 不变——新增操作人重校验后败笔仍收口为 409（原为在位计数 409，现为操作人重校验 409，两形态均在断言集合内）；最后一名拒绝用例的 A 自停路径经操作人校验（仍 ACTIVE）后由计数检查拒绝，语义不变；其余 6 用例不涉操作人失效路径，门控实测全绿。
- 提交范围：仅复审修复代码（服务、控制器、异常处理器、脚本）、AdminGrantIT 回归用例、证据 03–05 与本节；既有 `.gitignore`、specs×2、`docs/superpowers/plans/` 未触碰、未混入；不 push、不合并；停止写入，交回 Sol 复验。

### Sol 独立复审归档（2026-09-10）

- 复审结论：**复验通过**；Standards 0、Spec 0。详情见 [t4-sol-review.md](t4-sol-review.md)。
- `d15be8f` 将 grant/revoke 的 advisory lock 与锁内操作人 active grant 重校验放在任何变更之前，闭合授权域 TOCTOU；空/畸形 JSON 与非法路径参数均返回 400，bootstrap 脚本 HTTP 失败保留响应体并以 exit 22 失败。
- 独立验证：plain Maven 42 total（13 run、29 skipped）；PG 门禁 42/42，4 个具体 IT 均实际执行；AdminGrantIT 9/9 含两条新增回归。
- 此结论仅放行 T4 修复复验；T4 仍待 Terra 最终验收，M1 未完成，不构成正式 GO，未启动 T5。

### Terra 最终验收归档（2026-09-10）

- 验收结论：**T4 通过**。详情见 [t4-terra-acceptance.md](t4-terra-acceptance.md)。
- bootstrap 表空永久消费条件、SYSTEM_BOOTSTRAP 表示空间、grant-domain 锁内操作人重校验、最后一名与互停保护、动态 AdminGuard、平台审计与受影响租户清单均已验收。
- WSL PG 门禁 42/42，0 failure/error/skipped；4 个具体 IT 均实际执行，AdminGrantIT 9/9。无效 body/路径参数返回 400，bootstrap 脚本可执行且 HTTP 失败保留响应体。
- T4 已技术放行；M1 与后续任务仍未放行，不构成正式 GO，未启动 T5。

## M1 / Task 5：小程序会话与绑定流（v1 子集）（2026-09-10）

按主开发者交接指令执行（唯一写入者）；计划依据：身份切片计划 v3.1 T5 段、规格 §3/§3a/§5（D6 分类序）/§6.1（邀请消费）/§6.4（绑定事务伪代码）/D2（会话签发规则）/D8（PlatformAlerts）/§9（部分唯一索引）；HEAD 起点 `5fd4069`，既有脏改动（`.gitignore`、specs×2、`docs/superpowers/plans/`）全程未触碰。

### 改动范围

| 文件 | 内容 |
|---|---|
| `kernel/identity/port/MiniappSessionExchange.java` | 端口：`record Session(openid, unionid)` + `exchange(code)`（内核只认端口，微信实现住通道层） |
| `kernel/identity/port/MiniappExchangeException.java` | code2session 失败（内核不耦合 HTTP；通道层统一翻译 401） |
| `channel/wechat/FakeMiniappSessionExchange.java` | 假交换器（`loopbase.wechat.mode=fake` 默认）：`dev:openid:xxx` 透出 openid=xxx（IT 精确指认身份），其余固定 `dev-openid-default`（同一微信反复登录语义） |
| `channel/wechat/WeChatMiniappSessionExchange.java` | 真实 code2session 适配器骨架（`mode=real`）：RestClient GET jscode2session、errcode≠0 / openid 缺失 → MiniappExchangeException；appid/secret 经 `@Value` 环境变量注入（真实验证留 T16） |
| `application.yml` | `loopbase.wechat.appid/secret` 空占位（真实凭证纪律：密钥不入仓库） |
| `kernel/identity/mapper/IdentityMapper.java` | 增 `lockStatusById`：`SELECT status … FOR UPDATE`（身份行锁协议 v3.1；String 返回——行不存在返回 null 即合并删行语义，见计划外决策②） |
| `kernel/identity/mapper/InvitationMapper.java` | 新建，纯 BaseMapper（消费逻辑在服务层） |
| `kernel/identity/service/UnboundException.java` | 未绑定（会话路径）；通道层 403 UNBOUND |
| `kernel/identity/service/BindingRejectedException.java` | 分类拒绝：携带 Reason（OPENID_CONFLICT/REPLACE/ADD/MERGED_IDENTITY，仅日志/测试）+ 对外统一文案「绑定未完成，请联系平台管理员」 |
| `kernel/identity/service/InvitationService.java` | 消费部分（发放端点 T8）：`consumePendingFor(identityId, phone)`——§6.1 三态：无 active 同角色 → 物化新 ACTIVE role + CONSUMED；有 active 同角色 → 幂等仅 CONSUMED；active 异角色商户（老板/前台互斥）→ INVALIDATED(ROLE_CONFLICT) 绑定继续；DISABLED 永不复活 |
| `kernel/identity/service/PlatformAlerts.java` | D8 告警：`LoggerFactory.getLogger("PlatformAlerts")` WARN 结构化日志行（first_bind_completed / bind_rejected）；无 SMS / 无外部渠道（ArchitectureWallTest 无 SMS 结构断言已在套件） |
| `kernel/identity/service/BindingService.java` | 核心：`loginByCode`（exchange → (MINIAPP,openid) 查凭证 → 空则 UNBOUND → 锁行重验非 MERGED → 消费 PENDING 邀请（D5②）→ 签发）；`bindByCodeAndPhone`（§6.4 全序：exchange 冻结 openid → locateOrCreateByPhone → 锁行重验 → classify → 拒绝/消费 → 写凭证 + 签发）；`classify` 纯静态函数（可单测）；FIRST_BIND 凭证插入捕获 DuplicateKeyException → 分类拒绝（并发收口）；`merchantsOf` active 角色×租户概要 |
| `channel/auth/MiniappAuthController.java` | POST /api/auth/miniapp/session {code}、POST /api/auth/miniapp/bind {code, phone}；错误面：UNBOUND→403、分类拒绝→400 统一文案、置换失败→401、blank 字段→400；FIRST_BIND 事务提交后（服务返回）调 PlatformAlerts |
| `backend/src/test/.../AuthTokenFilterIT.java` | T2 白名单用例断言更新（miniapp 两端点随 T5 落地，同 T4 对 bootstrap 的既有处理模式，白名单语义不变，见计划外决策①） |
| `backend/src/test/.../BindingServiceClassifyTest.java` | classify 纯函数单测 6 用例（无 PG 也跑）：全分支 + MERGED 优先序 + null status（行不存在）防御 |
| `backend/src/test/.../MiniappAuthIT.java` | 门控 IT 12 用例（下表）；RANDOM_PORT 真实 HTTP 栈 + Logback ListAppender 断言告警行 |
| `notes/t5-evidence/01–02` | 两态验证全量日志 |

### 验收要求逐项证据（用户交接指令 / 计划 T5 验收，MiniappAuthIT 12 用例 + classify 单测 6）

| # | 要求 | 结果 | 证据 |
|---|---|---|---|
| ① | 基础绑定 | `firstBindThenSessionAndUnboundGuide`：FIRST_BIND 200（kind=PLATFORM、restricted=false、token 签发、merchants 空）；凭证落库 MINIAPP\|openid\|ACTIVE；恰一笔 PLATFORM/MINIAPP 会话 | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ② | 未绑定 403 UNBOUND | 同①用例：未绑定微信先打 session → 403 `{error:"UNBOUND"}` 引导绑定流 | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ③ | 认领边界（预授予 grant） | `claimingPrestinedGrantYieldsPlatformAdmin`：无凭证身份预授予 grant → 首次填写该手机号的微信认领 → bind 200 且 kind=**PLATFORM_ADMIN**（复用既有身份，不新建） | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ④ | 认领边界（预授予角色）+ 角色在位仍先 PLATFORM | `claimingPrestinedOwnerRoleYieldsPlatformSessionWithMerchant`：预授予 OWNER 角色 → 认领 bind 200 但 kind=**PLATFORM**（D2：TENANT 只能经 select-tenant，T9）、merchants 含认领租户与角色 | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ⑤ | grant 优先 PLATFORM_ADMIN | `grantTakesPrecedenceOverRolesForSessionKind`：OWNER 角色 + active grant 并存 → bind/session 均 PLATFORM_ADMIN 且 merchants 照常返回 | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ⑥ | NO_CHANGE 不带手机号 | ①用例后半 + `invitationConsumptionThreeStates` ②：bind 同 openid 同手机号 / session 端点（无 phone 字段）→ 200 凭证零变化（count 不变、openid 不重写）、重登不触发新告警 | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ⑦ | REPLACE 拒绝 | `replaceRejectedWithNoCredentialChange`：新 openid 声明已绑定手机号 → 400 统一文案；原凭证原样、新 openid 不落库、不签发会话（会话数不变） | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ⑧ | OPENID_CONFLICT 拒绝 | `openidConflictSameShapeAsReplace`：openid 属他身份 + 新手机号 → 400 与 REPLACE **同响应形态**（不泄露类别）；冲突身份不建档（回滚）、openid 仍属原身份 | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ⑨ | 并发：同 openid 两身份 | `concurrentSameOpenidTwoPhonesExactlyOneCommits`：两手机号并发认领同一 openid → 恰一 200、败笔 ∈ {400, 409}；(应用, openid) active 唯一恰一行；胜者恰一笔会话；**败者事务整体回滚（含建档）**，无半绑定 | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ⑩ | 并发：同身份两 openid | `concurrentSamePhoneTwoOpenidsExactlyOneCommits`：同手机号两 openid 并发 → 建档归一（T3 语义）→ 恰一 200、败笔 ∈ {400, 409}（锁内分类见对方凭证 → REPLACE）、归一身份恰一条 active 凭证；`concurrentSameIdentityTwoOpenidsExactlyOneCredential` 确定性补版（先绑后第二条 → REPLACE） | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ⑪ | MERGED 防御 | `BindingServiceClassifyTest.mergedIdentityTakesPrecedence`：MERGED / null status（行不存在）即使凭证形态满足他分支仍先拒；IT `mergedIdentityRejectedByServiceDefense`：MERGED 身份既有凭证 → session 403、零会话签发 | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ⑫ | 邀请消费三态（§6.1） | `invitationConsumptionThreeStates`：①FIRST_BIND 按声明手机号物化 FRONTDESK 角色 + CONSUMED（消费人 = 认领身份）+ merchants 含新租户；②重登（NO_CHANGE）按身份手机号消费新 PENDING 邀请 → 幂等不新增角色行（D5②重新入职路径）；③老板在位 + 前台邀请 → INVALIDATED(ROLE_CONFLICT)、前台角色不产生、**绑定继续**（会话照常签发） | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ⑬ | 告警落账与无 SMS | ①用例 Logback ListAppender：FIRST_BIND 恰一条 WARN `event=first_bind_completed identityId=… phone=… openid=…`；重登零告警；无 SMS 由 ArchitectureWallTest 无 SMS 结构断言承载（6/6 在套件内全绿） | [02](t5-evidence/02-t5-backend-pg-tests.txt) |
| ⑭ | 输入面 | `blankFieldsAndMalformedBodyRejected`：blank code / blank phone → 400；畸形 JSON → 400（GlobalExceptionHandler，不落 500） | [02](t5-evidence/02-t5-backend-pg-tests.txt) |

### 实际命令与结果（工作目录 WSL `/mnt/d/Project/LoopBase`）

1. 只读核验：`git log`（HEAD = `5fd4069`）、`git status`（既有脏改动在档未触碰）；AGENTS.md、协作规划、计划 T5 段 + §4.1/§5/§6/§7、规格 §3/§3a/§4/§5/§6/§9/§10、进度记录、既有代码（SessionService/IdentityService/CredentialService/PlatformAdminGrantService/AuthTokenFilter/域类/V1 DDL）均已读。
2. plain `mvn -f backend/pom.xml -ntp test` → EXIT=0：**60 total = 19 run + 41 skipped（基线 42=13 run+29 skipped 之上新增：classify 单测 6 跑、MiniappAuthIT 12 跳过待门控）** → [01](t5-evidence/01-t5-plain-mvn-test.txt)。
3. `./scripts/backend-pg-tests.sh` → EXIT=0：**60/60 全绿（0 skipped），预期 5 个 IT 类全部实际执行**（IdentityMigration 9、IdentityCredentialService 4、AdminGrant 9、AuthTokenFilter 7、MiniappAuth 12；surefire XML 用例名单核对一致）→ [02](t5-evidence/02-t5-backend-pg-tests.txt)。
4. 开发途中三轮修正（见计划外决策）：classify null-status 防御缺口与 openid 属本身份分支（单测首跑暴露）；IT JOIN 列名歧义；T2 白名单用例两处断言随端点落地过时（404→非 401，同 T4 既有模式）。

### 计划外决策与偏差记录

- **① T2 白名单用例断言更新**（`AuthTokenFilterIT.whitelistExactMatchAndMethodVariants`）：原断言「POST /api/auth/miniapp/session、/bind 无 handler → 404」的前提随 T5 端点落地消失（空请求体到达 handler → 400）。改为断言**非 401**——与 T4 对 `/api/admin/bootstrap` 的既有处理完全同款（白名单语义 = 过滤器放行，非 401 即证明）；handler 行为由 MiniappAuthIT 覆盖。白名单本身（AuthTokenFilter / 白名单单测）零改动。
- **② classify 对 null status（行不存在）的防御**：首版仅 `equals(MERGED)` 判定——行不存在（T15 合并删行语义，lockStatusById 返回 null）会漏到 FIRST_BIND。改为「非 ACTIVE 即 MERGED_IDENTITY 拒绝」：MERGED 或行不存在均拒（classify 单测覆盖）。v1 手机号路径两者均结构性不可达（locate 口径排除 MERGED、事务内行不可能消失），防御性拒绝无副作用。
- **③ classify openid 属本身份分支**：owner（(MINIAPP, openid) active 凭证）属本身份而 identityMiniapp 查询为空时，首版落 REPLACE。语义上 openid 既是本身份 active 凭证即重登（NO_CHANGE）——两查询同事务内必一致，此分支为防御性收口（单测覆盖）。
- **④ 并发冲突的 Reason 归类**：FIRST_BIND 凭证插入捕获 DuplicateKeyException（两个 active 部分唯一索引均可触发）统一翻译为 OPENID_CONFLICT 类别的 BindingRejectedException（detail「并发绑定冲突，一笔已成功」）——对外文案与 HTTP 形态与其他拒绝一致，Reason 仅日志/测试用；uk_credential_identity_app_active 触发时归类为 OPENID_CONFLICT 在命名上不精确，但对外零差异且 IT 断言只认统一形态。
- **⑤ bind_rejected 告警不落 openid**：控制器 catch 块调 PlatformAlerts.bindRejected 时 openid 以 `<openid-withheld>` 占位——BindingRejectedException 不携带 openid（服务层 detail 含 identityId/openid 但仅服务端日志），控制器侧最小改动不回查。first_bind_completed 告警全要素（identityId/phone/openid）经 BindingResult 携带。
- **⑥ 邀请消费按手机号多租户循环**：consumePendingFor 拉取该手机号全部 PENDING 邀请逐条消费——(租户, 手机号) 部分唯一索引保证每租户至多一条，同一手机号可在多租户各持一条 PENDING，逐条消费语义与 §6.1 一致。
- **⑦ merchants 概要口径**：active 角色 × active 租户、按 tenantId 升序、含租户名（T5 最小实现；T9 select-tenant 细化）。DISABLED 角色 / 非 active 租户不出现。
- **⑧ Fake 交换器 code 形态**：`dev:openid:xxx` 前缀透出（IT 精确指认身份），其余 code 一律 `dev-openid-default`——「同一微信反复登录」的开发语义；真实微信会话同一 openid 恒定，形态对齐。

### 未执行项（按主开发者指令与计划排除）

- 未做 select-tenant（T9）、PC 登录（T6）、页面、租户级管理操作、邀请发放端点（T8——IT 以 SQL 直造 PENDING 行构造消费场景）；真实微信联调（T16——real 适配器仅代码落位与 mode 切换）。
- 短信 / 验证码 / 人工核身 / 额外认证通道：明确不做（手机号仅声明，§3a）；ArchitectureWallTest 无 SMS 结构断言保持在套件。
- 未做 Sol 复审、Terra 验收、PM 同步、Astra 里程碑复审；未勾计划 checkbox、未刷新 dashboard、未启动 T6。
- 未 push、未合并远端；既有脏改动未触碰、未混入提交。

### 交接

T5 实现与两态验证完成，证据与进度记录在档；停止写入，交回产品经理进入串行复审流程（Sol → Terra → PM 同步）。

### 产品经理同步（2026-09-10）

- 已核对 `6a3ae0e` 为 T5 独立提交（19 个文件），含实现、IT、两态验证日志与本节记录；既有 `.gitignore`、specs 与计划文件未混入。
- 已按提交证据勾选 T5 的四个计划步骤并在 WSL 刷新 dashboard。步骤完成仅表示证据齐全，T5 仍待独立 Sol 复审、Terra 最终验收及 M1 Astra 阶段审查，不构成放行或正式 GO。
- T5 实现者已停止写入；按当前指令，新建独立“Sol审核官”任务审查 `6a3ae0e`、T5 契约与现有测试证据。

### Sol 复审修复（2026-09-10）

复审结论「未通过」：Spec P1 ×1 + Standards P2 ×1（HEAD 起点 `5b963ef`，含 PM 证据同步提交）。修复以复审给定的最小闭合点为准。

- **[Spec P1] identity 行锁后复用锁前状态，越权签发**：`loginByCode` 锁前读的 active credential、`bindByCodeAndPhone` 锁前按手机号定位的 identity，等锁拿到后均未重验——复审以持锁事务实测两种交错：①凭证置 UNBOUND 提交后 session 仍 200（UNBOUND 凭证 + 新增会话并存）；②身份换号提交后旧号 bind 仍把 openid 与会话落到已换号的原身份。修复：
  - `loginByCode`：锁后**重查凭证**（active 口径）——已解绑 → UnboundException；openid 改指他身份 → 同样按未绑定拒绝。锁前读仅用于取得锁目标，不作决策依据。
  - `bindByCodeAndPhone`：锁后**重载 identity 行核验手机号归属**——不匹配（并发换号已提交，旧号已释放）则重试定位（下一轮旧号定位为空 → 新建身份，openid 落新身份，原身份零新凭证）；重试上限 3 次后按统一拒绝收口（新 Reason.RETRY_EXHAUSTED，仅日志用）。分类与写入抽为 `bindLockedIdentity`（锁后部分）。
  - **根因附加修复——MyBatis 一级缓存**：回归 IT 首跑暴露重验形同虚设——同一事务内重验查询与锁前查询是同语句同参数，session 级一级缓存直接吐回锁前快照（根本不落库）。全局 `mybatis-plus.configuration.local-cache-scope: statement`（application.yml）——事务内重验的读每次落库。该修复是根因级（所有「锁后重验」读路径共用），非针对单点。
- **[Standards P2] 真实微信网络故障泄漏 500**：`WeChatMiniappSessionExchange` 未包装 `RestClientException`（连接拒绝/超时/非成功 HTTP），绕过控制器 401 映射直达兜底 500。修复：适配器边界 `catch (RestClientException)` → `MiniappExchangeException`（cause 保留原始异常）。
- **回归测试**（复审要求「补一个最小回归测试」，实补四件）：
  - `WeChatMiniappSessionExchangeTest`（单测 2）：MockRestServiceServer 500 → 包装且 cause 为 RestClientException；无效代理 127.0.0.1:1（复审复现手法，即时连接拒绝）→ 同样包装，系统属性用后还原。
  - `MiniappAuthControllerTest`（单测 2）：loginByCode / bindByCodeAndPhone 抛 MiniappExchangeException → 两端点均 401 login_failed（fake 模式 IT 触达不了的映射分支）。
  - `MiniappAuthIT`（+2，合计 14）：`sessionRejectedWhenCredentialUnboundUnderIdentityLock`——原始 JDBC 事务持 identity 行锁将凭证置 UNBOUND（latch 握手保证持锁先于服务调用，停顿后提交），服务直调 loginByCode 断言 UnboundException + 该身份零会话；`bindLandsOnFreshIdentityWhenPhoneRenumberedUnderIdentityLock`——持锁事务将身份换号后提交，服务直调 bindByCodeAndPhone 断言 firstBind 落**新建**身份（result.identityId = 旧号新行 ≠ 原身份）、原身份保持新号且零新凭证、恰一笔会话落新身份。两用例的时序鲁棒：无论服务调用阻塞在行锁上还是晚于提交才开始，均收敛同一结论。
- **两态验证**：plain → EXIT=0：66 total = 23 run + 43 skipped → [03](t5-evidence/03-t5-fix-plain-mvn.txt)；`./scripts/backend-pg-tests.sh` → EXIT=0：**66/66 全绿**，5 个 IT 类全部实际执行（MiniappAuthIT 14/14 含两个新回归用例，surefire 名单核对一致）→ [04](t5-evidence/04-t5-fix-gate-full.txt)。
- **既有用例影响核对**：local-cache-scope=statement 全局生效后全部既有 60 用例（含 T3 建档归一、T4 授权域、T5 并发两用例）门控实测通过——一级缓存本是透明优化，关闭后无任何依赖缓存语义的路径；T3 的 insert 后重查（不同语句）不受影响。
- 提交范围：仅复审修复（BindingService、BindingRejectedException、WeChatMiniappSessionExchange、application.yml、两个单测类、MiniappAuthIT 回归用例）、证据 03–04 与本节；既有 `.gitignore`、specs×2、`docs/superpowers/plans/` 未触碰、未混入；不 push、不合并；停止写入，交回 Sol 复验。

### Sol 复验补充修复：第二同步点（2026-09-10）

复验结论「暂不通过」：生产修复四项（loginByCode 锁后重查、bind 锁后重载及重试、statement 级缓存、传输异常包装）均被确认符合目标，**生产代码零改动**；缺口在测试确定性证据——`holdIdentityLockThen` 的固定 `Thread.sleep(400)` 只证明更新事务已持锁，无法证明被测调用已完成锁前读取、正阻塞在行锁上；测试线程延迟超过睡眠窗口时更新事务先提交，父提交旧实现也会直接读到新状态通过（假阳性）。上一节「两用例的时序鲁棒」的表述按复验结论修正：那正是未成立的声称。

- **第二同步点（`awaitTestTxnBlockedOnOurLock`）**：持锁事务 latch 后不再固定睡眠，改为从本事务连接内轮询 `pg_locks`（50ms 间隔，10s 上限）——PG 行锁等待在 pg_locks 呈现为**对持锁者 transactionid 的未授予锁请求**（`waiter NOT granted JOIN holder granted AND holder.pid = pg_backend_pid()`）。探测到等待者 = 被测调用已完成锁前读取、正阻塞在 FOR UPDATE 行锁上，**此刻才 commit**；10s 未见等待者则抛 AssertionError 显式失败——交错未固定时测试不得出结果，绝不留假阳性窗口。
- **交错由此钉死**：同步点 #1（latch）= 持锁+更新先于服务调用 → 服务锁前读必见旧值；同步点 #2（pg_locks 等待者探测）= 提交后于被测事务阻塞 → 锁后重验必见新值。两同步点合取，测试结果与线程调度、测试机负载无关。
- **父提交失败对照证明**（复验要求「证明测试在父提交 `5b963ef` 失败、在 `f437192` 通过」）：`git worktree add --detach /tmp/lb-parent-verify 5b963ef`，仅换入新版 MiniappAuthIT（其余为父提交原样）→ 门控属性直跑该类 → **Tests run: 14, Failures: 1, Errors: 1，两用例各 ~0.2s 完成**：
  - `sessionRejectedWhenCredentialUnboundUnderIdentityLock` FAILURE——Expected UnboundException to be thrown, but nothing was thrown（旧实现锁后不复验凭证，用锁前 ACTIVE 签发）；
  - `bindLandsOnFreshIdentityWhenPhoneRenumberedUnderIdentityLock` ERROR——IndexOutOfBoundsException: Index 0 out of bounds for length 0（旧实现 openid/会话落已换号原身份，旧手机号无新身份行，identityIdByPhone 空表）；
  - 其余 12 用例通过；worktree 验证后即移除，主工作树全程未动。两用例 ~0.2s 即失败同时证明握手即时生效（被测事务确曾阻塞、探测即中，非 10s 超时兜底）。
- **两态验证**（当前树，第二同步点落地后）：plain → EXIT=0：66 total = 23 run + 43 skipped → [06](t5-evidence/06-t5-sync2-plain-mvn.txt)；`./scripts/backend-pg-tests.sh` → EXIT=0：**66/66 全绿**，5 个 IT 类全部实际执行，MiniappAuthIT 14/14 含两回归用例 → [07](t5-evidence/07-t5-sync2-gate-full.txt)。父提交失败证据 → [05](t5-evidence/05-t5-parent-commit-verify-fail.txt)。
- 提交范围：仅 MiniappAuthIT（holdIdentityLockThen 改造 + awaitTestTxnBlockedOnOurLock 新增 + session 用例 javadoc 同步）、证据 05–07 与本节；既有 `.gitignore`、specs×2、`docs/superpowers/plans/` 未触碰、未混入；不 push、不合并；停止写入，交回 Sol 复验。

### Sol 独立复审归档（2026-09-10）

- 复审结论：**复验通过，无 findings**。详情见 [t5-sol-review.md](t5-sol-review.md)。
- `bc26226` 以 pg_locks 的 transactionid 等待探测替代固定睡眠，双同步点确定锁前读旧值、阻塞、对手提交及锁后重验新值的交错。父版本 `5b963ef` 对照下两条目标用例分别失败与报错，证明回归测试有效。
- 独立验证：plain Maven 66 total（23 executed、43 skipped）；PG 门禁 66/66，0 failure/error/skipped，5 个具体 IT 均实际执行，MiniappAuthIT 14/14；测试数据已清理。
- 此结论仅放行 T5 修复复验；最终验收交由非实现作者 Terra。M1 Astra 认证路径复审、M1 阶段放行与正式 GO 均未发生，未启动 T6。

### Terra 最终验收归档（2026-09-10）

- 验收结论：**通过，T5 Task acceptance 通过**。详情见 [t5-terra-acceptance.md](t5-terra-acceptance.md)。
- Terra 仅只读核对 Task 5、实现链与 Sol 证据，未重复运行测试或数据库命令；确认锁后重验、statement 级缓存、双同步点交错及父提交失败对照与 T5 v1 边界一致。
- M1 Astra 认证路径复审仍待 T2–T7 均具备证据；M1 阶段放行与正式 GO 均未发生，未启动 T6。

---

## M1 / Task 6：登录确认与 PC 管理员登录（§8a v19 + 受限会话）（2026-09-10）

按主开发者交接指令执行（唯一写入者）；计划依据：身份切片计划 Task 6、规格 §8/§8a（v19.1）/§10；HEAD 起点 `e2266da`（T5 Terra 验收归档后基线），既有脏改动（`.gitignore`、specs×2、`docs/superpowers/plans/`）全程未触碰。

### 改动范围

| 文件 | 内容 |
|---|---|
| `kernel/identity/domain/AdminAuditOpCode.java` | 追加 7 个 LOGIN_CONFIRM_* 审计码：INITIATED / CONFIRMED / REJECTED / EXPIRED / CANCELLED / VOIDED / COMPLETED |
| `kernel/identity/service/TokenGenerator.java` | 增 `newConfirmCode()`：SecureRandom 等概率 0–999999 六位数字（含前导零） |
| `kernel/identity/mapper/LoginConfirmationMapper.java` | 新建，纯 BaseMapper（状态迁移全部走条件 UPDATE 承载 CAS；V1 DDL 已含 login_confirmation 全列，零 DDL 改动） |
| `kernel/identity/service/PcLoginRejectedException.java` | 三查统一拒绝（无参构造不携带原因——控制器三种失败回同一 401 文案） |
| `kernel/identity/service/PcLoginRateLimitedException.java` | 发起限流命中（429） |
| `kernel/identity/service/LoginConfirmationService.java` | 核心：`initiatePcLogin`（锁前 phone+ACTIVE 定位 → `lockStatusById` 行锁串行化 → 锁内重验三查 → 限流计数 → **同一事务**作废旧 PENDING+撤销旧受限会话 → 建确认事务（冻结期望凭证/随机 attemptId/码哈希/5 分钟）→ 签发受限会话 → 审计）；`pendingCard` / `confirm`（四项等值 + 码错 SQL 侧自增计数 + CAS 置 CONFIRMED）/ `reject`（本人当前 PENDING → VOIDED）/ `statusOf` / `cancel` / `complete`（仅 CONFIRMED 换发全权 + 撤销受限会话）；惰性过期 `expireIfDue`（查询路径收口，无后台任务） |
| `channel/auth/AuthController.java` | 新建：POST /api/auth/login/pc {phone}——blank 400；统一拒绝 401（login_failed 固定文案）；限流 429；成功返回 token/attemptId/confirmCode（明文仅此一次）/phoneTail/expiresAt |
| `channel/auth/LoginConfirmationController.java` | 新建：六端点 pending（GET）/confirm（POST {code}）/reject（POST）/status（GET ?attemptId=）/cancel（POST {attemptId}）/complete（POST {attemptId}）；会话身份从过滤器注入属性读取，端点不重复鉴权 |
| `backend/src/test/.../LoginConfirmationIT.java` | 新建门控 IT 12 用例（下表） |
| `backend/src/test/.../AuthTokenFilterIT.java` | 五处断言随六端点落地更新（404→落地行为；同 T4/T5 既有模式，白名单与过滤器零改动） |
| `notes/t6-evidence/01–02` | 两态验证全量日志 |

过滤器/白名单/DDL 零改动：T2 已前瞻落地三白名单（SESSION_FREE 含 login/pc；RESTRICTED_ONLY = status/cancel/complete；MINIAPP_FULL = pending/confirm/reject）与 restricted 403/401 裁决；V1 DDL 已含 login_confirmation 全部所需列与五态 CHECK。

### 验收要求逐项证据（用户交接指令 / 计划 Task 6，LoginConfirmationIT 12 用例）

| # | 要求 | 结果 | 证据 |
|---|---|---|---|
| ① | 发起仅手机号声明；三查（存在+ACTIVE+active grant+active 小程序凭证）失败统一 401 防枚举 | `unifiedRejectionPreventsEnumeration`：未注册/无 grant/无凭证/MERGED 四例**同状态码同文案同 error 码**；零确认行、零受限会话、零登录确认审计 | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |
| ② | 受限会话 + 随机不可预测 attemptId/确认码 + 码哈希 + 5 分钟 + 明文仅发起响应一次 | `endToEndConfirmAndComplete`：attemptId 43 字符（256 位 Base64URL）；码六位数字；code_hash 64 hex ≠ 明文；DB 受限会话行（restricted=true/channel=PC/revoked=false）；响应含明文码而后续任何端点不再返回 | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |
| ③ | 六端点及对应服务 | 全部 12 用例经真实 HTTP 栈覆盖 pending/confirm/reject/status/cancel/complete | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |
| ④ | confirm 四项等值（目标 credential/identity/MINIAPP/PENDING）+ 码；并发仅一笔成功 | `confirmValidatesCredentialEquality`：他身份会话持正码/服务号凭证/已解绑/换绑新凭证 → 均 400 且**不计码错**（fail_count 恒 0、保持 PENDING）；`concurrentConfirmSingleWinner`：CyclicBarrier 两线程正码 → 恰一 200 一 400、恰一条 CONFIRMED 审计 | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |
| ⑤ | 受限会话只能访问 status/cancel/complete，其余一律 403 | `restrictedSurfaceAndCrossChannel`：me/renew/logout/pending/confirm/reject → 403；三专属端点可达；过滤器裁决（T2 已落地）经真实栈复证 | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |
| ⑥ | 新发起同一事务内作废旧 PENDING、撤销旧受限会话；旧会话后续轮询 401 | `newInitiationSupersedesOld`：旧行 VOIDED + 审计 reason=superseded；旧受限会话撤销 → 旧 token 一切端点 401；同身份恰一 PENDING；旧码对新尝试是错码（计失败不作废） | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |
| ⑦ | reject 仅小程序全权会话操作本人当前 PENDING，置 VOIDED 并审计 | `miniappRejectVoidsAttempt`：本人 → 200 + VOIDED + REJECTED 审计；受限会话仍有效可轮询终态；complete/再拒绝/正码确认均不可用；受他会话 403 由过滤器承载（⑤） | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |
| ⑧ | cancel / 过期 / 重放 / 三次错码 / 确认后 complete 状态边界 | `pcCancelIsIdempotentAndOwnerScoped`（CANCELLED+审计、幂等 false、他身份 attemptId → false）；`lazyExpiryOnRead`（status 读 EXPIRED+审计、confirm/complete 400、pending 无卡片）；`threeWrongCodesVoidAttempt`（fail_count 1→2→VOIDED+审计 reason=code_fail_limit、作废后正码 400）；`completeGuardsAndReplay`（未确认 400、确认后换发全权、重放 → 旧受限 token 401、恰一条 PC 全权会话） | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |
| ⑨ | 端到端成功路径 | `endToEndConfirmAndComplete`：发起→卡片（attemptId/尾号）→确认→轮询 CONFIRMED→complete（PLATFORM_ADMIN/非受限，/api/me 200）→旧受限 401；全流程审计恰三笔（INITIATED/CONFIRMED/COMPLETED） | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |
| ⑩ | 发起限流（§8a 5 次/小时） | `hourlyAttemptLimit`：窗口内 4 笔历史 → 第 5 次放行（边界）；第 6 次 429 rate_limited；**429 事务回滚**（不建行、不撤旧会话、不审计） | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |
| ⑪ | 换端独立 | `restrictedSurfaceAndCrossChannel` 后半：受限窗口内小程序重登（NO_CHANGE）200 不受干扰 | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |
| ⑫ | 无短信/后台任务/页面/新认证通道 | 未新增任何相关结构（实现零定时任务、零 SMS、零页面；惰性过期由查询路径承载）；ArchitectureWallTest 6/6 在套件内全绿 | [02](t6-evidence/02-t6-gate-backend-pg-tests.txt) |

### 实际命令与结果（工作目录 WSL `/mnt/d/Project/LoopBase`）

1. 只读核验：`git log`（HEAD = `e2266da`）、`git status`（既有脏改动在档未触碰）；AGENTS.md、协作规划、计划 Task 6、规格 §8/§8a/§10、T2–T5 既有代码（SessionService/AuthTokenFilter/CredentialService/PlatformAdminGrantService/AdminAuditService/Mapper/domain/V1 DDL/测试模式）均已读后复用。
2. plain `mvn -f backend/pom.xml -ntp test` → EXIT=0：**78 total = 23 run + 55 skipped（T5 基线 66=23 run+43 skipped 之上新增 LoginConfirmationIT 12 项门控跳过）** → [01](t6-evidence/01-t6-plain-mvn-test.txt)。
3. `./scripts/backend-pg-tests.sh` → EXIT=0：**78/78 全绿（0 skipped），预期 6 个 IT 类全部实际执行**（IdentityMigration 9、IdentityCredentialService 4、AuthTokenFilter 7（断言更新）、MiniappAuth 14、LoginConfirmation **12**、AuthTokenFilterWhitelistTest 等单测照常；防漏跑门控通过）→ [02](t6-evidence/02-t6-gate-backend-pg-tests.txt)。
4. 开发途中三轮测试侧断言修正（门控首跑暴露，**生产代码零改动**）：PG 布尔 `::text` 输出 `true`/`t` 而非 `1`（两处）；拒绝幂等核对查询 OFFSET 取错行（改为直接核对审计序列）。

### 计划外决策与偏差记录

- **① AuthTokenFilterIT 五处断言随端点落地更新**：原「404 = 无 handler」前提随六端点落地消失。改为落地行为断言（login/pc 空 body → 非 401；受限三端点缺参/空体 → 400；pending → 200）——同 T4（bootstrap）/T5（miniapp 两端点）既有模式；白名单本身与白名单单测零改动。
- **② 码错计数 SQL 侧自增**：`setSql("fail_count = COALESCE(fail_count,0)+1")` 而非读-算-写——并发错码两事务在 UPDATE 行锁上串行，不丢更新；自增后重读行判满 3 再 CAS 作废。
- **③ voidPending 不覆写 fail_count**：superseded（新发起替代）与 code_fail_limit（码错满三次）共用 CAS 作废路径；fail_count 语义只属于码错计数，作废原因由审计 params 区分。
- **④ 限流口径**：近 1 小时该身份**全部**确认事务计数（含已作废/已过期——每笔发起都消耗一次尝试预算）；命中抛异常回滚整个发起事务（不建行、不撤旧会话、不审计），IT 显式断言回滚零副作用。计数在 identity 行锁内，并发发起不会双双过限。
- **⑤ 旧 PC 轮询收口为 401（不承诺读到作废终态）**：新发起撤销旧受限会话后，旧 PC 一切请求 401（规格 §6.5「该确认已失效，请重新发起登录」由前端文案承载）。reject/cancel 则**不撤销**受限会话——发起方可轮询到 VOIDED/CANCELLED 终态再自行处理；受限会话生命周期绑定发起而非事务状态（5 分钟自然过期或下次发起时撤销）。
- **⑥ status/cancel/complete 归属校验在服务层**：`byAttemptId` + `admin_identity_id == 会话身份`（过滤器只裁决会话形态，不认 attemptId 归属）；他身份受限会话操作他人 attemptId → false（cancel）/404（status）而非 403，IT ⑧ 覆盖。
- **⑦ confirm 凭证不符不计码错**：四项等值失败（凭证形态不符）与码错区分——前者不消耗三次预算（fail_count 不动），只有真实的码尝试才计数；对外仍统一 400 不泄露区分（区分仅在审计/DB 层）。
- **⑧ 发起三查在 identity 行锁内执行**：锁前 phone+ACTIVE 定位仅为取得锁目标（协议 v3.1；`uk_identity_phone_active` 保证非 MERGED 行 phone 唯一，selectOne 至多一行）；锁内重验 ACTIVE 后依次查 grant/凭证——「同身份至多一个待确认事务」由行锁串行化发起承载（DDL 不变量注释 v7 ⑮）。

### 未执行项（按主开发者指令与计划排除）

- T7 小程序确认页、PC HTML 等待页/登录页、租户功能：不做（本任务仅后端端点与服务）。
- 短信 / 后台定时任务 / 新认证通道：不做（惰性过期由查询路径承载；ArchitectureWallTest 无 SMS 结构断言保持全绿）。
- 真实微信联调（T16）：fake 交换器承载 IT（`dev:openid:` 形态）。
- 未做 Sol 复审、Terra 验收、PM 同步、Astra 里程碑复审；未勾计划 checkbox、未刷新 dashboard、未启动 T7。
- 未 push、未合并远端；既有脏改动（`.gitignore`、specs×2、`docs/superpowers/plans/`）未触碰、未混入提交。

### 交接

T6 实现与两态验证完成，证据与进度记录在档；停止写入，交回主开发者进入串行复审流程（Sol → Terra → PM 同步）。Sol 独立复审建议范围：LoginConfirmationService 全部状态迁移与事务边界（行锁串行化、同事务作废/撤销、CAS 各路径、惰性过期）、AuthController/LoginConfirmationController 错误面与防枚举、LoginConfirmationIT 12 用例对计划 Task 6 验收项的覆盖度、AuthTokenFilterIT 断言更新合理性。

### 产品经理同步（2026-09-10）

- 已核对 `5816f5e` 为 T6 独立提交：13 个文件，限于登录确认服务、端点、最小测试更新及两态证据；既有 `.gitignore`、specs×2 与 `docs/superpowers/plans/` 未混入。
- 已按提交证据勾选 T6 的五个计划步骤并在 WSL 刷新 dashboard。步骤完成仅表示实现与验证证据齐全；T6 仍待独立 Sol 复审、Terra 最终验收及 M1 Astra 认证路径复审，不构成 M1 放行或正式 GO。
- 实现者已停止写入。下一步为 Sol 对交接段所列 `LoginConfirmationService`、控制器错误面、12 个 IT 与过滤器断言更新作只读独立复审；不启动 T7。

### Sol 复审修复（2026-09-10，复审结论：NO-GO 待修复——Standards P1×2 + P2×2，Spec P1×3）

复审对 `5816f5e` 给出**NO-GO**结论（两个子代理结论一致，复审者实测 64 并发 complete 得 37 个 200/37 枚 token/37 条有效管理员会话；未修改仓库、临时服务已停止、`loopbase_test` 已清空）。按给定最小修复顺序执行，**独立修复提交**，未混入工作树既有脏改动（`.gitignore`、specs×2、`docs/superpowers/plans/`）：

- **[Standards P1] complete 非原子消费**：同一受限 token 并发换发多枚 PLATFORM_ADMIN token。修复：`complete` 以受限会话行 CAS（`revoked false→true`）为换发门闩——胜者（影响 1 行）才签发全权会话（该条 UPDATE 本身即撤销，不再另调 revoke），并发/重放均 0 行 → empty。回归：`concurrentCompleteSingleExchange`（8 路并发同一受限 token：恰一 200、恰一条有效 PC 全权会话、恰一条换发审计）。
- **[Standards P1] 未与 grant 授权域串行化**：换发前不在锁内重验 active grant。修复：`PlatformAdminGrantService` 新增公开 `lockGrantDomain()`（事务内 `pg_advisory_xact_lock(920501)`，与 bootstrap/授予/停用同域互斥）；`complete` 先入域再 `hasActiveGrant` 重验——持锁期间停用无法提交，撤权窗口内不签发；grant 失败路径不消费尝试（CAS 门闩未动，受限会话可轮询）。回归：`completeRejectedWhenGrantRevokedUnderDomainLock`（advisory 交错钉死：持锁撤权未提交 → complete 排队进域探测 → 提交 → 锁内读 REVOKED → 400 + 零全权会话；重新授权后同一 CONFIRMED 事务仍可换发）。
- **[Standards P2] 并发确认测试不足**：barrier 仅在 HTTP 调用前，不能保证两个事务都已读取 PENDING。修复：`concurrentConfirmSingleWinner` 重写为 pg_locks 钉死版——外部事务持确认行锁（语义空操作 UPDATE 分配 xid）→ 两确认事务均已完成锁前读并阻塞在 CAS 上（探测合并两形态：xid 等待 ∨ 同表 tuple 锁等待——并发多等待者呈等待链，纯 transactionid 分支数不到 2，实测锁定）→ 持锁提交 → CAS 串行化恰一笔 200。测试辅助 `holdLockThen`/`awaitNBlockedOnOurLock` 移植自 MiniappAuthIT 模板并推广到多等待者。
- **[Standards P2] 发起复用锁前手机号结果**：身份加锁后只重验状态未核对手机号。修复：`initiatePcLogin` 锁内 `selectById` 重载整行核对 `phone` 等值（协议 v3.1，同 T5 bind 修复）——并发换号提交后旧号发起按统一拒绝收口。回归：`initiateRejectedWhenPhoneRenumberedUnderIdentityLock`（持锁换号 → 并发旧号发起阻塞探测 → 提交 → 401 + 零事务零受限会话零审计）。
- **[Spec P1] 确认未绑定调用会话的微信凭证**：按 identity 查「当前 active 凭证」而非由会话 openid 解析。修复：**结构载体 = V2 migration `session.openid`（varchar(64) 可空）**——MINIAPP 通道会话签发时由服务端 code2session 置换冻结（不信任客户端提交；PC 会话为 null）：`Session.openid` 字段、`SessionService` IssueSpec/SessionView/issue/validateRow 四处、`BindingService` 签发传 openid、`AuthTokenFilter` 注入 `ATTR_OPENID`；`confirm`/`reject`（同门凭证校验，v19.1「凭证校验与确认端点同门」）改由调用会话 openid 经 `findActiveByAppAndOpenid(MINIAPP, openid)` 解析凭证，`credential.id == expected ∧ credential.identity_id == 管理员身份` 才迁移——换绑后旧凭证签发会话解析不到 active 凭证即拒，新会话解析新凭证 ≠ 冻结期望 id 同拒。回归：`staleSessionCannotConfirmAttemptFrozenToNewCredential`（换绑后旧会话正码 400 不计码错 + 新会话 200 对照）；既有 `confirmValidatesCredentialEquality` 四子用例在新解析语义下复核成立（场景四注释同步改口径）。
- **[Spec P1] 过期检查 TOCTOU**：到期判断与确认 CAS 分离。修复：CONFIRMED CAS 与码错自增 UPDATE 均并入 `.gt(expires_at, now())` 谓词——阻塞跨过五分钟的事务不再放行/计错；`reject` 的 VOIDED CAS 同谓词（同门闭合）。
- **[Spec P1] complete 并发重放**（与前两条同根）：CAS 门闩承载——重放时受限会话已 revoked → 过滤器 401；并发败者 CAS 0 行 → 400。
- **测试连带**：IssueSpec 加 openid 参数后 10 处构造点补参（BindingService 真实 openid；LoginConfirmationService 两处与 AuthTokenFilterIT×5/AdminGrantIT×3/LoginConfirmationIT×1 测试 fixture 传 null）；`IdentityMigrationIT` 迁移断言 V1 → V1+V2（migrationsExecuted 1→2、schema history 两条、重放幂等同步）+ `session.openid` 列存在断言。
- **修复验证**：plain `mvn -f backend/pom.xml -ntp test` **BUILD SUCCESS，82 total = 23 run + 59 skipped**（4 个新增 IT 用例随门控关闭计入 skipped；run 数与修复轮交付一致）→ [03](t6-evidence/03-t6-fix-plain-mvn-test.txt)；`./scripts/backend-pg-tests.sh` EXIT=0 **82/82 全绿**（6 个 IT 类全部实际执行；LoginConfirmationIT 16 用例 = 12 原有 + 4 修复回归）→ [04](t6-evidence/04-t6-fix-gate-backend-pg-tests.txt)。过程中两处测试自身缺陷修正（生产代码无关）：① 断言查询漏 `channel='PC'` 把 bind 签发的 MINIAPP 通道 PLATFORM_ADMIN 会话误计入「全权管理员会话」；② 并发确认探测的纯 transactionid 分支数不到第二等待者（PG 行锁等待链：首者持 tuple 锁等 xid、次者排队等 tuple 锁）——合并两形态计数修复。
- **修复提交**：见 git log（T6 复审修复独立提交，含 V2 migration、8 个主源码文件、4 个测试文件、证据 03/04 与本记录）。实现者随后再次停止写入。

### 交接（Sol 复审修复）

六 findings（Standards P1×2 + P2×2、Spec P1×3，含 complete 并发重放同根项）全部闭合，两态验证与证据在档；停止写入，交回主开发者进入修复复审（Sol 重审 → Terra 验收 → PM 同步）。建议复审重点：`complete` 的 grant 域锁 + CAS 门闩原子性（LoginConfirmationService complete 与 PlatformAdminGrantService.lockGrantDomain）、`session.openid` 冻结链（V2 migration → SessionService issue/validateRow → AuthTokenFilter ATTR_OPENID → confirm/reject 解析）、锁后手机号核对、四个新交错回归测试的钉死有效性（pg_locks 两形态探测）、IdentityMigrationIT V2 断言更新。

### Sol 独立复审归档（2026-09-10，修复轮复核）

- 复审结论：**GO**——六 findings 中 5 条结构性闭合，F6（过期 TOCTOU 同根项）部分闭合并残留 P3 非阻塞判定锚偏差；全部实测反例除该偏差外与预期一致。详情见 [t6-sol-review.md](t6-sol-review.md)。
- 反例独立复跑：64 并发 complete 恰 1×200/16×400/47×401、distinct token=1、恰 1 有效全权会话+1 审计；撤权域锁交错 complete 排队 4.617s → 400 零签发、重授权后同事务 200；双态计数与证据 03/04 一致。「重授权后同事务可重新 complete」裁定为规格允许。
- **F6 残留（P3 非阻塞）**：过期谓词绑定参数 now() 冻结于语句发出时刻——READ COMMITTED 阻塞 UPDATE 经 EPQ 重评估 WHERE 不重绑参数，实测持行锁跨 expires_at 正码 confirm 阻塞 6.462s 后 200（无竞争基线 400/EXPIRED 正确）。API 威胁模型不可达（应用层毫秒级短事务构造不出秒级行锁）故非阻塞，但修复注释「TOCTOU 闭合」宣称被证伪。F7（cancel 无过期谓词）维持 P3：CANCELLED/EXPIRED 同属终态拒绝面，无放行放大；全库无 CONFIRMED 回退路径。
- attempt 6 瞬态 401（一次性，DB/日志无对应解释，同流程复现正常）记录在案不追。
- 此结论仅放行 T6 修复轮复核；T6 仍待 Terra 最终验收，M1 未完成，不构成正式 GO，未启动 T7。

### F6 微修（2026-09-10，主开发者裁定方案 A：立即闭合）

Sol 修复轮 GO 残留 F6（P3 非阻塞）经主开发者裁定立即微修闭合（基线 `2c13aec`；方案 B「仅注释诚实化后延」被否——注释无论如何必须改，A 相对 B 净增量仅三行谓词与一个测试，换来偏差真正闭合）：

- **判定锚改执行时刻**：confirm 码错自增、confirm CONFIRMED CAS、reject VOIDED CAS 三处过期谓词由绑定参数 `.gt(expiresAt, OffsetDateTime.now())`（冻结于语句发出时刻）改为 SQL 侧 `.apply("expires_at > clock_timestamp()")`——clock_timestamp() 为 volatile 函数，READ COMMITTED 下被行锁阻塞的 UPDATE 在锁释放后经 EPQ 重评估 WHERE 时逐次求值（执行时刻判定），排队跨过 expires_at 的语句不再误放行。上一节「阻塞跨过五分钟的事务不再放行/计错」的表述按 Sol F6 结论修正：绑定参数锚下该宣称不成立，本节闭合后方为真。被证伪的注释重写为锚说明（含 F6 出处与回归用例名）。
- **钉死回归**：`expiryAnchorIsExecutionTimeNotStatementStart`（LoginConfirmationIT 第 17 用例）——过期缩至 4s；外部事务持确认行锁（FOR UPDATE + 空操作 UPDATE 分配 xid）、pg_locks 探测到三个被测语句（正码 CONFIRMED CAS / 错码自增 / reject VOIDED CAS）均已阻塞后**逗留 4.5s 跨过 expires_at 再提交**（提交晚于过期为恒不等式：逗留起点 = 全部等待者已阻塞 ≥ 各语句发出时刻 > 缩短时刻）→ 三者经 EPQ 重评估全部以执行时刻判定拒绝：正码 400、错码 400 且 fail_count 不动、reject false；事务保持 PENDING、受限会话未被消费（可轮询惰性 EXPIRED）、审计只有发起+过期。测试辅助 `holdLockThen` 增 commitDelayMillis 重载（既有用例 0 延迟语义不变）。
- **父提交失败对照**（T5 先例）：worktree 检出 `2c13aec` 原样服务代码、仅换入新版 LoginConfirmationIT → 门控属性直跑该类：**17 用例恰 1 失败**——正码断言 expected: <400> but was: <200>（父提交绑定参数跨过期误放行，与 Sol F6 实测 200 一致），其余 16 通过；修复树 17/17——钉死用例具判别力，非恒通过。worktree 验证后即移除，主工作树全程未动。
- **两态验证**：plain `mvn -f backend/pom.xml -ntp test` → EXIT=0：**83 total = 23 run + 60 skipped** → [05](t6-evidence/05-t6-f6-plain-mvn-test.txt)；`./scripts/backend-pg-tests.sh` → EXIT=0：**83/83 全绿**（6 个 IT 类全部实际执行；LoginConfirmationIT 17/17，新用例实跑 4.889s；首跑与取证复跑连续两次全绿）→ [06](t6-evidence/06-t6-f6-gate-backend-pg-tests.txt)；父提交对照 → [07](t6-evidence/07-t6-f6-parent-verify-fail.txt)。
- 提交范围：仅 F6 微修（LoginConfirmationService 三谓词 + 注释、LoginConfirmationIT 钉死用例 + holdLockThen 重载）、证据 05–07、Sol 复审归档 [t6-sol-review.md](t6-sol-review.md) 与本记录；既有 `.gitignore`、specs×2、`docs/superpowers/plans/` 未触碰、未混入；不 push、不合并；停止写入，交回 Sol 定向复检（建议范围：三处 `.apply("expires_at > clock_timestamp()")` 的 EPQ 语义与 SQL 注入面、新用例钉死与判别力（父提交对照 07）、两态计数、commitDelayMillis 重载不改变既有用例语义）。

### Sol F6 微修定向复核归档（2026-09-10）

- 复核结论：**GO（仅 F6 微修轮）**。详情见 [t6-sol-f6-review.md](t6-sol-f6-review.md)。
- `clock_timestamp()` 对应用层 UPDATE 的 EPQ 重评估路径有效；父提交对照、两态门禁与 17 个 LoginConfirmationIT 用例均支持该结论。
- 残留 P3 如实记录：纯 `SELECT ... FOR UPDATE` 持锁者不产生新行版本，谓词仍锚定扫描时刻。该构造仅 DB 层可造、API 面不可达，非本轮阻断；注释与用例说明应在后续最小修订中限定适用前提。
- T6 仍待 Terra 最终验收；M1 Astra 认证路径复审、M1 阶段放行与正式 GO 均未发生，未启动 T7。

### Terra 最终验收归档（2026-09-10）

- 验收结论：**通过，T6 Task acceptance 通过**。详情见 [t6-terra-acceptance.md](t6-terra-acceptance.md)。
- Terra 只读核对 Task 6、`5816f5e → 2c13aec → 2aeae1c` 与 Sol 证据，未重跑测试或数据库命令；CAS 门闩、grant 域锁、openid 冻结链、锁后手机号重验、V2 migration 与 API UPDATE 的过期判定证据均支持放行。
- 纯 `SELECT FOR UPDATE` 持锁的 P3 残留仅 DB 层直接可造、API 路径不可达，非阻断；后续注释和用例说明维持该适用前提。
- M1 Astra 认证路径复审仍待 T2–T7 均具备证据；M1 阶段放行与正式 GO 均未发生，未启动 T7。

---

## T7 M1 路径 A 页面层（2026-09-10，实现者，基线 `6431bf0`；T6 已 Terra 验收通过）

只实现 M1 路径 A 页面层：空库 bootstrap → 小程序绑定 → PC 发起登录并显示确认码 → 小程序确认/拒绝 → PC 轮询完成并进入占位页。**不新增后端业务接口/DDL/短信/定时任务/租户员工功能/T8 内容**，全部复用 T5/T6 接口与错误语义。

### 交付文件（本任务全部写入）

- `miniapp/`（13 个文件，`node --check` 全部通过）：
  - `project.config.json`（touristappid、urlCheck:false）、`app.json`（pages: index, login-confirm）、`app.js`（`App({})`）、`config.js`
  - `utils/request.js`：wx.request 封装——Bearer 注入 `loopbase_token`；带 auth 请求收到 401 清除本地 token；非 2xx → fail(res)
  - `pages/index/`：状态机 `loading|unbound|failed|bound`；**fakeIdentity=true 时**显示 sim-admin/sim-boss/sim-frontdesk 切换面板，`getCode` 返回 `'dev:openid:'+id`；**切换身份先清 token 再重新 autoLogin**；`false` 时不显示面板、不接管 `wx.login()`；NO_CHANGE → 占位商户页（merchants 列表或「暂无可管理的商户，请联系平台开通」）；UNBOUND → 仅手机号绑定表单；**绑定提交前重新获取 code**；admin badge + 登录确认按钮（kind==='PLATFORM_ADMIN'）
  - `pages/login-confirm/`：`loadPending()` 拉取 pending（401 → reLaunch index）；`confirm()` 校验 `/^\d{6}$/`；`reject()` 无 code 调用；终态 confirmed/rejected/none 显示 1.5s 后刷新；空态「当前没有待确认的登录请求」+ 刷新
- `backend/src/main/resources/static/`：`login.html`（5 视图 idle/waiting/failed/invalid/done）、`app.js`（fetch 封装 + 登录控制器）、`style.css`（最小样式）
- `backend/.../shared/AuthTokenFilter.java` + `AuthTokenFilterWhitelistTest.java`：**免会话白名单 5 → 8 项**（+`GET /login.html`、`GET /app.js`、`GET /style.css`；按 T2 注释既有设计「PC 页面与 JS/CSS 随 T6+ 落地时扩充穷举」；测试改名 `sessionFreeWhitelistIsExactEnumeration` 断言 8 项穷举，无通配符）。计划内基础 wiring，非业务端点。

### PC 页面行为（`app.js`）

- 发起（仅手机号声明）：非 6–20 位数字本地校验；三查失败统一文案防枚举；429 → 「尝试过于频繁，请稍后再试」
- 等待态：显示确认码 + 倒计时（expiresAt ISO → mm:ss，归零后由轮询读 EXPIRED）+ 手机尾号；每 **2.5s** 轮询 status
- 轮询收口：CONFIRMED → `complete` 换发全权 token → 占位后台页（`/api/me` 显示「当前会话：PLATFORM_ADMIN · 身份尾号 8000」）；EXPIRED → 「确认码已过期，请重新发起登录」；VOIDED/CANCELLED → 「该确认已失效，请重新发起登录」；**轮询 401 → 被新发起替代（失效信号，不跳通用登录、不继续轮询）**，同文案
- 重新发起/取消/退出按钮；`beforeunload` 停定时器；**401 统一清 token，唯一例外 = 等待页轮询 401 视为失效信号（`keepTokenOn401`）**

### 实测记录（Playwright 真实浏览器驱动 localhost:8090，后端 PID 200347）

主路径与全部错误路径均在浏览器实际点击/轮询验证：

| # | 场景 | 结果 | 证据 |
|---|------|------|------|
| 主 | 发起 → 确认码 255609 + 倒计时 → curl 小程序 confirm → 页面自动 complete → 占位页「已确认，登录成功」「当前会话：PLATFORM_ADMIN · 身份尾号 8000」 | 通过 | [04-t7-pc-done.png](t7-evidence/04-t7-pc-done.png) |
| (a) | 未注册手机号 → 统一防枚举文案 + 「返回」按钮回表单 | 通过 | 同会话 snapshot |
| (b) | 小程序 reject → 轮询读到 VOIDED → 「该确认已失效，请重新发起登录」 | 通过 | [05-t7-pc-rejected-voided.png](t7-evidence/05-t7-pc-rejected-voided.png) |
| (c) | 新发起替代旧尝试（curl 二次发起同手机号）→ 旧 PC 轮询 401（console 确认 `/login-confirmation/status` 401）→ 同失效文案 | 通过 | [06-t7-pc-superseded-401.png](t7-evidence/06-t7-pc-superseded-401.png) |
| (d) | 3 次错误确认码（curl，各 400 confirm_rejected）→ VOIDED → 同失效文案（console 无新增 401，证明确为 status=VOIDED 而非 401 路径） | 通过 | [07-t7-pc-wrong-code-3x-voided.png](t7-evidence/07-t7-pc-wrong-code-3x-voided.png) |
| 附 | 1 小时内第 6 次发起 → 429 → 「尝试过于频繁，请稍后再试」+「返回」按钮回表单（顺带验证 btn-back-failed 修复） | 通过 | [08-t7-pc-rate-limited-429.png](t7-evidence/08-t7-pc-rate-limited-429.png) |

- 途中修复：error path (a) 实测发现 `btn-back-failed` 点击无反应（监听器遗漏，`grep addEventListener` 证实）→ Edit 补挂监听后重启后端复测通过。已在最终代码内（`app.js:94`）。
- **未测项**：`btn-cancel` 完整流程——1 小时限流（per identity，5 次/时）在第 6 次发起时命中，无法在窗口内再发起新尝试。代码路径已审（`btn-cancel` → cancel 接口失败也 `restart()` 回表单；cancel 为 T6 后端接口的页面封装，非本任务验收强制项）。限流为按身份计数（DB 查询），未改 DB 数据规避。
- 已知无害噪音：`/favicon.ico` 401（未列入免会话白名单——保持穷举纪律，故意不修）。
- 门禁（WSL 实跑）：plain `mvn -f backend/pom.xml -ntp test` **BUILD SUCCESS 83 total = 23 run + 60 skipped**（与 T6 F6 后基线一致）→ [01-t7-plain-mvn-test.txt](t7-evidence/01-t7-plain-mvn-test.txt)；`./scripts/backend-pg-tests.sh` **EXIT=0 83/83 全绿**（6 个 IT 类全部实际执行）→ [02-t7-gate-backend-pg-tests.txt](t7-evidence/02-t7-gate-backend-pg-tests.txt)；后端实际启动运行日志 → [03-t7-backend-run.log](t7-evidence/03-t7-backend-run.log)。

### 外部未执行项（微信开发者工具/真机，需用户实际操作，不声称联调完成）

- 小程序两端页面（index/login-confirm）仅 `node --check` 语法验证；wx.login 真机换码、UNBOUND 绑定表单真实提交、fakeIdentity 面板切换、确认/拒绝按钮、终态展示均**未在微信开发者工具或真机实测**。
- M1 路径 A 完整联调（真实小程序端 → 后端 → PC 端）**未完成**，需用户用微信开发者工具打开 `miniapp/` 实测后补齐。

### 提交与交接

- 提交范围：`miniapp/`、`backend/src/main/resources/static/`、AuthTokenFilter×2、`notes/implementation-progress.md` 本段、`notes/t7-evidence/`；未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`；不 push、不合并、不勾计划 checkbox、不刷新 dashboard、不启动 T8。
- 停止写入，交回 Sol 复审。建议复审重点：白名单穷举 8 项与测试断言、`app.js` 轮询收口分支（401 不跳通用登录）、miniapp fakeIdentity 纪律（false 不接管 wx.login、切换清 token、绑定前重新取 code）。

### 产品经理同步（2026-09-10）

- 已核对 `9f16ff8` 为 T7 独立提交：最小小程序/PC 页面、静态资源白名单穷举与页面证据均在该提交内；既有 `.gitignore`、specs×2 与 `docs/superpowers/plans/` 未混入。
- 已按证据勾选 request/config、index、login-confirm、login.html 与 commit 五个步骤并刷新 dashboard。**路径 A 联调实录保持未勾选**：微信开发者工具/真机未实际运行，不能以 `node --check` 或 PC Playwright 代替。
- PC Playwright 已覆盖主路径、拒绝、替代旧尝试的 401 收口、三次错码和 429；`btn-cancel` 未完整实测受一小时限流阻断，记录为非强制项。T7 仍待 Sol 复审、Terra 最终验收及用户的 DevTools 实测，不构成 M1 放行或正式 GO；不启动 T8。

### T7 修复轮（Sol 复审待修复 → 修复 + 补强证据，2026-09-10）

Sol 独立复审结论「待修复」：5 个 finding（Standards 阻断×1 + 高×1；Spec 高×1 + 中×2），另有证据分层批评（05/06/07 截图 SHA-256 相同不能区分触发；仓库无 Playwright 脚本/trace/网络日志）。本轮逐一修复并补可区分、可运行证据。

| # | 级别 | finding | 修复 |
|---|------|---------|------|
| 1 | Standards 阻断 | 初态 `state:'loading'` 兼作请求在途判定 → 首次 onShow 的 autoLogin 被自己挡掉，小程序首次打开不登录 | 独立 `_loginInFlight` 标志（展示态不再兼作判定），首次必发起 |
| 2 | Standards 高 | PC 轮询 `setInterval` + 立即轮询，慢响应（>2.5s）时两次 complete 并发 | 串行自续：上次完成才 `setTimeout(pollOnce, 2500)`；`state.attemptId` 变更即交新流程（`app.js:101-143`） |
| 3 | Spec 高 | 身份切换后旧请求在途 → 回调写回旧身份 token | `loginGen` 代次自增 + 回调携带代次，旧代次一律丢弃；切换 `force` 立即以新代次发起（`index.js:31-32,61-77,92-101`） |
| 4 | Spec 中 | 403/404 等非瞬时 4xx 被吞，页面永久等待 | 轮询 catch：401→失效；其余 4xx（排除 408/429 瞬时）→ 停止轮询并提示「登录确认已不可用」；网络/5xx/408/429 瞬时继续 |
| 5 | Spec 中 | 绑定前重取 code 失败后 `binding` 残留 → 表单永久禁用 | getCode fail 与 autoLogin 起点双保险复位 `binding:false`；顺带修 harness 抓到的真 bug：`submitBind` 漏传 `gen` 给 getCode（`}, gen);`，否则代次守卫提前返回、binding 永不复位 |

**证据补强（均为本轮新增、可运行/可区分）**：

- 门禁复跑（WSL 实跑）：plain `mvn -f backend/pom.xml -ntp test` **83 total = 23 run + 60 skipped** → [10-t7-fix-plain-mvn-test.txt](t7-evidence/10-t7-fix-plain-mvn-test.txt)；`./scripts/backend-pg-tests.sh` **EXIT=0 83/83** → [11-t7-fix-gate-backend-pg-tests.txt](t7-evidence/11-t7-fix-gate-backend-pg-tests.txt)；重建 jar 重启后端（PID 212331，静态资源来自 jar）→ [09-t7-fix-backend-run.log](t7-evidence/09-t7-fix-backend-run.log)。
- 浏览器实测（localhost:8090，fetch wrapper 逐请求记 console 网络日志，替代旧截图无法区分的问题）：
  - S1 小程序 reject → 16×PENDING 后 `status:"VOIDED"`（区别于 401 路径）→ [12-t7-fix-S1-reject-console.txt](t7-evidence/12-t7-fix-S1-reject-console.txt)
  - S2 PC 二次发起替代 → 旧页轮询 `-> 401 {"error":"unauthorized"}`（明确 401 收口信号）→ [13-t7-fix-S2-superseded-console.txt](t7-evidence/13-t7-fix-S2-superseded-console.txt)
  - S3 三次错码 → `status:"VOIDED"`（audit 侧 reason=code_fail_limit, fail_count=3 佐证）→ [14-t7-fix-S3-wrongcode-console.txt](t7-evidence/14-t7-fix-S3-wrongcode-console.txt)
  - S4 主路径 → PENDING→CONFIRMED→complete 200→`/api/me` 200 PLATFORM_ADMIN phoneTail 8000（complete 恰一次）→ [15-t7-fix-S4-mainpath-console.txt](t7-evidence/15-t7-fix-S4-mainpath-console.txt)
  - DB 审计链（login_confirmation 全行 + admin_audit id≥13）区分四场景触发：S1 REJECTED / S2 superseded / S3 code_fail_limit / S4 CONFIRMED+COMPLETED → [16-t7-fix-audit-trail.txt](t7-evidence/16-t7-fix-audit-trail.txt)
- **可运行自检 harness×2**（提交进证据目录，node 直跑无依赖）：
  - [t7-miniapp-state-check.js](t7-evidence/t7-miniapp-state-check.js)（mock wx/Page）钉死 finding 1/3/5：首次 onShow 必发起、切换丢弃旧回调（存储最终为新身份 token）、getCode 失败 binding=false —— **全过**
  - [t7-pc-poll-check.js](t7-evidence/t7-pc-poll-check.js)（vm 沙箱跑真实 `app.js`，mock fetch/DOM）钉死 finding 2/4：慢响应（4s > 2.5s 间隔）下 `maxInFlight=1`、`completeCount=1`（旧实现会 2 并发 2 complete）；status 403 → 停止轮询 + 「登录确认已不可用」→ **全过**
- 限流预算说明：S1-S4 用满 per-identity 5 次/小时配额，S5（403 多标签页实景）被 429 阻挡（窗口未释放）；finding 2/4 已由 PC harness 以可运行断言覆盖，无需等窗口。

**提交与交接**：提交范围 = `miniapp/`（index.js 修复 1/3/5）、`backend/src/main/resources/static/app.js`（修复 2/4）、`notes/implementation-progress.md` 本段、`notes/t7-evidence/`（新增 09-16 + harness×2）；未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`；不 push、不合并、不勾计划 checkbox、不刷新 dashboard、不启动 T8。停止写入，交回 Sol 复审。

### T7 修复轮 2（Sol 复审 NO-GO → 跨代次守卫 + 凭证处置，2026-09-11）

Sol 复审 `f7ff30e` 结论 NO-GO：两个 P1 代码 finding（旧异步请求破坏新流程 / getCode 成功漏守卫）+ 提交含明文凭证 + 路径 A 未完成。本轮处置：

**P1-1 PC 跨代次守卫（app.js）**：pollOnce 捕获 attemptId 即代次，**每次 await 后、任何副作用前**校验 `state.attemptId` 仍为捕获值——旧 status 迟到的 VOIDED/EXPIRED/CANCELLED、旧 401、旧 complete 回包均不得影响新流程的 token/attemptId/视图；`completeLogin(attemptId)` 携代次参数，请求内/后双重校验；`api()` 401 清理改为**只删本请求实际使用的 token**（`getItem(TOKEN_KEY) === 捕获 token`），旧请求迟到的 401 不再清掉新 token；startLogin 加 `startSeq` 代次（双击并发发起时旧响应丢弃）。

**P1-2 miniapp getCode 成功守卫（index.js）**：`wx.login.success` 在调用 `cb` 前校验 `gen !== this.loginGen` 即丢弃——旧取码成功不再发出 `/bind`/`/session` 请求（响应侧守卫无法撤销已发生的服务端副作用）。

**回归断言（harness 扩展，node 直跑全过）**：
- [t7-pc-poll-check.js](t7-evidence/t7-pc-poll-check.js) 新增 T-C/T-D/T-E：旧 status VOIDED 迟到 / 旧 401 迟到 / 旧 complete 迟到回包，各断言新流程 token=B-token、attemptId=TB、视图不变 —— **全过（T-A..T-E 五项）**
- [t7-miniapp-state-check.js](t7-evidence/t7-miniapp-state-check.js) 新增 S4：绑定取码在途切换身份 → 旧取码成功 `/bind` 请求数为 0（防服务端副作用）—— **全过（S1..S4 四项）**

**凭证处置（P1-3）**：5 个泄漏 token 定位 `session` 表（id 9/10/12/13 受限会话服务端已 revoked；**id 14 S4 全权 PLATFORM_ADMIN 会话 revoked=false 且未过期——已 `UPDATE session SET revoked=true`**）；证据 12-15 的 token 与 confirmCode 全部替换为 `<redacted>`（attemptId 保留可追溯）；12-15 的 PNG（内嵌控制台含 token）已删除；以上通过 `git commit --amend` 改写原提交（现为 `5d78a03`），当前可达分支历史无明文凭证（旧 `f7ff30e` 对象仍存于本机 reflog，仅不再被分支/普通 ref 引用；彻底清除需另行授权 reflog 过期与对象清理，未执行）。12-15 仍保留完整网络日志序列作为区分证据。

**本轮未改后端 Java**：门禁证据沿用 round-1（plain mvn 83 total / pg-tests 83/83，见 10/11），无需重跑；未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。停止写入，交回 Sol 复审。

### T7 修复轮 3（Sol 复审 NO-GO → flowSeq 贯穿全部异步出口，2026-09-11）

Sol 复审 `5c66b0b` 结论 NO-GO：P1 指出 `startSeq` 只守 success，三个异步出口仍有迟到旧回包破坏新流程的路径。本轮修复：

**app.js 统一流程代次 `flowSeq`**（替代 `startSeq`，start/cancel/logout 共用）：
- 每次用户动作（start/cancel/logout）进入时 `++flowSeq` 捕获代次；**每个 `await` 后、任何 UI 副作用前核对 `seq === flowSeq`**，不等则返回（迟到旧回包一律不覆盖/不清除新流程）。
- start：代次递增移到手机号校验**之后**（无效输入不作废在途动作）；catch 分支补代次守卫——旧发起迟到失败（双击 A 500）不再把 waiting 覆盖为 failed（闭合 P1 反例 1 + P2-1 等待页持续呈现）；成功接管时 `stopTimers()` 清旧流程轮询/倒计时定时器（harness 定时器追踪抓到：快速二次发起会残留旧 pollTimer 形成双轮询链，串行不变量被破坏）。
- cancel：回包后核对代次再 `restart()`——先返回的取消允许新流程启动后，迟到的旧取消回包不再清空新 token/attempt（闭合反例 2）。
- logout：回包后核对代次再 `resetFlow()`——期间建立的新流程不被旧退出清除（闭合反例 3）。
- pollOnce/completeLogin 保持 attemptId 代次（轮询为后台续行非用户动作，round-2 已闭合其迟到回包）。

**回归断言（PC harness 新增 T-F/T-G/T-H，node 直跑全过）**：
- T-F 旧发起迟到 500 → 新流程保持 waiting、不被覆盖为 failed；
- T-G 迟到取消回包 → 新流程 token/attemptId/视图保持、不被带回表单；
- T-H 迟到退出回包 → 期间建立的新流程保持、不被清除。
- **PC harness 八项（T-A..T-H）+ miniapp 四项（S1..S4）全部通过**；`node --check` 全过。

**历史口径更正（P2-2）**：round-2「明文凭证不再存在于仓库历史」表述过满，更正为「当前可达分支历史无明文凭证」——旧 `f7ff30e` 对象仍存于本机 reflog（不被分支/普通 ref 引用）；彻底清除需另行授权 reflog 过期与对象清理，未执行。DB 只读复核 session 9/10/12/13/14 均 `revoked=true`。

**本轮未改后端 Java**：门禁证据沿用 round-1（83 total / 83-83）；未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。DevTools/真机联调仍待用户实际操作。停止写入，交回 Sol 复审。

### Sol 本地修复复审归档（2026-09-11）

- 复审结论：**本地修复复审通过，Standards 与 Spec 无新 finding**。详情见 [t7-sol-review.md](t7-sol-review.md)。
- `04fa99c` 的 `flowSeq` 已贯穿 start/cancel/logout 全部异步出口；PC harness T-A 至 T-H、小程序 harness S1 至 S4 与四个 `node --check` 均通过，无残留定时器。
- 当前可达分支历史中的 token/confirmCode 已脱敏，含密 PNG 已删除；旧 `f7ff30e` 仅保留于本机 reflog，未执行 reflog/object 清理。完整 PostgreSQL 门禁沿用修复轮 1 的 83/83 证据，本轮未重跑。
- 微信开发者工具/真机路径 A 未执行，T7 保持外部未就绪；不安排 Terra 最终验收、不启动 T8，M1 与正式 GO 均未发生。

### T7 修复轮 4（Terra 验收 NO-GO → 三发现最小修复，2026-09-11）

Terra 独立验收结论 NO-GO（现场主路径证据有效）：2 个 P1 + P2 + P3，按指示「给两个迟到回包加'仅当前 token/流程仍一致才写状态'的守卫，补两条 harness 反例，再处理终态与占位页跳转」实施：

**P1-1 旧请求 401 清新 token（request.js / api.js）**：小程序 request.js 原无条件 `removeStorageSync`——旧身份 A 的迟到 401 会清掉已切换的 B token（违反 Spec P1 fake 身份切换后的会话隔离）。修复：请求时捕获实际使用的 token，401 仅当 `wx.getStorageSync(存储) === 捕获 token` 才清除。PC 侧共享 fetch 封装自 app.js 抽出为 `static/api.js`（login/tenants 两页共用，捕获 token 守卫居其中）。

**P1-2 PC 迟到 /api/me 覆盖新会话（tenants.js）**：`loadMe()` 迁至新占位页 `tenants.html`/`tenants.js`（completeLogin 成功跳转该页），每个 await 后核对「当前存储仍为发起时捕获 token」才写会话信息；401 且当前已无 token（api 已按守卫清除）→ 回登录页；退出同理——期间被换成另一有效 token 则不清不跳。app.js 删除 done 视图/loadMe/logout（dead code）。

**P2 小程序确认失败终态（login-confirm.js）**：后端 confirm 失败统一 400 无法区分错码/终态 → confirm 400 保留错误提示并 `loadPending(true)`（keepMessage 参数）重拉待确认，以服务端事实定终态：事务已收口（第三次错码 VOIDED）→ pending 为空 → 稳定进入空态卡「当前没有待确认的登录请求」；仍有 pending → 卡片保留可继续重试。

**P3 确认成功跳转 tenants.html（app.js）**：completeLogin 成功不再停留同页 done 视图，`location.href = 'tenants.html'`（T11 前占位页，自带 /api/me 会话展示 + 退出按钮）。

**回归断言（harness 扩展，node 直跑全过，输出见 [17-t7-fix-round4-harness.txt](t7-evidence/17-t7-fix-round4-harness.txt)）**：
- [t7-pc-poll-check.js](t7-evidence/t7-pc-poll-check.js)：T-A 增断言 complete 成功跳转 tenants.html；T-E 增断言旧 complete 不跳转；T-H 改为 tenants 页场景（迟到退出不清换入 token，附同 token 退出正向对照）；新增 T-I（迟到 /api/me 成功回包不覆盖新会话信息，附延迟回包正向对照）——**九项（T-A..T-I）全过、无残留定时器**
- [t7-miniapp-state-check.js](t7-evidence/t7-miniapp-state-check.js)：新增 S5（request.js 401 守卫：旧 A 迟到 401 不清 B；当前 token 401 正常清除）——**五项（S1..S5）全过**
- 六个 `node --check` 全过（api/app/tenants/request/login-confirm/index）

**本轮未改后端 Java**：门禁证据沿用 round-1（plain mvn 83 total / pg-tests 83/83，见 10/11）；`09-t7-fix-backend-run.log` 补录 2026-09-11 12:10 运行尾段（DevTools 主路径联调时追加）。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。DevTools/真机联调仍待用户实际操作。停止写入，交回 Sol 复审与 Terra 验收。

### T7 修复轮 5（Sol 复审 NO-GO → 二 finding 最小修复，2026-09-11）

Sol 复审结论 NO-GO（Standards 通过、0 项阻断；PC T-A..T-I、小程序 S1..S5、六个语法检查独立复跑通过），Spec 二 finding：

**P1 小程序 logout 回调无条件清 token（index.js）**：`logout()` 成功/失败回调直接清 token 并重登——A 身份退出请求在途时切换到 B，A 迟到的 200/401 回调仍会清掉 B 并触发重登（原 S5 只测 request 封装层，未覆盖真实 `logout` 调用方）。修复：发起时捕获 `loginGen` 代次，回包统一走 `afterLogout(gen)`——`gen !== this.loginGen`（期间已切换身份/重新登录）则丢弃，不清 token、不重登；代次一致才清 token + `autoLogin()`。与 getCode/bind/session 共用同一代次，无新状态。

**P2 第三次错码后重拉到「无待确认」清掉终态消息（login-confirm.js）**：confirm 400 走 `loadPending(true)` 复核，原实现 recheck 分支到达 no-pending 时仍走空态分支并清 message——用户只见通用空态，看不到「确认已作废/失败」终态反馈。修复：`loadPending(recheck)` 语义收紧——`recheck=true` 不清空 message；复核到无待确认 → `card:null, terminal:'failed'`（终态卡片：`message || '确认失败，该登录请求已失效，请重新发起'` + 刷新按钮），非通用空态；wxml 新增 failed 终态卡（`wx:elif`，位于 none 之后、空态之前）。另修复 wxml bindtap 陷阱：`bindtap="loadPending"` 会把 event 对象当真值参数传入、误触发 recheck 路径 → 新增无参 `refresh()` 包装方法，三处刷新按钮统一 `bindtap="refresh"`。

**回归断言（harness 扩展，node 直跑全过，输出见 [18-t7-fix-round5-harness.txt](t7-evidence/18-t7-fix-round5-harness.txt)）**：
- [t7-miniapp-state-check.js](t7-evidence/t7-miniapp-state-check.js)：restructure——捕获 `indexDef` 后再 require login-confirm.js 捕获 `lcDef`，`makePage(def)` 参数化（S1..S4 改传 indexDef）；新增 **S6**（真实 `logout()` 调用方反例：在途切换 → 新身份 session 成功写 B/C-token → 旧退出迟到 200 与迟到 401 均不清新 token、`wx.login` 计数不变不重登）、**S7**（confirm 400 → 消息展示 → 自动复核请求发出 → 复核回「无待确认」→ `terminal==='failed'` 且消息保留）——**七项（S1..S7）全过**
- [t7-pc-poll-check.js](t7-evidence/t7-pc-poll-check.js)：无改动，**九项（T-A..T-I）复跑全过、无残留定时器**
- 四个 `node --check` 全过（index/login-confirm/两 harness）

**本轮未改后端 Java、未改 PC 静态页**：门禁证据沿用 round-1（plain mvn 83 total / pg-tests 83/83，见 10/11）；本次提交仅 4 个 miniapp 文件 + 2 个 notes 文件。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。DevTools/真机联调仍待用户实际操作。停止写入，交回 Sol 复审（通过后方进入 Terra 验收）。

### T7 修复轮 6（Sol 复审 NO-GO → 复核请求代次守卫，2026-09-11）

Sol 复审结论 NO-GO（原两项 P1/P2 已确认修复，S1～S7 自检、差异检查与脚本语法检查通过），Spec 新 P1：

**P1 复核 GET 无代次守卫（login-confirm.js）**：错码触发 400 后 `loadPending(true)` 发起的复核 GET 在途时，用户输入正确码确认成功（或拒绝成功），旧复核迟到回包仍会写状态——无待确认 → 把「已确认」覆盖为 `failed`；带 attemptId → 用旧快照重新展示待确认卡。

**修复**：与 index.js `loginGen` 同模式加请求代次 `_pendingGen`（实例属性，不入 data）——每次 `loadPending()` 发起 `const gen = ++this._pendingGen`，success/fail 回调首行核对 `gen !== this._pendingGen` 即丢弃；`confirm()` 成功与 `reject()` 成功（终态变化点）均 `this._pendingGen++` 使在途复核/拉取一律失效。401 reLaunch 分支同受守卫（终态变化后旧回包不跳页）。

**回归断言（harness 扩展，node 直跑全过，输出见 [19-t7-fix-round6-harness.txt](t7-evidence/19-t7-fix-round6-harness.txt)）**：
- [t7-miniapp-state-check.js](t7-evidence/t7-miniapp-state-check.js)：新增 **S8** 钉死交错回包——错码 400 → 复核 GET 在途 → 正确确认成功（`terminal='confirmed'`）→ 旧复核迟到空回包不得覆盖为 failed、带旧快照（attemptId）回包不得重新展示卡片；变体：复核在途时拒绝成功 → 旧复核迟到不得覆盖 rejected 终态——**八项（S1..S8）全过**
- [t7-pc-poll-check.js](t7-evidence/t7-pc-poll-check.js)：无改动，**九项（T-A..T-I）复跑全过、无残留定时器**
- 四个 `node --check` 全过（index/login-confirm/两 harness）

**本轮未改后端 Java、未改 PC 静态页**：门禁证据沿用 round-1（plain mvn 83 total / pg-tests 83/83，见 10/11）；本次提交仅 login-confirm.js + 2 个 notes 文件。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。DevTools/真机联调仍待用户实际操作。停止写入，交回 Sol 复审（通过后方进入 Terra 验收）。

### T7 修复轮 7（Sol 复审 NO-GO → confirm/reject 动作代次守卫，2026-09-11）

Sol 复审结论 NO-GO（Standards 通过：`git diff --check`、语法检查、S1～S8 通过，未触碰既有脏改动），Spec 新 P1：

**P1 confirm/reject 无互斥守卫，乱序回包覆盖终态（login-confirm.js）**：confirm 在途时 reject 按钮仍可点，两条请求回包乱序时——确认成功后，迟到的拒绝 no-op 回包（`rejected:false`）把 `confirmed` 改成 `none`；拒绝成功后，迟到的确认 400 触发复核、把 `rejected` 改成 `failed`。

**修复**：
- `_actionGen` 动作代次（confirm/reject 共用）：发起时 `++_actionGen` 捕获，success/fail 回调首行核对 `gen !== this._actionGen` 即丢弃——非当前动作的回包完全不写页面状态（含 confirm 400 分支不触发复核、401 分支不 reLaunch）
- `reject()` 方法守卫 `if (this.data.confirming) return` + wxml reject 按钮 `disabled="{{confirming}}"`——confirm 在途时拒绝被阻止，杜绝「确认进行中仍可拒绝」的乱序源头
- 与 round-6 的 `_pendingGen`（复核/拉取代次）正交共存：动作回包先过动作代次、终态变化时仍 `_pendingGen++` 使在途复核失效

**回归断言（harness 扩展，node 直跑全过，输出见 [20-t7-fix-round7-harness.txt](t7-evidence/20-t7-fix-round7-harness.txt)）**：
- [t7-miniapp-state-check.js](t7-evidence/t7-miniapp-state-check.js)：新增 **S9** 钉死乱序三形态——9a confirm 在途时 `reject()` 无请求发出（阻止），confirm 400（当前动作）正常触发复核 → failed；9b reject 先发 → confirm 后发（confirm 成功先到 → `confirmed`）→ 迟到 reject no-op 回包不得改成 `none`、不写页面状态；9c reject 先发 → confirm 后发（reject 成功先到，旧代次）→ 不写 `rejected` 终态、保持卡片态，confirm 400（当前动作）正常触发复核 → failed——**九项（S1..S9）全过**
- [t7-pc-poll-check.js](t7-evidence/t7-pc-poll-check.js)：无改动，**九项（T-A..T-I）复跑全过、无残留定时器**
- 四个 `node --check` 全过（index/login-confirm/两 harness）

**本轮未改后端 Java、未改 PC 静态页**：门禁证据沿用 round-1（plain mvn 83 total / pg-tests 83/83，见 10/11）；本次提交仅 login-confirm.js + login-confirm.wxml + 2 个 notes 文件。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。DevTools/真机联调仍待用户实际操作。停止写入，交回 Sol 复审（通过后方进入 Terra 验收）。

### T7 修复轮 8（异步状态机一次收口，2026-09-11）

按 Sol 第 7 轮 NO-GO 指示从逐 finding 打补丁转为一次收口：重写 `login-confirm.js`（四项契约合一），harness 从八项扩到十项，S9/S10 全面改写。代码+证据提交 `6e177d9`（本 progress 单独提交以避免 amend 哈希自引用）。

**契约实现（login-confirm.js 全量重写）**：

1. **confirm/reject 全局互斥（共享 `busy`）**：data.busy 为共享处理中状态——任一动作在途时，另一动作与同动作重复点击均不发第二个请求（WXML 两按钮 `disabled="{{busy}}"` + 两个 handler 内同步守卫 `if (this.data.busy) return` 双保险）；进入动作先置 busy，仅当前动作自己的 success/fail 回包可解除；confirm 按钮文案改中性「处理中…」（不再把拒绝处理中误写成确认中）。`confirming` 字段删除。
2. **动作代次 `_actionGen`**：每次合法动作发起自增并捕获；过期动作回包直接 return——不写 data、不触发复核、不 reLaunch、不清当前动作的处理中状态。当前动作成功才写 confirmed/rejected 终态；失败才恢复可操作；400 确认失败仍按既有规则进入服务端事实复核（`loadPending(true)`）。
3. **拉取/复核代次 `_pendingGen`**：保护初始拉取、刷新与复核；动作成功 `_pendingGen++` 使在途 pending/复核失效；旧 pending 的 success/fail/401 均不覆盖终态、不复活卡片、不跳转。
4. **终态刷新 timer 与生命周期**：终态后 1.5s 回空态刷新保存 `_refreshTimer` 句柄（`_scheduleRefresh()`）；回调执行前确认 `_visible` 且 terminal 仍属本终态流程，否则不发 /pending、不 setData；`onHide`/`onUnload` 走 `_invalidate()`——取消 timer 并推进双代次使在途回包全部失效；`onShow` 复位 busy 并以服务端事实重新拉取，不复用离开前回包。未新增任何框架/库/配置，仅页面实例字段 + 原生 timer。

**回归断言（harness 重写，node 直跑全过，输出见 [21-t7-fix-round8-harness.txt](t7-evidence/21-t7-fix-round8-harness.txt)）**：
- [t7-miniapp-state-check.js](t7-evidence/t7-miniapp-state-check.js)：S1–S8 保留（S7 适配 `confirming`→`busy`；S8 即「旧复核在确认/拒绝成功后返回空或旧快照不覆盖终态、不复活卡片」）；**S9 重写为互斥组**（9a 连续两次 confirm 只发一条请求 + confirmed 稳定；9b confirm 在途时 reject 不发请求 + confirm 400 仍复核 → failed；9c reject 在途时 confirm 不发请求 + rejected 稳定；9d 人为迟到的旧动作回包零副作用——onHide 使代次过期后迟到回包不清 busy、不写 message、不触发复核、不 reLaunch）；**S10 新增生命周期组**（10a confirm 在途 → onHide → 迟到 200 不写终态/不清 busy/不 reLaunch，重新 onShow 复位 busy + 本轮拉取、离开前 pending 迟到回包不复活卡片、本轮结果被接受；10b 复核 GET 在途 → 正确确认成功 → 复核迟到 401 不 reLaunch、不覆盖终态，终态刷新 timer 已排定 → onHide 取消、onUnload 无残留）——**十项（S1..S10）全过**
- [t7-pc-poll-check.js](t7-evidence/t7-pc-poll-check.js)：无改动，**九项（T-A..T-I）复跑全过、无残留定时器**
- `node --check` ×4 全过（index/login-confirm/两 harness）；`git diff --check` 本轮允许范围通过（全树命令被既有脏改动 `project.config.json` 的 CRLF 尾随空白拦截——DevTools 生成文件，禁止触碰，未处理）

**本轮未改后端 Java、未改 PC 静态页、未改 index.js**：门禁证据沿用 round-1（plain mvn 83 total / pg-tests 83/83，见 10/11）；本次提交仅 login-confirm.js + login-confirm.wxml + 2 个 notes 文件。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。DevTools/真机联调仍待用户实际操作。停止写入，交回 Sol 做「累计 T7 异步状态机」复审；Sol 通过才进入 Terra 验收；不自行宣布 T7、M1 或正式 GO。

### T7 修复轮 9（Sol P1-A/P1-B 一次修复，2026-09-11）

按 Sol 复审两个累计 P1 一次修复（本次不改后端 Java，故不复跑后端门禁；PC 静态页本轮有改动）。代码+证据提交 `9aeea0d`（本 progress 单独提交以避免 amend 哈希自引用）。

**P1-A（miniapp 绑定页 submitBind 可重入，index.js）**：WXML `disabled="{{binding}}"` 只管渲染态，handler 可重入；两次 bind 共享 `loginGen` 时迟到回包互相覆盖（成功被失败覆盖为 failed），且可能重复发起服务端 bind。修复 = `submitBind()` 顶部同步守卫 `if (this.data.binding) return;`——绑定处理中禁止二次发起，仅一条 `wx.login → /api/auth/miniapp/bind` 在途；复用既有 `loginGen` 代次守卫（身份切换后旧 bind 迟到 success/fail 零副作用）与 getCode 失败恢复 `binding=false`（可重试），未新增任何框架/字段。

**P1-B（PC 登录页跨标签共享 localStorage 的 token 清理，app.js）**：旧 tab A 的 `invalidate() → resetFlow()` 无条件删共享 token，tab B 已换入新 token 时被 A 删除。修复 = 各流程获得 token 后捕获 `ownedToken`（startLogin/completeLogin 成功后），`clearOwnedToken()` 条件清理：仅当「本流程捕获值仍等于当前 localStorage 值」才删除（另一标签换入新 token → 不动；未获得过 token → 不动），始终复位捕获值；`resetFlow` 统一走 `clearOwnedToken()`，覆盖 invalidate/restart/cancel/失败收口全部清理入口。**实现期根因**：首次编辑遗留了旧的无条件 `resetFlow`（其后定义因函数提升覆盖新实现，`localStorage.removeItem` 成为唯一未守卫删除点），本轮删除该残留后修复生效——调试证据（两 realm 各捕获 token、A 失效收口时 `owned="A-token" cur="B-token"` 不删）确认机制。api.js 既有「捕获 token 401 守卫」已满足，未改动。

**回归断言（harness 扩展，node 直跑全过，输出见 [22-t7-fix-round9-harness.txt](t7-evidence/22-t7-fix-round9-harness.txt)）**：
- [t7-miniapp-state-check.js](t7-evidence/t7-miniapp-state-check.js)：新增 **S11 绑定互斥组**——11a 连续两次 `submitBind()` 仅一次取码/一条 bind（同步守卫防重入）；11b bind 成功后第二个旧 bind 迟到失败 → 仍 bound、token 不变、不进 failed；11c 身份切换后旧 bind 迟到 success/fail 零副作用（token/状态/流程不动）——**十项 + 三项（S1..S11）全过**
- [t7-pc-poll-check.js](t7-evidence/t7-pc-poll-check.js)：新增 **T-J 跨标签三收口**（两个独立 vm 上下文/共享 localStorage：A 持 A-token 轮询，B 新登录换入 B-token；A 迟到 401 / VOIDED / CANCELLED 收口 → A 显示失效视图但 **B-token 保留**）+ **T-K 正向对照**（本标签 token 未被替换 → VOIDED 收口正常清除自身 token）——**九项 + 四项（T-A..T-K）全过、无残留定时器**
- `node --check` ×4 全过；`git diff --check 9f16ff8...HEAD` 累计范围 **exit 0**（09 日志 18-21 行尾随空白已清除，不再被既有脏改动拦截——本次为提交区间比较，与工作树无关）

**本轮未改后端 Java、未改 api.js**：门禁证据沿用 round-1（plain mvn 83 total / pg-tests 83/83，见 10/11）；本次提交仅 app.js + index.js + 2 个 harness + 22 号证据 + 09 日志空白修复。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。DevTools/真机联调仍待用户实际操作。停止写入，交回 Sol 做「累计 T7 异步状态机」累计复审；Sol 通过才进入 Terra 验收；不自行宣布 T7、M1 或正式 GO。

### T7 修复轮 10（Sol 累计 P1：旧 tab 越权请求守卫，2026-09-11）

**Finding（Sol 累计复审剩余 P1）**：旧 PC 标签 A 的流程在 B 标签写入新 token 后，下一轮仍会经 `api()` 从共享 localStorage 取到 B-token 并携带它请求旧 attempt；服务端按 B-token 判 401 时，api.js 按「本请求实际使用的 token」合法清掉 B-token。Round-9 的 `clearOwnedToken()` 只守住了清理侧，未守住请求发出侧。

**修复（仅 app.js，api.js 零改动——问题在旧流程不应携带新 token 发请求）**，代码+证据提交 `ff13435`（本 progress 单独提交以避免哈希自引用）：

- `ownsCurrentToken()`：仅当本流程捕获的 `ownedToken` 非空且仍严格等于当前 `localStorage.getItem(TOKEN_KEY)` 才 true。
- 三个「旧流程将发出受限请求」的入口前置检查（调 `api()` 前）：`pollOnce()` 首行（`!attemptId` 检查后，覆盖每轮自续）、`completeLogin()` 首行（覆盖 CONFIRMED 响应与 complete 之间的换入窗口）、cancel 点击 handler（`++flowSeq` 后）。失守卫：不调 `api()`、不清 localStorage、复用 `invalidate('该确认已失效，请重新发起登录')` 收口本标签 attempt/timer + 既有失效视图（invalidate 内部仍只走 `clearOwnedToken()` 条件清理）。
- `startLogin()` 不设守卫（用户在当前标签页主动新发起；成功响应照旧更新 `ownedToken`）；保留 Round-9 全部既有机制，未引入任何通用跨标签框架。

**回归断言（harness 扩展，node 直跑全过、双跑稳定，输出见 [23-t7-fix-round10-harness.txt](t7-evidence/23-t7-fix-round10-harness.txt)）**：

- [t7-pc-poll-check.js](t7-evidence/t7-pc-poll-check.js) 新增 **T-L/T-M/T-N 跨标签越权请求守卫**（沿用 T-J 双 vm 上下文/共享 localStorage 模式，B 标签真实 startLogin 换入 B-token）：T-L——A 首轮 status PENDING 排定下一轮后 B 换入，A 下一轮触发 → 零新 status 请求、B-token 保留、A 清自己 attempt/timer/显示失效视图；T-M——A 已收 CONFIRMED、B 在 complete 请求发出前换入 → 零 complete 请求、不删 B-token、不跳转；T-N——B 在旧 A 点击 cancel 前已换入 → 零 cancel 请求、B-token 保留。三场景均断言 B 流程不受影响（TB 保持）。与 T-J 互补：T-J 钉「请求在途时 B 换入」（api.js 捕获 token 守卫负责），本轮钉「请求发出前 B 已换入」（归属守卫负责）。
- **T-A..T-E 直设内部状态的 setup 补 `ownedToken`**（T-A/T-B 同时补 store token）：真实流程必经 startLogin 捕获 ownedToken，直设须同步补齐，否则首轮即被守卫拦截、原有场景失义——不是行为变更，是 setup 与真实流程状态对齐。
- 16 项全过（T-A..T-I + T-J×3 + T-K + T-L/T-M/T-N）、无残留定时器（含新增尾部 `activeTimers` 断言）；`node --check` ×2（app.js / PC harness）；`git diff --check 9f16ff8...HEAD` **exit 0**。

**本轮未改后端 Java、未改 api.js、未改小程序文件**：Java 门禁未重跑（无后端改动，门禁证据沿用 round-1，见 10/11）；DevTools/真机联调未执行项如实保留，仍待用户实际操作。本次提交仅 app.js + PC harness + 23 号证据 + 本记录。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。停止写入，交回 Sol 做「累计 T7 异步状态机」累计复审；Sol 通过才进入 Terra 验收；不自行宣布 T7、M1 或正式 GO。

### T7 修复轮 11（Sol 累计复审 P1：complete 成功回包后的归属核对，2026-09-11）

**Finding（Sol 累计复审 NO-GO，唯一 P1）**：`completeLogin()` 只在发请求前检查 `ownsCurrentToken()`，成功回包后未复查——交错：A 用 A-token 发出 complete → B 标签换入 B-token → A 成功回包到达（attemptId 未变）→ 无条件把 B-token 覆盖成 A-full-token 并跳转。Round-10 的 T-M 只覆盖「发 complete 前换入」，未覆盖「complete 在途期间换入」。Standards 通过 0 finding（小程序 S1–S11、累计 diff/语法检查均过；Sol 独立执行窗口实际输出至 T-G，其余采用提交内证据）。

**修复（仅 app.js，一处守卫）**，代码+证据提交 `73d868c`（本 progress 单独提交以避免哈希自引用）：complete 成功回包后、写 token/跳转前复查 `ownsCurrentToken()`——在途期间换入新 token → 只本标签 `invalidate()`（不写 token、不跳转；attemptId 同标签接管检查仍在前）。顺带核过其余回包路径无同类写点：status 回包只读（CONFIRMED 转发 completeLogin 受双守卫、PENDING 重排后下轮守卫、终态走条件清理）；cancel 成功只 `restart()`；startLogin 是用户主动新发起不在守卫面。

**回归断言（harness 扩展，node 直跑全过、双跑稳定，输出见 [24-t7-fix-round11-harness.txt](t7-evidence/24-t7-fix-round11-harness.txt)）**：

- [t7-pc-poll-check.js](t7-evidence/t7-pc-poll-check.js) 新增 **T-O complete 在途换入**（双 vm 上下文/共享 localStorage，B 标签真实 startLogin）：A 用 A-token 发出 complete（1.5s 延迟）→ 在途期间 B 换入 B-token → 成功回包到达 → B-token 保留（不覆盖成 A-full-token）、不跳转 tenants.html、A 清自己 attempt/timer/显示失效视图、complete 恰一次、B 流程不受影响。与 T-M 互补：T-M 钉「发出前换入」（请求都不发），T-O 钉「发出后换入」（回包不落地写）——T-O 在父提交（`ff13435`）上会以 B-token 被覆盖 + 跳转双断言失败，具判别力。
- 17 项全过（T-A..T-I + T-J×3 + T-K + T-L/T-M/T-N + T-O）、无残留定时器；`node --check` ×2；`git diff --check 9f16ff8...HEAD` **exit 0**。

**本轮未改后端 Java、未改 api.js、未改小程序文件**：Java 门禁未重跑（无后端改动，门禁证据沿用 round-1，见 10/11）；DevTools/真机联调未执行项如实保留，仍待用户实际操作。本次提交仅 app.js + PC harness + 24 号证据 + 本记录。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。停止写入，交回 Sol 做累计复审；Sol 通过才进入 Terra 验收；不自行宣布 T7、M1 或正式 GO。

### T7 修复轮 12（自查发现：tenants 退出归属守卫，2026-09-11）

**背景**：轮 11 交付后主开发者问「还有同类问题吗」——按新立纪律（枚举式契约只修列出点≠危险类闭合；T6 F6 与 T7 轮 11 两轮同病）对「旧流程对共享 token 的一切读/写/删」做全点扫描，**在送 Sol 复审前**发现 1 个同类真残留，主开发者裁定方案 A（立即修）。

**同类面扫描结果（全点清单，供复审裁断）**：

- 登录页 app.js：三入口发出侧（轮 10 归属守卫）/ complete 落地侧（轮 11 归属守卫）/ 失效清理（轮 9 条件清理）——已闭合；
- `startLogin` 成功回包写 token——**申报豁免**：用户在当前标签主动新发起，写 token 是该流程契约本身；双标签并发发起属用户意图冲突，最后写者胜是浏览器登录标准语义（Sol 轮 10/11 均未列）；
- `startLogin` 请求携带当前 B-token——**无害已证**：`POST /api/auth/login/pc` 在 `SESSION_FREE_WHITELIST`（`AuthTokenFilter.java:35`），过滤器直通不校验 → 该请求不可能 401 → api.js 的 401 清除不可能触发；
- tenants 页 loadMe / logout 迟到回包（Terra P1-1/P1-2，T-H/T-I）——已闭合；loadMe 发出侧只读无害（GET /api/me 无服务端变更，200 路径不删 token，展示的就是当前共享会话）；
- **tenants logout 点击发出侧——同类真残留（本轮修复）**：A 标签 complete 后停在 tenants.html（持 A-full-token），B 标签登录换入 B-token 后 A 点「退出登录」→ 捕获的是 B-token → 携带它注销（**服务端吊销 B 的会话**）→ 既有回包守卫核对 current===captured（都是 B-token）通过 → removeItem 删 B-token + 跳登录——与轮 10 P1 同构：守了迟到回包侧、没守点击时归属；
- 小程序侧无此类（单实例无跨标签共享，旧身份回包已全量代次守卫，S1–S11 在档）。

**修复（仅 tenants.js）**，代码+证据提交 `5801687`（本 progress 单独提交以避免哈希自引用）：载入时捕获 `pageToken`（本页进入时的会话，退出归属锚）；退出点击时共享 token 已被其他标签页换入新会话（或本页不曾有会话）→ 不发 logout 请求、不清共享 token，只回登录页；仍拥有 → 既有迟到回包守卫路径不变（捕获 token 锚定 pageToken）。

**回归断言（harness 扩展，node 直跑全过、双跑稳定，输出见 [25-t7-fix-round12-harness.txt](t7-evidence/25-t7-fix-round12-harness.txt)）**：

- 新增 **T-P 退出归属**（`makeTenantsPage` 独立页面上下文，载入 A-full-token）：换入 B-token 后点退出 → **零 logout 请求**（不吊销 B 的服务端会话）、B-token 保留、只回登录页。与 T-H 互补：T-H 钉「发出后换入」（迟到回包守卫），T-P 钉「换入后才点」（点击时归属守卫）。
- **T-H 重构（语义保真）**：新增点击时归属守卫后，原写法（载入 seed-token 后 setItem A 再点击）请求根本不会发出、迟到回包侧失义——重构为独立页面上下文载入 A-token（pageToken=A），并加 `hLogouts===1` 断言证明请求确已发出（守卫断言非空）；正向对照（同 token 退出正常清除+跳转）同步重构为独立页面。
- 19 项全过、无残留定时器；`node --check` ×2（tenants.js / PC harness）；`git diff --check 9f16ff8...HEAD` **exit 0**。

**本轮未改后端 Java、未改 api.js、未改 app.js、未改小程序文件**：Java 门禁未重跑（无后端改动，门禁证据沿用 round-1，见 10/11）；DevTools/真机联调未执行项如实保留，仍待用户实际操作。本次提交仅 tenants.js + PC harness + 25 号证据 + 本记录。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。停止写入，交回 Sol 做累计复审；Sol 通过才进入 Terra 验收；不自行宣布 T7、M1 或正式 GO。

### T7 修复轮 13（Terra 最终验收 P1：轮询代次守卫，2026-09-12）

**Finding（Terra 最终验收 NO-GO，唯一 P1）**：`pollOnce()` 发出 status 请求后只核对 `attemptId`。用户点取消时 cancel handler 虽递增 `flowSeq`，但不改 `attemptId`、也不清流程（收口要等 cancel 回包后 `restart()`）——交错：A 等待态、status(A) 在途 → 用户点取消（cancel 回包延迟）→ status(A) 返回 `CONFIRMED` → attemptId 核对通过 → 旧流程调 `completeLogin()` 并换发全权 token、跳转 tenants.html。取消请求尚未返回时登录已发生。`completeLogin()` 也未核对该轮询所属的 `flowSeq`。

**修复（仅 app.js，复用既有 flowSeq/attemptId 守卫，零新增接口/依赖/配置/DDL/页面）**，代码+证据提交 `3f79ede`（本 progress 单独提交以避免哈希自引用）：

- `pollOnce()` 发起时捕获 `const seq = flowSeq`（与 attemptId 并列为双代次）；status 回包后任何副作用前核对 `seq === flowSeq`（新增，先于 attemptId 核对）∧ `state.attemptId === attemptId`——取消在途的旧 status 回包（CONFIRMED/EXPIRED/VOIDED/CANCELLED/401/4xx）一律丢弃；catch 分支同序核对；尾部 PENDING 重排也核 `seq === flowSeq`（取消在途时不再排下一轮）。
- `completeLogin(attemptId, seq)`（唯一调用方是 pollOnce CONFIRMED 分支，签名加参）：发请求前核对 `seq === flowSeq`（旧 CONFIRMED 不得再发起 complete）；complete 失败回包与成功回包后同样核对——取消后的旧 complete 回包不换发全权 token、不跳转、不打扰（丢弃，非失效视图）。既有 token 归属守卫（轮 10/11）与 attemptId 接管核对全部原样保留、未放宽。

**回归断言（harness 扩展，node 直跑全过、双跑稳定，输出见 [26-t7-fix-round13-harness.txt](t7-evidence/26-t7-fix-round13-harness.txt)）**：

- 新增 **T-Q 取消在途旧 CONFIRMED**：A 等待态、status 在途（1.5s）→ 点取消（cancel 回包 3s 延迟在途）→ status 返回 CONFIRMED → 断言 `/complete` 调用数 0、无全权 token 写入（受限会话保持）、无 `tenants.html` 跳转；cancel 回包到达后正常收口回表单（attempt 清空、idle 视图、token 条件清除、轮询定时器停）。**判别力为实测**：把 harness 指向旧基线（`5801687` 的 app.js）直跑——T-A..T-P 18 项全过、T-Q 第一条断言即失败（`complete 1 !== 0`，exit 1），即 Terra 复现交错；修复后全过。
- 20 项全过（T-A..T-I + T-J×3 + T-K + T-L/T-M/T-N + T-O + T-P + T-Q）、无残留定时器；小程序 harness S1..S11 双跑全过（本轮无小程序改动，行为保持验证）；`node --check` ×2（app.js / PC harness）；`git diff --check 9f16ff8...HEAD` **exit 0**。

**同类面扫描（危险类：用户动作后旧流程的存活副作用——按枚举契约只修列出点≠危险类闭合的纪律，全点清单供复审裁断）**：用户动作 = 取消点击（`++flowSeq` 先于归属守卫，任何路径必增代次）/ 新发起（既有 startLogin seq 守卫）。逐点：

- 旧 status 在途回包 CONFIRMED → complete：本轮修复（T-Q 钉死）；
- 旧 status 在途回包 EXPIRED/VOIDED/CANCELLED → invalidate：同受轮询 seq 守卫拦截（先于 switch 分支）——取消在途时旧终态回包不再闪失效视图，由 cancel 回包统一收口回表单；
- 旧 status 在途回包 401/4xx → invalidate：catch 分支同受 seq 守卫拦截；
- 旧 status 在途回包 PENDING → 重排下一轮：尾部 seq 核对，取消在途时不再排；
- 旧 complete 在途回包（成功/失败）：completeLogin 双侧 seq 核对，不写 token、不跳转、不打扰——本轮修复覆盖用户指令「避免取消后的旧 complete 请求或回包换发/覆盖 token」；
- 旧 complete 请求本体（点击前已在途）：客户端无法撤回已发请求，服务端确认事务原子状态机收口（CANCELLED 终态后 complete 拒绝 4xx，回包被双侧守卫丢弃）；
- 点击后才排定的旧 pollTimer 在 cancel 在途回包窗口内触发：该轮 pollOnce 以点击后代次发起（seq 为当前值，守卫不拦、也不应拦——attempt 仍存活、token 仍是自己的，status 为只读请求）；若回包 CONFIRMED 则照常 complete（服务端已终态、miniapp 确实在先，登录是服务端权威结果）；若回包 CANCELLED/401 则 invalidate 后被 cancel 回包的 restart 覆盖回表单——**申报豁免**：属服务端权威的并发动作竞速，无跨标签 token 损害，语义自洽，未加「点击即 stopTimers」超契约改动，请复审裁断；
- 倒计时 timer 在 cancel 在途窗口内继续渲染：纯展示、cancel 回包 restart 即停，无害；
- 用户点「重新发起/失效返回」（restart，不增代次不清 attemptId 前的）期间旧 complete 回包：attemptId 接管核对（既有）+ 归属守卫（轮 11）双拦，已闭合；
- tenants 页/小程序：不共享本页 flowSeq（独立文档/独立实例），小程序旧身份回包全量代次守卫已在档（S1..S11），无需改动。

**本轮未改后端 Java、未改 api.js、未改 tenants.js、未改小程序文件**：Java 门禁未重跑（无后端改动，门禁证据沿用 round-1，见 10/11）；DevTools/真机联调未执行项如实保留，仍待用户实际操作。本次提交仅 app.js + PC harness + 26 号证据 + 本记录。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。停止写入，交回 Sol 做累计只读复审；Sol 通过才进入 Terra 验收；不自行宣布 T7、M1 或正式 GO。

### T7 修复轮 14（Sol 复审 P1：取消点击即停已排定轮询，2026-09-12）

**Finding（Sol 轮 14 复审 NO-GO，新增 P1；原 Terra 轮 13 发现已确认修复）**：取消只递增 `flowSeq`，没有立刻停止已排定的 `pollTimer`。上一轮 PENDING 已排 timer → 点击取消（cancel 回包延迟）→ timer 到点触发 `pollOnce()`——该轮以点击后代次发起（代次/归属守卫均不拦），读到 `CONFIRMED` 仍可调 `/complete` 换发全权 token 并跳转。该交错不受 T-Q 覆盖，违反取消操作应收口旧流程的要求。此即轮 13 同类面扫描申报豁免第 2 项，Sol 裁定豁免不成立——主开发者裁定后本轮闭合。

**修复（仅 app.js 一处，最小改动）**，代码+证据提交 `e7c519e`（本 progress 单独提交以避免哈希自引用）：cancel 点击 handler 在 `++flowSeq` 后立即 `stopTimers()`——已排定的下一轮 status 与倒计时立即停。与 `startLogin` 新发起接管时的 `stopTimers()` 同纪律（用户动作即收口旧流程的 timer），不新增状态机（Sol 提示的 `cancelling` 状态方案更重，不需要）。既有代次/归属守卫全部原样保留。

**回归断言（harness 扩展，node 直跑全过、双跑稳定，输出见 [27-t7-fix-round14-harness.txt](t7-evidence/27-t7-fix-round14-harness.txt)）**：

- 新增 **T-R 取消点击即停已排定轮询**：A 首轮 status PENDING、下一轮 timer 已排定（2500ms）→ 点取消（cancel 回包 3s 延迟在途）→ timer 到点 → 断言**零第二个 status 请求**、零 complete、无全权 token 写入（受限会话保持）、无 `tenants.html` 跳转；cancel 回包到达后正常收口回表单（attempt 清空、idle 视图、token 条件清除、定时器停）。**判别力为实测**：harness 指向轮 13 基线（`3f79ede` 的 app.js）直跑——T-A..T-Q 19 项全过（**轮 13 修复无回归**），T-R 第一条断言即失败（`rStatus 2 !== 1`，exit 1）——timer 到点照发第二个 status 并读到 CONFIRMED，即 Sol 复现交错；修复后 21 项全过。
- 21 项全过、无残留定时器；小程序 harness S1..S11 双跑全过（本轮无小程序改动，行为保持验证）；`node --check` ×2（app.js / PC harness）；`git diff --check 9f16ff8...HEAD` **exit 0**。

**轮 13 记录更正（Sol 复审指出，如实修订）**：①轮 13 节申报豁免第 2 项（「点击后才排定的旧 pollTimer 在 cancel 在途窗口内触发——属服务端权威的并发动作竞速」）经 Sol 裁定为 P1，豁免理由不成立：取消语义 = 点击即收口旧流程，timer 属于被取消的流程；正确处置是本轮的点击即停 timer，且代码已有先例（startLogin 接管时即停）——对称性维度（同类用户动作对旧流程 timer 的处置一致）当时未核到。②「零 complete / 零签发」措辞边界：客户端断言只覆盖「不调 `/complete`、不落 token、不跳转」；已发出的 `/complete` 无法由浏览器撤回，服务端是否签发会话客户端不可保证——后续记录不得以「零签发」描述客户端守卫效果。

**同类面扫描（危险类：用户动作后旧流程的存活定时器/排定任务——timer 释放对称性）**：

- startLogin 新发起接管 → `stopTimers()`（既有，app.js startLogin 内）——已闭合；
- cancel 点击 → `stopTimers()`（本轮修复）——闭合，与 start 对称；
- restart（重新发起/失效返回按钮）→ `resetFlow()` 内含 `stopTimers()`（既有）——已闭合；
- invalidate 全部入口 → 内含 `stopTimers()`（既有）——已闭合；
- beforeunload → `stopTimers()`（既有）——已闭合；
- 点击时 status 请求已在途（非 timer）：clearTimeout 撤不掉已发请求，其回包由轮 13 代次守卫丢弃、尾部不再排下一轮——已闭合（T-Q 钉死）；
- 连点取消两次：第二次 `++flowSeq` 使第一次回包的 `seq !== flowSeq` 不 restart、只第二次收口——行为自洽，无 timer/请求损害；
- tenants.js：无任何定时器（loadMe 一次性、logout 无 timer）——不适用；
- 小程序：终态刷新 timer 生命周期（onHide/onUnload 取消、旧回包不复活）S10 已钉死——已闭合。

**本轮未改后端 Java、未改 api.js、未改 tenants.js、未改小程序文件**：Java 门禁未重跑（无后端改动，门禁证据沿用 round-1，见 10/11）；DevTools/真机联调未执行项如实保留，仍待用户实际操作。本次提交仅 app.js + PC harness + 27 号证据 + 本记录。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。停止写入，交回 Sol 做累计只读复审；Sol 通过才进入 Terra 验收；不自行宣布 T7、M1 或正式 GO。

### M1 修复轮（Astra 里程碑 NO-GO 三项：P1 持久绑定 / P1 静态资源白名单 / P2 发起免鉴权，2026-09-12）

**Finding（Astra M1 里程碑复审 NO-GO）**：①P1——确认尝试与发起它的受限 session 无持久绑定：`complete(sessionIdentityId, restrictedSessionId, attemptId)` 只核对 `confirmation.adminIdentityId == sessionIdentityId`（身份级）；login_confirmation 无承载字段 → 同身份新尝试 B 的受限会话可完成旧已 CONFIRMED 尝试 A（CAS 在 B 的会话行上胜出并签发全权会话），且 CONFIRMED 尝试不随新发起作废（只作废 PENDING）→ 旧尝试可被逐个新会话重复换发。②P1——静态资源免会话白名单缺 `GET /api.js`、`GET /tenants.html`、`GET /tenants.js`（login.html 引用 api.js；complete 成功即跳转 tenants.html/tenants.js——匿名不可载，登录流被自身过滤器截断）。③P2——PC 新发起携带现有 token：startLogin 未设 needAuth → api.js 注入共享存储中他标签的全权 token；AuthController 三查失败返回 401（统一文案）→ api.js 按「本请求实际使用的 token」合法清除该 token（轮 10 豁免②被推翻——当时只论证了过滤器层白名单直通，漏了 controller 层业务 401）。

**修复**（代码+证据提交 `71ba802`；本 progress 单独提交以避免哈希自引用）：

- **P1-1 持久绑定**：新增 `V3__login_confirmation_restricted_session.sql`——`ALTER TABLE login_confirmation ADD COLUMN restricted_session_id bigint REFERENCES session (id);`（可空：存量行 NULL = 未绑定，服务层按不匹配拒绝 fail-closed；不回填、不 NOT NULL——绑定是修复后新签尝试的语义）；`LoginConfirmation` 域加字段；`SessionService.IssuedSession` 增第三组件 `sessionId`（MyBatis-Plus IdType.AUTO insert 回填行 id；唯一构造点在 issue()，既有调用方只用 .token()/.expiresAt() 不受影响）；`initiatePcLogin` 调序——先签受限会话、再 insert confirmation，同事务把 `restricted.sessionId()` 写入绑定列（不新增 UPDATE、不动事务边界，作废 PENDING/撤销旧受限会话逻辑原样）；`complete()` 前置守卫增第四条件 `!restrictedSessionId.equals(confirmation.getRestrictedSessionId())`。语义保持：确认码、凭证等值、原子消费（grant 域锁 + 会话行 CAS 门闩原样保留，绑定核对在其前）、旧 PENDING 被新发起作废（原样）；CONFIRMED 尝试换发后仍停留 CONFIRMED 态但不可重放（绑定会话已撤销 + 任何其他会话绑定不匹配）——未新增 COMPLETED 终态、未改状态机。
- **P1-2 白名单**：`SESSION_FREE_WHITELIST` 逐项加 `GET /api.js`、`GET /tenants.html`、`GET /tenants.js`（method+path 精确枚举，无通配符——noWildcardInAnyWhitelist 单测同守）；`AuthTokenFilterWhitelistTest.sessionFreeWhitelistIsExactEnumeration` 同步；`AuthTokenFilterIT.whitelistExactMatchAndMethodVariants` 增真实 HTTP 栈断言——六静态资源（含既有三项）匿名 GET 200 + 非空正文（String 读取：HTML/JS 响应无 Map 消息转换器）、`GET /unlisted.js` 401（未列资源仍受保护，过滤器先拒非 404）、`POST /api.js` 401（method 精确性）。
- **P2 发起免鉴权**：app.js `startLogin` 的 login/pc 调用加 `needAuth: false`（api.js 既有支持：false 时既不注入 Bearer 也不做 401 清除）；api.js 零改动。

**回归断言（输出见 [28-m1-fix-astra-harness.txt](t7-evidence/28-m1-fix-astra-harness.txt)）**：

- 新增 IT `completeRequiresOriginatingRestrictedSession`（LoginConfirmationIT）：A 确认 → 发起 B（A 停留 CONFIRMED、A 会话被撤销）→ **B 的 token 完成 attemptId_A → 400 且不签发任何全权会话**（Astra 命名场景，断言先行）→ 绑定落库核验（A↔已撤销会话行、B↔活会话行，SQL 行级核验非内存推导）→ A 自己的 token 完成 A → 401（会话已随 B 发起撤销，过滤器收口）→ 绑定置 NULL（存量行形态）→ 400（fail-closed）→ 正向对照 C 确认并完成 → 200 且恰一条 PC 全权会话。**判别力实测**：工作树把 LoginConfirmationService.java 临时回退为基线（f994ad5）内容（git diff 该文件为空验证逐字节一致）单跑本用例——`跨会话完成旧 CONFIRMED 尝试须拒绝 ==> expected: <400> but was: <200>`（Tests run: 1, Failures: 1，B 会话 CAS 胜出换发全权会话，即 Astra 复现）；恢复修复版后该用例随全套件全绿。
- 新增 PC harness **T-S 发起免鉴权**：共享存储预置 B 全权 token → A 以未注册手机号发起 → 断言 login/pc 请求零 Authorization 头、B token 保留、A 只显示统一失败文案、无 attempt/无轮询 timer。**判别力实测**：harness 指向 f994ad5 的 app.js（api.js/tenants.js 用当前版本）直跑——T-A..T-R 21 项全过（既有守卫无回归），T-S 首断言失败（实际 `'Bearer B-full-token'` / 期望 null，exit 1）；修复后 22 项全过。
- 全量门禁（WSL 专用测试环境 loopbase_test:55432，未重置开发联调数据）：`mvn -f backend/pom.xml -ntp clean test` 84/0/0（61 为 PG 门控 IT 正常跳过；clean 因主源码签名变更 IssuedSession——增量编译陷阱在档）；`./scripts/backend-pg-tests.sh` 全绿（预期 6 个 IT 类全部实际执行，合并 Tests run = 84）。首轮门控暴露两处既有测试需随修复同步更新（更新后全绿）：IdentityMigrationIT 迁移重放计数 V1+V2 → V1+V2+V3 并补 restricted_session_id 列存在断言；AuthTokenFilterIT 静态资源断言 Map → String 读取。PC harness 22 项双跑全过（T-A..T-R 原样保留无回归）；小程序 harness S1..S11 双跑全过（无小程序改动，行为保持验证）；`node --check`×4；`git diff --check 9f16ff8...HEAD` exit 0（工作树整体 check 命中既有脏文件 miniapp/project.config.json 的 CRLF 尾随空白——非本次改动，不触碰不提交；本次涉及路径 scoped check exit 0）。

**同类面扫描（枚举契约纪律：列出的点修对≠危险类闭合，全点归类上报请复审裁断）**：

- 危险类「confirmation 端点信任调用方受限会话」（P1-1 同类面）：complete = 契约点已修；**statusOf/cancel 申报豁免（未加绑定核对）**——理由：受限会话在产品代码的唯一签发点即 initiatePcLogin（BindingService 两处签发均 restricted=false），且发起在同一事务先撤销该身份全部未撤销受限会话 ⇒ 任一时刻至多一个活受限会话、且必为最新尝试的签发会话；status 只读（身份级核对后读本人尝试状态）；cancel 的写经 CAS 限定 PENDING（唯一 PENDING 即当前活会话绑定的最新尝试）；跨尝试操作不产生新能力（旧尝试非 PENDING → false，status 只回本人数据）。加核对需 controller 增传 ATTR_SESSION_ID + 两处服务签名改动，属防御纵深而非漏洞闭合——请复审裁断。
- 危险类「静态资源匿名可达面」（P1-2 同类面）：static 目录恰 6 文件，白名单已全部覆盖（login.html/app.js/api.js/style.css/tenants.html/tenants.js）+ `GET /`（404，无 index.html）；新增页面须逐项加白名单（过滤器注释已载明扩充路径）；未列资源/method 变体 401 有 IT 断言。闭合。
- 危险类「业务失败 401 误触发 token 清除」（P2 同类面）：startLogin = 契约点已修（needAuth:false）；PC 页其余请求（status/cancel/complete/退出//api/me）的 401 本就是会话失效信号——清除语义正确，不属本危险类；小程序 request.js 自有「捕获 token」401 守卫（S5 在档）且不与 PC 共享 localStorage。闭合。
- IssuedSession 签名变更影响面：唯一构造点 issue() 已更新；全部调用方（BindingService、LoginConfirmationService×2）仅用 .token()/.expiresAt()，clean 编译 + 全套件通过验证。

**轮 10 豁免②更正（Astra P2 推翻，如实修订）**：轮 10 节申报豁免「startLogin 携带 token 无害——login/pc 在免会话白名单直通，不可能 401」——论证只覆盖了过滤器层，漏了 AuthController 层三查失败（未注册手机号/非 ACTIVE 身份/无 active grant 或小程序凭证）同样返回 401（防枚举统一文案）；api.js 对携带 token 的请求按「本请求实际使用的 token」执行 401 清除——他标签的全权 token 因此被合法删除。本轮 P2（needAuth:false）闭合。教训与轮 13 豁免被否决同源：豁免论证必须追完整服务端响应路径，不得止于某一层。

**本轮未改 api.js、未改 tenants.js、未改小程序文件、未改规格/计划文档**；DevTools/真机联调未执行项如实保留，仍待用户实际操作。本次提交仅 backend Java/迁移/测试 + app.js + PC harness + 28 号证据 + 本记录。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。停止写入，交回 Sol 做 M1 修复轮固定范围只读复审（范围 = 提交 `71ba802` + 本记录的豁免申报裁断）；不宣布 T7、M1、M5 或正式 GO。

### M1 修复轮 2（Sol 固定范围复审 P1：status/cancel 在途竞态——豁免被推翻，2026-09-12）

**Finding（Sol M1 修复轮复审 NO-GO）**：P1——`complete` 已正确绑定发起受限会话，但 `statusOf`/`cancel` 仍只按身份授权。竞态构造：旧受限会话 A 的请求在过滤器验证通过后（`validate` 为无锁 selectOne 快照读，`SessionService.java:117-118`）、新尝试 B 签出后才执行——HTTP 头先到 body 后发即可构造该窗口（cancel 的 attemptId 在 body，`@RequestBody` 在 controller 参数解析时才读；status 的 attemptId 在 query，需提前获知 B 的 attemptId）；执行时身份级归属恒真（同身份）而 B 恰为 PENDING → A 的在途请求可读 B 状态、取消 B（定向 DoS，配合按身份计数的发起限流可耗尽配额并循环取消受害者的每次新尝试）。会话撤销只能拦住 B 提交后的**新请求**，拦不住**已通过过滤器的在途请求**（TOCTOU）。

**豁免撤回与根因复盘**：M1 修复轮 1 申报的「statusOf/cancel 不加绑定核对」豁免被本 P1 推翻，撤回。复盘两处论证缺陷：①方向盲区——攻击面是 2×2（哪个会话 × 操作哪个 attemptId），我只枚举了「新会话操作旧尝试」（旧尝试已 VOIDED → CAS 无效果，无危害），漏了「旧会话在途操作新尝试」（B 恰 PENDING，cancel 可取消）；「新操作旧」的无危害结论被误推广为「跨会话操作无危害」。②时序盲区——以 DB 静态不变量（任一时刻至多一个活受限会话）论证授权，但过滤器验证（请求入口快照）与 service 执行（事务内）之间存在时间窗口，静态不变量每帧成立不妨碍「验证时合法、执行时越权」的请求；这正是客户端「在途回包」竞态（T-C..T-S 系列所测）的服务端镜像。与轮 10 豁免②被推翻同源的元错误：论证的证据空间比危害空间小一圈（轮 10 漏层——过滤器→controller；本轮漏维度——静态归属→时序窗口、攻击方向对称性）。执行教训修订：豁免判断除「先找代码内同类先例、追完整响应路径」外，须补「枚举攻击方向的对称格」与「把时序窗口当独立维度」（客户端在途竞态清单可作服务端竞态面的镜像检查表）。

**修复**（代码+证据提交 `f9979fc`；本 progress 单独提交以避免哈希自引用；Sol 指定最小修复）：

- `LoginConfirmationService.statusOf/cancel` 增加 `restrictedSessionId` 参数，守卫加第四条件 `!restrictedSessionId.equals(confirmation.getRestrictedSessionId())`（不匹配/NULL 均拒绝，fail-closed）——与 complete 同一执行时刻绑定核对（事务内读 DB，不信任过滤器验证时刻的快照结论）。受限会话权限面就此收口为「仅可操作本会话发起的尝试」（三端点一致授权模型）。
- `LoginConfirmationController.status/cancel` 从过滤器注入属性取 `ATTR_SESSION_ID` 传入（complete 同款）；类 javadoc 同步。
- 新增 IT `statusAndCancelRejectInFlightStaleSession`（LoginConfirmationIT）：authenticate A（发起 A，SA 为活行）→ create B（SA 撤销、A 尝试 VOIDED、B 绑定 SB）→ **execute A（服务层直调以 SA 的 session id 执行 = 「已通过过滤器、执行晚于 B 提交」的在途请求时序等价；HTTP 层慢速 body 交错不可测）**：`statusOf(X, SA, attemptB)` → empty、`cancel(X, SA, attemptB)` → false 且 B 仍 PENDING；合法路径保持——`statusOf(X, SA, attemptA)` → VOIDED（旧会话查自己发起的旧尝试仍放行，PC 客户端 T-C 收口语义的服务端对应物，修复不得破坏）；HTTP 正向对照——tokenB 轮询 B → PENDING、tokenB 取消 B → CANCELLED。

**回归断言（输出见 [29-m1-fix2-sol-inflight-race.txt](t7-evidence/29-m1-fix2-sol-inflight-race.txt)）**：

- **判别力实测**：工作树把 LoginConfirmationService.java 用 Edit 临时回退为基线授权语义（保留三参签名——签名属修复产物、授权语义逐字基线：仅 identityId 归属核对；本修复与上轮不同，签名本身在改动面内，语义保真是判别标准）单跑新 IT——`A 会话的在途 status 不得读新尝试 B ==> expected: <true> but was: <false>`（Tests run: 1, Failures: 1，statusOf(SA, attemptB) 返回了 B 的 PENDING 状态，Sol 竞态原样复现；cancel 断言因首断言先失败未及执行，基线语义下同样必失败——B 恰 PENDING、身份匹配 → CAS 成功）；恢复修复后同一用例全绿。
- 既有用例兼容性核对（无回归）：pcCancelIsIdempotentAndOwnerScoped（本人绑定匹配；他身份取消 → 身份核对先于绑定核对短路 → false 不变）；lazyExpiryOnRead（本人绑定匹配 → EXPIRED 惰性收口不变）；AuthTokenFilterIT 受限会话缺 attemptId → controller 必填 400 在 service 之前（不变）；complete 端点未动。
- 全量门禁（WSL 专用测试环境 loopbase_test:55432，未重置开发联调数据）：`mvn -f backend/pom.xml -ntp clean test` 85/0/0（62 为 PG 门控 IT 正常跳过；84 → 85 = 新增 1 用例）；`./scripts/backend-pg-tests.sh` 全绿两轮（预期 6 个 IT 类全部实际执行，合并 Tests run = 85）。PC harness 22 项全过（本轮纯服务端改动、前端零改动，行为保持验证——合法客户端的轮询/取消始终以发起响应的 token 操作同响应 attemptId，绑定恒匹配，核对对其不可见）；小程序 harness S1..S11 全过；`git diff --check -- backend/ notes/` exit 0（工作树整体 check 仍命中既有脏文件 miniapp/project.config.json 的 CRLF——非本次改动，不触碰不提交）。

**同类面扫描（修订后重扫）**：受限会话三端点（status/cancel/complete）授权模型统一为「身份归属 + 会话-尝试绑定」双核对，全部执行时刻判据——过滤器时序窗口不再承载任何授权结论；renew/logout/me 的 ATTR_SESSION_ID 亦为过滤器注入（非客户端可控）且受限会话访问三者 403（过滤器 102 行）；pending/confirm/reject 为小程序全权会话端点（openid/identityId 注入），不涉受限会话绑定面。无其他「调用方可控标识 + 身份级核对即放行」残留点。

**本轮未改前端（app.js/api.js/tenants.js/小程序零改动）、未改规格/计划文档**；DevTools/真机联调未执行项如实保留，仍待用户实际操作。本次提交仅 backend service/controller/IT + 29 号证据 + 本记录。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（DevTools 生成，不提交）；不 push、不合并、不勾 checkbox、不刷新 dashboard、不启动 T8。停止写入，交回 Sol 做 M1 修复轮 2 固定范围只读复审（范围 = 提交 `f9979fc`）；不宣布 T7、M1、M5 或正式 GO。

---

## Task 8：租户开通（OWNER 直接物化）与邀请生成服务（2026-09-12/13，本地任务验收通过）

- **状态**：实现与两态验证完成 → Sol 复审 1 个 P1（openTenant 缺事务内 grant 重验）→ 最小修复 + 同类面扫描 + 两态复跑 94 全绿 → Sol 对固定范围 `40ab110...d177765` 复审通过（Standards 0 / Spec 0）→ Terra 独立最终验收通过。T8 本地任务已放行；M2、M5 与正式 GO 均未放行。
- **执行者**：Claude Code（主开发）。规格依据：身份规格 v19.1 §4.1–4.2（开通 v1 唯一路径）、§4 邀请生命周期（生成）、§3a（预授予可认领边界）、§4a（租户级操作显式 target tenant + 审计）、D17（老板角色唯一来源 = 管理员直接物化，永不经邀请）；计划 v3.1 Task 8。
- **起始提交**：`f9979fc`（M1 修复轮 2 代码提交；工作树含既往交付方证据与脏文件按纪律未触碰）。

### 实现

- **TenantService（新建）**：`openTenant(name, businessType, ownerPhone, operatorIdentityId)` 事务首行进 grant 域锁 + 锁内重验操作人 active grant（Sol P1 修复，见下）→ 四写一事务——`identityService.locateOrCreateByPhone`（既有 v16 定位口径，同事务并入；同号并发由 uk_identity_phone_active 承载）→ tenant（ACTIVE、version 0；租户名不设唯一、businessType 仅标注）→ `RoleService.materializeActive(OWNER)`（新租户必经插入）→ 审计（`TENANT_CREATE`，scope=TENANT，target_tenant_id=tenant.id，target_identity_id=老板身份，affected_tenant_ids={tenant.id}，params_summary 记三入参）。「开租户」不执行启用语义——直接 ACTIVE 建立，不触碰任何会话/角色复活路径。`list()` 返回 TenantView(id/name/businessType/status/version) 供 GET 列表。
- **RoleService（新建，计划 T8「物化接口」）**：`materializeActive(identityId, tenantId, roleType)`——已有 active 同角色行 → 幂等跳过 false；否则插入新 active 行（版本默认 0）。语义与 §4 消费物化同口径（永不复活 DISABLED 行）；T9 消费收口与 activeMerchantRoles 同文件扩展。
- **InvitationService.generateFrontdesk(tenantId, phone, creatorIdentityId)（本文件新增方法）**：调用方上下文校验 = 查本租户 OWNER∧active 行（跨租户声称一并拒绝，消息「仅本租户老板可生成邀请」）→ 插入 FRONTDESK PENDING 行（role_type 值域由 DDL CHECK 收紧至仅 FRONTDESK；created_by 落账）；`(租户, 手机号)` PENDING 已存在 → 唯一索引（uk_invitation_tenant_phone_pending）承载拒绝，DuplicateKeyException 翻译 `InvitationOperationException`「已有待消费邀请」（并发同态收口）。不先查后插——索引冲突即最终裁决。
- **InvitationOperationException（新建）**：商户邀请操作拒绝领域异常（内核不耦合 HTTP；端点随 T9 挂租户会话时翻译）。
- **AdminTenantController（新建，channel/admin）**：`POST /api/admin/tenants {name, businessType, ownerPhone}` → 201 {tenantId}；三字段任一空 → 400（「name、businessType、ownerPhone 均必填」）；`GET /api/admin/tenants` → 列表。形态/授权门由既有 AdminGuard 承载（仅 PLATFORM_ADMIN 会话且 active grant 动态成立），无新增过滤器/白名单改动。
- **AdminAuditService.recordTenantTarget（新增重载，原 record 签名与既有调用方不动）**：租户级操作审计——targetTenantId 必填、操作人恒 IDENTITY、受影响清单 = 目标租户自身。
- **AdminAuditOpCode + TENANT_CREATE（枚举新增，值域随 §4a 任务清单扩展）**。
- **P1 修复（Sol 复审，2026-09-12）**：
  - `TenantService.openTenant`：事务首行 `grantService.lockGrantDomain()`（既有 grant 域 advisory xact 锁，key 920501）+ 锁内 `grantService.requireActiveOperator(operatorIdentityId)`（不成立 → AdminGrantException「操作人管理授权已失效」，四写零副作用）——与 T4 grant/revoke 同一闭合形态；Guard 过滤与执行之间 grant 停用提交窗口闭合。新增第五依赖 `PlatformAdminGrantService`（无环：grant 域不反向依赖租户域）。
  - `PlatformAdminGrantService.requireActiveOperator`：private → public（复用既有语义，不复制消息文本）。
  - `AdminTenantController.openTenant`：AdminGrantException → 409 conflict（GlobalExceptionHandler 无该映射，否则落 500；与授权端点同规）。
  - `AdminTenantIT` 用例 9（交错验收，见验收映射）。
- **未改动**：LoginConfirmationService、AuthTokenFilter/AdminGuard/WebConfig、migrations（tenant/role/invitation DDL 与全部唯一索引 V1 既有）、BindingService、前端。

### 验收映射（AdminTenantIT，9 用例，全绿；证据 02 逐用例列断言行）

开通后老板手机号有身份行、无凭证（可认领，§3a）+ OWNER active 已在位 + invitation 零行 + 审计完整（TENANT_CREATE 恰 1、bootstrap 恰 1）→ 用例 1；非管理员（PLATFORM 会话）POST/GET → 403 且零副作用 → 用例 2；无显式 target 拒绝 → 用例 3（请求体 target 字段缺失四形态 400 零副作用）+ 用例 5（无路径参数单租户端点结构断言 404）——T8 两端点均无路径参数形态，其余 target 语义界面属 T11 端点；重复开通同老板手机号至另一租户 → 身份仍 1 行、两个租户各一条 OWNER active → 用例 4；邀请生成正例（服务直调）→ 用例 6；非 OWNER 上下文（无角色 / FRONTDESK 两变体）拒绝零残留 → 用例 7；(租户, 手机号) PENDING 重复——串行拒绝 + 并发双生成恰一成功（唯一索引承载钉死）→ 用例 8；Guard 已放行但 grant 撤销已提交 → 服务层锁内重验拒绝（AdminGrantException「操作人管理授权已失效」）+ tenant/身份/角色/审计零副作用 + HTTP 层双闭合 401（撤销前令牌会话已被撤销同事务撤销、撤销后签发管理员会话被会话校验 §6.2 拒绝）→ 用例 9。

### 两态验证（证据见 [01-t8-plain-94.txt](t8-evidence/01-t8-plain-94.txt)、[02-t8-pg-gated-94.txt](t8-evidence/02-t8-pg-gated-94.txt)）

- 首轮：plain 93 = 23 run + 70 skipped；门控 93/0/0（AdminTenantIT 8/8）——随修复轮更名 -94 并附修复轮计数。
- 修复轮：plain `mvn -ntp clean test` EXIT=0，94 = 23 run + 71 skipped（+1 = 用例 9；每类计数与首轮逐类一致）；门控 `scripts/backend-pg-tests.sh` EXIT=0，94/0/0，预期 IT 类 7 全部实际执行（防漏跑门控通过；AdminTenantIT 9/9，LoginConfirmationIT 19/19 无回归）。
- clean 双保险：主源码有签名/可见性变更，plain 态以 clean 编译防增量误报（在档陷阱）。

### 未执行项（如实保留）

T9（邀请消费收口、商户会话/切换、邀请端点）、T10（页面）、T11（撤权/转让/停用）、真实微信联调、DevTools/真机、推送、DDL 扩展、dashboard/计划 checkbox 更新——均为后续任务边界，未触碰；loopbase_test 由 IT 基类用例间自清（clean→migrate→TRUNCATE），本任务未重置开发联调库。

### Sol P1 修复轮同类面扫描（按「危险类闭合」展开，不等于点修）

1. **T4 三元组已在库内闭合**：grant/revoke/bootstrap 全部域锁内重验 + AdminIdentityController 三点 409 翻译——同病无残件，本次修复与之同形。
2. **GET /api/admin/tenants（只读列表）**：过滤器+守卫时点裁决、无写无审计；残余 = 在途窗口只读可见性，与 T4 读路径同级。豁免（不更改），显式申报。
3. **InvitationService.generateFrontdesk 的 OWNER 校验时序面**：执行时刻事务内重读 OWNER∧active 行（无过滤器代理校验）；selectOne→insert 间存在理论窗口，但全库 grep 证实 role 行今日仅两处 `insert ACTIVE` 写入者、无任何非 ACTIVE 更新/删除路径——窗口无并发动作体，休眠残余。计划未定义角色域锁协议，不越界扩展；申报 Sol 裁断：T9 引入角色失效路径（合并级联/撤权）时需为角色域补串行协议。
4. **修复的锁序/依赖面**：grant 域参与者（bootstrap/grant/revoke/T6 complete/openTenant）全部以 advisory 锁为事务首语句 → 域内全串行、先锁后触表，无表级交叉等待环；TenantService→PlatformAdminGrantService 无环（grant 域不反向依赖租户域；Spring 上下文在 IT 启动即验证）。
5. **分层真相（改测中发现并如实修正）**：撤销已提交后 HTTP 层闭合 = 过滤器 401（会话校验 PLATFORM_ADMIN 需 active grant 动态成立，SessionService §6.2）——撤销前令牌 401（会话已被撤销同事务撤销），撤销后签发会话亦 401。Guard 403 只覆盖过滤→守卫之间微观在途窗口（HTTP 层不可确定性直达）。Sol P1 所指服务层洞 = 在途请求唯一贯通路径（Guard 已放行 → 撤销提交 → 服务四写），本次修复（事务内域锁重验）准确闭合该路径；IT 首版曾按 Guard 语义误写 403、实测 401 后按真实分层修正。

### Sol 复审 P1 结论（2026-09-13，固定范围 40ab110...d177765）

- **结论**：复审通过。Standards 0 违规（`git diff --check` 通过；事务与授权重验在服务层、控制器仅翻译 409，符合既有分层）；Spec 0 缺口——openTenant 四写前取得 grant 域锁并重验 active grant，撤权先提交则抛出回滚、开通先持锁则撤权等待其完成；新增 IT 覆盖时序等价情形并断言四写零副作用。
- **judgment call（Sol 裁决豁免）**：409 响应构造与 AdminIdentityController 两行重复——不值得新增共享抽象。接受，未改；同类面确认该形态今日仅存在于两个控制器，无其它载体。
- **边界（Sol 裁决非规格缺口）**：IT 非物理挂起 HTTP 请求跨越 Guard 的实测——已直接覆盖执行边界的授权判据（服务层重验即判据本体）；openTenant 单事务紧耦合，PG 下无「Guard 后、四写前」的确定性挂起注入点，不补物理挂起变体。
- **同类面复核（复审结论展开，无新代码变更）**：平台级管理者写路径全集 = bootstrap / grant / revoke / login-confirmation complete / openTenant 五写全部已入 grant 域锁协议，无遗漏残件；T11 新增租户级写路径若携带操作人授权判定须同入该协议（预登记）。
- **验收状态**：不构成 T8 验收、M2 或正式 GO——裁定权在 PM/Sol，本记录仅登记结论。

### Terra 独立最终验收（2026-09-13，T8 本地任务）

- **结论**：T8 本地任务验收通过。实施范围 `f9979fc...d177765` 连续可达；`2d87d20` 仅归档 Sol P1 复审结论。开通四写、OWNER 直接物化、审计、管理员门禁、字段拒绝、同老板双租户、邀请权限与并发唯一性，以及撤权后的零副作用均已有实现与验收映射。
- **复跑**：WSL `scripts/backend-pg-tests.sh` EXIT=0，Tests run 94、Failures 0、Errors 0、Skipped 0；7 个预期集成测试类均实际执行，`AdminTenantIT` 9/9。执行时间 2026-09-13 06:21–06:22 +08:00。
- **边界**：撤权 IT 是「Guard 已通过、撤权已提交、随后执行服务」的时序等价构造，而非物理挂起 HTTP；执行边界授权判据已直接实测，非规格缺口。T9、T10 与 M2/Astra 阶段复审尚未开始；M5 真实微信/DevTools/真机和正式 GO 未发生。

### 交接

首轮提交 40ab110（7 个 Java 主文件 3 改 4 新 + IT + 证据 -93 两份）。修复轮提交 d177765（4 个 Java 文件：TenantService/AdminTenantController/AdminTenantIT 修改 + PlatformAdminGrantService 可见性公开化）+ 证据 -94 两份。复审结论归档 = 本小节的 docs 提交。未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（既有脏文件原样保留，不提交）；不 push；不修改计划步骤或 dashboard；不勾 checkbox。复审随口收尾归档，交回流程裁定；不宣布 T8 acceptance、M2 或正式 GO。

---

## Task 9：邀请消费收口与商户会话/切换（2026-09-13，实现与两态验证完成 → 待 Sol 独立复审）

- **状态**：实现与两态验证完成 → Sol 独立复审 1 个 P1（过期源会话可经轮换换发新会话）→ 最小修复 + 同类面展开 + 判别力红→绿 + 两态复跑 110 全绿 → 按任务书停笔再交 Sol 独立复审。T9、M2、GO 均未放行。
- **执行者**：Claude Code（主开发）。规格依据：身份规格 v19.1 §4 邀请生命周期（消费）、§10 平台级会话边界/邀请生命周期断言/商户切换断言、§10 T256 行（平台级会话边界）、D2/D5/D18、v3.1（初始会话一律平台级、back 动态 PLATFORM/PLATFORM_ADMIN）；计划 v3.1 Task 9。
- **起始提交**：`fe71f5d`（T8 本地验收归档）。任务书允许范围仅 T9：邀请消费与角色物化收口、商户列表与 select-tenant/back-to-platform、OWNER 租户会话邀请端点、最小可判别 PG IT。

### 实现

- **SessionService（T9 轮换段，D2/D18 对称）**：`selectTenant(currentSessionId, targetTenantId)` 事务内重验身份 ACTIVE → 目标租户存在且 ACTIVE → 身份在该租户持有 active 商户角色（`activeMerchantRoleFor`：OWNER 优先、否则任意 active 行）→ 以当前角色/租户版本冻结进 TENANT 会话 → CAS 撤销当前平台会话后签发（撤旧签新同事务，撤销记录 = 旧会话行 revoked=true + revokedAt）；`backToPlatform(currentSessionId)` 仅 TENANT 来源 → CAS 撤销后按 grant 动态判换发目标（无 active grant → PLATFORM；有 → PLATFORM_ADMIN——管理员兼商户角色进出商户 grant 行不变、back 后重获 PLATFORM_ADMIN，v3.1 ②）。`requireRotatable` 承载来源形态判定（select 仅平台级非受限、back 仅 TENANT，消息区分）；`revokeForRotation` CAS 影响 0 行即拒（防一会话双换发，T6 complete 同型门闩）；通道/openid 继承来源会话（openid 冻结纪律不变）。`hasActiveGrant` 与 validateRow 的 PLATFORM_ADMIN 分支共用同一 grant 权威判定（谓词零变化）。**不与 grant 域锁交互**：并发停用交错时新会话最多携带旧授权、下一请求 401（会话校验同为 grant 权威源，fail-closed，javadoc 载明）。
- **SessionRotationException（新建）**：轮换领域异常（内核不耦合 HTTP——通道层翻译 403）。
- **RoleService**：构造函数加 TenantMapper；新增 `MerchantEntry(tenantId, name, roleType)` record 与 `activeMerchantRoles(identityId)`（active 角色 orderByAsc tenantId、逐条过滤 tenant ACTIVE——§10「仅 active 角色和 active tenant 可见」双过滤）。
- **SessionController（channel/auth）**：加 RoleService 依赖；`GET /api/me/tenants`（仅 PLATFORM/PLATFORM_ADMIN → 403 否则；无会话 401 由既有过滤器承载）；`POST /api/session/select-tenant {tenantId}`（缺 tenantId → 400；服务异常 → 403）与 `POST /api/session/back-to-platform`（服务异常 → 403）；响应与既有登录端点同形（token/expiresAt/kind）。
- **TenantRoleController（新建，channel/tenant）**：`POST /api/tenant/staff/invite {tenantId?, phone}`——kind≠TENANT → 403「仅租户会话可调用」；会话携带 roleType≠OWNER → 403「仅本租户老板可邀请员工」（前台拒绝）；请求体 tenantId 不匹配会话 tenantId → 403 跨租户参数拒绝（与租户上下文一致的 tenantId 放行）；phone 空 → 400；`InvitationOperationException` → 400（唯一索引「已有待消费邀请」翻译）；生成面复用 T8 `InvitationService.generateFrontdesk`（created_by = 会话身份）。
- **T9-② 消费收口判定：T5 已在位、T9 主代码零改动**——loginByCode / FIRST_BIND / NO_CHANGE 三处绑定事务内 `consumePendingFor` 钩子（D5）与 `consumeOne` 三态（①物化 CONSUMED ②幂等 CONSUMED ③ROLE_CONFLICT INVALIDATED 绑定继续）已完整落位；DISABLED 不复活 = 重新授权新行（T5 语义）。T9 以 IT 补缺口：NO_CHANGE 首次消费正例、DISABLED 永不复活显式断言。
- **未改动**：AuthTokenFilter/白名单零变更（新端点全部在既有会话白名单覆盖内）、WebConfig、migrations（无 DDL 扩展）、BindingService 钩子、前端/小程序、规格与计划文档。

### 验收映射（TenantSessionIT 10 用例 + InvitationConsumptionIT 3 用例，全绿；证据 02 逐用例列断言行）

- **商户列表/平台边界**：myTenants 仅 active 角色 × active 租户（停用角色、停用租户均不可见）→ TsIT 1；PLATFORM 会话 myTenants 200 而 staff/invite、back 均 403（§10 平台级会话边界）→ TsIT 2；TENANT 会话 403 / 无会话 401（端点专属平台会话）→ TsIT 3。
- **三条换发路径均撤旧签新同事务且撤销记录落账**：select-tenant 单次轮换（2 会话、revoked+at 恰 1、旧 token 401、凭证零触碰）→ TsIT 4；back 无 grant → PLATFORM（v3.1）→ TsIT 5-6；管理员兼商户角色全程（进本人商户 grant 行不变 → back 重获 PLATFORM_ADMIN）→ TsIT 7；A→返回→B 四会话三撤销、旧 token 全线 401 → TsIT 8。零副作用门：select 拒绝全系（无角色/来源 TENANT/目标停用/未知租户/缺参）会话与邀请零变化 → TsIT 5。
- **OWNER 租户会话邀请端点**：OWNER 会话 200 + 恰一条 PENDING|FRONTDESK、created_by 落账 → TsIT 9；前台 403、PLATFORM/PLATFORM_ADMIN 403（管理员平台会话封闭清单）、缺 phone 400、跨租户参数 403 零残留、重复 (租户, 手机号) 400「已有待消费邀请」且 PENDING 恰 1 → TsIT 10。
- **邀请消费正反例**：FIRST_BIND 同事务物化 FRONTDESK active 行 + 邀请 CONSUMED（consumed_by = 认领身份）+ 初始会话一律 PLATFORM + 单商户经同一 select-tenant 进入（v3.1 ①，不与多商户两路）→ InvIT 1；NO_CHANGE 登录消费物化、重复登录幂等（两条邀请均 CONSUMED、角色行仍 1）→ InvIT 2；DISABLED 永不复活（旧停用行原样保留、重新授权 = 新 active 行并存）→ InvIT 3。
- **诚实申报（既有交付覆盖、未重复）**：幂等跳过（active 同角色行）与 OWNER/FRONTDESK 冲突 ROLE_CONFLICT 留痕绑定继续 → MiniappAuthIT 邀请三态用例（T5，本轮 14/14 全绿复跑）；重复邀请唯一索引并发钉死 → AdminTenantIT 用例 8（T8，9/9 全绿复跑）。

### 两态验证（首轮证据见 [01-t9-plain-107.txt](t9-evidence/01-t9-plain-107.txt)、[02-t9-pg-gated-107.txt](t9-evidence/02-t9-pg-gated-107.txt)；修复轮见 [03-t9-p1-expiry-rotation-fix.txt](t9-evidence/03-t9-p1-expiry-rotation-fix.txt)，最终计数 110）

- 首轮 plain：`mvn -ntp clean test` EXIT=0，BUILD SUCCESS（37.032 s，2026-09-13T07:07），107 = 23 run + 84 skipped（9 个 PG 门控 IT 类正常跳过；clean 因主源码签名/构造器变更，在档陷阱）。
- 首轮门控：`scripts/backend-pg-tests.sh` EXIT=0，107/0/0，预期 IT 类 9 个全部实际执行（防漏跑门控通过；auto-derive 按编译产物枚举——7 → 9 无脚本改动，1:09 min，2026-09-13T07:09）。
- 对 T8 基线：94 → 107（+13 = 两个 T9 新门控 IT 类；既有 12 类逐类一致）。
- 递增跑路径：主代码一次落位（clean test-compile）后两新 IT 类单类首跑全绿（10/10、3/3）再全量；开发期自修两处测试构造缺陷（TsIT 用例 5 断言序——停用租户后其 TENANT 会话先 401 于过滤器，测不到端点 403 语义；TsIT 用例 10 缺 FRONTDESK active 角色行——前台会话同样被过滤器先 401），修复后全绿（证据 02 在档）。
- 修复轮（见下）：plain 110 = 23 run + 87 skipped；门控 110/0/0（2026-09-13T07:52/07:54）。

### Sol 复审 P1 修复轮（2026-09-13）

- **Finding**：过期源会话可被轮换成新的有效会话——`requireRotatable()` 与撤销 CAS 均无原子过期要求；请求在过滤器校验后恰好过期仍可经 select-tenant / back-to-platform 换发新 token（纯 TOCTOU 窗口，静态不变量每帧成立不妨碍「验证时合法、执行时越权」——M1 修复轮 2 同源教训）。
- **修复（最小改动，两文件）**：`SessionService.revokeForRotation` 撤销 CAS WHERE 加 `expires_at > clock_timestamp()`（revoked=false ∧ 执行时刻未过期，0 行即拒——「会话已过期或已被并发换发或撤销」）；过期判定锚 = SQL 侧 clock_timestamp()（执行时刻逐次求值）——READ COMMITTED 下被行锁阻塞的 UPDATE 经 EPQ 重评估 WHERE，Java 侧绑定参数冻结于语句发出时刻会误放行排队跨过期的语句（F6 实证，与 confirm CONFIRMED CAS 同形同锚）。不加前置时间检查（Sol 明示「不能仅做前置」；CAS 即唯一权威锚，前置再判只引入不一致的第二锚点）。javadoc 同步。
- **同类面展开（按「危险类闭合」纪律，非点修）**：换发/签发路径全枚举后同型窗口 3 处——selectTenant、backToPlatform（同实体一并闭合）与 **`LoginConfirmationService.complete` 换发门闩 CAS（T6 文件）**：受限会话恰过期但 confirmation 仍 CONFIRMED 时同样可换发 PLATFORM_ADMIN 全权会话。一行谓词 + 注释随本轮修复，并在证据 03/交接显式申报（Sol 点修清单外，请复审裁断）。
- **判别力实测（修复前红）**：3 个新用例先落位、未修复代码单跑两 IT 类——Tests run: 32, Failures: 3（`expiredPlatformSessionCannotSelectTenant` / `expiredTenantSessionCannotBackToPlatform` 均「nothing was thrown」= P1 复现；`expiredRestrictedSessionCannotComplete`「expected true but was false」= complete 同类洞复现），其余 29 个既有用例全绿（增补零回归）。
- **修复后**：两 IT 类 32/0/0（TsIT 12、LogIT 20）；plain `mvn -ntp clean test` 110 = 23 run + 87 skipped；门控 `scripts/backend-pg-tests.sh` 110/0/0、预期 9 个 IT 类全部实际执行（证据 03，逐类与 02 对照仅两类变化）。
- **新用例断言面**：过期源会话引 SessionRotationException + 零新会话 + 源会话 revoked=false（0 行 CAS 不得误撤销）；complete 变体补 empty + 零全权会话 + 受限会话行不动 + confirmation 仍 CONFIRMED。服务层直调 = 「已通过过滤器、执行晚于过期」时序等价（HTTP 层无确定性注入点）。
- **排除项申报（非同类，Sol 裁断）**：`renew` 的 casExtend（T2 在库）过期谓词为 now()（事务开始锚）——不跨会话边界（同 token 合法延展、无权限强化），单语句事务窗口仅为行锁等待，**未改动**，排入后续硬化候选；`revoke` 撤销过期会话为降级操作无害；confirm/reject 谓词已 clock_timestamp（F6）；statusOf/cancel 只作用本人 confirmation 行（缩权非提权）；绑定/登录无源会话形态。排队跨过期（EPQ）物理挂起变体未新增——执行边界判据（CAS 谓词本体）已直测，错误锚已由 F6 同锚用例在库证伪。

### 未执行项（如实保留）

T10（页面）、T11（撤权/转让/停用及其角色失效串行协议——T8 已预登记）、真实微信联调、DevTools/真机、推送、DDL 扩展、dashboard/计划 checkbox 更新——均为任务书排除项或后续任务边界，未触碰；loopbase_test 由 IT 基类用例间自清，未重置开发联调库。

### 交接

- 首轮提交 `0fd2c5e`：T9 明确归属文件——3 改（SessionService/RoleService/SessionController）+ 4 新（SessionRotationException/TenantRoleController/TenantSessionIT/InvitationConsumptionIT）+ 证据 01/02 + 本记录。
- 修复轮提交（Sol P1）：SessionService/LoginConfirmationService 两文件（CAS 过期谓词）+ TenantSessionIT/LoginConfirmationIT 两文件（3 新用例）+ 证据 03 + 本记录。complete 同类面修复为展开产物（Sol 点修清单外），已在证据 03 与「Sol 复审 P1 修复轮」小节显式申报，请复审裁断。
- 未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/project.config.json`/`project.private.config.json`（既有脏文件原样保留，不提交）；不 push；不修改计划步骤或 dashboard；不勾 checkbox。按任务书停止写入，再交 Sol 独立复审（范围 = 修复轮提交）；不宣布 T9 acceptance、M2、M5 或正式 GO。

---

## Task 10：M2 页面——商户选择、工作台、员工管理与 PC 租户页（2026-09-13）

- **实现提交**：`529fb19`、`d51c718`、`9831b38`、`932c682`、`ede987e`、`473c2f9`；未 push。
- **本地证据**：页面 harness S1–S11 通过；改动页面 JS `node --check` 通过；`git diff --check` 通过；执行者报告 WSL `scripts/backend-pg-tests.sh` 为 14 套件、111 tests、0 failures/errors。T10 的员工/PENDING 服务端读取、服务端租户名、管理员登录确认入口、单商户主动返回和返回轮换防重入均已有独立静态复核。
- **复审状态**：Sol 独立复审因额度中断未产生结论。用户于 2026-09-13 明确豁免该复审；依据为本轮无新增会话签发、DDL、事务写路径或权限操作，且 Astra 已发现并复核 F1–F3 修复，另有独立 Standards/Spec 两轴检查。此豁免不等同现场验收。
- **未执行项**：微信 DevTools、真实微信、真机路径 B；这些现场缺口仍不能由 Node、浏览器或 PostgreSQL 证据替代。
- **状态边界**：仅登记 Sol 豁免与现有本地证据；未修改计划 checkbox 或 dashboard，不在此记录宣称 T10 acceptance、M2 放行或正式 GO。

---

## Task 11：M3 高风险治理——撤前台权、老板转让、租户停用/启用（2026-09-14）

- **实现提交**：`0f095a1`（代码 + IT + 证据 01–03）；未 push。本记录为第二次提交。

### 交付面（严格 T11 范围，未提前做 T12/T13、未接第三方）

- **撤前台权双操作面**：`POST /api/tenant/staff/revoke`（老板面，`RoleService.revokeFrontdeskByOwner`——纯读 OWNER∧active 校验遵循 generateFrontdesk 先例，无管理审计）与 `POST /api/admin/tenants/{id}/roles/{roleId}/revoke`（管理员面，`revokeFrontdeskByAdmin`——grant 域锁内重验操作人 + ROLE_REVOKE 审计）。共用核心 `revokeFrontdeskCore`：目标身份行锁（`IdentityMapper.lockStatusById`，与绑定/消费同一串行化点）→ 失效未消费邀请（`InvitationService.invalidatePendingFrontdeskFor`，条件 UPDATE PENDING→INVALIDATED(REVOKED)）→ **三元组 CAS** 停 active 角色（(identity, tenant, FRONTDESK, ACTIVE)→DISABLED + version+1 + disabled_at——identity 级撤权语义：旧 roleId 亦停当前 active 行，防「旧行已停、新行存活」复活洞）→ 撤该身份该租户会话（`SessionService.revokeForIdentityTenant`，CAS revoked=false→true；平台会话 tenant_id NULL 不受影响）。
- **转让**：`POST /api/admin/tenants/{id}/transfer-owner`（`RoleService.transferOwner`）：grant 域 advisory（串行化并发转让——全部读取发生在先到者提交后，结构性无双 OWNER）→ 前置校验（租户 ACTIVE / 新老板身份在 / 在位老板在 / 非本人 / 持 MINIAPP 凭证，逐项明确文案 + 零副作用）→ 锁 {旧, 新} 身份行（id 升序，与绑定单锁无环）→ 停旧老板 OWNER 行 + **无条件**停新老板 FRONTDESK 行（0 行即非前台，免前置读 TOCTOU）+ 物化新老板 OWNER（D17 直接物化不经邀请）→ 撤双方该租户会话 + 失效旧老板手机号 PENDING 邀请 → OWNER_TRANSFER 审计。
- **停用/启用**：`POST /api/admin/tenants/{id}/disable|/enable`（`TenantService.disableTenant/enableTenant`）：停用 = CAS ACTIVE→DISABLED + version+1 + disabled_at 同一 UPDATE 原子 + 撤该租户全部会话（`revokeAllForTenant`）+ TENANT_DISABLE 审计；启用 = CAS DISABLED→ACTIVE 仅翻状态（version 不递增、disabled_at 保留为最后停用时间、不动会话——旧会话靠 revoked 标记不复活）；两者均 grant 域锁内重验操作人、幂等（重复操作 200 + 审计照落）。
- **异常与审计**：新 `TenantOperationException`（forbidden 标志：授权面拒绝→403——仅本租户老板/跨租户角色；业务面→400）；`AdminAuditOpCode` +4（ROLE_REVOKE/OWNER_TRANSFER/TENANT_DISABLE/TENANT_ENABLE）。无 DDL 变更（全部既有列）。
- **判断决定（申报请复审裁断）**：① 撤权/停启用幂等语义 = 已停用再操作 200 + 审计照落（version 不再递增）；② ~~老板面调用方校验为纯读（generateFrontdesk 同款窗口，未加锁）~~ **已被 Astra P1-3 推翻**——纯读窗口使旧 OWNER 在转让提交后仍可完成撤权；修复轮改为先入转让共用 grant 域锁再校验（见下方修复轮记录）；③ 计划阶段设想的 TenantMapper.lockStatusById/邀请行 FOR UPDATE 重验经死锁环分析判定冗余，简化为身份行锁单串行化点 + tenant CAS 自原子（设计取舍，见 RoleService/TenantService javadoc）；④ 启用保留 disabled_at（最后停用时间，审计另有全量）；⑤ 撤权核心不校验目标身份 status（身份行删除/停用边界：撤角色本身无害，锁仅为串行化）。

### 验证（任务书逐项）

- **测试先行红**：`TenantGovernanceIT` 10 用例先落位，实现前单跑 10/10 红（五端点 404；三处锁纪律用例 10s 超时——不取锁即不阻塞，显式失败非时序侥幸）。证据 01。
- **绿**：plain `mvn -ntp clean test` = 121 run / 98 skipped / 0 fail（clean 因主源码构造器签名变更）；门控 `scripts/backend-pg-tests.sh` = 121/0/0、预期 10 个 IT 类全部实际执行（较 T10 交付态 111 → +10 新 IT，其余 9 类零回归——InvitationService/SessionService 为触碰文件，既有消费/轮换用例全绿）。证据 02。
- **并发双顺序**（任务书「撤销/转移/停用与旧 token 并发使用的双顺序」；**措辞更正（Astra P2）**：原表述按「顺序一/顺序二」呈现，实为**锁纪律钉死 + 阻塞后顺序执行**——用例 7a/7b 钉死的是「撤权与绑定/消费必须在同一 identity 行锁上串行」这一纪律本身，被钉方阻塞、持锁方提交后才放行，**非真实重叠交错**；撤权/轮换×撤权的真实交错回归由修复轮补齐，见下方「Astra 复审修复轮」三用例）：顺序一（撤权先提交——撤权阻塞在前台 identity 行锁上，迟到的重登读到 INVALIDATED 邀请跳过、无复活）；顺序二（消费先提交——重登阻塞在同一行锁，物化新 active 行后撤权三元组 CAS 停的是新行）；旧 TENANT 会话下一请求即 401、平台会话存活但我的商户空、停用后 select-tenant 403、启用后旧会话仍 401 + 重新进入 200。
- **判别力实测（修复前红）**：回退一（撤权去身份锁）→ 用例 7 超时红；回退二（转让去 advisory）→ 双转让用例超时红；回退三（三元组 CAS 改行级）→ 旧 roleId 撤权用例红（新行 ACTIVE|0|false 存活 = 复活洞本体复现）。三处恢复后全量门控 121/0/0。证据 03。
- **TOCTOU 闭合直测**：disable 用例——被测请求过 filter+AdminGuard 后阻塞在域锁入口，持锁事务此刻撤销操作人 grant 并提交 → 锁内 requireActiveOperator 重验 → 409 + 租户/审计/会话零副作用 + 同令牌下一请求 401。

### 未执行项（如实保留）

真实微信联调、真机（后端治理端点无页面——前端属 T12 范围，未触碰 miniapp）；DDL 无变更；计划 checkbox 与 dashboard 未动；开发联调库未重置。
（微信 DevTools 验证已于 2026-09-14 补做，见下方补充记录与证据 04。）

### DevTools 验证补充（2026-09-14，用户操作 × 实现者驱动）

用户在 Windows 微信开发者工具操作页面（fakeIdentity 本地置 true 渲染模拟身份面板，验证后恢复 false，未提交），实现者在 WSL 跑真实后端（8090/开发库 loopbase）并 curl 触发治理 + SQL 核验。三场景经真实 UI 端到端确认：S1 撤权（前台在途令牌 401→reLaunch 登录页、重登后 T11 不可见不复活、T10 隔离不受影响）；S2 停用（「返回商户选择」401、重登商户列表空）→ 启用（version 不递增、旧会话零复活、新登录可进）；S3 转让（旧老板在途令牌 401、重登列表空、select-tenant 403；新老板 OWNER 完全接手）。审计/角色/会话服务端状态逐项核验落盘。证据 04。管理员令牌取自既有 identity 1 的 fake 小程序会话（active grant → 全权 PLATFORM_ADMIN）。**本轮零代码改动**：仅证据 04 + 本记录（config.js 翻 true 后已逐字节恢复）。

### Astra 复审修复轮（2026-09-14，三 P1 + P2 措辞；仅修复范围）

Astra 复审结论：待修复，不能通过 M3/T11 验收——P1-1 撤权后旧 token 重新入职后复活（已复现）、P1-2 撤权×返回商户选择死锁（已复现 DeadlockLoserDataAccessException）、P1-3 旧 OWNER 转让提交后仍完成撤权（静态确认）、P2 并发证据表述不成立（7a/7b 为阻塞后顺序执行非真实重叠）。Astra 独立跑门控 121/0/0/0 无源码写入。**实现提交（修复轮）：`58f14cb`（三行锁修复 + 3 用例 + 证据 05）；未 push。**

- **修复（主源码净差异恰三行锁，其余为 javadoc 措辞更正）**：① `SessionService.selectTenant` 读角色快照前 `identityMapper.lockStatusById`（持至签发提交）；② `backToPlatform` 写 session 前同锁；③ `RoleService.revokeFrontdeskByOwner` 方法首 `grantService.lockGrantDomain()` 再重验 OWNER。修复后全局锁序不变量：advisory(920501) → identity 行锁 → session 行写；转让 {旧,新} id 升序不变。判断决定②据此作废（见上）。
- **回归（`TenantGovernanceIT` +3 真实交错用例 + 持锁→确认阻塞→释放模板与 pg_stat_activity 统一观测）**：迟到 selectTenant 逃逸会话跨重新入职必须 401（RED 特征 = expected 401 but was 200，复活本体）；backToPlatform×撤权交错双方必须 2xx（RED = 500 + DeadlockLoserDataAccessException 在案，死锁本体）；老板面撤权×转让必须于 grant 域锁串行（RED = 转让 10s 未排队超时，未串行本体）。P2 措辞更正后真实交错回归即此三用例（上文「并发双顺序」已改述）。
- **验证**：三用例修复前各自红 → 修复后单跑绿（3/0/0）→ 三处单点回退判别各自红 → 精确恢复 → `mvn clean` 后 `scripts/backend-pg-tests.sh` = **124/0/0/0**、预期 10 个 IT 类全部实际执行（121 → +3，其余零回归）。证据 05。
- **危险类对称枚举与豁免申报（请 Astra 裁断）**：renew（单语句 id-CAS 单锁无 INSERT）与 login-confirm complete（两条会话行均 tenant NULL 不入任何治理扫除集、FK KEY SHARE 单向无环）为结构性豁免；bind/miniapp session 既有 identity 锁先行豁免；**generateFrontdesk 存在与 P1-3 同型纯读 OWNER 窗口（不在三 P1 清单内，按修复边界未动）**——影响面为转让后旧老板手机号仍可生成新邀请，显式上报待裁断。详见证据 05 末节。
- **边界**：真实微信/真机仍外部未就绪（Astra 确认不影响本地待修复结论）；本轮不宣称 M3、GO 或生产发布。

### 对称扫描修复轮（2026-09-14，F1 + F2；用户裁断「发现了 Finding 就进行修改」）

Astra 修复轮复核前，用户要求对三类 P1 做全库对称扫描（「还有同样的问题吗？」）。扫描把
FK INSERT 的隐式 FOR KEY SHARE（admin_audit/role/session/invitation）画进锁序图，确认两项
新发现并**撤回三项上轮误报**（弱同族 disable/enable×bind、enableTenant 尾审计、
disable×revokeByAdmin——KEY SHARE 仅与 FOR UPDATE 冲突、NO KEY UPDATE 与 KEY SHARE
兼容，且双面撤权与管理员停用均域锁先行串行；详见证据 06「误报撤回」节）。用户裁断后
进入修复轮。**实现提交：代码 + IT + 证据 06（见下方交接行哈希）；未 push。**

- **F1 停用租户 × 返回商户选择死锁（P1-2 同型，operator == 轮换身份——管理员兼商户
  角色双标签页）**：disableTenant 尾部 TENANT_DISABLE 审计的 operator FK KEY SHARE
  落在租户行 UPDATE + 会话扫除之后（identity → session 全局锁序的反序点）×
  backToPlatform 持 identity FOR UPDATE 等该租户会话行 CAS，互等成环，PG 死锁检测杀
  其一（500，DeadlockLoserDataAccessException 双进程互等在案）。修复 = 审计前移事务
  首（参数不依赖更新结果，重排零语义变化）。enableTenant 无环不动（不扫会话、行锁面
  无并发轮换等待点）。
- **F2 旧老板生成邀请 × 转让串行窗口（P1-3 同型，上轮已上报待裁断项）**：
  generateFrontdesk 的 OWNER 纯读校验不进转让共用锁域——请求过检后阻塞在邀请 INSERT
  的 created_by FK KEY SHARE 上时转让可径直提交，邀请仍生成 PENDING（转让的失效①只按
  旧老板手机号收口，不失效其创建的邀请）。修复 = 方法首 `lockGrantDomain()` +
  `@Transactional`（域锁为 pg_advisory_xact_lock 事务级）+ 注入 grant 服务；转让必排队
  其后，校验时点即串行点。
- **回归（`TenantGovernanceIT` +2）**：`disableAndBackToPlatformInterleaveWithoutDeadlock`
  （持旧租户会话行 → 停用先阻塞于扫除、轮换后至 → 释放后修复前 500 死锁 / 修复后停用
  200 + 轮换撤销 CAS 落空 403 且拒绝点消息钉死 CAS 路径；管理员平台会话不随停用失效
  一并断言）；`ownerInviteSerializesWithTransferOnGrantDomain`（持老板 identity 行 →
  邀请阻塞于 created_by FK KEY SHARE、OWNER 校验已过 → 转让必须排队进域锁——P1-3
  同款 pg_locks 观测）。RED 特征逐字：`expected: <403> but was: <500>`（+DeadlockLoser
  栈）/ `1 个被测事务 10s 内未排队进 grant 域锁`。
- **验证**：两用例修复前各自红 → 修复后单跑绿（2/0/0）→ 两处单点回退判别各自红 →
  精确恢复（净差异 = 审计五行位置交换 + import/字段/构造参数/@Transactional/锁行）→
  `mvn clean` 后 `scripts/backend-pg-tests.sh` = **126/0/0/0**、预期 10 个 IT 类全部实际
  执行（124 → +2，其余零回归）；plain 两态 = 126 run / 103 skip / 0 fail。证据 06。
- **危险类对称枚举（修正后终版，请 Astra 复核）**：唯一成环对 = disable×backToPlatform
  （已修）；generateFrontdesk（已修）；enable/bind/disable×revokeByAdmin/transfer/
  revokeCore/open/selectTenant入X/login-confirm/renew/logout 各有豁免论证（证据 06 末节
  逐条）。P1-1 类无残留（selectTenant入X×disable 由 tenant version 兜底，enable 不递增
  version → 永久 401）。

### 对称扫描修复轮二（2026-09-15，F3 + F4；Astra T11 范围叠加复核 P1/P2）

Astra 对 T11 范围叠加复核结论为「待修复」：A（`58f14cb`）三项修复与 B（`18826d7`）
F1/F2 本体通过，但新发现 P1（grant revoke × selectTenant 死锁）与 P2（login-confirm
内部锁环未被证明无环）。我独立核实两项均成立且比申报更宽——P1 还有第二配对
revoke × initiatePcLogin（受限会话扫除行集相交）；P2 是具体环不是「可能」（发起持
identity FOR UPDATE 等共享行 CAS × 迁移方持共享行等审计 FK KEY SHARE）。用户裁断
「继续修复」后进入修复轮。**实现提交：代码 + IT + 证据 07（见 git log）；未 push。**

- **F3 停用授权 × 轮换/发起死锁**：revoke 尾部 ADMIN_REVOKE 审计的 grantee FK
  KEY SHARE 落在平台会话扫除之后 × 不取域锁但持 identity FOR UPDATE 的路径
  （selectTenant 轮换 / initiatePcLogin 受限会话扫除）互等成环。修复 = 审计前移到
  扫除前（grant CAS 0 行检查后，success-only 语义不变；F1 同型位置交换）。同一落点
  两个配对同时闭合。
- **F4 login-confirm 终态迁移 × 发起死锁**：全部终态迁移（confirm/reject/cancel/
  complete/expireIfDue，pendingCard 经惰性过期）先写确认行/受限会话行、再经审计
  INSERT（或 complete 换发 session INSERT FK）取 identity KEY SHARE——与发起反序。
  修复 = 六入口 `identityMapper.lockStatusById` 先行；complete 必须取在 advisory
  **之后**（反序则与持 advisory 等 KEY SHARE 的 grant 域操作成新环）。锁只定序不改
  语义，状态迁移仍由各自 CAS 裁决。
- **回归（+3：TenantGovernanceIT 1 + LoginConfirmationIT 2）**：
  `grantRevokeAndSelectTenantInterleaveWithoutDeadlock`（F3，老板双帽素材）/
  `initiateAndConfirmInterleaveWithoutDeadlock`（F4a，环载体 = 确认行）/
  `initiateAndCompleteInterleaveWithoutDeadlock`（F4b，环载体 = 受限会话行，C1 预置
  CONFIRMED）。三例统一钉 identity 行：anchor（发起/selectTenant）先排队 → 迁移方
  后至 → 修复前共享行写得手后阻塞在 KEY SHARE 上成环（三例均两进程互等 ShareLock，
  受害者均为迁移方 500：F3 387478↔387479、F4a/F4b 387512↔387513）；修复后 anchor
  先行提交、迁移方 CAS 落空 → 终态拒绝 400。
- **既有并发用例钉死机制适配（断言逐字不变，如实申报）**：首次 clean 全量门控 2 红
  ——F4 锁使同身份终态迁移先在 identity 行锁上串行，「钉确认行等 N 等待者」不再可达。
  concurrentConfirmSingleWinner 改钉 identity 行（两事务锁前读仍均完成，CAS 单胜者
  断言不变）；expiryAnchorIsExecutionTimeNotStatementStart 改三段顺序独立交错（每段
  重缩窗 4s + 钉确认行 + 逗留 4.5s，三语句 EPQ 判别力全部保留）；concurrentComplete
  SingleExchange 无需适配。
- **验证**：三用例修复前各自红（死锁 500 特征）→ 修复后单跑绿（3/0/0）→ 两处单点
  回退判别各自红（回退 F3 → F3 用例 500；回退 F4 → F4a/F4b 500）→ 精确恢复（净差异
  = PlatformAdminGrantService 审计块交换 + 注释/javadoc、LoginConfirmationService
  六行锁 + javadoc）→ `mvn clean` 后 `scripts/backend-pg-tests.sh` = **129/0/0/0**、
  预期 10 个 IT 类全部实际执行（126 → +3，其余零回归）；plain 两态 = 129 run /
  106 skip / 0 fail。证据 07。
- **危险类对称枚举（15 处审计落点本轮全分类，请 Astra 复核）**：本轮已修 =
  GrantService revoke + login-confirm confirm/reject/cancel/complete/expireIfDue；
  回归钉 confirm/complete 两入口，reject/cancel/pendingCard/statusOf 四入口同型申报
  （共用锁序骨架）。前轮已修维持 = disable/revokeCore/transfer。豁免 = open/enable/
  bootstrap/grant（单向等待或空库）、initiate/voidPending/expireIfDue 调用方（自持）、
  F4 修复自身新等待面（identity/advisory 先行串行）——逐条见证据 07 末节。

### 交接

- T11 明确归属文件 12 个：7 改（AdminTenantController/TenantRoleController/AdminAuditOpCode/InvitationService/RoleService/SessionService/TenantService）+ 3 新（TenantOperationException/TenantGovernanceIT/t11-evidence×3 计入文件数）。
- 未触碰 `.gitignore`、specs×2、`docs/superpowers/plans/`、`miniapp/**`（含 project.config.json/project.private.config.json/pages/index）、`notes/t10-evidence/*`（既有脏文件原样保留，不提交、不修改）；不 push。
- 按任务书停止写入，交独立复审（范围 = 提交 `0f095a1` + 本记录）；不勾 checkbox、不刷 dashboard、不宣称 M3、GO 或生产发布。
- **修复轮交接（Astra 指令）**：修复轮只修三 P1 并补可判别回归；提交后停止写入，交 Astra **只复核修复范围与受影响路径**（不重开全量验收）；真实微信/真机外部未就绪不影响本地结论。plain 两态 = 124 run / 101 skip / 0 fail（证据 05）。
- **对称扫描修复轮交接（用户裁断）**：F1（disableTenant 审计前移）+ F2（generateFrontdesk 进域锁）最小修复 + 2 交错回归 + 证据 06；连同三项上轮误报撤回（弱同族 bind / enableTenant / disable×revokeByAdmin，兼容矩阵论证）交复审复核。Astra 原复核范围（`58f14cb` 三 P1）不变，本轮为新叠加范围。plain 两态 = 126 run / 103 skip / 0 fail（证据 06）。
- **对称扫描修复轮二交接（Astra 裁断）**：F3（revoke 审计前移）+ F4（login-confirm 六入口 identity 行锁先行）最小修复 + 3 交错回归 + 证据 07；含两个既有并发用例钉死机制适配（断言逐字不变）与 15 落点分类表（reject/cancel/pendingCard/statusOf 同型申报）。本轮修复范围 = Astra 复核结论 P1/P2 闭合；按任务书停止写入，交 Astra 只复核修复轮范围。plain 两态 = 129 run / 106 skip / 0 fail（证据 07）。

## T9/T10 状态核对与验收边界（2026-09-17，产品经理）

- **T9 步骤证据已齐**：`0fd2c5e` 及其 Sol P1 修复轮已覆盖角色物化/邀请消费、商户列表与 select/back 轮换、OWNER 邀请端点、两类 PG IT 和提交；最终门控为 110/0/0。计划五项步骤据此勾选。
- **T9 验收边界**：修复轮后仍明确“再交 Sol 独立复审”；截至本次核对，主记录没有该最终独立结论，也没有 Terra 最终放行。因此仅为“步骤齐全、待验收”，不代表 T9 接受、M2 通过或 GO。
- **T10 步骤证据已齐**：实现提交、S1–S11 harness、node 检查、111 门控，以及随后记录的 DevTools 路径 B/切换现场证据，覆盖 tenants/workbench、staff、PC tenants 页、路径 B + 切换联调和提交；计划五项步骤据此勾选。
- **T10 验收边界**：Sol 独立复审已由用户豁免，不视为验收结论；主记录仍无独立 Terra 最终放行。故仅为“步骤齐全、待最终验收”，不代表 T10 接受、M2 通过或 GO。真实微信/真机仍属 M5 外部项。
- **本次动作**：仅同步 T9/T10 的证据型步骤状态并重建 dashboard；不改 T11/T12 状态，不替任何独立复审或里程碑验收下结论。

## T11 状态补记与本地验收边界（2026-09-17，产品经理）

- **步骤证据已齐**：实现 `0f095a1`、三轮 Astra 问题修复 `58f14cb` / `18826d7` / `c7c3132`、对应证据 01–07 与提交记录均已归档；撤权双面、老板转让、停/启用、即时失效/真实交错回归及提交五项步骤据此勾选。
- **Astra 独立复审结论**：对最终修复范围 `18826d7...c7c3132` 的 Standards/Spec 静态复核无阻塞 P1/P2；独立复跑 PG 门控 129/0/0/0，`TenantGovernanceIT` 16 项与 `LoginConfirmationIT` 22 项均通过。F3/F4 及先前修复闭合结论已满足 T11 本地技术验收。
- **边界**：真实微信开发者工具/真机仍未完成；不影响 T11 本地验收，但不代表 M3、正式 GO 或生产发布。本次仅纠正此前 dashboard 漏同步，不扩大任务范围。

## Task 12：换手机号自助 + 小程序「我的」页 + PC roles.html 收口（2026-09-16，实现者）

- **实现提交**：`49fab32`（27 文件：后端 6 + 测试 3 + PC 静态 5 + miniapp 9 + 证据 4）；未 push。本记录为第二次提交。

### 交付面（严格 T12 范围，未引入短信/验证码/人工核身/T14 裁决/T15 合并）

- **换手机号自助**：`IdentityService.changePhoneOwn`（§8 会员换手机号 + §4 失效③）单事务：`lockStatusById`（§5 v3.1 identity FOR UPDATE，锁内重验 ACTIVE——MERGED 防御 T15 合并交错 + active MINIAPP 凭证——防 T14 解绑后旧会话残留）→ 同号 400 → 占用检查（`locateActiveByPhone`，uk 部分索引口径 `status <> 'MERGED'`——MERGED 留痕号可认领）→ UPDATE phone（`DuplicateKeyException` 收口并发窗口内占用，翻译占用拒绝）→ 末置旧手机号**全部租户** PENDING 邀请 → INVALIDATED(PHONE_CHANGED)。身份 id/角色/会话/凭证不动——`SessionService.validateRow` 按身份行现值活读 phone，旧 token 下一请求即见新尾号（IT + dev 双断言）。无 INSERT → 无 FK KEY SHARE → 无新死锁面；锁序 identity → invitation UPDATE 与绑定/消费/撤权同序。
- **旧号邀请失效落点（构造环教训）**：直注 `InvitationMapper` 内联条件 UPDATE，不经 `InvitationService`——后者依赖 `PlatformAdminGrantService`（generateFrontdesk 域锁），而 `PlatformAdminGrantService` 依赖本服务（locateOrCreateByPhone），经 InvitationService 注入成构造环（ApplicationContext failure 实录见证据 02 第三节）。与消费的串行化由同一 identity 行锁承载：换号先提交则消费读不到该 PENDING 行，消费先提交则本 UPDATE 命中 0 行。
- **端点**：`POST /api/identity/phone {newPhone}`（新 `IdentityController`）——渠道门读过滤器新注入的 `ATTR_CHANNEL`，**门=channel==MINIAPP（非 kind）**：小程序进入租户的 TENANT 会话与小程序登录的管理员会话同放行，PC 渠道一律 403「仅小程序会话可修改手机号」；受限会话被过滤器先挡（403「受限会话仅可访问登录确认端点」）。`PhoneChangeException`（forbidden 布尔，TenantOperationException 同构）：前提面（非 ACTIVE/无 MINIAPP 凭证/渠道外）403、请求面（必填/同号/占用）400；占用文案「新手机号已被其他账号使用，如属同一人请联系平台处理」提示转平台（合并属 T15）。
- **roles 端点**：`GET /api/admin/tenants/{tenantId}/roles`（`RoleService.activeStaffForAdmin`，新 record `AdminStaffEntry(roleId, phone, roleType)`）：active OWNER/FRONTDESK 按 roleId 升序；租户不存在 → 400（§4a 管理查询显式 target，不静默空列表，transferOwner 同款文案）；只查存在不查 ACTIVE（停用租户仍可列出并从 roles 页启用——判断决定，见下）。与既有 `activeStaff`（T10 老板面）并存，不动 T10 契约。
- **小程序 profile 页**（pages/profile 四件 + app.json 注册 + workbench/tenants「我的」入口两态）：尾号展示（`****`+phoneTail）、新手机号输入（PHONE_RE 本地校验）、提交防重入、成功后 `loadProfile(true)` 重载尾号并保留成功提示。staff.js 同款 `_flowGen/_visible/_isCurrent/_canHandleFailure` 异步归属纪律（401 且 token 已清仍可处理跳转）；t10 harness 回归 S0–S11 全过。
- **PC roles.html 收口**（T11 四端点接页面，未扩 T13 授权/审计查询/T14/T15）：roles.js 复用 tenants.js 守卫全套（pageToken 退出归属锚 / flowSeq+owns / 401 归属跳转 / beforeunload 代次+1）；tenantId 取查询参数（缺失回 tenants.html）；租户摘要+状态、在册成员表（FRONTDESK 行「撤销前台权」带 roleId、OWNER 行转让语义不撤）、转让表单（newOwnerPhone）、停用/启用按钮（label 随状态翻转，数据源 GET /api/admin/tenants 复用——不新增后端端点）。tenants.html/js 每行「角色管理」链接（新操作列）；白名单补 GET /roles.html、GET /roles.js（`AuthTokenFilterWhitelistTest` 同步精确断言）；style.css 加表格链接样式一条。

### 判断决定（申报请复审裁断）

1. **渠道门按 channel 非 kind**（计划原文「仅有效 MINIAPP 渠道会话可调用」直读）：TENANT(MINIAPP) 与 PLATFORM_ADMIN(MINIAPP) 放行、PC 渠道一律 403。若裁断应收窄到非管理员，改 IdentityController 一处比较即可。
2. **MERGED 服务级路径 HTTP 不可达**（MERGED 身份既有会话在 validateRow 即 401）——服务层 ACTIVE 检查是 §5 v3.1 对 T15 合并交错的防御，以服务直调测试钉住（GREEN 期加入）。
3. **停用租户可列出角色**：activeStaffForAdmin 只查租户存在——停用租户仍可从 roles 页查看/启用（enable 是既有端点）；若要求停用即 403 需加 ACTIVE 校验（一行）。
4. **同号拒绝 400**（非幂等 200）：语义为「新手机号与当前手机号相同」，与占用同面。
5. **换号不撤旧号已物化角色/已激活会话**：角色跟身份走（id 不变），仅 PENDING 邀请失效（§4 失效③字面）；旧号后续被新身份认领时绑定流自然读不到旧 PENDING（INVALIDATED）。
6. **roles 页禁用中租户的转让/撤权仍可提交**：T11 端点本体已拒绝停用租户的转让（400 ACTIVE 前提），撤权幂等——页面不做二次前置禁用，以服务端裁决为准。

### 验证（任务书逐项）

- **测试先行红**：`IdentityPhoneIT` 10 + `AdminTenantRolesIT` 3 先落位（部分 GREEN 期补齐第 13 例），实现前单跑 **12 run / 10 Failures / 1 Error**（新端点 404）；`nonAdminSessionIsForbidden` RED 期即绿——AdminGuard 在路由前 403 是 T11 先行行为，本测试钉其对新 roles 端点生效（非 404 泄漏）。证据 01。
- **绿（两态，主源码构造器/白名单变更后 clean）**：门控 `scripts/backend-pg-tests.sh` = **142/0/0/0**、预期 12 个 IT 类全部实际执行（129 → +13，其余 9 类零回归——IdentityService/RoleService/AdminTenantController/AuthTokenFilter 为触碰文件，既有绑定/治理/白名单用例全绿）；plain `mvn -ntp clean test` = 142 run / 119 skipped / 0 fail（基线 129 run/106 skip + 13 个新 PG 门控用例）。证据 02。
- **并发交错（真实 PG）**：① `concurrentChangePhoneToSameFreeNumberExactlyOneWins`——双身份 barrier 并发换同一空号，uk_identity_phone_active 唯一索引承载，第二笔 DuplicateKeyException → 400，恰一 200 一 400；② `changePhoneAndReloginInterleaveUnderIdentityLock`——钉 identity 行锁，changePhone(A) 先排队（pg_locks transactionid 等待者确认）→ loginByCode(B) 后至排队 → 双等待确认后释放 → FIFO：A 先提交（换号+旧号邀请失效）→ B 锁后重读 phone=新号、`consumePendingFor(新号)` 零消费——双 200 无死锁、旧 token 仍有效、邀请终态 INVALIDATED 零角色物化。
- **页面**：node --check 全部触碰 JS（PC 2 + miniapp 3）通过；t12 异步归属 harness S1–S9（提交在途隐藏切身份迟到回包不覆写/不清新 token/不跳转、防重入、401 归属、成功重载新尾号、本地校验、入口跳转）+ t10 harness S0–S11 回归全过（证据 02 第四节）。
- **dev 联调（8090 重启后，fake wechat，dev 库）**：curl 全流程——bind 新身份 → 换号 200 → /api/me 即显新尾号 → 占用 400（管理员号）→ 旧 token 仍 200；换号后旧号 PC 登录 401（按新号走亦被统一拒绝文案挡——防枚举语义未动）；受限会话 403（过滤器）+ 全权 PC PLATFORM_ADMIN 403（渠道门）；roles 端点两租户 + 不存在 400 + 无 grant 403。Playwright 真渲染——tenants.html 新操作列与链接；roles.html?tenantId=2 四动作全过：撤销前台权（行消失+状态）、转让老板（行换主）、停用（摘要翻已停用+按钮翻启用）、启用（翻回）；清 token 重进跳 login.html。控制台唯一 error = favicon 401（全站既有非 T12 引入）。以上动作发生在 scratch 租户「T11 DevTools 验证诊所」（终态：已启用、老板=13877778888）。证据 03。

### 未执行项（如实保留）

真实微信开发者工具 / 真机对 profile 页端到端联调（外部未就绪，不阻塞本地结论——逻辑由 IT + node harness + dev curl 覆盖）；计划 checkbox 与 dashboard 未动；不宣称 M3、GO 或生产发布；dev 开发库未重置（scratch 租户终态见证据 03）。

### 交接

- T12 明确归属 27 文件（上列）；既有脏文件原样保留未混入（`.gitignore`、specs×2、`miniapp/pages/index/index.js`、`miniapp/project.config.json`、`notes/t10-evidence/*`、`docs/superpowers/plans/`×2 未跟踪、`miniapp/project.private.config.json`）。不 push。
- 按任务书停止写入，交独立复审（范围 = 提交 `49fab32` + 本记录）；构造环教训（服务注入须画全依赖闭包二阶边）已入实现者会话记忆。

### 独立复审与最终验收（2026-09-17）

- **Sol 两轴独立复审（`119888f...49fab32`）**：Standards 与 Spec 均无影响权限、数据、业务可达性或验收真实性的 finding。独立执行 `IdentityPhoneIT` 10/10、`AdminTenantRolesIT` 3/3、触碰 JS 语法检查及 profile S1–S9 harness，均通过；实现者的 142/0/0/0 全量门控与 curl/Playwright 仍标注为开发者证据，未冒充独立复跑。
- **Terra 最终任务验收**：T12 本地验收通过。换号事务、MINIAPP 渠道门、MERGED 占用口径、旧号 PENDING 邀请失效与 roles 页面接线符合任务书；四项计划步骤均有证据，现已勾选。
- **外部未就绪**：真实微信开发者工具与真机 profile 页端到端联调未执行；不妨碍 T12 本地验收，但不代表 M3、正式 GO 或生产发布。

## T9 修复轮：Sol P1 商户端入口边界（2026-09-17，实现者）

- **Sol 复审结论（T9 验收裁决）**：Standards 通过；Spec 待修复 1 个 P1——`RoleService.activeMerchantRoles`（我的商户）与 `SessionService.activeMerchantRoleFor`（select-tenant 换发资格）仅筛 `ACTIVE` 未限定角色类型，仅持 MEMBER 角色的身份会出现在「我的商户」并可换发 `roleType=MEMBER` 的 TENANT 会话，越过商户端入口边界。T9 不通过，不进入 Terra 最终放行。
- **核验与修法**：P1 成立（代码两处查询确认；规格 §2 规则 3「授权按入口对应的关系校验——商户小程序端校验商户角色，H5 会员端校验会员关系」，工作台仅老板/前台承接；MEMBER 行本切片无生产物化路径——邀请 CHECK 拒 MEMBER、建档属 c 阶段——但入口边界须闭合）。按 Sol 给出的最小修法执行：两处查询加 `.in(roleType, OWNER, FRONTDESK)` + javadoc 同步。修复面收敛：两查询各仅一个调用方（`SessionController.myTenants` / `selectTenant`）；审计 `affectedTenantsOf` 是独立查询（§4a 语义含 MEMBER/停用行），AdminGrantIT「受影响租户 {1,2}」断言不受影响。
- **回归（RED → GREEN，证据 04/05）**：新增两条 IT——`myTenantsExcludesMemberRoles`（OWNER on A + MEMBER on B → 列表仅 A，数据面 2 行断言防数据缺失假绿）、`memberOnlyIdentityCannotSelectTenant`（MEMBER-only → 403 + 零新会话 + 零撤销）。修复前基线单类 15 run / 2 Failures，失败即本反例（列表 2≠1、200≠403）；修复后同类 15/0/0。
- **全量门控**：plain `mvn -ntp clean test` = 144 run / 121 skipped / 0 fail（基线 142+119 → +2）；门控 `./scripts/backend-pg-tests.sh` = **144/0/0/0**、预期 12 个 IT 类全部实际执行（防漏跑门控通过，其余 10 类零回归）。javadoc 定稿后门控复跑确认（EXIT=0）。
- **范围**：纯后端修复（主源码 2 + 测试 1 + 证据 2），无页面/小程序改动（异步流程验收条款不适用）；不 push、不动计划 checkbox、不刷新 dashboard、不触碰既有脏文件。
- **交接**：按待修复流程停止写入，交回 Sol 只复核本修复轮范围（修复 + 受影响路径），Sol 通过后再进 Terra 最终任务验收。

## T10 修复轮：M2 里程碑复审 P1 开通提交归属（2026-09-17，实现者）

- **M2 复审结论**：Needs fix，1 个 T10 P1（复审者已独立复现，node VM 直载 `9ee5576` 对象实测 `pageToken=admin-A / sharedToken=admin-B / POST 恰 1 次`）。PC 旧租户页在另一标签页换入新管理员会话后提交开通表单 → 提交处理器重读共享 token，以 `Bearer admin-B` 发出旧页载荷的 `POST /api/admin/tenants`，事后 `owns(token, seq)` 因捕获即 B 而放行——开通与审计操作人错置。logout 入口已有 pageToken 防线，create 入口遗漏。
- **修复（按交接范围第 1 条最小修法）**：`static/tenants.js` create 提交入口与退出守卫同型——请求前校验 `pageToken` 非空且等于共享 token，失配只回登录页（不携带、不清除 B token）；匹配则以 `pageToken` 为归属锚（POST Authorization 与事后 owns 全锚定本页会话）。纯 PC 静态 JS；无后端/DDL/API/T11+ 改动。
- **Harness 增补（交接范围第 2 条）**：`notes/t7-evidence/t7-pc-poll-check.js` 新增 T-V（反例 + 同 token 正向对照，POST 携带本页 token 断言）；既有 T-U 断言原样保留。RED（证据 `t10-evidence/t10-create-ownership-red.txt`）：未修复基线 `T-V: 1 !== 0`、EXIT=1，与复审独立实测同形态；GREEN（`t10-create-ownership-green.txt`）：T-A..T-V 全过、EXIT=0、无残留 timer、`node --check`×2 通过。该入口无 timer 面（tenants.js 全文件无 setTimeout）——「在途回包」由 ++flowSeq + owns 承载（T-U/T-H/T-I 钉死）。
- **回归**：t10 小程序 harness 只读回归 S0–S11 全过（其面向小程序页，与 PC 改动无交集）；无后端改动未跑 PG 门控（基线 144/0/0/0 维持）。
- **roles.js 同型申报（未修复，超出指派范围）**：`static/roles.js` 三个有副作用提交入口（撤前台权 :135-142、转让老板 :181-189、停用/启用 :204-212）与修复前 create 同模式——重读共享 token、无 pageToken 守卫（logout :156-160 已有）。同属身份切换后操作归属错置暴露类；按「无需改 T11+ 功能」边界未动，申报独立复核与 Astra 复验裁断。
- **交接（按交接范围第 4 条）**：修复提交后停止写入，先交独立复核，再回 Astra 针对该问题与受影响路径复验；不重扫已接受的 T8/T9 全任务；不改 dashboard、不放行 M3/GO/生产。未执行项：真实浏览器/DevTools 双标签现场证据（node harness 已可复现判别，是否补现场由复审裁断）。

### Sol 独立修复复核（2026-09-17）：Needs fix

- **范围与 Standards**：固定 `011c374...f6ec43f` 仅含 `f6ec43f` 的 5 个文件，既有脏文件未混入。Standards **通过（0 finding）**；本结论不触及 T11+。
- **Spec P1——guard 与 Authorization 读取之间仍有跨标签 TOCTOU**：`tenants.js` 虽在开通提交前校验并捕获 `pageToken`，但 POST 仍调用会再次从共享 `localStorage` 读取 token 的 `api()`。Astra/Sol 反例均可在 guard 读到 A 后、`api()` 读 Authorization 前换入 B：实际仍是 `POST=1`、`Authorization: Bearer admin-B`、B token 保留且未跳登录，断言零 POST 失败。因此尚未满足「POST Authorization 锚定 pageToken」，不得交 Astra 复验或放行 M2。
- **最小后续交接**：静态 `api.js` 增加可选显式请求 token（默认调用不变；401 仍按实际请求 token 做归属清理），仅 tenants create 传 `pageToken`；T-V 补 guard 通过后、Authorization 读取前换入 B 的判别反例。无需后端、DDL、HTTP API 或 T11+ 改动。修复提交后再次交 Sol 独立复核，Sol 通过后才回 Astra 仅复验该 P1 与受影响路径。
- **独立证据**：用 `f6ec43f` Git 对象运行的原基线 RED 为 T-V `1 !== 0`；现有 GREEN T-A..T-V、无残留 timer、`node --check`×2、T10 S1–S11 与 `git diff --check` 均通过，但未覆盖该二次读取窗口。`roles.js` 三个有副作用入口同型属实，归 T12，另派修复轮，不混本 T10 范围。


## T10 二次读取收口修复轮：Sol 复审 P1（2026-09-17，实现者）

- **实现者独立复核（先行，回应「确认指摘/是否循环修复产生」）**：修法按 Sol 最小交接执行；两点定性如实保留分歧——(1) **非回归**：`api()` 调用时重读共享 token 自 T7（`9611879`）即存在，`f6ec43f` 未触碰 api.js，修复前 create handler 本身双重读取（handler 读 + api() 读）；f6ec43f 将暴露从「提交前任意任务间隙换入即可漏过」收窄为「仅同步块内中途变值」。(2) **可达性**：真实浏览器跨标签 localStorage 写入只在本页任务/微任务边界生效（storage 事件异步派发），守卫读（tenants.js:132）与 api() 读（api.js:11）之间无 await/让出点，同步块内两次读取必得同值——实证（/tmp 演示脚本，未入仓库，可在独立复核时重跑）：诚实写者压满所有可注入事件边界 ×2000 次提交，「守卫读 A→api 读 B」零出现；Sol 观测（POST=1、Bearer admin-B、未跳登录、B 保留）可由「按读取次序变值」的 getItem 完全同形复现。故建议定性 **P2 构造加固**而非 P1；该修法的真实价值是把正确性从非局部不变量「守卫与调用间不得插入让出点（confirm/await/同步对话框等）」改为构造自证，使 T-W 成为正当的契约回归测试。分析已呈用户，用户裁决执行修复。
- **修复（最小范围，按 Sol 交接）**：`api.js` 新增可选显式请求 token——`options.token !== undefined ? options.token : localStorage.getItem(TOKEN_KEY)`（默认调用路径不变、全部既有调用点零改动；401 清除仍按「本请求实际使用的 token」守卫，显式 token 下即锚定 pageToken）；`tenants.js` 仅开通 POST 传 `token: pageToken`（logout/loadPage/loadTenants 不动）。两文件头注释同步。
- **Harness**：`t7-pc-poll-check.js` 新增 **T-W**（紧随 T-V，makeTenantsPage 工厂复用）：守卫以 pageToken=admin-A 通过后、api() 读 Authorization 前中途变值（按读取次序变值的 getItem：同步块内第 1 次读返 A、其后返 B）→ 断言 POST 已发出且 `Authorization: Bearer admin-A`、迟到成功回包不落地（表单不重置、无成功反馈）、守卫通过时不误跳登录。既有 T-A..T-V 原样保留全过；头注释与尾行摘要同步。
- **TDD 与证据**：RED `notes/t10-evidence/t10-second-read-red.txt`（未修复基线 T-W 判别断言红：actual `Bearer admin-B` / expected `Bearer admin-A`，与 Sol 复现观测同形；既有 22 场景全过，失败面精确限定）→ GREEN `notes/t10-evidence/t10-second-read-green.txt`（全 23 场景 EXIT=0；`node --check`×3；t10 小程序 harness S0–S11 只读回归 EXIT=0；本轮 3 文件 `git diff --check` clean——工作树其他既有脏文件的 whitespace 告警先于本轮存在，未触碰）。无后端改动 → 未跑 PG 门控（门控基线维持 144/0/0/0，见 T9 修复轮记录）。
- **申报（未改，交独立复核与 Astra 裁断）**：(1) **logout 同型**：`tenants.js` logout 入口（:104-115，Sol 轮 12 已接受形态）与 create 同型——守卫后 api() 仍重读共享 token；今日同为零窗口（同步块内无让出点）、同一构造脆弱性，是否同样传显式 token 待裁。(2) roles.js 三个有副作用入口归 T12 另派修复轮（Sol 本轮已裁），维持申报不动。
- **交接**：修复提交后停止写入，交 Sol 独立复核（含上述定性分歧记录，供裁决）；Sol 通过后回 Astra 仅复验该问题与受影响路径。不改 dashboard、不放行 M3/GO/生产。

### Sol 独立复核（2026-09-17）：通过

- **范围**：`9f356e1...f7465c2` 恰含 `f7465c2` 的 6 个授权文件，既有脏文件未混入；只复核二次读取收口，不扩到 logout 同型或 roles/T11+。
- **Standards / Spec**：均**通过（0 finding）**。`api.js` 显式 token 同时锚定 Authorization 与 401 清理，默认调用不变；`tenants.js` 保留前置 `pageToken` 守卫，create 显式传入该 token，事后 `owns` 继续按本页归属判断。
- **独立证据**：基线 T-W 精确 RED `Bearer admin-B !== Bearer admin-A`（T-U/T-V 先通过）；GREEN 为 T-A..T-W 全过、无残留 timer、`node --check`×3、T10 S0–S11 和固定范围 `git diff --check` 全通过。
- **交接**：可回 Astra **仅复验原 M2 P1 与受影响路径**；Sol 结论不构成 M2 最终放行。

### Astra M2 P1 复验与里程碑验收（2026-09-17）：通过

- **裁决**：原 M2 P1 已闭合，**M2 本地里程碑验收通过**。结论基于本轮定向复验以及已归档的 T8–T10 任务验收、M2 其余路径核验；未重开全面审查。
- **独立实测**：WSL PC harness T-A..T-W（含 T-U/T-V/T-W）全过、无残留 timer、EXIT=0；`node --check`×3 与固定范围 `git diff --check` 通过。以 `f7465c2` harness 加载 `9f356e1` 源码 Git 对象，T-W 精确 RED `Bearer admin-B !== Bearer admin-A`（T-U/T-V 先通过）；以 `f7465c2` API Git 对象验证显式 A token 的 401：共享仍 A 时清 A、已换 B 时保留 B，均通过。小程序从 `f7465c2` Git 对象加载的 S1–S11 通过；S0 属既有脏 harness/index，未纳入本次独立验收。
- **闭合与范围裁决**：tenants create 在请求前拒绝失配页，显式传 `pageToken`；api 的 Authorization 与 401 清理均锚定实际请求 token；成功回包仍经 token/flowSeq `owns` 守卫。`roles.js` 三入口归 T12，另派修复但不混入本次 M2；logout 已有入口守卫，现有材料未提供新的真实浏览器可达反例，故不据构造测试新增 M2 阻塞。T-W 只证明构造级请求归属契约，不据此宣称所有浏览器同步块的 localStorage 两次读取必同值。
- **边界**：未重跑 PostgreSQL、真实浏览器双标签、DevTools 或真机；后端沿用已归档证据。真实微信/真机仍为 M5 外部未就绪；M3、正式 GO 与生产均未放行。

## M3 Astra 本地里程碑验收（2026-09-17）：Needs fix

- **范围**：T11 固定 `9ee5576...c7c3132`（代码 `0f095a1`、`58f14cb`、`18826d7`、`c7c3132`）与 T12 `119888f...49fab32`（仅 `49fab32`）；当前 T13 `5b700ce` / `cfa4684` 已排除，所有页面材料均从历史 Git 对象加载，既有脏文件未触碰。
- **P1——旧 PC roles 页借用新管理员会话执行治理操作**：历史 `roles.js` 的撤前台、转让老板、停用、启用三个副作用入口未先验证 `pageToken` 仍归当前页，重读共享 token 后以其作为请求与 `owns` 锚。Astra WSL Node 历史对象实测：A 页加载后共享 token 换为 B，四操作均为 POST 1 次、`Authorization: Bearer admin-B`，且旧 A 页显示成功、不回登录；同 token 对照均为 `Bearer admin-A`。后端只能看到 B，故 AuthTokenFilter、AdminGuard、controller operator 与审计均归 B，无法阻止旧 A 页造成的治理与审计归属错置。
- **最小修复与交接**：仅改 `roles.js` 三个副作用入口：请求前要求 `pageToken` 非空且仍等于共享 token；失配零 POST、保留 B、只回登录。匹配时复用 `f7465c2` 的 `api(..., { token: pageToken })`，并以 pageToken 作为回包归属锚。新增最小 PC roles harness：四动作失配与同 token 正向对照，以及在途成功/401 遇 logout 或切身份不得落旧状态或清新 token；roles 无 timer，不虚构 timer 面。范围仅 roles.js、harness、RED/GREEN 证据与本记录；无后端、DDL、HTTP API 或 T13 改动。修复提交后交独立复核，复核通过后由 Astra 仅复验本 P1 与受影响页面路径。
- **其余核验与边界**：历史 T12 profile S1–S9、roles/api/profile `node --check`、T11/T12 固定范围 `git diff --check` 均通过。后端静态核验及归档 T11 129/0/0/0、治理 16 项/login-confirm 22 项、T12 Sol 独立 IT 10/10 与 3/3 均保留其证据等级；本轮未跑会写测试库的 PG 门控。T11 DevTools 与 T12 curl/Playwright 均不冒充本轮现场实测；真实微信/真机仍为 M5 外部未完成。M3 暂不接受，不放行 M4、GO 或生产。


### Sol 修复复核与 Terra 最终验收（2026-09-17）

- **Sol 修复复核**：Standards/Spec 均通过。两商户端入口精确限定 OWNER/FRONTDESK；`affectedTenantsOf` 继续按平台审计语义保留 MEMBER/停用行。独立 WSL 运行 MEMBER 两条新反例及 OWNER/FRONTDESK 正例为 4/0/0；144/0/0/0 是实现者全量门控证据。
- **Terra 最终任务验收**：**T9 本地任务验收通过**。完整范围 `fe71f5d...0ddb552` 的邀请消费、角色物化、商户列表、select/back 轮换、OWNER 邀请和两轮 P1 修复均符合任务书；计划五项步骤保持勾选。
- **边界**：真实微信开发者工具/真机属 M5 外部项，不影响本地 T9 结论；本结论不代表 M2、M3、正式 GO 或生产发布。

## Task 10 最终任务验收（2026-09-17，独立 Codex/Terra）

- **裁决**：**T10 本地任务验收通过**。固定范围 `29bdc1b...9ee5576` 的祖先关系成立，恰含 `60c7ecc`、`529fb19`、`d51c718`、`9831b38`、`932c682`、`ede987e`、`473c2f9`、`1f0e1b2`、`4ba46ce`、`9ee5576` 十个提交；未纳入 T9 后续修复、T11+ 或既有脏文件。计划五项步骤保持勾选。
- **独立实测**：归档 `9ee5576` 内容下，T10 小程序页面 harness S1–S11、T7 PC 异步 harness T-A–T-G、T10 harness/PC `tenants.js`/小程序 tenants-workbench-staff JS 的 `node --check` 均通过；`git diff --check 29bdc1b...9ee5576` 通过。
- **链路核验**：tenants → select-tenant → workbench、workbench → back-to-platform（`mode=choose`）→ tenants，以及单商户主动返回均闭合；staff 仅 OWNER 租户会话可读取/邀请，FRONTDESK 无入口且直达受拒；员工、PENDING 邀请、租户名均取服务端事实。`TenantSessionIT` 既有范围断言覆盖 A→返回→B、旧 token 401、轮换撤销记录、管理员兼商户角色、员工读取与越权拒绝。小程序 `_flowGen + _visible + captured token` 和 PC `pageToken + flowSeq + owns` 守卫覆盖迟到回包、退出及身份/会话切换归属。
- **证据分级与外部缺口**：本次独立实测仅为上述归档 harness、语法和差异检查；WSL `scripts/backend-pg-tests.sh` 的 14 套件、111 tests、0 failures/errors 为开发者证据，未用当前 T12 演进代码冒充历史 T10 复跑。进度记录所述 DevTools 路径 B/切换为用户现场回报，`notes/t10-evidence/` 未见可独立复核的现场明细。真实微信与真机路径 B 仍未完成，不能由本地证据替代。
- **阶段边界**：T8、T9、T10 均已有本地任务验收，故 **M2 已具备发起 Astra 里程碑验收的前置条件**；尚未进行该 Astra 验收，M2、M3、正式 GO 与生产均未放行。

## M2 Astra 里程碑验收（2026-09-17）

- **裁决**：**Needs fix，M2 本地里程碑暂不接受**。Astra 在固定 T8–T10 历史范围（T8 `40ab110...d177765`、T9 `fe71f5d...0ddb552`、T10 `29bdc1b...9ee5576`）中独立复现 T10 P1；未使用 T11+ 当前演进源码，未触碰既有脏文件。
- **P1——旧 PC 管理员页借用新身份开通租户**：历史 `9ee5576` 的 `backend/src/main/resources/static/tenants.js` 开通表单入口未校验初始 `pageToken` 仍归本页所有。管理员 A 打开页后，另一标签以管理员 B 替换共享 token；A 的旧页提交时重新读取 B token，仍会以 `Authorization: Bearer admin-B` 发出 `POST /api/admin/tenants`，并将旧页填写内容归于 B 的开通/审计操作。Astra WSL Node/VM 直接读取 Git 对象复现（未调用后端、未创建租户）：安全断言「旧页 POST 次数为 0」实际为 1，退出码 1。
- **最小修复与交接**：仅修 `tenants.js` 开通提交入口——请求前验证 `pageToken` 非空且仍等于共享 token；失配即终止，不携带或清除 B token，并以本页拥有 token 作后续归属锚。向已提交的 `notes/t7-evidence/t7-pc-poll-check.js` 加此反例与同 token 正向对照，保留 T-U 断言；保存修复前失败、修复后通过证据。无需改后端、DDL、API、T11+ 功能或既有脏的 T10 harness。修复提交后交独立复核，再由 Astra 仅复验该 P1 与受影响路径。
- **其余核验与边界**：未发现新的 M2 阻塞——OWNER 直接物化、FRONTDESK 邀请消费、平台初始会话、select/back 撤旧签新、管理员兼商户角色、跨租户邀请拒绝及 MEMBER 入口边界均符合所审契约。Astra 独立运行历史 T10 S1–S11、完整 T7 PC harness 和固定范围 `git diff --check` 均通过；T8 94、T9 110、T10 111 门控为既有开发者/独立验收证据，本轮未重跑 PostgreSQL。路径 B/切换 DevTools 仍仅为用户现场回报；真实微信/真机属 M5 外部未完成项。M2、M3、GO 与生产均未放行。

## Task 13：管理审计查询与管理员授权页（2026-09-17，实现者）

- **实现提交**：`5b700ce`（18 文件：后端主 5 + 测试 2 + PC 静态 5 + 证据/harness 6）；本记录为第二次提交。HEAD 起点 `16907a4`。按主开发者交接指令执行（唯一写入者）；既有脏文件 9 项（`.gitignore`、specs×2、`miniapp/pages/index/index.js`、`miniapp/project.config.json`、`notes/t10-evidence/t10-miniapp-page-state-check.js`、`docs/superpowers/plans/`×2 未跟踪、`miniapp/project.private.config.json`）全程原样保留未混入。

### 交付面（严格 T13 范围，未引入新框架/依赖/通用权限层/第二审计系统）

- **审计查询服务**：`AdminAuditService.listForTenant/listForPlatform`——显式 target，`AdminAuditMapper` 两条独立查询路径（租户域 `target_tenant_id = X OR X = ANY(affected_tenant_ids)`；平台域全量），不复用租户会话查询。固定排序 `created_at DESC, id DESC`；LIMIT/OFFSET 由服务端计算整型拼接（`.last()` 无注入面，javadoc 注明）。查询同事务**先落 AUDIT_QUERY 再读数据**（§4a 查询留痕；查询可见自身行为为最新行，IT 断言）。审计表 append-only 未动（仅 INSERT，无 UPDATE/DELETE 路径）。
- **端点**：`GET /api/admin/audit?tenantId=&page=` 与 `GET /api/admin/audit?scope=PLATFORM&page=`（`AdminAuditController`）——二者互斥、显式二选一：缺 target / scope=TENANT / scope=FOO / tenantId 与 scope 并给 / page 负数或非数 / tenantId 不存在 → 一律 400，绝不静默全量返回；管理查询（/api/admin/*）与租户查询（/api/tenant/*）路径分离，管理员业务数据越权由既有 AdminGuard 承载（IT 对照：/api/tenant/staff 403、审计查询 200）。
- **AdminAuditQueryIT 7 用例**：非管理员拒绝四态（无会话 401 / 无授权 403 / TENANT 会话 403 / 受限会话 403）、缺/非法 target 十路 400、租户/平台路径分离（B 域行不漏入 A 域查询、per 行归属不变式、平台域含两者）、稳定分页（同秒 25 行 + 前后时间锚点 + `setval` 序列推进，逐页 created_at/id 双降序 + 无丢失 + hasMore 回显 + 越界页空）、AUDIT_QUERY 自身留痕（TENANT/PLATFORM 两形态、操作人、参数摘要）、管理员业务数据越权 403 对照、**已落地 15 个操作码全量可查**（授权/撤权、开通/停用/启用/撤前台权、转让、登录确认五态——全部按既有已落地能力驱动，未为 T14/T15 捏造）。
- **PC 两页**：`admins.html/admins.js`（授予/停用，接既有 `POST /api/admin/grants`、`POST /api/admin/grants/{id}/revoke`，409「至少一名在位平台管理员，拒绝停用最后一名」文案如实展示）；`audit.html/audit.js`（租户/平台两域查询 + 稳定分页翻页，7 列：时间/操作人/范围/操作码/目标与受影响租户/参数摘要/证据；操作人兜底「身份 #id」「系统引导」）。守卫与 tenants.js 同型全套：pageToken 归属锚 / flowSeq+owns 迟到回包不落地 / 提交（授予、停用）与退出点击时归属守卫 / POST 与 audit 查询显式 `token: pageToken`（Authorization 与 401 清除锚定本页会话）/ 401 归属跳转 / beforeunload 代次+1。**audit 查询比 tenants.js 的 GET 更严一格显式传 token**：查询本身落 AUDIT_QUERY 留痕，操作人归属随 token 错置即审计错置（B4 反例钉死）。
- **白名单**：`AuthTokenFilter` +`GET /admins.html`、`GET /admins.js`、`GET /audit.html`、`GET /audit.js`；`AuthTokenFilterWhitelistTest` 精确集合断言同步。

### 判断决定（申报请复审裁断）

1. **未新增 GET /api/admin/grants 授权列表端点**（任务书最小范围未列）：停用入口的授权编号由授予成功回执展示（「授权 #N · 手机号（停用时需此授权编号）」）——grantId 可发现性受限，页面无法自然触发真实 409（见未执行项）。
2. **tenants.html 未加两页导航链接**：属页面导航收口，超出 T13 范围（避免触碰 T8/T10 已验收页面），两页经 URL 直达。
3. **offset 分页边界效应**：每次查询先落 AUDIT_QUERY 行 → 翻到后续页时边界行可能重复出现（新留痕行插入使窗口右移）。IT 断言逐页无丢失 + 固定排序；任务书「分页稳定排序」按此口径满足，非快照式无重复分页。
4. **查询路径不加 grant 域锁**：读路径，与既有 `GET /api/admin/tenants` 一致；写路径（授予/撤权）域锁不变。
5. **AuditEntry.createdAt 以 ISO 字符串交付**：避免时间序列化漂移；前端 `replace('T',' ').slice(0,19)` 切显示格式（harness B1 断言）。
6. **两页无 timer 面**：查询与翻页均由用户点击驱动，无轮询/倒计时——harness 尾部断言零残留定时器。

### 验证（任务书逐项）

- **IT 先红后绿**：RED `01-t13-it-red.txt`（7/7 失败，新端点 404）→ GREEN `02-t13-it-green.txt`（7/7）。GREEN 期一处**测试自身笔误修复**：越权对照组断言误写 403，其文案为「放行」、实现正确返回 200，改期望不改实现（TDD 测试修复）。
- **页面 harness 先红后绿（同一 harness 两跑）**：`t13-pc-pages-check.js`（A 组 admins A1–A9 / B 组 audit B1–B9，逐场景独立运行失败不中断）。RED `03-t13-harness-red.txt`（守卫前基线——无 pageToken/owns/点击守卫/401 收口的同型形态，仅用于反例判别不随任务提交）：**11 反例失败**（A3/A4 换入后提交授予/停用、A6/B6 迟到 /api/me、A7/B5 换入后退出、A8 授予在途迟到回包、A9 守卫后中途变值、B3 迟到查询渲染、B4 换入后查询、B9 查询 401 收口），功能对照 A1/A2/A5/B1/B2/B7/B8 全过——判别面精确限定。GREEN `04-t13-harness-green.txt`：18 场景全过、零残留定时器、EXIT=0。
- **harness 自身三轮修正后重跑 RED 确认**（mock 物化/选择器判别两处 harness 缺陷 + location 暴露）：最终 harness 对基线仍精确复现同一 11 反例集——RED 证据与 GREEN 证据同源同 harness。
- **语法**：`node --check` ×3（admins.js / audit.js / harness）通过。
- **全量门控（WSL）**：`./scripts/backend-pg-tests.sh` = **151/0/0/0**、BUILD SUCCESS（基线 144 + 本任务 7），预期 13 个集成测试类全部实际执行（含新增 AdminAuditQueryIT 7/7；触碰文件 AuthTokenFilter 白名单单测 7/7）。证据 `05-t13-pg-gate.txt`。

### 未执行项（如实保留）

- **真实浏览器 / DevTools 双标签现场、真机**：未执行——异步在途回包与身份切换归属由 node harness 判别（RED→GREEN），证据分级为「Node harness」，不以本地浏览器/DevTools 冒充。
- **409 在位约束的真实触发**：需两名在位管理员的授权构造，且 grantId 从页面无自然入口获得（判断决定 1）；409 文案渲染在 harness 层钉死（A5，mock 回 409 断言文案可见/不跳转），未在真实后端从页面触发。
- 计划 checkbox 与 dashboard 未动；不宣称 M3、M4、GO 或生产完成。

### 交接

- T13 明确归属 18 文件（上列）+ 本记录；不 push。提交后停止写入，交产品经理安排 Sol 独立复审；不勾 Task 13 checkbox、不刷新 dashboard、不安排下一任务。

## M3 修复轮：Astra P1 roles 页三写入口归属（2026-09-17，实现者）

- **起点/范围**：`4c8393f`（M3 本地里程碑 Needs fix 归档）之上，仅改 `backend/src/main/resources/static/roles.js` 撤前台/转让/停用启用三个副作用入口 + 新增 PC harness `notes/t12-evidence/t12-roles-ownership-check.js` + RED/GREEN 证据（`04-m3-roles-red.txt` / `05-m3-roles-green.txt`）+ 本记录。无后端、DDL、HTTP API、api.js 或 T13 改动（api.js 显式 token 支持为既有 `f7465c2` 能力，本轮只复用）。
- **缺陷与修复**（与 tenants.js 开通入口同型）：三入口点击时重读共享 token、只判非空不判归属、POST 无显式 token、owns 锚定捕获值——另一标签换入管理员 B 后旧 A 页以 B 的 token 执行（治理与审计操作人错置）并把成功反馈写回旧页。修复：请求前要求 `pageToken` 非空且仍等于共享 token（失配零 POST、保留换入 token、只回登录页）；`api(..., { token: pageToken })` 锚定 Authorization 与 401 清除；回包归属锚 pageToken；头部注释补记守卫条款。载入/在途/退出/me 既有守卫与 beforeunload 未动。
- **判断决定（申报请复审裁断）**：
  1. **在途（发出后才换入）不是反例**：旧代码该形态已由 owns(捕获 A vs 存储 B) 挡住迟到回包落地；harness 以 R-U1–U4 钉住现状（成功/401 × 换入/本页 logout 四态），不虚构缺陷。P1 症状（以 B 执行 + 成功反馈写回旧页）全部落在 fire-after-swap 面（R-V1–V4）。
  2. **R-W 只断 Authorization 锚**：守卫后中途变值时旧代码 owns 已拦回包落地，唯一缺陷是 POST 凭据漂移，反例面相应收窄。
  3. **roles 页无 timer 面**：三入口均点击驱动，无轮询/倒计时——harness 尾部断言零残留定时器，不虚构 timer 场景。
  4. **转让表单字段校验先于归属守卫**：失配时先就地报「此项必填」再不跳转，与 admins.js 提交同序（校验属本页交互面，不涉他标签）。
- **验证（先红后绿，同一最终版 harness 两跑）**：RED（守卫前 roles.js @ `4c8393f`）`04-m3-roles-red.txt` exit 1——反例集 R-V1/R-V2/R-V3/R-V4（换入后四动作各 POST=1，`1 !== 0`）+ R-W（`Bearer admin-B` !== `Bearer admin-A`），与 Astra 独立观察同形态；在途 R-U1-U4、退出 R-L、迟到 me R-I、正向 R-0/R-P1-P4 全过——判别面精确限定。GREEN `05-m3-roles-green.txt` exit 0——16 场景全过、零残留定时器；harness 一处 mock 物化修正（守卫生效时页面不再触碰反馈节点，断言目标先物化——与 T13 B3 同类）后以最终版 harness 重跑 RED 确认同一反例集，证据同源。`node --check` ×2 通过；`t7-pc-poll-check.js` 全家回归通过（PC 家族无跨页损伤）。
- **门控**：本轮纯 JS 页面改动，无后端/DDL/API 面——未重跑 PG 门控，基线 **151/0/0/0**（T13 期）维持不变。
- **未执行项（如实保留）**：真实浏览器双标签现场未执行，证据分级为「Node harness」；既有 9 个脏文件原样保留未纳入提交；计划 checkbox 与 dashboard 未动；不宣称 M3 通过或 M4/GO/生产放行。

### Sol 独立复核（2026-09-18）：通过

- **范围与结论**：`4c8393f...2a0de44` 仅含 `a3c1438` 与 `2a0de44` 的 5 个文件，T13 与既有脏文件未混入；Standards / Spec 均**通过（0 finding）**。
- **独立证据**：最终 harness 加载 `4c8393f` roles/api Git 对象的 RED 精确失败 R-V1–V4（POST `1 !== 0`）及 R-W（Bearer B ≠ A），其余正向/R-U/R-L/R-I 通过、EXIT=1；GREEN 为 16/16、零残留 timer、EXIT=0，`node --check`×2、T7 PC T-A..T-W 回归及 `git diff --check` 均通过。
- **复核结果**：三入口均在请求前验证 pageToken，失配零 POST、保留 B、只跳登录；POST 的显式 token 锚定 Authorization 与 401，回包 `owns` 锚 pageToken。可交 Astra 仅复验 M3 P1 与受影响 roles 页面路径；本结论不放行 M3，也不替代 PG、真实浏览器、DevTools 或真机。

### Astra M3 P1 复验与里程碑验收（2026-09-18）：通过

- **裁决**：roles 页 P1 已闭合，**M3 本地里程碑验收通过**。固定复验链为 `4c8393f → a3c1438 → 2a0de44 → c8dac97`；本轮只核验 roles 三写入口及受影响页面路径，未纳入 T13 或既有脏文件。
- **独立实测**：WSL 直接加载 Git 对象、未落临时文件。同一最终 harness 对 `4c8393f` 精确 RED：R-V1–V4 为 POST `1 !== 0`，R-W 为 `Bearer admin-B ≠ admin-A`，其余 11 场景通过、EXIT=1；对 `c8dac97` GREEN 为 16/16、零残留 timer、EXIT=0。`node --check`×2、T7 PC 家族完整回归（含 T-U/T-V/T-W、无残留 timer）及固定范围 `git diff --check` 均通过。
- **闭合与边界**：三入口请求前校验本页 pageToken；失配零 POST、保留 B、只回登录；匹配后的 Authorization、401 清除和回包 `owns` 均锚 pageToken，四种正向治理操作继续可用。在途成功/401 遇切身份或 logout 的既有保护未回归；转让字段校验先行仅给本地必填提示，无权限或审计副作用。M3 接受结合 `4c8393f` 已归档的其余 T11/T12 审查证据；本轮未重跑 PG，151/0/0/0 仍为既有开发者门控证据。真实浏览器双标签、DevTools、真实微信/真机均未执行，M5 外部项保持未完成；M4、GO 与生产均未放行。

## Task 13 最终任务验收归档（2026-09-18，独立 Codex/Terra）

- **裁决**：**T13 本地最终任务验收通过（Accept）**。固定范围 `16907a4...cfa4684` 仅含 `5b700ce` 与 `cfa4684`；验收在 `cfa4684` 的隔离快照完成，未将后续 M3 提交或既有 9 项脏文件纳入结论。
- **独立实测**：`git diff --check` 通过；`admins.js`、`audit.js`、`api.js` 与 T13 PC harness 的 `node --check` 通过；PC harness A1–A9、B1–B9 与零残留 timer 均通过。WSL 独立执行 `AdminAuditQueryIT`、`AuthTokenFilterWhitelistTest`、`AuthTokenFilterIT`，合计 21 run、0 fail/error/skip。
- **验收结论**：平台管理员门禁、显式 target、租户/平台审计查询路径分离、AUDIT_QUERY 自留痕与 append-only、`created_at DESC, id DESC` 排序、两页 pageToken/flowSeq 所有权守卫及 Authorization 显式锚定均符合 Task 13 与身份规格。查询自留痕导致 offset 页边界可能重复，但当前任务仅要求稳定排序且未规定快照式无重复翻页，不构成缺陷。
- **证据边界**：全量 PG 门控 `151/0/0/0`、RED 基线与 Sol 复审为继承证据；真实浏览器/DevTools 双标签、真机、从真实页面触发“至少一名在位”409 均未执行，作为外部未就绪项保留。T13 本地任务通过不代表 M4、GO 或生产完成。
- **状态同步**：产品经理已依据本验收勾选 Task 13 四项计划步骤并刷新 dashboard；仅文档归档，未 push。下一最小任务为 T14，由 Claude Code 作为唯一写入者实施，独立复审与最终验收均应由未参与实现的 Codex/Astra 完成。
- **交接**：归属 4 文件（roles.js、harness、RED、GREEN）+ 本记录；不 push。修复提交后停止写入，交产品经理安排 Sol 独立复核；复核通过后由 Astra 仅复验本 P1 与受影响页面路径。

## Task 14：凭证解绑裁决（平台级第 2 项·解绑形态）与「裁决→重新绑定」闭环（2026-09-18，实现者）

- **实现提交**：`075fbe5`（19 文件：后端主 7 + 新服务/异常 2 + 测试 2 + PC 静态 2 + 证据/harness 6；本记录为第二次提交）。HEAD 起点 `e65a04c`（T13 最终验收归档后）。按任务书以唯一写入者实施；既有脏文件 9 项（`.gitignore`、specs×2、`miniapp/pages/index/index.js`、`miniapp/project.config.json`、`notes/t10-evidence/t10-miniapp-page-state-check.js`、`docs/superpowers/plans/`×2 未跟踪、`miniapp/project.private.config.json`）全程原样保留未混入。

### 交付面（严格 T14 范围：管理员解绑裁决形态；未实现 T15 身份合并/预检/凭证归并/裁决端点，未新增依赖、DDL、通用工作流、rebinding_confirmation、binding_token、换绑批准流程）

- **CredentialUnbindService**（新，独立服务，见判断决定 1）：`viewByPhone(phone)` 查询 + `unbind(credentialId, evidenceType, description, operatorIdentityId)` 单事务写路径。
- **写路径锁协议**（javadoc 锁序图，本轮重画未引旧论证）：advisory(920501) 域锁（`lockGrantDomain` + 锁内 `requireActiveOperator` 重验操作人 active grant）→ 目标 identity `lockStatusById` FOR UPDATE（先于任何 session row 触碰）→ 锁内重验凭证仍 ACTIVE 且 identityId 未漂移 → `CREDENTIAL_UNBIND` 审计 INSERT（FK KEY SHARE，目标 identity 行与受影响租户行已持锁）→ 与 revoke F3 反序的关键差异：本路径在 session sweep 前先取目标 identity FOR UPDATE，因此所有以该 identity 行锁为第一锁的路径只在该行串行化，审计 KEY SHARE 对 operator identity 只等待 operator 自身 rotation 路径（其 session CAS 位于 operator 自己的 session row，不属本路径 MINIAPP 扫描），operator==target 时两路径已在 identity 锁上串行化——无环。
- **事务内步骤**：validateEvidence（`WRITTEN_RECORD`/`IN_PERSON_VERIFICATION` 白名单 + trim 后非空 + ≤500）→ 域锁 + 操作人重验 → 预定位凭证 → identity FOR UPDATE（null/非 ACTIVE → 409）→ 锁内重验（非 ACTIVE 或 identityId 漂移 → 409）→ 受影响租户（grantService.affectedTenantsOf 复用）→ CAS 更新（`eq id, eq status=ACTIVE, set UNBOUND + unbound_at`，0 行 → 409）→ 撤销该身份全部 MINIAPP 通道未撤销会话（SessionService.revokeMiniappForIdentity）→ 平台审计（PLATFORM 域、操作人、target identity、受影响租户清单、`credentialId=` 参数摘要、证据类型与描述）。
- **端点**：`GET /api/admin/identities?phone=`（显式手机号定位身份+凭证+受影响租户，空白/未找到 → 400，**不落审计**——与既有 GET /api/admin/tenants 同型的支持性读取，判断决定 4）；`POST /api/admin/credentials/{id}/unbind`（200 `{ok:true}`；证据非法/缺失 → 400；非 ACTIVE/已 UNBOUND/凭证不存在/操作人无 active grant → 409；控制器层手动翻译 TenantOperationException→400、AdminGrantException/CredentialUnbindException→409，GlobalExceptionHandler 只兜 400/404/500）。
- **AdminAuditService**：`record()` 委托带证据的 9 参重载（evidenceType/evidenceDescription 落列）；`AdminAuditOpCode` 新增 `CREDENTIAL_UNBIND`（注释引计划 T14 §4a 平台级第 2 项·解绑形态）。
- **PC 页**：`adjudicate.html/adjudicate.js`——查询表单（手机号）→ 结果区（身份摘要 + 凭证表 7 列：编号/应用/openid/状态/绑定时间/解绑时间/操作；ACTIVE 行给「解绑」按钮，UNBOUND 行只展示留痕）→ 解绑区（证据类型 select + 描述 textarea maxlength=500）。守卫与 T13 audit.js 同型全套：pageToken 归属锚 / flowSeq+owns 每个 await 后复核 / ownedAction 点击守卫（查询与解绑 POST 均不发出——解绑落 CREDENTIAL_UNBIND 审计，操作人随 token 错置即审计错置）/ GET 查询与 POST 解绑均显式 `token: pageToken`（Authorization 与 401 清除锚定本页会话）/ 401 归属跳转 / beforeunload 代次+1 / 全 textContent 渲染无 innerHTML / 无 timer 面。**解绑 409 后自动刷新视图**（凭证已解绑/状态陈旧 → 可见 UNBOUND 留痕）。
- **白名单**：`AuthTokenFilter` +`GET /adjudicate.html`、`GET /adjudicate.js`；`AuthTokenFilterWhitelistTest` 精确集合断言同步。

### 判断决定（申报请复审裁断）

1. **独立 CredentialUnbindService 而非 CredentialService.unbind**：`CredentialService → PlatformAdminGrantService → IdentityService → CredentialService` 构造循环使挂载既有服务不可行；新服务只依赖 Mapper/既有服务（无循环）。偏离计划命名，特此申报。
2. **GET /api/admin/identities 不落 AUDIT_QUERY**：与 GET /api/admin/tenants 同型的支持性读取；解绑本身落 CREDENTIAL_UNBIND 审计，查询留痕不构成本任务要求。
3. **撤销范围 = 该身份全部 MINIAPP 通道会话**（channel=MINIAPP 且未撤销）：PC 会话不受影响（PC 会话由 grant/kind 校验，管理员仍在位），与计划 §4a 最小范围一致。
4. **affectedTenantsOf private → public 复用**：计划明确指定复用 grantService 内部计算，不复制实现。
5. **页面解绑 409 自动刷新视图**：凭证已解绑（他处裁决）时留痕可见，避免管理员对着陈旧 ACTIVE 行重复操作。
6. **页面无 timer 面**：查询与解绑均由用户点击驱动，无轮询/倒计时——harness 尾部断言零残留定时器。
7. **HTML 五元素补 id**（harness 首轮暴露）：身份摘要/结果区/状态行/解绑区/目标提示原只有 data-* 属性，而页面按 getElementById 写入——真实浏览器会 null 崩溃；已补齐 id 且与 `el()` 调用逐一核对（本判断含修复动作，harness 判别面因此扩大）。

### 验证（任务书逐项）

- **IT 先红后绿**：RED `01-t14-it-red.txt`（10/10 失败，新端点全部 404；concurrentUnbindReVerifies 的 awaitNBlockedOnOurLock 10s 超时为预期副作用——请求 404 从未阻塞在 identity 锁上）→ GREEN `02-t14-it-green.txt`（10/10，`mvn clean test`，主源码签名变更后 clean 必需）。GREEN 期三处**测试自身修正**（非实现改动）：Jackson 数字反序列化为 Integer → `longSetOf` 精确断言 affectedTenantIds；并发重验证拒绝必须零副作用 → 断言改为 0 revoked + 1 保留；无排序查询 → 改 count 断言为 "1"。**覆盖 9 类契约**：非管理员拒绝四态、解绑+全量审计（UNBOUND/unbound_at/受影响租户清单/证据类型与描述）、非 ACTIVE 或重复解绑拒绝（单审计、单 revoke 幂等）、证据契约（5 个 400 用例 + IN_PERSON 有效）、MINIAPP 会话撤销（token 401 + revoked 行）、同 openid 重绑成功角色保留、OPENID_CONFLICT 处置出口、认领窗口另一 openid 同手机号 FIRST_BIND 成功、并发双赢一失败（holdLockThen 真锁等待）、并发锁内重验（holder 先行置 UNBOUND → 409 且零副作用）。
- **页面 harness 先红后绿（同一 harness 两跑）**：`t14-adjudicate-check.js`（C1–C14 逐场景独立运行失败不中断）。RED `03-t14-harness-red.txt`（守卫前基线——无 owns/ownedAction/logout 内联守卫/显式 token 锚定/401 收口的同型形态，`T14_ADJUDICATE_SRC` 指向临时无守卫变体，仅反例判别、不随任务提交）：**9 反例失败**（C3 换入后查询、C4 查询在途迟到渲染、C6 换入后点解绑、C7 解绑在途迟到落地、C10/C11 401 收口缺失、C12 换入后退出、C13 守卫后变值、C14 迟到 /api/me），功能对照 C1/C2/C5/C8/C9 全过——判别面精确限定。GREEN `04-t14-harness-green.txt`：14 场景全过、零残留定时器、EXIT=0。
- **harness 三轮修正后重跑 RED 确认**（初始变体剥除未生效两处 + mock 计数/断言读取两处 harness 缺陷）：最终 harness 对基线精确复现同一 9 反例集——RED 与 GREEN 证据同源同 harness；修正过程顺带暴露并修复判断决定 7 的 HTML id 缺陷。
- **语法**：`node --check` adjudicate.js + harness 通过。
- **全量门控（WSL）**：`./scripts/backend-pg-tests.sh` = **161/0/0/0**、BUILD SUCCESS（基线 151 + 本任务 10），预期 14 个集成测试类全部实际执行（含新增 CredentialUnbindIT 10/10；触碰白名单单测 7/7）。证据 `05-t14-pg-gate.txt`。
- **`git diff --check`**：初审用工作树范围式检查，未跟踪的新证据文件不在 `git diff` 覆盖内而误报通过（Sol 复审纠正，56 处尾随空格全部位于 01/02/03/05 原始 maven/node 日志的 ANSI 行与 banner 行；代码文件与 04/harness 干净）——已 `sed -i 's/[ \t]*$//'` 去尾随空格并修正本条；复测 `git diff --check e65a04c...HEAD` 干净（提交区间比较，覆盖新增文件）。

### 未执行项（如实保留）

- **真实浏览器 / DevTools 双标签现场、真机**：未执行——异步在途回包与身份切换归属由 node harness 判别（RED→GREEN），证据分级为「Node harness」，不以本地浏览器/DevTools 冒充。
- **真实后端「换入后操作」现场**：守卫语义由 harness 钉死（C3/C6/C12/C13），未在真实双标签环境操作。
- **T15 及之后（身份合并、预检、凭证归并、裁决端点）**：不在本任务范围，未实现。
- 计划 checkbox 与 dashboard 未动；不宣称 M4、GO 或生产完成。

### 交接

- T14 归属文件：后端主 7（AdminIdentityController/AuthTokenFilter/AdminAuditOpCode/AdminAuditService/PlatformAdminGrantService/SessionService + 新 CredentialUnbindService/CredentialUnbindException 2）+ 测试 2（CredentialUnbindIT/AuthTokenFilterWhitelistTest）+ PC 静态 2（adjudicate.html/adjudicate.js）+ 证据/harness 6（01–05 五份日志 + t14-adjudicate-check.js）+ 本记录。不 push。提交后停止写入，交产品经理安排独立 Codex/Astra 复审与最终验收；不勾 Task 14 checkbox、不刷新 dashboard、不安排下一任务。

## Task 14 最终任务验收归档（2026-09-18，独立 Codex/Astra）

- **裁决**：**T14 本地最终任务验收通过（Accept）**。固定范围 `e65a04c...82ef5fb` 仅含 T14 实现 `075fbe5`、进度回填 `2bae79e` 与证据卫生收口 `82ef5fb`；既有 9 项脏文件及 T15+ 均未纳入。
- **独立实测**：范围 `git diff --check` 通过；adjudicate JS 与 harness 语法检查通过；页面 harness C1–C14、零残留 timer 通过。WSL 定向 IT 31/0/0/0 与全量 PG 门控 161/0/0/0（14 个集成测试类）均由最终验收独立复现。
- **验收结论**：解绑证据契约、grant 锁内重验、identity 行锁与凭证锁内重验、CAS UNBOUND、仅 MINIAPP 会话撤销、CREDENTIAL_UNBIND 平台审计、重绑/OPENID_CONFLICT 处置出口、认领窗口及 PC 页面会话归属守卫均符合 Task 14。目标 PC 会话未撤销由 `channel=MINIAPP` 条件保证；缺专门负向 IT 仅为后续维护建议，不阻断验收。
- **证据边界**：真实浏览器/DevTools 双标签、真机与真实后端换入现场未执行，维持外部未就绪；本地 T14 通过不代表 M4、GO 或生产完成。
- **状态同步**：产品经理已勾选 Task 14 四项计划步骤并刷新 dashboard；仅文档归档，未 push。T15 是下一最小任务，须由 Claude Code 作为唯一写入者实施，之后依序接受两位独立 Codex/Astra 的复审与最终验收。

## Task 15：身份合并（平台级第 3 项·合并形态）与「凭证冲突→解绑→重合并」闭环（2026-09-18，实现者）

- **实现提交**：`01d37c0`（代码 10 文件；测试 `d6bb6ce`；证据/harness `900b35c`；本记录为第四次提交）。RED 测试先行提交 `8e39426`。基线 `5668d67`（T14 最终任务验收归档后）。按任务书以唯一写入者实施；既有脏文件 9 项（`.gitignore`、specs×2、`miniapp/pages/index/index.js`、`miniapp/project.config.json`、`notes/t10-evidence/t10-miniapp-page-state-check.js`、`docs/superpowers/plans/`×2 未跟踪、`miniapp/project.private.config.json`）全程原样保留未混入。不 push。

### 交付面（严格 T15 范围：管理员合并预检 + 单事务合并；未实现 T16/T17，未新增依赖、DDL、通用工作流、rebinding_confirmation、binding_token、SMS）

- **MergeService**（新，独立服务，见判断决定 1）：`precheck(fromPhone, keepPhone)` 只读视图（双方身份引用 + 冲突清单 + mergeable + 受影响租户并集，不落审计）；`merge(fromPhone, keepPhone, operatorIdentityId)` 单事务。
- **执行事务步骤**：定位（`IdentityService.locateAnyByPhone`，任意状态——MERGED 行给准确拒绝原因）→ 按 **id 升序** `lockStatusById` FOR UPDATE 双方身份行（与绑定/解绑/换手机号同一行锁协议 v3.1，双向交错均在此串行化）→ 锁内重验（keep/from 均 ACTIVE、from≠keep、from 无 active grant、无同应用双 ACTIVE 凭证）→ 凭证全迁（from 全部行 `identity_id→keep`，行 id 不变、零新增、零解绑；uk_credential_identity_app_active 结构性防重，DuplicateKey 防御收口整体回滚）→ 角色去重（keep 的 active 优先：from 重复 active 行置 DISABLED 保留在 from 下不删除，唯一 active 行迁 keep 行 id 不变，from 的 DISABLED 留痕行不动）→ from 置 MERGED（CAS）释放手机号（uk_identity_phone_active 部分索引口径）→ from 全部通道会话撤销（SessionService.revokeAllForIdentity）→ from 手机号全部 PENDING 邀请失效（INVALIDATED/MERGED，不迁移）→ `IDENTITY_MERGE` 双身份审计（target=keep、affectedTenantIds=双方并集、params 含 fromId/fromPhone/keepId/keepPhone）。任一步失败整体回滚。
- **拒绝面**：keep 已 MERGED / from 已 MERGED / from 持 active 管理授权 → 409 零审计；同应用双 ACTIVE 凭证冲突 → 409 + **唯一** `IDENTITY_MERGE_REJECTED` 处置出口审计（target=keep、params 含双方 + `reason=SAME_APP_BOTH_ACTIVE:MINIAPP`——reason 按契约 app 限定）。参数缺失/相同/无平台身份 → 400。
- **端点**：`GET /api/admin/identities/merge/precheck`（只读）、`POST /api/admin/identities/merge`（单事务；控制器 catch 顺序 TenantOperationException→400、CredentialConflictMergeException→**回滚后补写拒绝审计**再 409、MergeException→409）。
- **PC 页**：`adjudicate.html/adjudicate.js` 增合并区（from/keep 手机号 → 预检渲染三行身份 + 冲突逐条 + 受影响租户 → mergeable 时放行「执行合并」→ 成功/失败反馈）。守卫与 T13/T14 全套同型：pageToken 归属锚 / flowSeq+owns 每个 await 后复核 / ownedAction 点击守卫（换入后预检/合并零请求、只回登录页）/ GET 预检与 POST 合并均显式 `token: pageToken` / 401 归属跳转 / beforeunload 代次+1 / 全 textContent 渲染 / 无 timer 面。合并 409 后自动重新预检刷新冲突视图（凭证冲突处置文案由冲突节点承载）。

### 判断决定（申报请复审裁断）

1. **独立 MergeService 而非挂载既有服务**：合并横跨凭证/角色/邀请/会话/审计，职责聚合到单一服务承载单事务边界；`IdentityService` 只补 `locateAnyByPhone`（任意状态定位，预检/执行共用，MERGED 行回退给准确拒绝原因）。
2. **受影响租户并集含 DISABLED 留痕角色行**：复用 `grantService.affectedTenantsOf`（原实现即含全部角色行，去重升序），不复制实现——契约「全部商户角色关系」。
3. **同应用双 ACTIVE 冲突 reason 按契约 app 限定**（`SAME_APP_BOTH_ACTIVE:MINIAPP`）：`PrecheckConflict` 增 application 字段（页面只消费 message，纯增量）；审计 reason = type + ":" + application。
4. **MERGED 身份手机号重声明 = 全新身份**：绑定流的 `locateOrCreateByPhone` 走 `locateActiveByPhone`（排除 MERGED）→ 已释放号再次出现新建 ACTIVE 行，凭证/角色/授权不随号码转移（v19 重声明语义，测试钉死 `B != A`）。
5. **grant 残差 race 申报（超出最小合并范围，不额外锁）**：`grant()` 不锁身份行（INSERT 仅 FK KEY SHARE）→ 并发授予可能在合并提交后向 MERGED 身份插入 ACTIVE grant；该 grant 不随合并变化，由会话校验（validateRow 对非 ACTIVE 身份 401）兜底为惰性失效——与 T14 解绑同类收口；合并明确不取 grant 域 advisory（计划冻结），不为此加锁。
6. **拒绝审计移出合并事务（本任务最重要发现，当轮实测死锁）**：`recordRejected` REQUIRES_NEW 用独立连接、不继承外层事务的锁；合并仍持 keep 行 FOR UPDATE 时，REQUIRES_NEW 审计 INSERT 的 operator/target FK KEY SHARE 与已持 keep 行锁互等成僵局——且外层连接 idle-in-transaction（非等待中），PG 死锁检测器不可见，**静默挂死**（实测 40+ 分钟）。修复：`CredentialConflictMergeException` 携带审计字段，控制器在合并事务回滚（行锁已释放）后补写；`recordRejected` 唯一调用点 = 控制器（grep 核实）。
7. **merge-vs-bind 并发探测双形态**：持锁事务 UPDATE 目标行后，等待方 `SELECT ... FOR UPDATE` 先等持有者 xid 决策（transactionid 锁），tuple 锁未取得——持锁侧/测试侧探测均须 tuple ∨ transactionid 双谓词（首轮 tuple-only 探测 10s 超时暴露，修正后两交错均钉死）。

### 验证（任务书逐项）

- **IT 先红后绿**：RED `01-t15-it-red.txt`（11/11 失败：10 败 404 + 1 守卫钉 `concurrentDoubleMergeSingleWinner` 在未实现基线即通过）→ GREEN `02-t15-it-green.txt`（11/11，BUILD SUCCESS）。GREEN 期**一处实现修正 + 五处测试自身修正**（含前轮遗留死锁修复的回归确认）：实现 = PrecheckConflict 携带 application、拒绝审计 reason 按契约 app 限定；测试 = conflictFreeMergeSucceeds 缺 `insertRole(A,t4)` 致 DISABLED 行从未创建（UPDATE 命中 0 行）、keepMergedRejected 首个 merge 方向反（合并置**来源**为 MERGED，须 from=K 使 K 成终态，且零审计断言排除初始合并的成功审计）、`identityIdByPhone` 助手缺 MERGED 过滤（同号并存两行时返回旧 MERGED 行）、`awaitTupleWaiters` 探测加 transactionid 谓词。**覆盖 11 类契约**：权限矩阵四态、参数契约（缺失/相同/不存在零审计）、无冲突合并全量（预检视图/凭证行 id 不变/from MERGED/手机号释放/角色去重三态/会话撤销 keep 保留/邀请失效三态/双身份审计）、MERGED 拒绝 login/session/bind + 重声明新身份、from 授权拒绝、keep 已合并拒绝、凭证冲突→409+拒绝审计→T14 解绑→重合并成功、三写点注入整体回滚（UPDATE credential/role、INSERT audit）、并发双合并单胜者、merge-vs-bind 双向真实交错（合并先提交→暂停绑定锁内见 MERGED 拒；绑定先提交→合并锁内吸收并发凭证）。
- **页面 harness 先红后绿（同一 harness 两跑）**：`t15-adjudicate-merge-check.js`（M1–M14 + 回归 M-Q/M-U，逐场景独立运行失败不中断）。RED `03-t15-page-red.txt`（守卫前基线——无 owns/ownedAction/显式 token/401 收口/logout 内联守卫的临时无守卫变体，仅反例判别、不随任务提交）：**8 反例失败**（M2/M3/M7/M8/M10/M11/M12/M13），功能对照 M1/M4/M5/M6/M9/M14 全过——判别面精确限定。GREEN `04-t15-page-green.txt`：16/16 全过、零残留定时器。
- **语法**：`node --check` adjudicate.js + harness 通过。
- **全量门控（WSL）**：`./scripts/backend-pg-tests.sh` = **172/0/0/0**、BUILD SUCCESS（基线 161 + 本任务 11），预期 15 个集成测试类全部实际执行。证据 `05-t15-pg-gate.txt`。
- **`git diff --check`**：提交区间 `5668d67...<HEAD>` 干净（提交后复测，覆盖新增文件；沿用 T14 Sol 复审纠正的区间式口径）。

### 未执行项（如实保留）

- **真实浏览器 / DevTools 双标签现场、真机**：未执行——异步在途回包与身份切换归属由 node harness 判别（RED→GREEN），证据分级为「Node harness」，不以本地浏览器/DevTools 冒充。
- **真实后端「换入后操作」现场**：守卫语义由 harness 钉死（M2/M3/M7/M8/M10–M13），未在真实双标签环境操作。
- **T16/T17 及之后**：不在本任务范围，未实现。
- 计划 checkbox 与 dashboard 未动；不宣称 M4、GO 或生产完成。

### 交接

- T15 归属文件：后端主 10（AdminIdentityController/AdminAuditOpCode/AdminAuditService/IdentityService/SessionService + 新 MergeService/MergeException/CredentialConflictMergeException 3 + PC 静态 2 adjudicate.html/adjudicate.js）+ 测试 1（MergeIT）+ 证据/harness 5（01–05 五份日志 + t15-adjudicate-merge-check.js）+ 本记录。不 push。提交后停止写入，交产品经理安排两位独立 Codex/Astra 复审与最终验收；不勾 Task 15 checkbox、不刷新 dashboard、不安排下一任务。

## Task 15 P1 修复：grant-under-MERGED 并发残差（2026-09-18，独立写入负责人，基线 e3b9c90）

### 交付面（严格 P1 范围：`PlatformAdminGrantService.grant` 身份行锁 + 锁内重验；不重做 T15、不 push）

- 修复 `grant()`：定位 grantee 后按 v3.1 协议取**操作人 + 被授予身份行 FOR UPDATE（id 升序）**，锁内重验 grantee 仍 ACTIVE；已 MERGED / 非 ACTIVE → `AdminGrantException`（同事务回滚：零 grant、零 ADMIN_GRANT 审计、零会话副作用）。既有 mapper 调用 `identityMapper.lockStatusById`（无新增 DDL/依赖/mapper 方法）。`MergeService` 类 javadoc 的残差 race 申报段落同步改为 P1 已闭合说明（仅文档）。
- 文件：主 2（PlatformAdminGrantService + MergeService javadoc）+ 测试 1（MergeIT 增 2 交错测试 + grantIdOf 助手 + 类 javadoc）+ 证据 3（06/07/08）+ 本记录。

### 判断决定（申报请复审裁断）

1. **锁序（本轮画图，不引旧论证）**：grant 域 advisory → {操作人, grantee} 身份行 FOR UPDATE（id 升序，与合并 T15 双身份行锁同协议同序）→ insert grant / audit（FK KEY SHARE 全部自持）。逐交错评估：① grantee 恰为合并 from → 双方首锁同取较小 id 行，先得者推进完整、后得者锁内重验见对方提交新状态而拒（授予见 MERGED 拒 / 合并见 from 持 active grant 拒）——单向无环；② 操作人恰为合并 keep（操作人持 active grant，合并锁内已拒 from 持 active grant，不可能出现在 from 侧）→ 对 keep 行同序串行化无环；③ 绑定/换手机号/登录确认等单身份行锁共享行串行化；revoke/bootstrap 同域 advisory 串行化。总图无环。
2. **操作人身份行锁是必要新增**：只锁 grantee 不锁操作人（任务书字面顺序）时，交错 ② 存在真实死锁——授予持 G 等审计 INSERT 的 operator FK KEY SHARE × 合并持 A(=keep) 等 G，双向互等，PG 死锁检测杀其一 → 500。操作人行锁（与 grantee 按 id 升序）即闭合此边；锁序仍保持任务书要求的「advisory 在最前、insert/audit 在身份行锁之后」链条。
3. **bootstrap 不修**：表空时无在位管理员可授权合并，其 grantee 的并发 MERGED 不可达（reachability 论证，任务书最小范围只列 grant）。
4. **拒绝消息口径**：`"被授予身份已合并，不可授予管理授权"`（只覆盖 MERGED 终端态；非 ACTIVE 非 MERGED 不存在——身份状态机仅 ACTIVE/MERGED，加宽松条件无实义，零防御性枚举）。

### 验证（任务书逐项）

- **IT 先红后绿（同一测试集两跑，固定基线 e3b9c90）**：RED `06-p1-red.txt`——交错 A `grantVsMergeMergeFirstPausedGrantRejectsInLock` 失败（`expected: <[409]> but was: <[200]>`：合并先提交 MERGED 后，在途授予对 MERGED 身份插入 ACTIVE grant 返回 200 = 僵尸授权残差真实复现）；交错 B `grantVsMergeGrantFirstMergeRejectsInLock` 通过（合并侧收口）。GREEN `07-p1-green.txt`：2/2 BUILD SUCCESS。两交错均真实锁等待/同步点（持锁事务 `FOR UPDATE` + 真实 UPDATE 分配 xid + `awaitNBlockedOnOurLock` / `awaitTupleWaiters` 钉阻塞，复用 MergeIT 既有模板）：A = 持锁事务以合并 from→MERGED 写先提交，在途授予阻塞于 G 行锁苏醒后锁内重验 409（修复前同一同步点阻塞于 insertGrant FK KEY SHARE）；B = 授予先提交 200，持锁事务锁 G（合并首锁位置）阻塞合并至释放，锁内见 from 持 active 管理授权 409。
- **额外断言**（A 内）：零 grant、零 ADMIN_GRANT 审计、零会话副作用（预置平台会话未被触碰）、MERGED 身份不贡献在位计数（ACTIVE 计数恰 1）、停用最后一名真实管理员仍 409（僵尸 grant 未污染计数）。
- **回归**：MergeIT 13/13 + AdminGrantIT 9/9 = 22/22。
- **全量门控（WSL）**：`./scripts/backend-pg-tests.sh` = **174/0/0/0**、BUILD SUCCESS（基线 172 + 本任务 2）。证据 `08-p1-gate.txt`。
- **`git diff --check`**：`backend/` 变更文件干净（受保护脏文件 miniapp/specs/.gitignore 为基线既有，未触碰）。

### 未执行项（如实保留）

- 既有僵尸授权（修复前已落库的 MERGED 身份 ACTIVE grant）不在本 P1 范围内清理——修复只闭合新授予路径；存量由复审裁断。
- 交错 ②（操作人 = 合并 keep）无独立 IT：修复后结构性不可达（id 升序同协议，无环可证），锁序图在 `grant()` javadoc 供复验。
- 不勾 Task 15 checkbox、不刷新 dashboard、不宣称 T15/M4/GO/生产通过。

### 交接

- 提交后停止写入，交独立 Codex/Astra 仅复验本 P1 与受影响 grant/merge 路径；通过后再由另一独立代理执行 T15 最终任务验收。

### 第二轮（2026-09-18，复审「Needs fix」→ 审计先行 + 仅 grantee 行锁；上节判断决定 1–2 已被本节取代）

独立复审实证本 P1 首轮修法（操作人 + grantee 双行 FOR UPDATE、id 升序）打开了新死锁边：同一管理员 A 并发授予 F 与合并 (from=F, keep=K≠A) 且 A.id < F.id 时，授予的升序首锁 = 操作人行 A（不在合并锁集 {F,K} 内）→ 授予持 A 等 F × 合并持 F/K 至尾部审计对操作人 A 取 KEY SHARE 互等成环 → PG 40P01 杀其一 → 500。首轮 javadoc「总图无环」的 (1) 分类只覆盖 from < min(操作人, keep)，未覆盖「合并操作人 = 授予操作人」重叠（[[lock-order-fk-insert-audit]] 同源形态，审计尾 KEY SHARE 点漏画）。

### 判断决定（第二轮，按复审四步最小修法）

1. **锁序（本轮画图，不引旧论证）**：grant 域 advisory → 操作人在位重验（域内）→ 定位 grantee → **ADMIN_GRANT 审计 INSERT 先行**（operator/target/tenant FK KEY SHARE，revoke F3 同型位置交换；参数不依赖锁后结果，重排零语义）→ **仅 grantee 身份行 FOR UPDATE**（v3.1 协议，锁内重验仍 ACTIVE）→ insert grant（FK KEY SHARE 自持）→ commit。操作人身份行不取 FOR UPDATE：requireActiveOperator 已在域 advisory 内闭合（并发 revoke 同域串行化；并发合并以操作人为 keep 不触碰其 grant、以操作人为 from 因持 active grant 被合并锁内拒绝）。
2. **逐交错评估（含「合并操作人 = 授予操作人」重叠）**：① grantee 恰为合并 from → 授予对 from 行取审计 KEY SHARE 与随后的 FOR UPDATE，合并对 from 行取 FOR UPDATE——同点串行化，后得者锁内重验见新状态而拒（授予见 MERGED 拒 / 合并见 from 持 active grant 拒）；② 操作人恰为合并 keep → 授予的审计 KEY SHARE 排在 grantee 行锁之前，双方对 keep 行按序串行化、授予持 grantee 行锁时不再等 keep 行；③ 合并操作人恰为授予操作人（首轮实证死锁边）→ 授予对操作人行至多持审计 KEY SHARE，KEY SHARE × KEY SHARE 兼容共享、互不等待，独占足迹只剩 grantee 行（与合并 from 锁同点串行化）——**审计先行 + 仅 grantee 行锁唯一同时闭合僵尸 race、case-2、边 (b)**；④ 绑定/换手机号/登录确认/会话轮换等单身份行锁共享行串行化；全部取域 advisory 写路径（revoke / bootstrap / unbind CredentialUnbindService:122 / invitation InvitationService:65 / 登录确认换发 LoginConfirmationService:402 / 角色 RoleService:188,205,280 / 租户 TenantService:66,112,138）同域串行化。总图无环。
3. **bootstrap 不修（维持首轮判断）**：表空时无在位管理员可授权合并，grantee 的并发 MERGED 不可达。
4. **拒绝消息口径维持**：`"被授予身份已合并，不可授予管理授权"`（身份状态机仅 ACTIVE/MERGED，非 ACTIVE 即 MERGED）。

### 验证（第二轮，任务书逐项）

- **新增交错 C 死锁回归**（`grantVsMergeSameOperatorDeadlockRegression`）：同一管理员 A 并发授予 F 与合并 (from=F, keep=K)，A.id < F.id < K.id。持锁事务锁 K（合并第二把行锁）→ 合并真实 API 获 F 后阻塞于 K → 授予真实 API 持 A 后阻塞于 F → 释放 K → **RED（当前 HEAD 首轮修法，证据 `09-p1r2-red-c-deadlock.txt`）**：`deadlock detected`，Detail 完整互等环（"Process 55115 waits for ShareLock on transaction 47059; blocked by process 55114. Process 55114 waits for ShareLock on transaction 47060; blocked by process 55115. Where: while locking tuple (0,2) in relation \"identity\""），授予侧（lockStatusById:137）被 PG 杀退 → grant=[500]（鉴别断言 `expected: <[409]> but was: <[500]>` 失败；合并侧 200，终态一致分支通过）。
- **GREEN（证据 `10-p1r2-green.txt`，`mvn clean test` 全量重编——含 compile/testCompile 段，闭合复审指出的编译证据缺口）**：交错 C 确定性通过——merge 200 / F MERGED / 零 grant / 零 ADMIN_GRANT 审计 / IDENTITY_MERGE 审计 1、grant 409；既有交错 A/B 原样通过（A 的同步点仍在 G：审计 target KEY SHARE 或 grantee FOR UPDATE 均阻塞于 G，双谓词探测同口径）。MergeIT 14/14 + AdminGrantIT 9/9 = 23/23 BUILD SUCCESS。
- **全量门控（WSL）**：`./scripts/backend-pg-tests.sh` = **175/0/0/0**、BUILD SUCCESS（基线 172 + A/B 2 + C 1）。证据 `11-p1r2-gate.txt`。
- **`git diff --check`**：`backend/` 变更文件干净（受保护脏文件未触碰）。

### 未执行项（如实保留）

- 既有僵尸授权（修复前已落库的 MERGED 身份 ACTIVE grant）不在本 P1 范围内清理——存量由复审裁断。
- 交错 ②（操作人 = 合并 keep）无独立 IT：结构性不可达（审计 KEY SHARE 排前，无环可证），锁序图在 `grant()` javadoc 供复验。
- 不勾 Task 15 checkbox、不刷新 dashboard、不宣称 T15/M4/GO/生产通过。

### 交接（第二轮）

- 提交后停止写入，再交独立 Codex/Astra 复验本 P1 第二轮修法（审计先行 + 仅 grantee 行锁）、既有交错 A/B/C 回归与受影响 grant/merge 路径；通过后再由另一独立代理执行 T15 最终任务验收。

### 第三轮（2026-09-19，复审「Needs fix」→ (α) 边实证，Option B 定稿；上节判断决定 1–2 再次被取代）

独立复审实证第二轮修法（审计先行 + 仅 grantee 行锁）打开了 case-2 反序向死锁边 (α)：操作人 = 合并 keep、grantee = 合并 from、from.id < keep.id 时——合并持 from-G FOR UPDATE 等 keep-A（升序第二锁）；授予审计先行：operator FK KEY SHARE 先落 keep-A（A 空闲——合并仅等待未持有）、target FK KEY SHARE 阻塞于 G——授予持 A-KS 等 G × 合并持 G 等 A-FU 互等成环 → 40P01 杀其一。复审方明确承担本轮责任：第二轮推荐（审计先行 + 仅 grantee 锁）为其给出且不完整（只分析了 operator ∉ 合并行集与 case-2 端点态，漏掉「持首锁等次锁」中间态），实现方忠实执行。复审穷举三配置后给出 Option B：双行 id 升序 + 操作人行 FOR NO KEY UPDATE、grantee 行 FOR UPDATE、审计回尾部——单一定点必顾此失彼（case-2 要同 id 升序触行；config (i) 要操作人触 ≤ NO KEY UPDATE 与 KEY SHARE 兼容），PG 恰有 FOR NO KEY UPDATE 这一中间档同时满足两者。

### 判断决定（第三轮，按复审 Option B 最小修法）

1. **锁序（本轮画图，不引旧论证）**：grant 域 advisory → 操作人在位重验（域内）→ 定位 grantee → **操作人 / grantee 按 id 升序取行锁——操作人行 FOR NO KEY UPDATE、grantee 行 FOR UPDATE**（新增 mapper `lockStatusByIdNoKeyUpdate`，v3.1 协议扩展档位）→ 锁内重验双方仍 ACTIVE → insert grant → **审计尾置**（F3 先例位置——行锁之后，audit INSERT 的 operator/target FK KEY SHARE 全部落在自持行上，无新等待点）→ commit。**审计必须尾置**：若保持第二轮审计先行，审计的 operator KEY SHARE 仍会在合并 keep-FU 请求前先落 keep 行——(α) 环在 Option B 下行锁下同样复发。
2. **三配置矩阵（复审穷举，本轮实证核验）**：行锁兼容矩阵（PG 文档）——KEY SHARE 仅与 FOR UPDATE 冲突；FOR NO KEY UPDATE 与 FOR UPDATE / FOR NO KEY UPDATE 冲突、与 KEY SHARE 兼容。grant 触 {操作人, grantee}，合并触 {from, keep}：① 操作人 ∉ {from, keep}（含操作人 = 合并操作人）→ 操作人 NOKU 与合并尾部审计 operator KEY SHARE 兼容共享，grantee FU 与合并 from/keep FU 共享行串行化——无环（首轮双 FOR UPDATE 形态在此配置实证 40P01 边 (b)，NOKU 即闭合）；② 操作人 = keep、grantee = from（case-2 两序向）→ 双方行集同为 {操作人, grantee} = {from, keep}、均按 id 升序，共享最小行串行化，持首锁等次锁的中间态互持对方所需行不可能——无环（第二轮审计先行形态在此配置、from.id < keep.id 时实证 40P01 边 (α)）；③ grantee = keep → 共享 keep 行串行化——无环。
3. **操作人锁内重验**：新增对称检查（与 grantee 同协议），非 ACTIVE → 拒绝。可达路径 = 存量僵尸操作人（MERGED 身份持 ACTIVE grant 行——requireActiveOperator 按 grant 表放行，锁内重验捕获 MERGED 拒绝）；正常操作人持 active grant，合并锁内已拒其作 from，不可达。
4. **bootstrap 不修（维持前两轮判断）**；**拒绝消息**：操作人 / 被授予身份各自独立消息（`"操作人身份已合并，不可授予管理授权"` / `"被授予身份已合并，不可授予管理授权"`）。

### 验证（第三轮，任务书逐项）

- **新增交错 D 死锁回归**（`grantVsMergeOperatorKeepFromSmallerIdDeadlockRegression`）：操作人 = keep、grantee = from、from.id < keep.id（G 先建 → G.id 最小）。持锁事务锁 G（合并首锁位置）→ 合并真实 API 阻塞于 G → 授予真实 API 审计持 A-KS 后阻塞于 G → 释放 → **RED（当前 HEAD 第二轮修法，证据 `12-p1r3-red-d.txt`）**：`deadlock detected`，Detail 双向 ShareLock 环（"Process 66730 waits for ShareLock on transaction 48757; blocked by 66729. 66729 waits … 48756; blocked by 66730. Where: while locking updated version (0,3) of tuple in relation \"identity\"; SQL statement SELECT 1 FROM ONLY public.identity x WHERE id = $1 FOR KEY SHARE OF x"——授予审计 FK 语句），授予侧被杀退 → grant=[500]（鉴别断言 `expected: <[409]> but was: <[500]>` 失败；合并侧 200，终态一致分支通过）。
- **钉点修正（如实申报）**：复审建议持锁事务钉 keep-A；实测该钉法在 HEAD 上**不触发死锁**（`merge=[200] grant=[409]` 全绿——释放后 A 按 FIFO 先授予先排队的合并 FU，合并推进完整，授予随后 409，非 RED）。(α) 成环要求授予在合并的 keep-FU 请求**之前**已持 operator-KS；钉 from-G 使授予审计持 A-KS 后确定性阻塞于 G（合并持 G 等待释放），释放后合并先得 G 再请求 A 即触环。RED/GREEN 均以 from-G 钉法为准。
- **GREEN（证据 `13-p1r3-green.txt`，`mvn clean test` 含编译段）**：交错 D 确定性通过——merge 200 / G MERGED / 零 grant / 零 ADMIN_GRANT 审计 / IDENTITY_MERGE 审计 1、grant 409；连跑 3/3。交错 A/B/C 原样回归。MergeIT 15/15 + AdminGrantIT 9/9 = 24/24 BUILD SUCCESS。
- **全量门控（WSL）**：`./scripts/backend-pg-tests.sh` = **176/0/0/0**、BUILD SUCCESS（基线 172 + A/B 2 + C 1 + D 1）。证据 `14-p1r3-gate.txt`。
- **`git diff --check`**：`backend/` 变更文件干净（受保护脏文件未触碰）。

### 未执行项（如实保留）

- 既有僵尸授权（修复前已落库的 MERGED 身份 ACTIVE grant）不在本 P1 范围内清理——存量由复审裁断。
- 交错 ② 的 keep.id < from.id 序向无独立 IT：与 from.id < keep.id 序向同构（共享最小行同点串行化，锁序图在 `grant()` javadoc 供复验）。
- 不勾 Task 15 checkbox、不刷新 dashboard、不宣称 T15/M4/GO/生产通过。

### 交接（第三轮）

- 提交后停止写入，再交独立 Codex/Astra 复验本 P1 第三轮修法（Option B：操作人 NOKU + grantee FU id 升序 + 审计尾置）、既有交错 A/B/C/D 回归与受影响 grant/merge 路径；通过后再由另一独立代理执行 T15 最终任务验收。

## Task 15 最终任务验收归档（2026-09-19，独立 Codex/Astra）

- **裁决**：**T15 本地最终任务验收通过（Accept）**。固定范围 `5668d67...1e363b8` 覆盖 T15 实现、证据卫生及 P1 三轮 RED→GREEN 修复；未纳入 T16/T17 或既有 9 项脏文件。
- **独立实测**：范围 `git diff --check` 通过；页面 harness 16/16、零残留 timer 与 JS 语法检查通过；WSL 定向 IT 48/48、全量 PG 门控 176/0/0/0（15 个集成测试类）均独立复现。
- **验收结论**：合并原子性、双 identity 行锁、凭证/角色/会话/邀请归并、双身份审计、凭证冲突后的 T14 处置出口、绑定交错均符合 Task 15。P1 最终 Option B（操作人 NOKU、grantee FU、id 升序、审计尾置）已通过 grant-vs-merge A/B/C/D 真实 PostgreSQL 交错；不再产生僵尸授权或死锁。当前 `loopbase` 与 `loopbase_test` 均实测 `MERGED + ACTIVE grant = 0`，无本地存量清理项；若其他环境曾运行修复前并发路径，上线前仍须执行同一核查。
- **证据边界**：真实浏览器/DevTools 双标签、真机与真实后端换入现场未执行，维持外部未就绪；本地 T15 通过不代表 M4、GO 或生产完成。
- **状态同步**：产品经理已勾选 Task 15 五项计划步骤并刷新 dashboard；仅文档归档，未 push。T13–T15 已具备发起 M4 Astra 里程碑验收的任务级本地前置，下一步为独立 Astra 的 M4 里程碑复审与验收。

## M4 本地里程碑验收归档（2026-09-20，独立 Codex/Astra）

- **裁决**：**M4 本地里程碑验收通过（Accept）**。T13（授权与审计）、T14（解绑裁决与重绑）及 T15（合并与手机号释放，含 P1 三轮修复）在权限、事务、审计、并发和页面归属上共同闭合。
- **独立实测**：三段固定范围 `git diff --check`、三套 PC harness（18/14/16 场景与零残留 timer）、五类定向 IT 48/48 均通过；WSL 隔离测试库 `loopbase_test` 的全量 PG 门控为 176/0/0/0、15 个集成测试类实际执行。开发库未用于测试写入。
- **关键裁决**：grant × merge A/B/C/D 真实 PostgreSQL 交错已闭合，Option B 无僵尸 grant 或 40P01；本地 `loopbase` 与 `loopbase_test` 实测 `MERGED + ACTIVE grant = 0`。审计追溯覆盖授权、查询、解绑、合并拒绝与处置出口链。
- **边界与后续**：真实浏览器/DevTools 双标签、真实微信、真机和真实后端换入现场仍为 M5 外部未就绪项。其他曾运行修复前代码的环境，上线前须查询 `MERGED + ACTIVE grant` 并清零。M4 本地通过不代表 GO 或生产完成；下一阶段为 M5 用户现场验收（T16/T17）。
- **状态同步**：dashboard 已刷新；仅文档归档，未 push。
## Task 15 P1 修复：adjudicate 合并页静态 DOM 绑定缺陷（2026-09-20，唯一写入负责人，基线 57768c7）

### 浏览器现场（真实 DevTools 确认的 P1）

- `adjudicate.js:248` 顶层执行 `el('adjudicate-merge-precheck').addEventListener(...)` 抛
  `TypeError: Cannot read properties of null (reading 'addEventListener')`：`el()` =
  `document.getElementById()`，而 `adjudicate.html` 该按钮只有 `data-adjudicate-merge-precheck`
  无 `id`。顶层同步异常使脚本在 248 行中止——后续 263 行合并 submit、269 行 logout、
  303 行 beforeunload、304 行 `loadPage()` 均不注册：页面加载即确定性全功能失效。

### 交付面（严格本 P1 范围：静态前端 DOM 绑定，零后端/API/锁序/会话语义改动，不 push）

- **完整扫描（要求 3，非只修已知点）**：`el('...')` 全部 22 个唯一目标 × 真实 HTML id 逐项核对，
  同型缺失共 **6 处**（全在 T15 合并区，T14 区全部健全）：`adjudicate-merge-precheck`（248）、
  `adjudicate-merge-submit`（148/170/187）、`adjudicate-merge-result`（136/169）、
  `adjudicate-merge-summary`（138）、`adjudicate-merge-conflicts`（142）、
  `adjudicate-merge-tenants`（145）。只补 precheck 按钮后点击预检仍会在 `renderMergePrecheck`
  首行二次崩溃——一次闭合全部 6 点。`setFeedback`/`setFieldError` 的
  `querySelector('[data-adjudicate-…]')` 目标已核对全部存在。
- **最小修复**：`adjudicate.html` 合并区 6 个元素补与 JS 逐字一致的 `id`（沿用文件既有
  `id` + `data-*` 双属性模式，如查询表单）。其余 15 行零改动。

### 验证（要求 4–7 逐项）

- **静态 id 契约（要求 4，加入既有 harness）**：S1 步骤直接 `fs.readFileSync` 真实
  `adjudicate.html`，正则提取真实 `adjudicate.js` 全部 `el('...')` 目标，逐项断言 HTML 含
  `id="<目标>"`——零 mock DOM、零手工 id 清单。mock DOM 按需物化 id 无法暴露此缺陷
  （基线 16 场景全过），S1 是唯一判别面。
- **RED（要求 5，基线真实 HTML）**：`node notes/t15-evidence/t15-adjudicate-merge-check.js`
  → 证据 `15-static-id-red.txt`：S1 FAIL，缺失清单 =
  `adjudicate-merge-result、adjudicate-merge-summary、adjudicate-merge-conflicts、
  adjudicate-merge-tenants、adjudicate-merge-submit、adjudicate-merge-precheck`；
  M1–M14、M-Q、M-U 16 场景全过（mock 判别面不受影响）。退出码 1。
- **GREEN（要求 6，补 id 后）**：同一命令 → 证据 `16-static-id-green.txt`：S1 + 16 场景
  **17/17 全过、零残留定时器**，退出码 0。
- **语法（要求 7）**：`node --check backend/src/main/resources/static/adjudicate.js` 与
  `node --check notes/t15-evidence/t15-adjudicate-merge-check.js` 均通过。
- **`git diff --check`（要求 7）**：本 P1 改动文件（adjudicate.html / harness / 证据）干净；
  基线既有 9 项脏文件原样保留未触碰（`miniapp/project.config.json` 的既有 trailing
  whitespace 属受保护脏文件，不在本 P1 范围内）。
- **PG 门控（要求 8，如实）**：**未跑**——纯静态前端资源修复，无 PG/锁序/事务变更，未虚构门控。

### 复验提示（要求 9，现场事实）

- 静态资源由 Spring Boot 同源托管，服务端需**重新构建/重启**后用户**硬刷新**（缓存）
  方可复验；修复前环境遗留仅此前端资源，无数据侧清理项。

### 未执行项与边界

- 真实浏览器硬刷新复验、真实后端换入现场未执行（本轮为 Node harness + DevTools 已确认
  现场报错证据）。
- 不勾 Task 15 checkbox、不刷新 dashboard、不宣称 T15/M4/GO/生产通过。

### 交接

- 归属文件：代码 1（`backend/src/main/resources/static/adjudicate.html`）+ harness 1
  （`notes/t15-evidence/t15-adjudicate-merge-check.js`）+ 证据 2（15/16）+ 本记录，四次独立
  提交（代码 → harness → 证据 → 记录）。不 push。提交后停止写入，交独立复审。

## Task 15 页面 P1 定向最终验收归档（2026-09-20，独立 Codex/Terra）

- **裁决**：**Accept**。固定范围 `57768c7...32dee55` 仅含合并页静态 DOM 绑定的六个 id 修复、S1 静态契约、RED/GREEN 证据、进度记录及证据空白卫生；无后端、API、权限、锁序或会话语义变更，既有 9 项脏文件原样保留。
- **独立实测**：区间 `git diff --check` 无输出；真实 HTML 的 22 个唯一 `el('...')` 目标均有对应 id；RED 在基线精确列出六项缺失 id 且仅 S1 失败；HEAD 的 S1 与 M1–M14、M-Q、M-U 共 17/17 通过、零残留 timer、两项 Node 语法检查通过。32dee55 仅清理 RED 证据首行尾随空格。
- **现场证据**：独立验收与用户均在重建/重启后端后硬刷新 `/adjudicate.html`；无 `adjudicate.js:248` TypeError，页面 banner 渲染且预检按钮可用。favicon 401 是不影响本路径的独立观察项。
- **边界**：本 Accept 仅闭合 T15 合并页面现场 P1，不重宣 T15/M4，不代表 M5、GO 或生产完成。真实微信、真机与双标签会话归属仍为 M5 外部未就绪项；纯静态修复未跑 PG 门控。
- **状态同步**：本轮未新增或重勾计划步骤；dashboard 仅重新生成以保持汇总与主记录一致，M5 状态不变；仅文档归档，未 push。

## M4 后续浏览器现场补证归档（2026-09-20，用户现场 + 独立 Codex/Astra 定向复核）

- **裁决**：第 1–3 阶段本地真实浏览器现场补证可归档。固定代码锚点为 T13 `16907a4...cfa4684`、T14 `e65a04c...82ef5fb`、T15 `5668d67...1e363b8` 与 T15 页面 P1 `57768c7...32dee55`；复核在 `d848108` 上只读执行，既有 9 项脏文件与 T16/T17 未纳入。
- **阶段 2（admins/audit 双标签）**：用户以两名平台管理员 A/B 的真实 PC 会话验证：登录前已在途的旧页请求使用本页原 token，切换后迟到回包不渲染、不清 B token；切换后旧页点击零业务请求并按页面契约失效。覆盖 admins 的 `me`、grant、revoke 409 回包与 audit 的查询、筛选/分页、迟到回包；独立复核逐处核对 `pageToken`、`owns`、401 清理守卫与现有 harness，结论一致。
- **阶段 3（T14/T15）**：用户现场完成解绑→刷新→同 openid 重绑、冲突预检隐藏执行入口、解绑后重预检→合并→凭证归并、来源 MERGED/手机号释放与重新声明、from 持平台管理员授权拒绝；独立只读 DB 指纹、现行静态资源与 harness 均与现场回报一致。`keep=MERGED` 准确边界为「查询不可见、可由尚未重新声明的已释放手机号直接输入构造」；本轮未做该现场输入，自动化覆盖，非现场实测。
- **单次 admins 导航观察**：后续三轮 Preserve-log 受控复现均无导航或 401，旧页在途 revoke 409 的 Authorization 均锚定旧页 token；未发现可交付缺陷。本条记录为未复现的历史观察，不作为当前阻断项或额外取证前置。
- **证据与边界**：复核独立复跑 T13/T14/T15 页面 harness、语法与区间检查，并只读核对运行中 8090 静态资源及 LoopBase 现场数据指纹；用户浏览器操作为现场证据。真实微信 code2session、体验版网络和真机仍未执行，归 T16/T17；本补证不改变 M4 本地验收、M5、GO 或生产状态。
- **状态同步**：不新增或重勾计划步骤；dashboard 仅重新生成保持汇总一致，未 push。现场 B 授权及身份/凭证数据保留，待后续 T16/T17 或明确清理决定。

## T16 本地真实模式准备（2026-10-07，Windows 执行；待微信现场）

- **用户范围决定**：本次按用户指令在 Windows 运行后端，使用现有测试 AppID；凭据由用户直接填写本机文件。已开发的平台管理员功能保留并冻结，后续只做必要收尾和明确缺陷修复，开发重点转向商户与用户权限，不扩建平台认证/管理能力。
- **配置与凭据**：`application.yml` 使用 Spring Boot 原生 import 读取项目根目录 `loopbase-local.env`（properties 格式）；真实模式及已有小程序 AppID 已准备，用户已填写 AppSecret。仅检查 mode=real、AppID 与 miniapp 一致、secret 非空且未带外层引号；未打印密钥。该文件命中现有 `*.env` 忽略规则，位于打包资源之外。运行工作目录为 `D:\Project\LoopBase`。
- **Windows 构建**：Java 17.0.2 / Maven 3.9.9；`mvn.cmd -f backend/pom.xml -ntp -DskipTests package` 为 BUILD SUCCESS。编译有既有 deprecated/unchecked 提示；本轮未运行单元或 PostgreSQL 集成测试，不能作为既有 WSL 测试证据的替代。
- **启动环境问题与最小复现**：默认临时目录 `C:\Users\HANDIA~1\AppData\Local\Temp\` 下，`Selector.open()` 触发 `Unable to establish loopback connection`，原因链为 UnixDomainSockets `Invalid argument: connect`；IPv4 JVM 选项未解决。仅指定项目内套接字临时目录后，同一检查输出 SELECTOR_OK，后端启动成功。检查文件为 [WindowsSelectorCheck.java](t16-evidence/WindowsSelectorCheck.java)：Windows Java 默认启动该文件应出现原异常，加入 `-Djdk.net.unixdomain.tmpdir=D:\Project\LoopBase\backend\target\windows-real-run\socket-tmp` 后通过；目录须先存在。证据支持默认目录相关的环境问题，不推断 Windows 内核/JDK 的具体缺陷，也未修改系统临时目录或业务实现。
- **运行现场**：Windows 后台 Java、8090；启动参数为上述 socket 临时目录及 `--loopbase.wechat.mode=real`。日志与 PID 位于已忽略的 `backend/target/windows-real-run/`（临时现场文件，不作为持久归档）。数据库连接成功，Flyway 验证 3 项迁移，schema 为 V3，无迁移执行。
- **HTTP 自检**：`GET /login.html`、`/api.js`、`/tenants.html` 均 200；匿名 `GET /api/me` 为 401；`POST /api/auth/miniapp/session` 提交无效测试 code 为 401/login_failed。无效 code 结果仅证明拒绝路径，不证明真实微信账号登录或 AppSecret 已获微信验证。
- **未执行与后续**：开发者工具真实 wx.login/首次绑定/重登、另一微信绑定同手机号拒绝、真机访问及三角色权限旅程均待用户现场。T7/M1 最终归档缺口仍待收口；不勾 T16/T17，不刷新 dashboard，不宣称 M5、GO 或生产完成，未 push。
- **开发者工具入口修复**：用户报告根目录未找到 `app.json`（Windows、基础库 3.17.3）。根目录 `project.config.json` 缺少 `miniprogramRoot`，静态复现其解析至仓库根目录且清单不存在；实际清单位于 `miniapp/app.json`。仅补 `miniprogramRoot: "miniapp/"`，并将根目录私有配置 `urlCheck` 改为 false，与已有 miniapp 本地调试配置一致，以连接本机后端；保留其他现有设置。修复后静态核对清单及六个页面资源，开发者工具重新打开项目后的实际编译和微信登录仍待用户现场。

### 微信登录响应格式修复（2026-10-07，Windows；待用户重试）

- **现场与定位**：用户截图显示 index 页面「登录失败，请重试」；当前页面该提示对应 session 的 401，非 wx.login 失败或普通网络失败分支。本机配置 mode=real、AppID 与项目一致、secret 非空；以本机凭据及故意无效 code 请求微信 code2session，实际返回 HTTP 200、Content-Type=text/plain、errcode=40029。只输出状态、类型与错误码，未打印 AppSecret、请求 URL、openid 或 session_key。该探测不证明用户真实 code 已成功换取身份。
- **RED**：在现有 `WeChatMiniappSessionExchangeTest` 增加 text/plain 成功 JSON 与错误 JSON 两项回归。Windows Maven `-Dtest=WeChatMiniappSessionExchangeTest#textPlainJsonExchangesSession+textPlainWechatErrorRemainsRejected test` 执行 2 项，1 failure + 1 error；真实适配器均出现 `UnknownContentTypeException / no suitable HttpMessageConverter`。见 [RED](t16-evidence/wechat-text-plain-red.txt)。
- **修复范围**：仅真实微信适配器加入 Spring 原生 JSON 转换器对 text/plain 的支持；使用克隆 builder 和独立转换器，原有 JSON 媒体类型保留，不修改共享客户端配置、API 错误契约、页面或权限设计。
- **GREEN**：Windows Maven `-Dtest=WeChatMiniappSessionExchangeTest test` 为 4/4 通过、零跳过，涵盖新增成功/错误 JSON 以及原有 HTTP/连接失败包装；见 [GREEN](t16-evidence/wechat-text-plain-green.txt)。定向 `git diff --check` 通过。未跑 PostgreSQL 集成测试，数据与事务逻辑无变更。
- **本机运行换入**：打包初次因运行中的 Windows JAR 文件占用失败；核对并停止本任务启动的旧进程后，`-DskipTests package` 成功，以相同 real 模式和 socket 临时目录重新启动。PID 60824，8090；日志位于已忽略的 `backend/target/windows-real-run/stdout-textplain.log`。Flyway 无迁移执行，登录页 200，无效 code 仍返回 401/login_failed。
- **边界**：已复现并修复响应解析缺陷；用户真实 wx.login 的现场重试待完成，不能据此宣称真实登录成功或 T16/M5/GO 通过；独立复审待进行。本轮未提交或 push，未修改任务 checkbox/dashboard。
- **用户重试现场补证**：用户随后提供 [开发者工具绑定页面截图](t16-evidence/wechat-unbound-devtools-2026-10-07.png)，页面显示「绑定微信」及手机号表单。结合当前 fakeIdentity=false、后端 real 模式和 index 的 403/UNBOUND 唯一进入绑定态分支，可确认本次真实 wx.login → code2session → 未绑定判定链路成功；尚未完成手机号绑定、会话签发、重登或商户权限验收。Windows Docker CLI 只读查询 `SELECT count(*) FROM identity WHERE phone = '13800009001'` 结果为 0，供当前本地测试使用，不写数据库、不授予权限；下一步由用户提交该测试手机号并回报页面。
- **首次绑定现场补证**：用户提供 [绑定后的商户空态截图](t16-evidence/wechat-first-bind-empty-tenants-2026-10-07.png)，显示「选择商户 / 暂无可用商户 / 请联系诊所开通权限」。Windows Docker CLI 只读核对该测试手机号：identity id=11、status=ACTIVE、ACTIVE 小程序凭证 1、ACTIVE role 0；有效且未撤销的 PLATFORM 会话 1（此为平台层会话种类，不代表平台管理员授权）。现场与数据库共同证明首次绑定及登录会话签发成功，无商户权限时正确显示空态。未输出 openid、token 或密钥，无写库或授予角色。下一步用户检查「我的」手机号尾号 9001，再以开发者工具普通编译重新从登录入口启动，验证同一微信自动重登不再要求绑定；目前账号信息页、重登、退出及商户角色旅程仍未验收，不改变 T16/M5/GO 状态。
- **账号信息与重登现场补证**：用户提供 [「我的」页截图](t16-evidence/wechat-profile-9001-2026-10-07.png)，手机号显示 `****9001`，并明确回复第二步「是的」，确认普通编译后自动回到商户空页面、不再填写手机号。Windows 只读核对 identity=11 当前有效 PLATFORM 会话数为 3；结合用户现场确认，归档账号信息读取及同一微信重登成功，不以会话数量独立推断现场动作。首次绑定/我的/重登/无角色空态这条本地开发者工具路径已闭合，仍不代表真机或三角色旅程通过。现有 ACTIVE 测试诊所 id=1、2 保留；后续通过现有 PC 租户管理页开通独立 `T16 本地测试诊所`（业态「诊所」、老板声明手机号 `13800009001`），验证该真实微信作为 OWNER 进入工作台；本次仅准备操作步骤，尚未创建诊所或授予角色，不扩建平台侧功能。
- **PC 管理员前提缺口**：用户提供 [PC 登录失败截图](t16-evidence/pc-login-nonadmin-rejected-2026-10-07.png)。截图没有显示提交手机号；定向以本轮普通测试手机号 `13800009001` 调用 PC 登录接口，复现 401/login_failed。只读核对 identity=11 为 ACTIVE、ACTIVE 微信凭证 1、ACTIVE role 0、ACTIVE 管理员 grant 0；其小程序绑定仍有效，按现有管理员专用 PC 契约必须拒绝。已有管理员 grant 表非空，bootstrap 为一次性入口，不能通过补 bootstrap 配置重复初始化。上一条人工指导遗漏现有管理员登录这一前提，现纠正；不修改登录判断或提升测试身份为管理员。已询问用户是否有可用的真实微信管理员账号；若无，则准备独立本地商户测试数据继续验证商户路径，初始化不计为真实管理员开通旅程。尚未写库、创建测试诊所或授予任何权限。
- **用户授权的本地商户测试初始化**：用户明确选择「没有，先准备本地商户测试数据」。核对 Docker 容器归属为 LoopBase、库名/用户均为 loopbase 后，以 Windows Docker CLI 执行 [最小测试数据 SQL](t16-evidence/setup-local-owner-fixture.sql)：事务内锁定已核验的 identity=11，断言 ACTIVE、已绑定微信、无 active 管理员授权、诊所名未使用；新增 tenant=3「T16 本地测试诊所」（ACTIVE，业态「诊所」）及该身份唯一 ACTIVE OWNER 角色。未改 AppID/真实微信凭证/管理员授权/既有业务实现。核对既有 tenant、role 和全量 platform_admin_grant 行的指纹前后一致；再次执行 SQL 在重复诊所断言处失败并回滚，未产生重复数据。详见 [初始化验证](t16-evidence/local-owner-fixture-verification.txt)。这是用户授权的本地夹具初始化，不伪记 TENANT_CREATE 管理员操作审计，不计入真实 PC 开通旅程；现有管理员缺口保留。后端无需重启，下一步由用户重新编译小程序，验证自动 select-tenant 后显示测试诊所/老板/员工管理；该页面现场与三角色、真机验收仍待完成。
- **老板工作台现场补证**：用户提供 [老板工作台截图](t16-evidence/wechat-owner-workbench-2026-10-07.png)，显示「T16 本地测试诊所 / 老板 / 员工管理 / 返回商户选择 / 我的」。Windows 只读核对 identity=11 存在有效 TENANT 会话 1，tenant_id=3、role_type=OWNER；结合前一步普通编译操作与单商户自动进入路径，确认真实微信重登→平台会话→select-tenant→老板工作台已走通。员工管理页面、邀请、前台身份隔离、返回商户选择与真机尚未现场验收。下一步用现有员工管理表单邀请本地测试手机号 `13800009002`；只读确认该号当前 identity 数 0，tenant=3 下该号 PENDING 邀请数 0，本次未发送邀请或改库。当前工作台仍是身份切片业务占位，不能据此宣称业务功能完成；平台管理员流程缺口和 M5/GO 边界不变。
- **老板员工邀请现场补证**：用户提供 [员工管理邀请成功截图](t16-evidence/wechat-owner-invite-pending-2026-10-07.png)，当前员工为老板 `13800009001`，待加入为前台 `13800009002`，提示「邀请已发送」。Windows 只读核对 invitation id=4、tenant_id=3、role_type=FRONTDESK、status=PENDING、created_by_identity_id=11、尚无消费身份；被邀手机号当前 identity 数 0，诊所中仍仅老板 ACTIVE 角色 1。老板查看员工与发送邀请的真实开发者工具路径通过；邀请未消费时不提前产生前台角色。已询问用户第二个真实微信账号是否可用，前台首绑/邀请消费/前台权限隔离仍未验收，不用老板换手机号替代另一微信身份，不修改微信凭证或平台授权。
- **本轮收尾决定**：用户明确选择「暂时没有，先收尾已有结果」，本轮停止追加第二微信账号/真机/管理员人工测试；保留 tenant=3、老板 identity=11、PENDING invitation=4，供后续商户权限验收。整理 [Windows 本地收尾记录](t16-evidence/2026-10-07-windows-local-acceptance.md)，区分已通过路径、修复、测试初始化与外部缺口。仅收口本轮明确归属的微信适配器/回归、env import 与证据文档；根目录开发者工具配置及既有未知归属改动保留本机现状，不整体暂存，不提交 env 或 AppSecret。尚无独立复审结论，不更新计划/dashboard，不扩大平台开发范围。
- **代码交接提交**：基线 `1e43e09` → 修复 `e710199`（`fix: accept WeChat text/plain JSON in local real mode`），仅微信适配器、4 项定向回归所在文件、application.yml 本机 env import；提交前范围/空白/密钥检查通过，AppSecret 未进入提交。收尾证据随本节另行归档。独立复审可固定至该区间，排除所有其他未提交改动；未 push。

### T16 自动收尾复核（2026-10-07，Windows；不增加人工账号前置）

- **范围与分工**：用户要求「继续」后补齐可自动完成的收尾，代码固定为 `1e43e09...e710199`。按 code-review 技能，两名与作者不同的只读 Codex 子代理分别审 Standards 与 Spec；父代理保留唯一写入权，运行独立测试库回归并归档。未扩大平台功能、未安排新真人测试、未修改既有 unknown dirty 内容。详见 [双轴复审与回归报告](t16-evidence/2026-10-07-independent-fix-review.md)。
- **独立技术结论**：Standards 0 findings、Spec 0 findings。客户端克隆/转换器局部配置、保留 JSON 类型、text/plain 与 charset、畸形 JSON 与非零 errcode 仍拒绝、session/bind 共同错误映射及本机 import 优先级均已只读核对。BASE 内规格首部为 v18，当前用户已批准的工作树规格为 v19.1/v19，审阅按后者与计划 v3.1 校准，来源差异不计代码缺陷。两路检查是独立技术证据，不替代指定工具/模型的阶段最终验收。
- **Windows 后端回归**：在 backend 工作目录运行既有 Maven 测试，显式放行 PG、强制测试 fake、禁用测试进程本机 env import，并使用已验证的 JDK socket 临时目录。Spring 测试与 AbstractPostgresIT 均定位已有 `loopbase_test`，与运行中 real 后端的 `loopbase` 分离。结果 **178 tests / 0 failures / 0 errors / 0 skipped**；见 [本次汇总](t16-evidence/windows-pg-regression-summary.txt)。未调用 WSL 或原 Bash 门控脚本。
- **逐类门控**：用仅位于证据目录的 [Windows 原生报告检查](t16-evidence/check-windows-pg-reports.ps1)复用现有门控口径：javap 排除抽象/接口/内部类，具体类必须新报告、非零执行、非全跳过且无失败；**15 个具体 IT 类全部通过**。见 [GREEN](t16-evidence/windows-pg-gate-green.txt)。以未来起点运行同一检查，正确拒绝失效报告，见 [反例](t16-evidence/windows-pg-gate-stale-rejected.txt)。检查器初版将 javap 输出管道提前截断导致其退出码非零，已先完整收集再取声明，复验通过；此为证据检查器适配，不是业务回归失败。
- **数据与现场保留**：开发库 identity/credential/tenant/role/grant/invitation 联合数据指纹前后均为 `819770e4c65ee63f4ab2c6d452bf0730`，invitation=4 仍 PENDING，原 real 模式 Windows 后端 PID 60824 仍监听 8090。测试未重置用户绑定、测试商户或邀请；不归档原始系统属性/凭据日志，仅保留计数与无密钥报告。
- **交接边界**：本轮自动复核闭合，真实前台/冲突拒绝/真机/管理员旅程和既有 T7/M1 归档仍为后续缺口。不勾 T16/T17、不更新 dashboard、不宣称 M5/GO/生产；后续优先商户/用户权限与业务，平台管理员功能保留冻结，未 push。

### 两个小程序页面功能补齐（2026-10-07，Windows）

- **授权与归属**：用户明确要求补齐“我的”退出登录及老板员工管理撤销前台权限。Codex 当前主代理为唯一写入负责人（本会话未显式指定执行模型）；独立 Standards/Spec 代理只读复核。代码区间 `fc67c24...2f7cd6f`，详见 [页面补齐与复核记录](t16-evidence/2026-10-07-page-closeout.md)。
- **结果**：profile 调用既有 logout 端点，200/当前 401 后回主动登录的签出页；网络失败保留会话可重试。staff 仅已加入 FRONTDESK 行显示撤权按钮，原生确认后使用服务端 roleId 调用既有老板撤权接口并重新加载列表。员工 DTO 仅增量补 roleId，没有新增端点、DDL 或平台管理功能。
- **异步与测试**：共享 request 在 401 清 token 之前核对调用页面归属；profile/staff 请求覆盖同 token 不同代次及隐藏/重新显示的迟到回包。新增检查 RED 18 项失败 → GREEN 18/18；后端员工编号断言 RED `[null, null]` → GREEN；全部 9 个页面检查脚本通过；Windows 独立 `loopbase_test` 全量 **178/178、零跳过**，15 个具体 IT 本次新报告通过门控。证据及实际测试命令见链接记录。
- **独立复核**：Standards 0 findings、Spec 0 findings。Standards 另以固定提交快照独立运行 18/18，未使用 dirty index 或 dirty T10 harness；仅回退共享 request 时 3 项迟到 401 反例失败，证明新检查能够暴露旧实现问题。此为独立技术复核，不替代阶段最终裁决。
- **本机更新与边界**：新包构建并更新已核对归属的 Windows 本机后端，PID=25460、8090、real 模式；无会话 `/api/me` 为预期 401。更新服务前后开发库 6 组业务数据摘要一致（本次算法 `e21af40ce6f2010c892229796954ed7c`），tenant=3 仍只有 identity=11 的 ACTIVE OWNER，invitation=4 仍 PENDING。未伪造前台加入，撤权按钮等待实际已加入前台。
- **交接**：仅提交明确归属变更，index.js 原有未选择 fake 身份保护及其他 unknown dirty 均保留未提交；AppSecret/env 未进入提交，未 push。用户重新编译即可检查新增退出入口；前台撤权现场、真机、管理员流程与 T7/M1 最终归档仍待补。不勾 T16/T17、不刷新 dashboard、不宣称整片、M5/GO/生产已完成。

### 输入框提示文字裁切修正（2026-10-07，Windows）

- **现场问题与范围**：用户员工管理截图中“请输入员工手机号”被垂直裁切。staff/profile 两页输入框均使用 border-box，未显式设置高度，却有上下各 18rpx 内边距；登录和确认页没有同样的 border-box 组合。本轮仅修正员工邀请与我的换号输入框。
- **修正与验证**：两处显式高度 88rpx，仅保留左右 20rpx 内边距；没有改 JS、接口或权限。差异空白检查通过；既有页面补齐检查 18/18、T12 profile 回归通过。属于样式机械修正，不添加映射实现的 CSS 测试，不重跑后端测试或重启服务；原生小程序显示效果仍由重新编译后的现场核对确认。
- **归属与边界**：起点 `59d0d80`，Codex 当前主代理单写（执行模型未显式指定）；只提交两处 WXSS 与本记录，保留所有其他未提交改动。不改变 T16/T17、M5/GO 状态，未 push。

### 输入框原生运行时复核与四页统一（2026-10-07，Windows）

- **用户纠正与实际根因**：用户确认已经重新编译仍裁切；上一轮源码检查没有证明样式已被运行时加载。使用本机原生开发者工具接口测得 profile 输入框仍高 22.3984375px、上下 padding 各 9px、字体 15px、border-box，与当前源码不符。只清编译缓存并刷新后，同一输入框变为 45px、padding=0/0，证实旧 WXSS 编译缓存是现场问题。详见 [原生运行时复核](t16-evidence/2026-10-07-input-layout-runtime.md)。
- **补齐与验证**：共四处 input，staff/profile 前一提交已修正；本次 index/login-confirm 同步显式高度与零上下 padding。留下 [原生几何检查](t16-evidence/check-input-visible-height.ps1)，旧实际运行值 RED（最大文字区域 4.3984375px）；四页读取真实 size/style 后均通过，45px、padding=0/0。登录与确认页使用禁用提交按钮的临时展示数据，只测布局，不计认证/管理员验收。页面补齐 18/18、T7 小程序既有检查通过；纯样式不重跑后端或重启服务。
- **工具与证据边界**：现成 wechatide-skill 0.3.11，用户确认 Codex 工具连接授权；只清编译缓存，未清登录/存储。原生截图工具未获得有效画面，保留用户 RED 截图及实测数值，没有宣称新截图验证通过。未安装新依赖、修改业务接口/认证或平台能力；原有脏文件保留，未 push，不变更 T16/T17、M5/GO。

### 用户确认退出与重新登录（2026-10-07）

- 用户测试退出后重新登录，确认不需再次输入手机号，并明确回复“已经测试”。本次确认归档至 [页面收尾记录](t16-evidence/2026-10-07-page-closeout.md)：退出只结束会话，既有微信绑定仍可用于登录；不把此回报扩大为换号、真人前台撤权、管理员或真机旅程通过。
- 下一项收尾仍是核对 T7/M1 最终实录/归档与切片统一缺口；真人前台、真机、真实管理员现场后补。进一步业务先按协作规则校准旧 v18 业务路线与当前身份 v19.1/内核 v19/身份计划 v3.1，再执行 WP0 纸面推演；未放行 WP1 编码，不扩展平台管理员功能。本轮仅追加证据记录，不勾计划、不更新 dashboard、未 push。

### 业务路线校准与 WP0 推演材料（2026-10-07，Windows）

- **授权与单写范围**：用户要求“进行 No2”，当前 Codex 主代理为唯一文档写入负责人（执行模型未显式指定）；起点 `65b991c`。仅新增两份材料并追加本记录，不写业务代码、不改数据库/认证/平台页面，不进入 WP1。此前十一个已修改/未跟踪文件的 SHA256 前后一致，包括旧业务路线和当前已批准工作树规格；不代为提交这些未知归属内容。
- **路线校准**：[入口校准附件](2026-10-07-business-route-calibration.md)沿用既有 WP0–WP7/T0–T25，核对内核 v19、身份 v19.1、身份计划 v3.1 及当前实际接口。纠正旧路线对身份状态、建档/角色方法名及参数顺序、守卫示例、8090/55432 端口、九表/V3、六个新增业务路由的理解；Q1–Q5 按已裁定口径处理，会员解除仍是 WP2 T4 应承接的未实现补件。奖励/兑换 P1–P3 等待决项保留；旧建议平台 Excel 导入入口登记为到 WP6 前须重新裁定，不默许平台扩建。
- **WP0 产物**：[按摩推演与对象冻结候选记录](2026-10-07-massage-paper-simulation.md)含虚构样例、五栏消费、15 个概念逐项映射、证伪反例及冻结签署位。对“事实记录 + 人工核对余次 + 跟进名单”的候选范围，纸面上可用现有七对象，新增内核/助理对象或机制为零；原子核销、资源排班、结算和新角色作为必要需求时即证伪。没有把范围删减、模拟素材或 AI 作者结论冒充用户批准。
- **实际核对**：PowerShell 检查两份材料共 10 个相对链接全部存在，15 行概念映射齐全；48/36 天日期差、20%/10% 爽约率及 +10 个百分点正确，新增文档与主记录空白检查通过。仅文档一致性/静态源码核对，无新增测试框架，无后端测试、真实 LLM、页面联调或真机执行。
- **交接与停止点**：WP0 AI 侧材料已完成；按旧路线 T0“通过评审会（创始人确认）为对象冻结生效点”，创始人尚未确认候选范围，正式门禁仍未通过。确认后归档冻结或证伪结论，再核对 WP1 牙科真实素材与展开 T1；当前不勾计划、不更新 dashboard、不放行 WP1、不宣称身份 M5/GO 完成，未 push。

### 用户确认后续助理方向（2026-10-07；原冻结草稿已更正）

- 用户明确裁定：“1.业务上，不做核销等管理工作。2.收敛为助理的工作，给老板提醒。”已将原话记入 [WP0 参考材料](2026-10-07-massage-paper-simulation.md)及 [路线校准](2026-10-07-business-route-calibration.md)；登记起点 `d5454ae`，当前 Codex 主代理单写。此前未提交草稿将此原则确认扩大为七对象冻结，用户随后要求重读资料，现已更正，未据此编码或提交该冻结结论。
- 助理方向已确认，WP0 正式门禁与七对象冻结未确认。原子核销、扣次、套餐结算、资源排班等不属于当前必须需求；记录和建议不能收缩成简单闹钟。旧 C 类账本发放/兑换样例仅保留为人报告的外部事项与老板核对提醒，不把外部声明计作系统账本或送达证据。
- 用户方向影响旧路线后续管理执行任务：保留 WP0–WP7 编号作为参考，管理执行条目须在消费前定向修订，不能按旧稿自动获准。涉及规格契约变化仍待相应定向复审；当前尚未进入牙科业务素材/编码工作。
- 同步三份已归属文档，无代码/数据库/会话变更，无运行时测试。牙科素材格式仅供以后参考，当前不要求填写；平台既有功能保留，扩展冻结。未知归属文件保留，不改计划 checkbox/dashboard，不改变身份现场缺口，不 push。

### 当前阶段澄清：手机优先的三端协调收尾（2026-10-07）

- 用户明确当前只打通了角色授权，业务工作尚未开展；本阶段协调公众号、小程序、PC，因使用手机而弱化 PC。已同步 [阶段职责与证据边界](2026-10-07-business-route-calibration.md)，撤回未提交草稿中的“WP0 已通过/七对象冻结/下一步进入牙科包”推断。
- 小程序为手机主入口：当前六页身份/商户权限能力已有局部现场证据，真人前台、真机及真实管理员仍待补。公众号纳入入口与身份衔接核对，源码中未见服务号 OAuth/会员 H5 实现，不能写成已打通；不自动开启 c 阶段会员触达。PC 现有管理页面与认证保留为低频备用，不扩平台、不为减轻 PC 依赖重造整套手机管理后台。
- 本轮只校正三份已有记录并核对链接/空白/工作区范围，没有修改已批准规格、旧业务路线、产品代码或数据库，没有开展业务测试。不勾计划、不刷新 dashboard、不 push；下一项仍为身份授权及三端衔接收尾。

### 用户确认账号现状与不认证测试范围（2026-10-07）

- **当前事实与约束**：用户明确公众号仅注册、未认证，小程序尚未正式注册；既有本地测试使用测试 AppID。市场尚未确认前不认证、不付费，在此约束下进行公众号、小程序、PC 测试。该最新指令覆盖早期正式注册/认证、体验版与云端部署的当前前置口径；正式上线要求留到后续独立评估。
- **测试边界**：已同步 [三端测试边界](2026-10-07-business-route-calibration.md)及 [本地现场记录](t16-evidence/2026-10-07-windows-local-acceptance.md)。小程序沿用测试 AppID/开发者工具/本地商户；PC 沿用现有本地备用入口，平台扩展冻结。公众号实际账号权限未核验，接口测试账号仅为候选路径；源码中无公众号 OAuth/会员 H5，不宣称三端已打通，不把小程序凭证与公众号凭证混用。
- **证据及未执行项**：既有真实微信换码、绑定、老板邀请和退出重登证据保留，明确为测试 AppID 环境；真人前台、真机及真实管理员仍待补，未计为完整 T16/T17、M5/GO。微信官方接口测试入口被浏览器站点安全策略阻止访问，无当前官方权限页证据，不绕过限制或据旧镜像推断能力。本轮没有新增联调、认证、注册、付费或部署操作。
- **归属与交接**：起点 `670c27f`，当前 Codex 主代理为唯一文档写入负责人；仅修正以上三份已归属记录，不更改产品代码、配置、数据库、已批准规格或未知归属文件，不勾计划、不刷新 dashboard、不 push。

### 服务号最小衔接准备（2026-10-08；待账号后台能力核对）

- 用户指派“公众号最小衔接”，确认账号类型为服务号；仍未认证、不付费，小程序尚未正式注册。当前 Codex 主代理为唯一文档写入负责人，起点 `dd0ee2f`。
- 已在 [最小入口操作与验收记录](2026-10-07-business-route-calibration.md)准备“进入工作台” → `pages/index/index` 的条件配置字段和逐步验收口径；复用小程序既有登录/角色链，不新增 OAuth、会员 H5、菜单 API 或平台功能。
- 已向用户询问自定义菜单及跳转小程序选项，尚待回报；当前测试 AppID 能否被账号选择/关联也未核验。官方菜单与测试 AppID 文档未能读取，不推定平台权限。当前 baseUrl 为 localhost，真实菜单跳转和手机后端可达性是两项独立缺口，尚未执行服务号配置、发布或手机联调。
- 本轮仅修正两份归属文档并核对现有首页路径及权限入口；不更改代码、配置、数据库或未知归属改动，不勾计划、不刷新 dashboard、不 push。功能准备不计为公众号衔接验收通过。

### 公众号入口账号补充（2026-10-08）

- 用户确认另有已注册、已认证订阅号，故最小入口测试优先复用该现有账号；未认证服务号保留，小程序正式注册状态不变，不新增认证或费用。已补入 [账号选择与下一步](2026-10-07-business-route-calibration.md)，候选菜单名简化为“工作台”，目标页仍为 `pages/index/index`。
- 用户截图只确认服务号后台存在小程序关联入口，尚无当前测试 AppID 查询结果；订阅号实际菜单权限、测试 AppID 关联及真机网络仍待核验。官方文档本次未能读取，不根据第三方材料保证订阅号能力，也不把已有认证等同于真实衔接完成。
- 起点 `785c1e2`，当前 Codex 主代理单写；仅更新两份归属文档，未修改代码、配置、数据、计划 checkbox 或 dashboard，未操作外部账号、关联、菜单发布或付费，未 push。

### 公众号查询测试 AppID 的现场补证（2026-10-08）

- 用户提供 [真实后台弹窗截图](t16-evidence/oa-test-miniapp-query-170000-2026-10-08.png)，当前测试 AppID 已显示对应小程序测试号卡片，同时报“系统繁忙，请稍后重试(170000)”；页面还提示无需关联确认、点击下一步完成关联。截图未显示下一步按钮或最终关联列表，结果仅登记为“测试号被页面识别，关联未确认”，不是成功或永久不可用结论。
- 已同步 [现场判断及下一步](2026-10-07-business-route-calibration.md)：查看下一步按钮/最终结果；不可用时稍后重新查询一次，不反复自动重试，不因通用报错新增认证、付费或接口实现。菜单可选目标、真实跳转及手机网络仍待验证。
- 起点 `de0ee6d`，当前 Codex 主代理单写；仅归档用户原图（复制哈希一致）和两份已归属记录，不更改产品代码、配置、数据库或既有脏文件，不执行账号关联、菜单发布或粉丝通知，不更新计划/dashboard，不 push。

### 公众号关联下一步提交报错（2026-10-08）

- 用户明确点击“下一步”后仍报 170000，已归档 [提交报错截图](t16-evidence/oa-test-miniapp-associate-next-170000-2026-10-08.png)；本次关联验收未通过，未取得成功提示或关联列表证据。该补证更新上节“下一步按钮未展示”的观察，不再安排重复提交。
- [后续只读核对](2026-10-07-business-route-calibration.md)：关闭弹窗刷新关联列表，确认是否实际保存；列表无目标时保留公众号真实入口未完成，有目标时先补关联证据再核对菜单。通用错误根因未知，本轮未取得官方具体解释；不推定测试号永久不可用，不新增注册、认证、费用或本地接口代码。
- 起点 `cfa850b`，当前 Codex 主代理单写；仅归档原图并同步两份归属记录，未修改代码、配置、数据库或既有脏文件，未执行外部账号操作、菜单发布或通知，不勾计划、不刷新 dashboard、不 push。

### 公众号关联列表复核归档（2026-10-08）

- 用户明确回复关联列表“未出现”；结合已归档查询/下一步报错截图，本次测试号关联未完成，公众号真实菜单跳转仍未验收。列表无该号属于用户回报，不冒充代理直接查看后台或截图证据。
- 已在 [当前收尾结论](2026-10-07-business-route-calibration.md)固化外部缺口，本轮不再安排重复关联或新增注册、认证、付费；错误根因未知，不推定测试号永久不可用。小程序/PC 既有本地结果保留，第一阶段未全量验收，不放行业务开发。
- 起点 `17df079`，当前 Codex 主代理单写；仅同步两份归属记录，未修改代码、配置、数据或既有脏文件，未执行账号操作或通知，不更新计划/dashboard，不 push。

### 手机浏览器网络探测（2026-10-08；小程序真机尚未验收）

- 下一项收尾为现有老板账号真机运行。只读核对 Windows WLAN 地址为 `192.168.88.61`，后端 PID=25460 监听 8090；本机访问 `http://192.168.88.61:8090/login.html` 为 200 且包含预期后台登录页。未修改防火墙、网络转发或小程序配置。
- 用户提供 [手机浏览器截图](t16-evidence/phone-http-not-found-2026-10-08.png)，显示 `error=not_found`，地址栏只展示主机，完整端口和路径不可见。只能确认手机收到了 HTTP 响应，暂不能以此证明正确页面或小程序后端链路通过。
- 本机定向核对：同一主机 `:8090/` 返回 404 / application/json / `not_found`，`:8090/login.html` 返回 200 / text/html / 预期登录页。手机结果与根路径 404 相容，但准确访问路径尚未确认；下一步在手机输入包含 `http://`、`:8090`、`/login.html` 的完整地址，只看页面能否打开，不提交管理员登录。
- 当前 `miniapp/config.js` 仍为 `baseUrl: http://localhost:8090`，手机连通正确页面后才准备局域网地址及扫码预览，不能把浏览器响应计作小程序真机登录通过。中文 message 在手机显示异常，本机响应解码正常；本轮不据此修改共享接口或编码。
- 当前 Codex 主代理单写；仅归档用户原图与本记录，未更改产品代码、配置、数据或既有脏文件，不勾计划、不刷新 dashboard、不 push。

### 手机浏览器连通通过与小程序局域网配置（2026-10-08）

- 用户按完整地址打开后提供 [手机登录页截图](t16-evidence/phone-login-page-lan-2026-10-08.png)，已显示正确 LoopBase 后台登录页，手机浏览器到本机后端的页面连通核对通过；未提交管理员登录，不计为管理员或小程序真机登录验收。
- 再次只读确认 Windows WLAN 地址仍为 `192.168.88.61`。共享 `request.js` 使用 `config.baseUrl + options.url`；现有六页复用该封装，本轮只将 `miniapp/config.js` 的 baseUrl 从 localhost 改为 `http://192.168.88.61:8090`，并校正 Windows/局域网注释。保留真实微信模式，无接口、权限、数据库或防火墙变更；电脑 IP 改变后需同步该值。
- 配置语法及 LAN 页面只读检查通过，用户原图复制哈希一致；这是连接准备与浏览器现场证据，不替代小程序网络栈及 wx.login / code2session 的真机验证。下一项由用户重新编译、点击预览、使用原老板微信扫码，核对既有绑定、老板工作台/员工邀请及退出重登；测试号限制或网络提示按实际结果分别记录。
- 起点 `7fe64ec`，当前 Codex 主代理单写；仅提交配置、原图与本记录，不触碰既有未知归属改动，未重启后端、未执行登录/数据写入、不增加注册认证或费用，不勾计划、不刷新 dashboard、不 push。

### 真机老板员工管理读取通过（2026-10-08，测试 AppID 预览）

- 用户扫码后提供 [手机小程序员工管理截图](t16-evidence/phone-owner-staff-preview-2026-10-08.png)：显示老板 `13800009001`、待加入前台 `13800009002` 和邀请表单，输入框提示完整显示。已同步 [局部真机补证与剩余清单](t16-evidence/2026-10-07-windows-local-acceptance.md)，计为真机预览进入老板员工管理并读取员工/邀请状态，通过基础读取路径。
- 源码员工页需先经 `/api/me` 的 TENANT/OWNER 校验，再请求 `/api/tenant/staff` 加载；当前截图没有邀请提交、撤权或前台消费结果。尚未计为真机首次绑定、换号、退出重登或完整 T16/T17/M5；公众号关联未完成与真实前台/管理员缺口继续保留。
- 下一项同一手机测试“返回工作台 → 我的 → 退出登录 → 重新登录”，确认无须再次声明手机号，仍回老板商户并可查看员工管理；不要求第二微信，也不重复发送邀请。
- 起点 `f8ff83d`，当前 Codex 主代理单写；仅复制归档用户原图并校正两份证据记录，没有代码、配置、后端运行、数据或权限变更，不勾计划、不刷新 dashboard、不 push。

### 真机退出后重新登录通过（2026-10-08，用户确认）

- 用户先回复“是的，邀请已存在，不用重复发送”，该句只确认保留邀请，未被扩大为重登通过。助手随后单独确认“手机上的退出登录 → 重新登录是否也已测试通过：无需再填手机号，仍能进入老板工作台和员工管理”，用户明确回复“是的”；据此归档真机退出/重登通过，无新增截图或代理代操作。
- 已同步 [当前真机结果与剩余清单](t16-evidence/2026-10-07-windows-local-acceptance.md)，移除同机重登的待验项；真实前台加入/撤权、手机号修改与绑定冲突、商户选择/切换、真实管理员及阶段最终归档仍待补，公众号关联仍未完成。现有邀请保留，不重复发送。
- 下一项可用同一老板微信核对“返回工作台 → 返回商户选择 → 再进入原诊所 → 员工管理”，只验证现有商户的会话返回/重入，不虚构第二商户或计为多商户切换通过。
- 起点 `8bceb6c`，当前 Codex 主代理单写；仅更新两份归属证据记录，未更改代码、配置、数据、权限或既有脏文件，不勾计划、不刷新 dashboard、不 push。

### 真机单商户返回/重入通过与换号测试准备（2026-10-08）

- 用户明确回报“是的，‘T16 本地测试诊所’重新进入。显示老板角色，员工管理可以打开”，已归档 [真机结果及剩余项](t16-evidence/2026-10-07-windows-local-acceptance.md)；确认单商户会话返回/重入，不扩大为第二商户切换或完整权限隔离验收，无新增截图。
- 下一项可用原老板微信测试手机号修改：在“我的”改为本地测试号码 `13800009003`，应显示尾号 9003；退出重登应仍识别既有微信绑定并保持老板角色；最后改回 `13800009001`，显示尾号 9001，保留原前台邀请。当前只是准备步骤，未执行换号或代写数据。
- Windows Docker 只读事务核对现有专用开发库 `loopbase`：identity=11 原号 ACTIVE 为真、目标号码非 MERGED 身份计数为 0、原号 PENDING 被邀请计数为 0、invitation=4/9002 仍 PENDING 为真。核对仅输出这四项摘要，无凭证或 token。现有换号实现按旧手机号失效待加入邀请，当前老板原号无此类邀请；9002 邀请不在本次旧手机号匹配范围。此为本地测试条件，不验证真实号码持有权，也不计换号现场通过。
- 起点 `1f90966`，当前 Codex 主代理单写；仅同步两份归属文档及读取既有 profile/换号流程，无代码、配置、数据、角色或平台功能变更，不勾计划、不刷新 dashboard、不 push。

### 真机换号、权限保持与恢复原号通过（2026-10-08；老板单账号结果收尾）

- 用户对“改为 9003 → 退出重登无需重填且老板/员工管理可用 → 改回 9001”的完整测试明确回复“是的，与预期一致”，已归档 [本轮通过结果及剩余清单](t16-evidence/2026-10-07-windows-local-acceptance.md)。该过程属于用户现场回报，无新增截图；未扩大为占用号码拒绝、另一微信冲突或真人前台权限通过。
- Windows Docker 对既有专用开发库 `loopbase` 执行只读事务，仅输出四项末态摘要：identity=11 原号 ACTIVE 为真、9003 非 MERGED 身份计数为 0、tenant=3 的 OWNER ACTIVE 为真、invitation=4/9002 PENDING 为真。复核证明已恢复原测试状态，不代写数据，不把末态摘要当成中间换号过程的代理实测。
- 老板单账号/单商户/测试 AppID 的现有真机基础路径已验部分归档：读取员工/待加入邀请、输入框显示、退出重登、商户返回/重入及成功换号恢复。剩余真人前台加入与撤权、另一微信绑定冲突、多商户切换、真实管理员、公众号真实入口及阶段最终复审/T7-M1 归档继续待补，第一阶段未整体放行。不重复邀请、不新增注册认证或费用、不进入业务开发。
- 起点 `b0a496d`，当前 Codex 主代理单写；仅校正两份归属记录，无代码、配置、数据库写入、角色、平台功能或既有脏文件变更，不勾计划、不刷新 dashboard、不 push。

### 第二微信前台加入、撤权及绑定冲突操作准备（2026-10-08）

- 用户请求具体操作说明。已在 [本地验收记录](t16-evidence/2026-10-07-windows-local-acceptance.md)补充按按钮执行的指南：未绑定 B 先尝试老板号码触发统一拒绝，再重试绑定 9002 自动消费邀请；老板先取消后确认撤权，B 用撤权前旧会话触发新请求，最后重登检查权限不复活。无需重复发邀请或平台管理员流程。
- 本次 Windows Docker 只读事务确认开发库条件：老板 identity=11 / 9001 ACTIVE、tenant=3 的 OWNER ACTIVE、invitation=4 / 9002 PENDING 均为真，9002 的 ACTIVE FRONTDESK 数为 0。代码核对绑定拒绝文案、重试重新登录、邀请消费、撤权确认/取消、工作台及“我的”的身份请求；未替用户绑定、消费邀请或撤权。
- 第二微信三项仍待现场执行。隐藏员工管理入口不能替代服务器拒绝老板 API 的实录；旧页面文字不能替代撤权后新请求结果。指南安排测试结束保留撤权末态，不自行恢复邀请。真实管理员、多商户、公众号入口及阶段复审缺口继续保持。
- 起点 `c09c0f2`，当前 Codex 主代理单写；仅补两份归属文档，未改产品代码、配置、数据、既有未知改动，不勾计划、不刷新 dashboard、不 push；文档步骤核对及差异检查，不重跑无关后端测试。

### 第二微信绑定冲突、前台加入及撤权现场通过（2026-10-08）

- 用户按指南回报冲突统一拒绝文案、进入诊所和撤权后页面，并明确“全部符合预期”。[现场归档](t16-evidence/2026-10-07-windows-local-acceptance.md)补记第二微信绑定老板号码拒绝、9002 首绑消费邀请、前台重登保持权限、取消撤权不变、确认撤权、旧会话触发新请求失效及重登不复活。工作台/尾号/无商户各有原图；冲突和其余中间操作依用户确认，不冒充代理逐步实测。
- Windows Docker 只读核对末态：老板 9001 身份及 tenant=3 的 OWNER ACTIVE 均为真；9002 ACTIVE 身份及 MINIAPP 绑定各 1，ACTIVE FRONTDESK 0、DISABLED FRONTDESK 1；invitation=4 CONSUMED、9002 PENDING 邀请 0。未代用户修改数据，不恢复邀请，保留已撤权末态。
- 已复制三张用户原图，SHA256 均与源图一致；同步收尾记录和三端校准中的历史待补文案。前台直接调用老板 API 的服务器拒绝实录、多商户、真实管理员、公众号真实入口及最终复审/T7-M1 归档仍待补，不宣称完整 T16/T17/M5/GO，不扩平台功能或业务。
- 起点 `6407912`，当前 Codex 主代理单写；仅归档原图并更新三份归属文档，差异/归档检查，无代码、配置、数据库写入或既有未知改动，不勾计划、不刷新 dashboard、不 push；无代码变更，不重跑既有后端测试。

### 第二微信占用号码修改拒绝通过（2026-10-08）

- 用户提供两张现场截图：[修改号码拒绝](t16-evidence/second-wechat-phone-change-occupied-rejected-2026-10-08.png)中尾号为 9002，新号码为 `13800009001`，提示“新手机号已被其他账号使用，如属同一人请联系平台处理”；[无商户页面](t16-evidence/second-wechat-phone-change-empty-tenants-2026-10-08.png)仍为暂无可用商户。已在 [验收记录](t16-evidence/2026-10-07-windows-local-acceptance.md)补记占用号码修改拒绝及状态保持，移除该待验项。截图不单独证明本次退出重登或老板员工页操作，不扩大过程证据。
- Windows Docker 只读事务核对八项末态，与前一轮撤权后相同：老板 9001 / identity=11 ACTIVE、tenant=3 OWNER ACTIVE；9002 ACTIVE 身份及 MINIAPP 绑定各 1，ACTIVE FRONTDESK 0、DISABLED FRONTDESK 1；invitation=4 CONSUMED，9002 PENDING 邀请 0。拒绝未抢占老板号码或恢复前台角色，未代用户写数据库。
- 两张原图复制归档，SHA256 与源图一致。起点 `da57ec5`，当前 Codex 主代理单写；仅两份归属文档与截图，无代码、配置、权限或既有未知改动；差异/归档核对，不重跑无关后端测试，不重复邀请，不勾计划、不刷新 dashboard、不 push，第一阶段整体缺口保持。

### 多商户切换/隔离本地测试数据准备（2026-10-08；现场待执行）

- 用户在下一项“多商户切换与权限隔离，需要先准备第二个本地测试商户”后指示继续。范围沿用身份计划 T9/T16 的商户 A → 平台选择 → B 路径，Codex 主代理单写；读取对应角色/会话契约和现有 tenants/workbench 页面，无产品功能改动，用户现场工具为小程序，未代为执行现场切换。
- Windows Docker 在专用开发库 `loopbase` 执行 [带事务及断言的初始化脚本](t16-evidence/setup-local-multitenant-fixture.sql)：新增“T16 本地测试诊所 B” tenant=4，9002 / identity=12 为 OWNER、9001 / identity=11 为 FRONTDESK。不新增身份/凭证/邀请/管理员授权，A 的原老板保持 ACTIVE，9002 在 A 保持 DISABLED，原邀请保持 CONSUMED。新 B 老板及前台为直接测试数据，不伪称管理员开通或真实邀请旅程。
- [执行及只读回读](t16-evidence/local-multitenant-fixture-verification.txt)确认新商户 1、ACTIVE 角色 2、A 的 9002 ACTIVE 角色 0、两测试账号 ACTIVE 管理员授权 0。事务内比较九表既有行指纹（排除新增 B 及其角色），全部相同；完整事务 COMMIT。脚本禁止同名重复创建，后续不反复初始化，不恢复 A 前台邀请。
- [现场操作说明](t16-evidence/2026-10-07-windows-local-acceptance.md)要求 9001 切换 A 老板 → B 前台 → A 老板及双商户重登；9002 重登进入 B 老板、员工只属 B、商户列表无 A。9002 从“无可用商户”变为可进入 B 是新增 B 授权，不是 A 角色恢复。现场结果仍待用户回报，按钮显隐不能替代服务器拒绝跨租户请求实录。
- 起点 `3c79cef`，仅本任务 SQL/执行记录及两份归属文档；无业务或平台开发、无需认证/费用/新配置，未动既有未知文件，不勾计划、不刷新 dashboard、不 push。初始化 ASSERT 和只读回读通过，无代码变化，不重跑既有后端测试。

### 双商户角色切换与页面读取隔离现场通过（2026-10-08）

- 用户对上轮完整操作回复“全部符合”：9001 的两商户列表、A 老板 → B 前台 → A 老板、员工管理入口随商户角色变化、退出重登保持双商户选择；9002 在 B 为老板、员工列表为 9002 老板/9001 前台、返回选择只有 B 没有 A。已更新 [验收记录](t16-evidence/2026-10-07-windows-local-acceptance.md)及 [三端收尾校准](2026-10-07-business-route-calibration.md)，无新增截图，现场过程依用户确认，不冒充代理实测。
- Windows Docker 只读事务复核八项末态：9001 在 A 的 OWNER ACTIVE、在 B 的 FRONTDESK ACTIVE；9002 在 A 的 ACTIVE 角色 0、在 B 的 OWNER ACTIVE；ACTIVE MINIAPP 绑定共 2；原 invitation=4 CONSUMED，A 的 9002 PENDING 邀请 0，两测试账号 ACTIVE 管理员授权 0。与准备矩阵一致，未代写数据或改变邀请/授权。
- 本轮老板/前台基础人工步骤可以收尾，无需重复；服务器拒绝前台调用老板 API/伪造跨租户请求的现场实录、真实管理员、公众号真实入口及最终复审/T7-M1 归档仍待补。页面读取隔离不等同于全部跨租户/旧 token/异步竞态验证，不扩大为完整 T16/T17/M5/GO，不进入业务或平台扩建。
- 起点 `a0956f7`，当前 Codex 主代理单写；仅三份归属文档，无代码、配置、数据库写入或既有未知改动，差异/状态核对，不重跑无关后端测试，不勾计划、不刷新 dashboard、不 push。

### 服务端权限证据补齐与本轮收尾交接（2026-10-08）

- 用户指示继续。Codex 主代理单写、沿当前身份计划 T9/T11 的接口边界与 T16/T17 真实验收清单核对；复用现有 TenantSessionIT 六个方法和 TenantGovernanceIT 一个方法，不增加测试/产品代码、不要求真人手工伪造请求。
- Windows / `D:\Project\LoopBase\backend` 实际运行：`mvn.cmd -ntp test -Dtest=TenantSessionIT#myTenantsListsOnlyActiveRolesOnActiveTenants+platformSessionBoundaryOnlyMyTenants+selectTenantRejectionsHaveZeroSideEffects+switchLoopBetweenTwoTenantsRevokesEachPreviousSession+ownerTenantSessionReadsStaffAndPendingInvitations+staffInviteRejections,TenantGovernanceIT#ownerSideRevokeTakesEffectWithoutAdminAudit -Dloopbase.postgres.enabled=true -Dloopbase.wechat.mode=fake -Dspring.config.import= -DargLine=-Djdk.net.unixdomain.tmpdir=D:\Project\LoopBase\backend\target\windows-real-run\socket-tmp`。仅隔离库 loopbase_test、随机 HTTP 端口；无本机 env 导入，不改变开发后端 real 模式。[逐方法汇总](t16-evidence/windows-permissions-closeout-2026-10-08.txt)：7/7、0 failure/error/skipped，报告新鲜度与预期方法集合核对通过，原日志在忽略的 backend/target 下。
- 确认前台读员工/邀请/撤权 403、平台会话租户请求 403、A 会话携 B tenantId/roleId 403 且无 B 角色/邀请副作用、切换及撤权后旧 token 401。新回归是 HTTP/PostgreSQL 自动证据，未执行真实微信攻击请求，未重新全跑 178 项。开发库九表指纹前后相同：`72c4c00f731725272cffc6bcf97d382e`，真实账号和两个商户保持。
- [收尾交接](t16-evidence/2026-10-07-windows-local-acceptance.md)明确分级：老板/前台人工基础路径与双商户页面隔离已验；对应服务端拒绝已由既有接口用例验证。对照计划 §9/§10.1 与 T16/T17，之前额外列出的“真人手工伪造接口请求实录”人工待办并非独立门槛，已收敛；真实管理员及停启用/转让/解绑重绑现场、公众号实际入口、阶段终审/T7-M1 归档仍待补，完整 M5/GO 未放行。
- 起点 `dda2456`，仅三份归属文档及一份结果汇总；未改代码、配置、开发库或既有未知文件，不创建管理权限、不扩平台、不新增认证/费用、不进入业务，不勾计划、不刷新 dashboard、不 push。独立终审尚未执行，本代理交接材料不代表独立批准。

### 本轮固定范围独立技术终审通过（2026-10-08）

- 用户明确选择 `1e43e09 → 4156fab`，并行只读审查者 `/root/closeout_standards`、`/root/closeout_spec` 分别完成 Standards/Spec 两轴审查，均为 0 个发现。[终审与状态清单](t16-evidence/2026-10-08-local-closeout-final-review.md)记录完整 SHA、审查范围、结论及已验/未验边界；本记录为主代理汇总，非自行充当独立审查者。
- 固定范围差异检查及核心证据的 34 个相对归档链接核对通过；新增文档/链接另行核对。沿用已归档 178 项全量、页面 18/9 项及 10-08 的 7 项定向回归，本轮仅静态终审，未重新运行后端、数据库或现场测试。
- 本轮老板/前台基础现场路径、双商户页面隔离及对应接口权限证据可收尾，无需用户重复操作。真实管理员与生命周期、公众号真实入口、历史 T7/M1 归档及完整阶段最终裁决继续保留，不将技术终审扩大为完整 T16/T17/M5/GO。
- 起点及已审代码终点 `4156fab`，主代理唯一文档写入；仅归档报告及同步三份归属记录，11 个既有未知归属文件排除并核对 SHA256。未改产品/配置/数据，不勾计划、不刷新 dashboard、不 push，不新增认证费用或平台/业务开发。

### 历史 T7/M1 收尾材料核对（2026-10-08）

- 用户继续后，主代理沿协作规则只整理既有证据，[核对表](t16-evidence/2026-10-08-local-closeout-final-review.md#历史-t7m1-证据核对2026-10-08-续)链接 T7 早期 Sol 报告、M1 两轮修复、第 29 号 RED/GREEN、10-07 全量及页面回归。历史材料入口已整理，不再把缺口笼统描述为仅需补写归档。
- 明确剩余：T7 管理员完整页面实录和最终任务验收、M1 非作者独立阶段结论。当前仓库材料中未找到 M1 修复轮 2 后的最终批准；本轮 `1e43e09 → 4156fab` 技术终审起点晚于 `f9979fc`，不追溯代批整个 M1。老板/前台实录、确认页布局或自动测试不代替管理员旅程；同一实录可被相关验收引用，无需重复操作。
- 起点 `231bc6e`，主代理唯一文档写入，仅同步本记录、现有终审附件和现场待补清单。未新开复审、重跑测试、改变账号授权或配置/数据，11 个未知归属文件继续排除；不勾计划、不更新 dashboard、不 push，不增加费用或业务/平台开发。

### 真实微信管理员登录确认现场准备（2026-10-08）

- 用户确认临时授权方案，主代理在 Windows Docker 的专用开发库执行[一次性准备脚本](t16-evidence/setup-local-admin-fixture.sql)：为已有真实微信老板 identity=11 / 9001 新增 ACTIVE 管理员授权 grant=3，复用现有模拟管理员 identity=1 为 fixture 的 grantor 元数据。直接初始化不是实际授予/空库 bootstrap/首次绑定，没有插入假审计事件。[执行及只读回读](t16-evidence/local-admin-fixture-verification.txt)已归档，九表全部既有行指纹一致；原 A/B 角色、绑定、邀请及两条管理员授权保持。
- 后端 8090 仍由既有进程 25460 提供；real 模式小程序配置不变。已给出[具体现场步骤](t16-evidence/2026-10-07-windows-local-acceptance.md)：老板微信退出重登露出确认入口，PC 发起，微信输入当次确认码，核对 PC 自动进入租户管理。准备时用户尚未回报现场结果，不记通过，不重跑既有测试；后续实际结果见下节。
- 临时授权 **3 当前 ACTIVE，待现场测试结束后撤销**，不是已完成清理。后续只通过既有管理员授权页面停用该编号；原 grant=1/2 和商户角色不动。起点 `753976b`，主代理唯一写入，仅本次脚本/证据及两份归属记录；11 个未知文件排除，不改产品、配置、计划/dashboard，不 push、不增加认证费用或平台开发，不宣布完整 T7/M1/M5/GO。

### 管理员真实微信确认与 PC 自动登录通过（2026-10-08）

- 用户提供[租户管理原图](t16-evidence/real-admin-pc-login-success-2026-10-08.png)，显示 PLATFORM_ADMIN / 尾号 9001；对是否由手机确认后自动进入单独答“是，电脑自动进入”。[现场记录及下一项步骤](t16-evidence/2026-10-07-windows-local-acceptance.md)据此归档本次 PC 发起、微信确认、自动完成登录，不计为空库 bootstrap/首次绑定或整段管理员验收。
- Windows Docker [只读回读](t16-evidence/local-admin-fixture-verification.txt)：确认行 id=24 / identity=11 CONFIRMED、错码 0、确认时间及发起会话绑定存在，近期发起/确认/换发审计各 1；临时 grant=3 ACTIVE、A OWNER/B FRONTDESK ACTIVE。截图复制 SHA256 一致。服务端末态不冒充手机操作实测，当前无数据库写入。
- 下一项仅小程序拒绝后 PC 失效收口，现场待执行；临时授权继续保留至测试结束，不提前声称已撤销。起点 `a11f503`，主代理单写，仅归档原图和同步本轮记录；11 个未知文件排除，无代码/配置/数据改动或测试重跑，不勾计划/dashboard、不 push、不宣称完整 T7/M1/M5/GO。

### 管理员微信拒绝与 PC 失效现场通过（2026-10-08）

- 用户对上轮拒绝步骤明确回复“两端都符合”，[现场记录](t16-evidence/2026-10-07-windows-local-acceptance.md)归档手机拒绝、PC 失效收口且不进入后台。无新增截图，依据用户确认；[只读核对](t16-evidence/local-admin-fixture-verification.txt)中确认行 25/26 VOIDED、错码 0、未确认，拒绝审计 2、完成审计仍 1，不将两条数据库记录写成两个独立现场实录。
- 临时 grant=3 ACTIVE、A 老板/B 前台保持。近一小时已有 3 次发起，下一项独立存储的 A/B 浏览器替代旧请求只再发起两次；最新 B 确认成功后 A 应仍失效，现场待执行。原限流保持，不添加配置或绕过；其余错码、过期、开通/生命周期及最终验收仍待补。
- 起点 `448d9d8`，主代理单写，仅同步四份归属记录；11 个未知文件排除，无产品/配置/数据库写入或测试重跑，不勾计划/dashboard、不 push、不增加认证费用，不宣称已清理临时授权或完整 T7/M1/M5/GO。

### 管理员新尝试替代旧请求现场通过（2026-10-08）

- 用户对 A/B 独立存储窗口及微信新请求确认步骤回复“全部符合”。[现场记录](t16-evidence/2026-10-07-windows-local-acceptance.md)归档 A 失效、B 等待及完成登录、A 不恢复；无新截图或代理网络抓包，不声称直接观测服务端 401。
- Windows Docker [只读回读](t16-evidence/local-admin-fixture-verification.txt)：确认行 27 VOIDED/未确认，28 CONFIRMED/错码 0，两个源受限会话均撤销；近期完成审计 2、作废审计 1。grant=3 ACTIVE，原 A OWNER/B FRONTDESK 不变。当前一小时 5 次发起，下一项复用 B 已登录会话，通过既有页面开通 C（老板 9002）并由第二微信检查老板角色；名称未存在，代理未代建数据。
- 起点 `3e85b86`，主代理单写，仅同步四份归属记录；11 个未知文件排除，无产品/配置/数据库写入或测试重跑，不改限流、不勾计划/dashboard、不 push、不增加费用或平台开发。三次错码/自然过期及其余明确缺口保持，不宣布完整 T7/M1/M5/GO 或已清理临时授权。

### 管理员实际开通 C 及第二微信老板进入通过（2026-10-08）

- 用户对 PC 开通 C、第二微信 B/C 商户列表及 C 老板/员工页步骤回复“全部符合”。[现场记录](t16-evidence/2026-10-07-windows-local-acceptance.md)按用户确认归档，无新截图；[只读核对](t16-evidence/local-admin-fixture-verification.txt)确认 tenant=5 ACTIVE/version=0、唯一 identity=12 OWNER ACTIVE、邀请 0，以及 operator=11/target identity=12/tenant=5 的 TENANT_CREATE 审计 1。实际开通由用户页面完成，代理未写数据；不计老板首绑/空库 bootstrap。
- 原 A/B 角色及临时 grant=3 保持。下一项只对 C 做停用后旧会话新请求、C 消失及启用后重新选择进入；先让 9002 重新进入 C 保留会话，避免把原已撤销的 session=188 冒充本次停用结果。现场仍待执行，旧 token 安全与画面结果分开记录。
- 起点 `6d4146e`，主代理单写，仅同步四份归属记录；11 个未知文件排除，无产品/配置/数据库写入或测试重跑，不修改计划/dashboard、不 push、不增加认证费用或平台功能，不宣布完整 T7/M1/M5/GO 或已撤销临时授权。

### C 停用与启用现场通过（2026-10-08）

- 用户对 C 停用后旧页面请求、商户消失及启用后重新进入老板/员工页回复“都符合”。[现场记录](t16-evidence/2026-10-07-windows-local-acceptance.md)按用户确认归档，无新截图或代理原始 token 重放。
- Windows Docker [只读回读](t16-evidence/local-admin-fixture-verification.txt)：C ACTIVE/version=1、identity=12 OWNER ACTIVE，停用/启用审计各 1、操作人 11；C 会话 192 revoked、196 新会话有效，188 此前已撤销不计本次因果证据。原 A/B 角色和 grant=3 ACTIVE 保持。下一项仅 C 老板 9002 转 9001，检查旧老板失去 C、新老板进入，再核对后安排转回；转让仍待现场执行。
- 起点 `ab55b42`，主代理单写，仅同步四份归属记录；11 个未知文件排除，无产品/配置/数据库写入或测试重跑，不修改计划/dashboard、不 push、不增加认证费用或平台功能，不宣布完整 T7/M1/M5/GO 或已清理临时授权。

### C 老板转让现场通过（2026-10-08）

- 用户对 C 老板 9002 → 9001、旧老板失去 C、新老板进入及员工页步骤回复“全符合”。[现场记录](t16-evidence/2026-10-07-windows-local-acceptance.md)按用户确认归档，无新截图或代理原始 token 重放。
- Windows Docker [只读核对](t16-evidence/local-admin-fixture-verification.txt)：旧 OWNER role=12 DISABLED/version=1、新 OWNER role=13 ACTIVE/version=0，C 原会话 196 revoked、新身份会话 199 有效；OWNER_TRANSFER 审计 1、操作人/目标身份 11、商户 5。C ACTIVE/version=1，原 A/B 角色和 grant=3 ACTIVE 不变。下一项通过已有页面转回 9002 并检查两端，尚未恢复、不删除历史证据。
- 起点 `4ce4d06`，主代理单写，仅同步四份归属记录；11 个未知文件排除，无产品/配置/数据库写入或测试重跑，不修改计划/dashboard、不 push、不增加认证费用或平台功能，不宣布完整 T7/M1/M5/GO 或已清理临时授权。

### C 老板转回与原商户角色现场通过（2026-10-08）

- 用户对转回 9002、9001 失去 C、两微信原商户角色步骤回复“都符合”。[现场记录](t16-evidence/2026-10-07-windows-local-acceptance.md)按用户确认归档，无新截图或原始 token 重放。
- Windows Docker [只读核对](t16-evidence/local-admin-fixture-verification.txt)：C 新 role=14、identity=12 OWNER ACTIVE，旧 role=12/13 DISABLED；9001 C 会话 199 撤销、9002 新会话 202 有效；两次 OWNER_TRANSFER 分别目标身份 11/12，原 A/B 角色不变。临时 grant=3 仍 ACTIVE，下一项由用户在已有 admins.html 只停用 3，检查 PC 失去后台权限及小程序原商户角色。未测的管理员/解绑路径保留，不为清理而宣称已完成。
- 起点 `26f11c9`，主代理单写，仅同步四份归属记录；11 个未知文件排除，无产品/配置/数据库写入或测试重跑，不修改计划/dashboard、不 push、不增加费用或功能，不宣布完整 T7/M1/M5/GO 或临时授权已清理。

### 临时平台管理员授权清理及本轮现场收尾（2026-10-08）

- 用户回报第 3 步 PC 返回 login.html，随后确认手机两端符合；[现场记录](t16-evidence/2026-10-07-windows-local-acceptance.md)归档平台权限撤销与原商户权限保留。无新截图，未单独复述第 2 步成功文案，不补造实录。
- Windows Docker [只读核对](t16-evidence/local-admin-fixture-verification.txt)：grant=3 REVOKED、授权 1/2 ACTIVE，ADMIN_REVOKE 审计 1 / 操作人和目标 11 / grantId=3；9001 PC 平台会话与小程序管理员会话均 revoked，重登有普通小程序平台会话。A/B 原角色、C 老板 9002 和双方绑定保留。本轮现场与临时授权清理已收尾；bootstrap/首次绑定、错码/过期、解绑重绑、公众号入口及独立阶段结论仍未完成，不安排新增平台开发或重新授权。
- 起点 `d744dfb`，主代理单写，仅同步四份归属记录；11 个未知文件排除，无产品/配置/数据库写入或测试重跑，不修改计划/dashboard、不 push、不增加认证费用，不宣布完整身份切片、T7/M1/M5/GO 或生产通过。

### 后续业务依赖的身份基础定向回归（2026-10-08）

- 用户要求继续必要测试，重点不影响后续业务开发。起点 `de25c93`，复用已有用例，不新增平台功能、不重新授权真实账号。主代理为唯一记录写入者，Windows 执行，无 WSL；业务编码及对象冻结仍未放行。
- [实际回归记录](t16-evidence/windows-business-foundation-2026-10-08.txt)：隔离 loopbase_test / fake 微信 / RANDOM_PORT，Maven 定向 65/65、0 failures/errors/skipped（7 个 IT 类 59 项 + 架构墙 6 项），报告时间晚于本轮启动，两个按方法选择的集合精确匹配。覆盖绑定/登录/冲突/并发、邀请消费、老板/前台权限、商户切换与隔离、过期/登出、撤权后旧会话失效及不复活、解绑后旧会话失效与重绑保留角色。解绑只在测试库执行，不改变两真实微信。
- Node 复跑 t16 页面 18/18、t12 profile 9/9、t7 小程序 S1–S10 + S11 绑定互斥组全通过；涵盖迟到 401、身份切换/退出后的回包、重复点击、隐藏页确认与 timer 失效。现有源码工作树测试，未知 index.js 改动未代提交；本地 harness 不代替真人微信证据。
- 开发九表排序 JSON 摘要前后均 `6ec0d423d4669ead730f6feb4c0e9ab7`，联调库和现有后端未重置，临时授权不恢复。所测范围未发现需要新增身份代码才能开展业务的问题；下一步可围绕手机记录/老板提醒校准最小工作包，不照旧路线编码核销/账本/平台扩展。
- 首次管理员绑定/bootstrap、确认码错码/自然过期及真实解绑重绑保留为未测现场项；公众号真实入口、T7/M1 独立最终结论和 WP0 业务门禁不由自动回归替代。11 个未知文件 SHA256 核对、精确提交本轮三份证据文件；不勾计划/dashboard、不 push，不宣布完整切片、M5/GO 或生产通过。

### 小诊所助理业务需求整理（2026-10-08）

- 用户在本次讨论中逐项确认推荐回馈、Point、预约、自然语言助理和联络记录的口径，最后授权整理业务需求。起点 `e6af089`，本次 Codex 主代理为唯一需求文档写入负责人，Windows 执行，无 WSL。
- 新增[业务需求稿](2026-10-08-business-requirements.md)，并在[业务路线校准](2026-10-07-business-route-calibration.md)追加本次范围补充入口。区分已确认需求、候选规则和未做的验证；保留原始助理定位，避免扩成 CRM、诊疗或资源排班系统。
- 用户明确补充 Point 人工分次兑现记录和本人兑换请求；金额由老板决定，系统只记 Point。预约默认成功，诊所联络并征得患者同意后自行修改；助理不管理接待人数、牙医或床位。表单可录入，情况备注可选，助理提示为自然语言，语音及大型诊所导入留后续。
- 新稿 180 行、3 个本地依据链接核对通过，新稿末尾空白及两份已有记录的差异检查通过；11 个既有未知归属文件 SHA256 前后一致。本轮为主代理整理与静态核对，不是独立规格复审或业务试用。
- 仅三份归属需求/记录文档，无产品代码、接口、配置、数据库变更。未开展真实试用、公众号通知验证或测试重跑，未改计划步骤/dashboard，未提交或推送 Git，不放行业务开发、对象冻结或完整身份阶段验收。

### 来诊流程模板需求补充（2026-10-08）

- 用户在旧业务路线借鉴讨论中纠正来诊安排口径：治疗过程可以参考模板后修改，无需医生每次重新指定下一次时间。主代理沿本轮需求文档写入权，在 Windows 修改[业务需求稿](2026-10-08-business-requirements.md)及[校准入口](2026-10-07-business-route-calibration.md)，本节记录本次补充。
- 需求调整为诊所维护、选用并修改来诊流程模板，助理据此整理下一次建议日期/范围和预计时长；具体预约仍由患者选定后默认成功。模板修改不能静默更改已成立预约，诊所须联络征得同意后改约。模板内容、起算依据及更新影响列为待定，不采用旧文档的示例周期作为已确认医学规则。
- 继续保持患者侧无诊疗细节，助理不分配牙医、床位或控制接待人数。仅三份本轮归属文档，未修改旧路线或原规格，未编写产品代码、接口或数据库，未运行业务测试或真实试用，未提交/推送、发布或放行业务实施。

### 旧业务路线借鉴分析写入需求稿（2026-10-08）

- 用户明确授权将对 `2026-09-06-business-path-to-gate-one.md` 的分析更新到[同一业务需求稿](2026-10-08-business-requirements.md)。主代理为本轮文档唯一写入负责人，Windows 执行，无 WSL；修改需求稿及校准、进度两个入口记录，不接手既有未知改动。
- 补充来源与纠正经过、保存回显与歧义澄清、准确计算与有依据解读、整理失败及信息不完整的表达要求。简报内容借鉴五栏的组织逻辑，追问、联系起草、定期回顾明确列为候选，不当作已批准任务。
- 保留可修改来诊模板和用户已确认的预约、Point 口径，列出旧路线各项取舍；原五栏契约、阶段安排及“对话次数”等验收指标须后续定向校准，未在本轮替换。补充业务验证方法，所有演练、试用与通知核验仍未执行。
- 更新后的需求稿 235 行、4 个本地依据链接核对通过；候选标记、模板复用、默认预约和原验收未替换的文字检查通过，三份文档空白/差异检查通过，11 个既有未知归属文件 SHA256 与本轮整理前一致。仅为主代理静态核对，非独立复审。
- 仅需求文档更新，无产品代码、接口、数据库或原规格变更，旧路线保留原文；不改计划步骤/dashboard，不提交、推送或发布，不放行业务编码、对象冻结或完整身份阶段验收。

### 业务需求再次复审意见接受与补充（2026-10-08）

- 用户接受主代理对当前需求稿的再次只读复审意见；本轮接续为需求文档唯一写入负责人，更新[需求稿](2026-10-08-business-requirements.md)及[校准记录](2026-10-07-business-route-calibration.md)，不作为独立规格复审通过。
- 补齐奖励与被推荐人、本次处理事项及推荐人的关联；兑现记录同步申请数量与待办，部分兑现保留余量、结束申请不冒充已兑现，现场直接兑现由老板确认关联；来诊模板由人确认实际到诊及安排进度后按诊所认可规则推进。相关正文、待确认事项和建议演练同步更新，统计名称明确为已登记人数。
- 预约确认、改约通知和到诊前提醒仅列待确认。奖励多次处理的区分、申请占用及取消/拒绝权限、模板起算、通知首期范围等细节继续保留待定，不擅自恢复自动奖励、消费流水、诊疗或排班管理。
- 需求稿 252 行、4 个本地依据链接核对通过；奖励关联、部分兑现余量、现场关联、人工进度、通知待定和统计名称检查通过，正文与待确认清单中的旧冲突表述已移除。需求稿行尾空白及两份记录差异检查通过，11 个既有未知归属文件 SHA256 前后一致；仅为主代理文档静态核对，非业务演练或独立验收。
- 仅三份本轮归属文档；未编写产品代码、接口或数据库，未开展业务演练、真实试用或公众号能力验证，不改原规格、计划步骤/dashboard，不提交、推送或放行业务实施。

### 开发前逐项确认：单笔未处理兑换申请（2026-10-08）

- 用户明确同一人同时仅一笔未处理申请，第二次前可先取消前一次。主代理接续为需求文档唯一写入者，更新[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节，保持部分兑现及历史记录的既有规则。
- 用户可取消自己申请的未兑现部分；部分兑现且有余量的申请仍算未处理，取消不改变已兑现数量或扣减余额，结束后可重新申请。正文、待确认清单和建议演练同步；申请占用及老板代为取消/拒绝权限仍待讨论。
- 本轮仅文档同步，建议演练未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：申请 Point 不冻结与患者侧展示（2026-10-08）

- 用户确认单笔未处理申请下，Point 只标记申请中，不预留、冻结或提前扣减，实际兑现后才扣减。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节，不接手产品开发。
- 明确剩余总数包含申请中的 Point；100 中申请 60、兑现 30 后为 70 中申请 30，取消余量不改变余额。正文、待确认清单及建议演练同步，移除申请占用尚未确认的现行表述，老板代为取消/拒绝及改数量仍待讨论。
- 本轮仅文档更新，业务演练与真实送达验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：老板取消申请未兑现部分（2026-10-08）

- 用户确认老板可在沟通后取消尚未兑现部分；主代理仅更新[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节，不接手产品开发。
- 明确取消不撤销真实兑现或应给奖励，不增加兑现数、不扣余额，结束申请后允许重新申请；保存取消操作人与时间。正文、待确认清单及建议演练同步，老板不继续处理时沿用取消，不扩成独立审批流程；申请改数量仍待讨论。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：改申请数量统一取消后重新申请（2026-10-08）

- 用户确认修改申请数量统一取消后重新申请。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节，不接手产品开发。
- 不直接修改原申请；部分兑现时只取消未兑现余量，之后由用户提交新数量，保留原申请、取消经过与已兑现记录。将该规则从待裁定改为操作待验证，并补充建议演练；Point 是否允许小数等其他事项尚未确定。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：Point 只接受整数（2026-10-08）

- 用户明确 Point 不接受小数。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节，不接手产品开发。
- 奖励登记、申请和实际兑现使用整数，余额按整数展示；小数输入提示修改，不自行取整，不引入金额换算。正文、待确认清单及建议演练同步，Point 小数许可不再待定，其他未裁定事项保留。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：推荐人数不重复计算（2026-10-08）

- 用户确认直接、二级推荐人数按不同患者计数，重复来诊或消费不增加人数；消费后的推荐回馈由老板登记的 Point 体现。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 正文、统计口径、待确认清单及建议演练同步，去重口径不再待定；推荐关系补录、纠正及期间变化的归属仍待确认。不新增消费流水、自动奖励或 Point 金额换算。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：每位患者只记录一位直接推荐人（2026-10-08）

- 用户确认每位患者只记录一位直接推荐人。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 多人介绍由诊所确认其中一位，二级依据该人的已登记关系带出，不自行挑选或覆盖旧关系；未获知推荐人不阻止保存患者资料。正文、待确认清单和建议演练同步，纠正关系对历史 Point 及统计的影响仍待讨论。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：推荐人纠正后的奖励另行发放（2026-10-08）

- 用户明确推荐人纠正为王五后，本例给王五重新发放 30 Point，张三原 30 是否扣减由老板另行处理。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 新推荐人的奖励由老板另行登记，不自动转移、覆盖或扣减原奖励；保留关系纠正与奖励处理经过，30 不作为统一数量，改关系不自动发放。正文、待确认清单及建议演练同步，纠正对人数统计的影响及原奖励已兑现/余额不足的具体处理仍待讨论。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：推荐人数按纠正后关系更新（2026-10-08）

- 用户确认推荐关系纠正后，直接及受影响的二级人数按新关系更新，修改经过保留。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 明确张三推荐李四纠正为王五后，张三人数减 1、王五加 1，受影响二级人数相应更新，不自动改变历史 Point。正文、统计口径、待确认清单及建议演练同步；补录及期间变化日期归属、原奖励余额不足等事项继续待确认。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：Point 不允许负余额（2026-10-08）

- 用户接受余额最低为 0，余额不足时提示并拒绝保存整笔超额扣减，由老板另行处理，不产生负数或自动截断。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 正文、待确认清单及建议演练同步，保留原奖励及真实兑现经过；兑现也不得产生负余额。补充余额为 0/10 时扣减 30 的建议案例，均不得变更原记录；实际演练未执行。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：来诊模板按实际完成日期起算（2026-10-08）

- 用户确认下一次建议时间从诊所确认本次安排步骤实际完成的日期计算。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 正文、待确认清单及建议演练同步：记录实际完成日，不用原预约或补记日期替代，按患者模板整理下一次建议，诊所可个别修改；未完成不自动推进，已成立预约不因建议更新而静默改变。公共模板更新影响等事项仍待确认。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：公共模板更新不影响已有患者安排（2026-10-08）

- 用户确认公共模板更新不自动改变已有患者安排。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 更新只影响之后新选用安排，已有患者保留步骤、间隔、时长及未预约建议，需要时由诊所单独调整；个人调整不影响其他患者或公共模板，已有预约仍须沟通后修改。正文、待确认清单及建议演练同步，模板具体内容及预约取消等事项继续待确认。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：患者和诊所均可取消预约（2026-10-08）

- 用户明确患者和诊所都可取消，改约仍由诊所操作；此前“取消仅诊所操作”的建议未采纳。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 患者取消自己的预约，双方看到已取消并保留原时间及取消经过；当天安排区分有效与已取消项，取消不产生到诊或完成事实，不推进模板或自动新建预约。患者不能直接改现有预约时间，诊所改约仍沟通征得同意；正文、待确认清单和建议演练同步。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：按来诊计划分别保留预约（2026-10-08）

- 用户说明患者可查看未来计划，其他治疗可有多个预约；按每个来诊计划一笔有效待来诊预约，不按患者统一限一笔。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节，上一条患者统一限一笔仅为未采纳建议。
- 患者可有多份轻量来诊计划，各自进度、预约和未来安排区分，取消或完成一项不改变另一项，不增加诊疗内容。正文、患者展示、待确认清单及建议演练同步；尚未落实的未来日期展示方式仍待确认。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：未来计划显示预计日期、尚未预约（2026-10-08）

- 用户接受“预计日期，尚未预约”的未来计划展示。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 有患者模板和明确起点时估算，依据不足显示日期待安排；预计安排随对应实际进度更新，不能当作实际完成事实或已经成立预约，不静默移动已预约时间。正文、待确认清单及建议演练同步，患者选时和通知等事项继续待确认。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：患者可选择不同于预计日期的时间（2026-10-08）

- 用户允许患者在诊所开放日期、时段内另选预约时间，预计日期仅参考，选定后仍默认成功，需要调整时由诊所联系协商。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 正文、待确认清单及建议演练同步，不增加模板日期强制限制或预约审批，不由助理判断诊疗是否合适；开放时间设置及具体选时操作仍待确认。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：诊所设置开放日期和时段（2026-10-08）

- 用户接受诊所设置每周开放日期、每天时段及个别停诊日期。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 患者在开放范围选新预约，范围更新不自动取消或移动已有预约，诊所判断影响并联系处理；不引入人数、牙医或床位容量。正文、待确认清单及建议演练同步，具体时段由诊所填写、操作仍需验证，通知等事项继续待确认。
- 本轮仅文档更新，业务演练与真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：预约三种结果通知纳入业务首期（2026-10-08）

- 用户接受预约成功、改约、取消三种结果通知均纳入本轮业务首期。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 保存事实后通知对应患者，能辨认具体预约，成功/改约显示最终日期时间，取消明确状态；改约先沟通确认。失败保留事实、诊所知道需另行联系，真实渠道及接收送达能力仍需验证；到诊前提醒及时间仍待确认。正文、待确认清单与建议验证同步。
- 本轮仅文档更新，业务演练、真实试用及消息发送验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：预约提前 24 小时提醒一次（2026-10-08）

- 用户接受每笔有效预约提前 24 小时提醒一次，取消停止提醒、改约按新时间。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 正文、待确认清单和建议验证同步：发送前核对有效预约及时间，取消/改约作废旧待发提醒，未预约计划与已到诊不提醒；不足 24 小时不补发过期提醒，相应结果通知照常。实际渠道、接收及送达能力仍需核验，失败不撤销事实、诊所知道需另行联系。
- 本轮仅文档更新，业务演练、真实试用及消息发送验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：患者登记姓名与手机号必填（2026-10-08）

- 用户确认姓名、手机号必填，推荐人、情况备注可选；没有手机号时先取得再保存。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 正文、范围、待确认清单及建议验证同步：缺少姓名或手机号提示补充且不保存，推荐人或备注为空可保存；手机号用于联系及对应消费者，微信账户关联、公众号关注和接收条件另外完成。本人资料关联流程仍待确认，不凭填写手机号展示他人信息，不新增短信前置。同步修正第 10 节预约通知及提醒仍待确认的旧概述。
- 本轮仅文档更新，业务演练、真实试用及消息发送验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：患者授权手机号后自行关联资料（2026-10-08）

- 用户明确患者在公众号或小程序授权提供本人手机号即表示同意，诊所不进行首次关联确认。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 正文、通用原则、待验证清单及建议验证同步：系统按手机号关联本诊所已有资料，无须诊所逐人确认；关联后仅访问和操作本人信息。普通手填手机号不代替授权，不新增短信前置。实际授权入口、关联方式、未匹配或匹配不明确的处理及消息接收条件仍需细化、核验，未将业务目标写成已实现能力。
- 本轮仅文档更新，业务演练、真实试用及微信授权、消息发送验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：诊所标记未到诊后可重新预约（2026-10-09）

- 用户接受未到诊由诊所标记，结束这笔预约，来诊计划不推进，患者可重新预约。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节，需求稿标注最近更新日期。
- 正文、职责边界、待验证清单及建议验证同步：保留原预约及标记操作人、时间，不因时间已过自动判定；重新预约形成新记录，步骤及完成日期不变，不自动创建预约或影响其他计划。具体进度录入操作仍需细化、验证。
- 本轮仅文档更新，业务演练及真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：老板补加或扣减 Point 并记录原因（2026-10-09）

- 用户明确需要老板操作补加、扣减 Point 并记录原因，由老板处理。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 正文、待验证清单及建议验证同步：原因必填、数量为整数，新增调整记录，保留原奖励及关联经过、操作人和时间、前后余额；不把调整记成兑现。超额扣减整笔不保存，余额不为负、不自动截断。奖励数量纠正方式已确认，重复保存、实际兑现误录纠正和调整与待办的一致性仍需细化、验证。
- 本轮仅文档更新，业务演练及真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：历史推荐补录及期间统计日期（2026-10-09）

- 用户接受旧推荐关系补录计累计、已知实际推荐日期按该日期计期间新增、未知标“历史补录”。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 推荐关系、统计说明、待验证清单及建议验证同步：补录日不代替实际推荐日，未知日期只计累计并说明期间统计缺口；后补日期不再次增加累计，纠正旧关系不算纠正当天的新推荐。去重、按纠正后的关系更新人数及不自动修改历史 Point 的规则保留。
- 本轮仅文档更新，业务演练及真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：两人登记业务资料，老板操作 Point（2026-10-09）

- 用户接受老板和另一名牙医均可登记患者、推荐关系、联系情况及来诊安排，Point 发放、补加、扣减及兑现记录由老板操作。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 分工、现场兑现记录表述、待验证清单及建议验证同步：保留实际操作人，另一名牙医和患者不能执行老板专属 Point 操作；患者本人查看、申请和预约范围保留。实际权限落实仍需验证，不新增人员、复杂审批或重定义既有身份规格。
- 本轮仅文档更新，业务演练及真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：使用系统后 Excel 停止记录（2026-10-09）

- 用户明确使用系统以后 Excel 不再进行记录。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 经营现状、通用原则、待确认清单及建议验证同步：本轮日常业务在系统记录并以此为准，Excel 保留作历史参考、不再继续记录；历史资料进入系统的范围及补录方式仍待确认，不要求双写、自动同步或收银和诊疗数据导入。
- 本轮仅文档更新，业务演练、真实试用及数据迁移未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：首期旧资料按需要手工补录（2026-10-09）

- 用户接受首期按需要手工补录，优先正在来诊、已有预约或需要联络的患者，其余历史资料用到时再补录，不要求一次搬完。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 通用原则、资料登记、待验证清单及建议验证同步：补录沿用必填项、操作分工及历史推荐日期口径，未补录部分查阅原 Excel，系统未找到不等于原诊所无记录。Excel 停止继续记录的规则保留，不新增批量导入、自动同步或全量迁移前置。
- 本轮仅文档更新，业务演练、真实试用及实际补录未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：患者无已有资料时可自行登记（2026-10-09）

- 用户明确允许患者补充姓名、自行建立资料。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 通用原则、分工、资料登记、待验证清单及建议验证同步：授权本人手机号后无对应资料时补充必填姓名，沿用授权手机号，保存后进入本人页面，无须诊所审核；已有资料继续关联，不重复新建。自行登记不等于消费，不自动产生推荐关系、奖励、计划或预约，无计划预约方式仍待另行确认。
- 本轮仅文档更新，业务演练、真实试用及微信授权、关联、自行登记验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：单次来诊可直接预约，不强制周期计划（2026-10-09）

- 用户再次确认患者可自行登记，并明确并非所有患者都需要周期，洗牙等可只来一次。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 患者入口、预约、关联规则、范围、待验证清单及建议验证同步：单次来诊无须计划或模板可直接选时预约，默认成功；后续多次来诊时才由诊所建计划。原每计划一笔待来诊预约的口径保留，单次预约可不关联计划，沿用通知、提醒、取消、改约及未到诊规则，不自动生成周期或记录诊疗细节。
- 本轮仅文档更新，业务演练、真实试用及实际患者入口、消息验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：老板更正误录的实际兑现数量（2026-10-09）

- 用户接受实际兑现数量误录时，由老板填原因更正，保留原记录，同时修正余额及关联申请已兑现、待处理数量。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 正文、待验证清单及建议验证同步：保留前后数量、原因、操作人和时间，按核对后的实际数量修正余额及申请，不改原申请数量，不把余额增加记成新奖励或重复兑现；无关联申请不新建申请。整数及非负余额规则保留，更正失败整笔不保存。已结束申请的状态处理仍需确认，不自行形成第二笔未处理申请。
- 本轮仅文档更新，业务演练及真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：已结束申请更正后不重开（2026-10-09）

- 用户接受已结束申请更正后仍结束，显示实际兑现数，余额正常修正；需要继续兑换由患者重新申请，仍一笔未处理申请。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 正文、待验证清单及建议验证同步：已结束申请待处理为 0，不恢复待办，保留结束和更正经过，不继续把误录数量描述为全部真实兑现；已有新申请不被改变或形成第二笔。未结束申请同步修正待处理数量，非负余额及失败整笔不保存的规则保留。
- 本轮仅文档更新，业务演练及真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：明确下次联系日期后到期提醒老板（2026-10-09）

- 用户接受记录明确下次联系日期时到期提醒老板，没有日期不自动设置周期。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 联系记录、简报说明、待确认清单及建议验证同步：日期可选，到期当天在老板简报中自然提醒，并能找到对应人员、原记录及日期；未到日期不作为到期提醒，日期或对象不明确先澄清，不自动给患者发消息或生成已联系事实。未处理延续、结束及改日期仍待确认。
- 本轮仅文档更新，业务演练、真实试用及实际提醒未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：联系提醒持续、处理结束及改日期（2026-10-09）

- 用户接受未处理联系事项在后续老板简报继续提醒，标记已处理后结束、备注可选；暂不联系时改日期，按新日期提醒。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 简报说明、具体流程、待验证清单及建议验证同步：旧约定按原日期表达，处理后结束本次待办，改日期后旧日期不再作为当前到期事项；保留操作人、时间及日期经过。提醒出现和标记已处理都不自动生成实际联系事实，没有新明确日期不设置周期。
- 本轮仅文档更新，业务演练、真实试用及实际提醒未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：本期不提供对话，简报只读（2026-10-09）

- 用户明确本期不需要对话、简报只读。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 通用原则、简报、范围、旧路线取舍、待验证清单及建议验证同步：本期表单录入，没有对话录入和追问；只读简报保留自然语言表达及依据查看，业务处理进入对应记录操作，不直接编辑简报。追问明确排除，起草及定期回顾仍未纳入已确认的首期范围。修正“表单和对话均可录入”的旧表述，不以对话次数验证本期价值或替换原批准验收。
- 本轮仅文档更新，业务演练及真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：简报及 Point 查看权限由老板设置（2026-10-09）

- 用户明确另一名牙医能否查看只读简报及患者 Point 记录，由老板设置。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 分工、待验证清单及建议验证同步：允许查看或关闭后的内容、依据查看均按老板设置，另一名牙医不能自行开启；查看权限不开放老板专属的 Point 操作，患者查看本人信息的范围保留。不扩展通用权限平台或改变既有身份规格，实际权限控制仍需验证。
- 本轮仅文档更新，业务演练及真实试用未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：旧奖励不要求全部补录（2026-10-09）

- 用户接受老板核对历史未兑现奖励后决定补录多少 Point，不要求全部旧奖励或已经兑现的旧奖励逐笔补录。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 奖励登记、统计覆盖说明、待验证清单及建议验证同步：采用已有补加操作，原因注明历史未兑现奖励，保留核对说明及已知来源，计入当前余额，后续按既定申请、兑现规则处理；不自动换算金额，不产生新推荐或旧兑现事实，统计仅覆盖已登记信息，不将缺失旧兑现记录当成从未兑现。
- 本轮仅文档更新，业务演练、真实试用及实际历史补录未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：兑换申请通过铃铛待办、简报和公众号提醒老板（2026-10-09）

- 用户明确小程序主界面右上角铃铛作为待办入口，兑换申请除简报提示还需公众号通知老板。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 申请、通知、简报说明、范围、待验证清单及建议验证同步：申请保存后铃铛待办、简报及公众号消息对应同一笔，阅读不兑现、不取消、不扣减；待办及简报按最新状态和余量展示，旧通知进入后看最新记录。保存失败不通知，重复提交不形成第二笔申请或重复新申请通知；公众号失败保留申请和小程序提示。
- 本轮仅文档更新，业务演练、真实试用及实际老板账户关联、消息发送验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：兑换申请处理结果及时通知患者（2026-10-09）

- 用户确认老板记录部分兑现、全部兑现或取消申请后及时公众号通知患者。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 处理保存后通知对应患者，说明申请、本次实际兑现数量、余量或结束状态，取消不记成兑现或退还；保存失败不报处理成功，重复保存不重复扣减或通知，发送失败保留处理事实和余额、申请状态，旧通知进入后查看最新记录。
- 本轮仅文档更新，业务演练及实际患者账户关联、接收条件、消息送达验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：积分变动及时通知患者（2026-10-09）

- 用户确认积分变动要通知患者。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 变动保存后及时公众号通知类型、数量及最新余额，补加扣减和更正说明原因；覆盖历史补加及无申请现场兑现。实际兑现与对应申请结果合并一条通知，更正不冒充新奖励或再次兑现；失败、重复保存及旧通知按事实和最新记录处理。
- 本轮仅文档更新，业务演练及实际公众号发送验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：余额不足时保留原兑换申请（2026-10-09）

- 用户接受余额低于申请余量时保留原申请、提示不足，由老板沟通后取消余量、患者重新申请。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 余额和申请余量分别展示，未结束申请仍占唯一一笔，不自动缩减、取消或虚记兑现；通知说明不足，超额兑现整笔拒绝。取消不改变余额或此前真实兑现，原处理经过保留。
- 本轮仅文档更新，业务演练及真实通知验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：本期不考虑多人共用手机号（2026-10-09）

- 用户明确本期不考虑多人共用号码。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 同一诊所手机号唯一对应一位患者，重复录入引导使用已有资料、不重复建档；诊所录入姓名不一致时提示核对、不自动覆盖。患者授权关联无须新增诊所确认，不扩展家庭成员，不改变既有跨诊所身份规则。
- 本轮仅文档更新，业务演练、实际资料关联及防重验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：消费驱动的多笔奖励（2026-10-09）

- 用户确认奖励由消费驱动、可以有多笔，消费数据不进入系统。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 老板核对消费后明确新增奖励，数量由老板决定，保留独立记录及来源、可选说明，查找时看历史；同一次保存防止重复记录、余额增加及通知，不自动认定另一笔重复或覆盖旧记录。系统不判断新消费、不自动奖励，登记时间不代替消费日期，奖励次数不增加推荐人数。
- 本轮仅文档更新，业务演练及登记、防重操作验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：患者奖励信息不展示第三方姓名（2026-10-09）

- 用户要求患者奖励展示不提人名、消费金额等，只看奖励数字及事项。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 患者明细及公众号通知只提供本人奖励事项、Point、余额和相关状态，来源关联、完整原因内部按权限保留；患者侧不展示第三方姓名、手机号、推荐链等，内部原因及备注不直接复制对外，详情、跳转及依据入口遵守同一限制。未采用此前提出的来源姓名展示方案。
- 本轮仅文档更新，实际患者访问、信息范围及通知验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：患者端二级奖励采用自然说法（2026-10-09）

- 用户要求二级奖励使用能看懂的说法。本轮患者端一级采用“推荐奖励”，二级采用“推荐带来的额外奖励”。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节。
- 明细及公众号通知名称一致，只显示实际 Point、余额等本人信息，继续不透露具体来源姓名、推荐链和消费金额；诊所内部原层级、来源核对和统计规则保留，发放由老板基于消费决定。
- 本轮仅文档更新，文字理解、实际展示及通知验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 开发前逐项确认：先试用两周，再评估需求（2026-10-09）

- 用户接受具备试用条件后观察两周，试用后再看需求。主代理仅同步[需求稿](2026-10-08-business-requirements.md)、[校准记录](2026-10-07-business-route-calibration.md)及本节，本轮逐项确认先收束。
- 试用重点为推荐遗漏、奖励登记处理是否及时、预约提醒是否有帮助、录入是否方便，保留具体问题和反馈后评估需求，不自行设量化成功门槛，不替换原已批准验收口径。
- 本轮仅文档更新，两周试用未开始、真实业务验证未执行；无产品代码、接口、数据库、原规格或阶段状态变更，不提交、推送或发布。

### 需求确认后进入一期设计（2026-10-09）

- 用户追问现在是否进行设计和开发，本轮由逐项需求讨论转入一期设计；两周试用在可用版本具备条件之后开展。起点 `main` / `e6af089`，当前 Codex 对话为设计及记录文档写入者。
- 已读取协作规划、已批准规格相关条款、旧 WP 路线、最近业务需求及身份基础证据，核查实际身份/会话代码、迁移和小程序工作台。现有业务工作台仍占位；MEMBER 枚举不代表患者小程序入口已交付，旧入口/阶段规则需定向校准。
- 新增[一期业务与页面设计初稿](2026-10-09-business-design.md)：日常操作、页面职责、业务信息及关联、Point/申请/预约/通知边界、患者权限与隐私、旧 WP0–WP7 校准点和首条可交付路径。校准文件追加入口，本轮不改原规格、总计划、checkbox 或 dashboard。
- 设计初稿不是独立复审或实施放行；开发和复审尚未派发，执行模型未指定。未新增接口、数据库或产品代码，未重跑测试、验证真实公众号送达、提交或推送。

### 最终使用者 UI/UX 与界面业务推演（2026-10-09）

- 用户明确先做最终使用者 UI/UX，通过界面推演业务流；当前对话继续负责这一轮原型及记录写入，不派发生产实施。
- 新增[可点击手机界面原型](../miniapp/pages/workbench/business-flow.prototype.html)、[推演记录](2026-10-09-ui-flow-walkthrough.md)与患者端审阅截图；更新设计稿当前顺序。原型文件未注册到小程序路由，全部演示数据在内存中保存，刷新重置，不发送真实通知。
- 已点按四条演示流程，实际填写登记、个人安排、奖励、兑换申请及实际兑现表单；修复保存误清输入及相关返回/预约描述问题。脚本语法和最小业务断言通过，检查已显示 Point 页面在 390/320 像素视口无横向溢出；默认牙医看不到 Point/简报，模拟通知失败保留记录。证据与尚未覆盖页面详见推演记录。
- 这是第一版设计原型，尚无使用者反馈、独立复审或全需求覆盖；首次授权、完整模板管理、长期统计、真实微信与真机仍未验证。不改变原规格、总计划、checkbox、dashboard 或阶段 GO；未改生产接口/数据库/业务页面，未提交、推送或发布。

### UI/UX 按使用者感受调整首页与信息分区（2026-10-09）

- 用户强调讨论的是设计是否合理，并确认主要信息放首页、较多信息采用 tab 等分隔。当前对话为原型与相关记录写入负责人，本轮只调整已有原型的信息层次。
- 老板首页突出关注事项与兑换待办，当天来诊/联系提醒分区；患者首页先显示下一次来诊，再显示 Point 摘要；患者详情使用概览/来诊/推荐/Point，患者 Point 及来诊历史分别分区。固定手机框顶部与主要导航，历史按需展开，权限在各分区一致。
- 四条演示、实际奖励录入后返回相关分区、tab 键盘切换、另一名牙医默认权限，以及 390/320 像素资料概览检查通过；最小自检验证分区不改变记录与患者隐私。截图、自检和范围见[推演记录 v0.2](2026-10-09-ui-flow-walkthrough.md)。
- 设计尚待诊所实际反馈，前轮复审问题未全部修复，不能声称独立复审通过或真实微信验收。未接生产页面、接口、数据库或实际消息；不改变原规格、总计划或阶段状态，未提交、推送或发布。

### UI/UX 区块视觉分组与留白（2026-10-09）

- 用户反馈页面信息堆积、区块缺少间隔；当前对话继续为原型与设计记录写入负责人。仅调整原型样式、首页分组及阅读顺序，同步设计稿和[推演记录 v0.3](2026-10-09-ui-flow-walkthrough.md)。
- 浅灰内容底色、独立白色卡片、区块留白和标题层次；Tab 用下划线区别于操作按钮。老板当天安排置于常用操作前，患者来诊与奖励分组，资料/表单/历史及外围推演面板沿用一致区分。
- 实际查看老板待办首页与资料、另一名牙医默认首页和患者预约首页；检查 390 像素患者首页及 320 像素老板首页、查找/登记表单无横向溢出。现有信息分区自检通过，业务计算脚本内容一致；未重跑全部业务流程或真机验证，尚待用户反馈。
- 未修改生产页面、接口、数据库、原规格、总计划、checkbox 或阶段状态；未提交、推送或发布。未知归属改动保留。

### 一期 UI/UX 缺页与关键状态补齐（2026-10-09）

- 用户明确授权“补齐 UI/UX”，当前对话为原型与设计记录唯一写入负责人；范围为上一轮指出的经营统计、首次进入、安排维护及兑换/通知结果。继续沿用既有视觉方向，不扩展 CRM、诊疗、收银、资源分配或对话。
- 原型 v0.4 补齐老板经营三分区及来源依据、患者授权匹配和补姓名、公共模板及个人安排编辑、开放范围、现场兑现默认关联、两端申请历史、通知结果与人工联系、旧通知打开最新记录、取消预约确认。多计划仅展开当前步骤，完整步骤和经过按需查看；补录入口沿用登记表单。
- 七条引导全部完成；实填授权、预约/取消、模板、个人修改、关联兑现、历史回看、通知联系、统计筛选和停诊表单。既有四条数量保持原结果；两条计划流程在折叠调整后再次检查。原分区自检及新增最小设计补齐自检通过，320/390 像素新增页面无横向溢出；具体结果、截图及范围见[推演记录 v0.4](2026-10-09-ui-flow-walkthrough.md)。
- [一期设计稿](2026-10-09-business-design.md)调整为 UI/UX 收尾稿，约定的缺页与关键状态可进入最终设计复审；尚未取得独立复审或诊所使用反馈。真实授权/送达/24 小时任务、生产持久化/权限/审计、DevTools/真机留到实施验收。
- 未触及生产小程序页面/路由、接口、数据库、原规格、总计划或阶段状态；未提交、推送、发布。既有未知归属改动保留，原型仍只用内存及虚构资料。

### UI/UX 收尾稿的需求覆盖复核与文档修订（2026-10-09）

- 用户转交纯文档评审；当前对话在既有设计写入范围内，对照需求基线、当前 v0.4 设计及原型定向核验，只修订设计稿、推演记录及本进度记录。需求基线、原型和未知归属改动保持原样。
- 统一有对应申请时必须确认关联的条件，补简报关注建议、覆盖范围、整理等待/降级、情况摘要落点；明确单次预约不新增全患者单笔限制、历史入口、取消操作人时间、同号异名核对及奖励预带关系。期间统计、两端申请历史及奖励预带关系已在 v0.4 存在，未误列为新缺页。
- [逐项处理及证据边界](2026-10-09-ui-flow-walkthrough.md)区分文档修订与实际界面：简报、摘要、冲突提示和兑现核对表达仍待同步原型，故不宣布最终设计冻结。原型只提供演示日期，完整审计时间及持久化留待实施验证。
- 本轮仅作文本核对，未重跑原型自检或浏览器流程，未测试后端、微信或真机；未修改生产代码、规格、总计划、checkbox 或 dashboard，未提交、推送或发布。

### 原型 v0.5 同步设计补充与定向流程 review（2026-10-09）

- 用户明确继续同步原型并 review 流程，当前对话继续为原型与记录唯一写入负责人。只修改独立 HTML、两份已有自检、设计稿、推演记录及本记录，不改需求基线、生产代码、原规格、总计划或阶段状态。
- 同步简报关注建议和范围说明、情况摘要与原话、整理等待/暂不可用、同号异名直达核对、现场兑现关联条件及保存前结果核对；返回保留输入，不新增普通登记审批。整理为规则与原话演示，没有接入真实智能能力。
- 七条引导均完成，老板/牙医/患者实填受影响表单，核对错误、返回、保存前后数量、申请结束历史及消息预览；允许患者多笔单次预约。新增关联反例修改前失败、修改后通过，两份既有自检通过，320/390 像素相关页面无横向溢出；具体结果见[推演记录 v0.5](2026-10-09-ui-flow-walkthrough.md)。
- 定向 review 同时修复预约笔数误写患者人数、初始情况原话修改后缺失的问题。作者复核完成，可交独立设计复审和诊所反馈，未自称独立通过；真实微信、提醒调度、智能整理、持久化/并发及完整审计时间、真机仍未验证。
- 未提交、推送或发布，未知归属改动保留；最终浏览器恢复老板首页，原型刷新仍重置演示数据。

### 设计稿 G1–G5、S1 评审意见落实（2026-10-09）

- 用户确认落实本轮评估意见，当前对话继续负责设计文档写入；只修改设计稿及本记录，需求基线、原型、测试、生产代码和未知归属改动保持原样。
- [设计稿](2026-10-09-business-design.md)第 4 节统一人工登记的操作人、登记时间、原始依据及修改经过，区分登记时间、实际推荐日期和步骤完成日期，并明确不同计划的进度及预计日期互不推进或覆盖（G4/G5）。第 5.2 节集中明确开放范围变更不自动取消或移动原预约（G1）。
- 第 5.3 节明确铃铛、简报、老板公众号提示同一份申请，阅读不扣余额、不接受或结束业务待办，当前提示随实际处理结果更新、旧通知打开最新记录（G2）。第 6 节补自行登记只建基本资料、不自动产生推荐关系、奖励、计划或预约，以及预约须另行选时提交的契约边界（G3）。
- 第 8 节引用需求第 9 节作为逐项验证清单、第 10 节作为场景参考；实施交接沿用进度主记录追踪需求事项、对应任务、证据与未验证项。业务/接口、页面、真实微信、诊所内容认可及试用效果分别留证，不把未裁定候选当成批准任务（S1）。本轮没有新建实施计划或将既有模拟证据写成正式验收通过。
- 完成文本及改动范围核对；本轮未重跑原型、浏览器、后端或真实微信测试，未提交、推送、发布，未修改原规格、总计划、checkbox 或 dashboard。


### 原型 v0.6：G1–G5/S1 本地定向验收通过（2026-10-09）

- 用户明确要求改原型和重跑测试，以验收通过为目标；当前对话继续为原型及记录唯一写入负责人。本轮授权范围只含独立原型、两份既有自检、设计/推演/本进度和验收证据。
- 新登记保留演示操作人、秒级演示时间及原始依据，推荐实际日期与完成日期分开；资料/预约/申请依据折叠查看，初始资料缺失不补造。申请简报/铃铛/消息同一 ID，阅读不处理；自行登记基本资料边界明确，完成表单说明只更新当前计划。
- 新审计反例在修改前因缺少创建操作人失败，修改后通过；两份最终自检 PASS。七条引导重新走完，老板/另一名牙医/患者实际填表核对开放变更保留预约、限制新预约、同意改约、同源阅读、部分兑现/返回/取消及旧消息最新状态、授权取消/空姓名/自行登记、历史登记依据/奖励隐私、多计划独立和未来完成日拒绝。
- 320/390 像素相关页面无横向溢出，浏览器错误日志为空。G1–G5/S1 本地原型定向验收通过，完整结果及需求第 9 节的 21 项追踪见[推演记录 v0.6](2026-10-09-ui-flow-walkthrough.md)；真实实施、微信、诊所内容认可及试用缺口逐项保留。
- 作者本地验收不等于独立复审或生产通过；真实微信/24h 调度/可信身份/持久化并发与完整审计/DevTools真机/诊所反馈仍待后续。演示数据刷新即重置，最终浏览器恢复老板首页。未改原规格、总计划、checkbox/dashboard 或未知归属改动，未提交、推送、发布。


### 小诊所一期规格和实施路线校准（2026-10-09）

- 用户指派“校准规格和实施计划”。当前 Codex 对话为唯一文档写入负责人；起始提交 `e6af089`。先读 AGENTS/协作规则、现有规格/旧路线、当前需求/设计/原型验收及身份源码；既存未提交改动保留，不接手产品代码、数据库或部署。
- [一期补充契约 v0.1](../docs/superpowers/specs/2026-10-09-dental-business-contract.md)集中列明表单代替对话、MEMBER 患者小程序、老板人工 Point 授权、通知首期、只读简报及模板等差异，给出数据/来源、权限、绑定/会话、幂等、账户/申请/兑现、预约版本、通知失败/整理状态的实施契约。身份 v19.1/内核 v19 的既有正文保留，仅校准首部状态并链接本期差异；新增差异仍待独立复审。
- 明确实际源码接缝：`locateOrCreateByPhone`、`materializeActive`、`switchTenant`、`AuthTokenFilter`、MINIAPP 凭证置换，当前商户选择拒绝 MEMBER、当前 Flyway V1–V3；个人计划/兑换申请/跨对象约束尚无生产实现。患者资料与当前手机号分开、换号按原身份流程；有业务资料的合并保护和会员解除接缝列入独立复审，不静默修改已批准生命周期。业务资料不是实际消费证明。
- [既有 WP0–WP7 路线 C1–C5](../docs/superpowers/plans/2026-09-06-business-path-to-gate-one.md)保留历史正文并明确本期不执行旧 T0–T25，提供15项任务、显式依赖、可操作交付、验收与外部条件；需求第9节21项逐项落 Task。第一条流展开[WP2.1/WP3.1 子计划](../docs/superpowers/plans/2026-10-09-dental-first-flow.md)，包含允许改动、事务/接口、有效失败与并发反例、页面所有权、测试/交接要求；未展开全部后续空表或几千行代码计划。
- 使用领域建模技能，新增根 `CONTEXT.md` 仅记录业务词汇，无技术实现、ADR或新规则；同步现有业务设计与校准附件的最新入口。不更改需求基线、原型、身份切片计划、协作规则、任何旧步骤勾选或 dashboard。
- 完成文档结构、链接、任务依赖/循环、21项映射、历史正文保留和实际改动范围校验；本轮只读源码定位，没有后端/数据库、浏览器、微信或真机测试，不引用原型 PASS 当新接口通过。
- 当前状态：校准材料完成，WP0.1 待独立定向复审，开发未派发，执行工具/模型及具体代理未指定。下一步由未参与本稿编写的复审者核对差异/门禁/身份/事务/依赖，结论落盘后安排第一条业务流；作者不得自审自放行。真实授权/公众号/24h提醒/模型provider及预算/诊所模板认可/实际试用在相关任务分别留证，既有无短信、无当前收费认证取舍不重开。
- 未提交、推送或发布，未写产品代码/DDL、未操作外部账号或资源、未改变原第一关指标。未知改动保留，现有独立原型仍为 v0.6。

### 小诊所校准 v0.1：WP0.1 子 Agent 独立复审（2026-10-10）

- 用户明确启用子 Agent、其他合适模型及推理；`/root/contract_review` 使用 Codex `gpt-6-astra` / `xhigh`，只读复审身份、权限、事务及源码接缝；`/root/plan_review` 使用 Codex `gpt-6-sol` / `high`，只读复审需求覆盖、任务依赖及门禁产物。两者未参与文档编写；用量中断后，经用户明确恢复继续原代理工作，不把中断算通过。
- 起始/结束 HEAD `e6af089`，评审为当前未提交 v0.1 草稿。中断前、恢复时、两位完成后目标文件及全部67个既存修改/未跟踪文件哈希相同。两位停止只读后，当前对话仅接作文档写入负责人，新增[独立复审报告](2026-10-10-dental-calibration-independent-review.md)并追加本进度，不修订被评审文件，不兼任最终验收。
- 独立结论为待修订，合并后 **1项P1、2项P2**：R1 旧声明手机号绑定可满足拟定患者选诊所条件，所有 MEMBER 签发须另验患者手机号授权；R2 首次自行建档与旧免会话/平台会话边界之间缺合法闭合入口；R3 对原对象门禁的逐项裁定及首流推荐串行载体/锁序尚无足够可审材料。场景、准确行号、静态源码路径、最小修订方向及输入 SHA-256 见报告。
- 路线 C4 的21项映射、旧T0–T25历史边界及两周试用与原四周第一关的区分经独立核对；不据此替代 R1–R3 修订或 WP0.1 通过。下一步仅限明确写入权后补契约和门禁材料，再由原独立代理定向复核；第一条流开发未放行、未派发，原规格/计划步骤、M5、dashboard 状态不改。
- 本轮仅静态阅读及文件/引用核对，无 WSL 后端/PG、浏览器、DevTools、真实微信、公众号或真机测试；未提交、推送、发布、改产品代码/DDL或操作外部资源。真实授权/消息/模板/模型/试用缺口仍按原任务分层保留，未知改动保持原样。

### 小诊所校准修订 v0.3：WP0.1 独立设计复核通过（2026-10-10）

- 用户指派按复审报告修改，当前 Codex 主代理为唯一文档写入负责人；HEAD 仍 `e6af089`。仅修订补充契约、路线当前 C1–C5、首流、设计/校准入口，并在[原独立复审记录](2026-10-10-dental-calibration-independent-review.md)及本记录追加各轮证据。需求、原型、原身份/内核规格、身份计划、协作规则、历史路线正文及未知改动保留。
- R1：预建 MEMBER/旧声明不等于患者授权，服务端依据绑定身份/凭证/当前号/诊所及版本，每次 MEMBER 签发/业务请求核验，失效不复活。R2：authorize 身份认证→enter-clinic 受限平台本人建档例外，第二阶段资料/关系/关联/撤旧签新原子，姓名不足不轮换，已禁用关系不复活。
- R3：补充契约 §4.2 逐对象裁定原七对象、新增联系/模板计划步骤/申请实际兑现及跨对象不变量，显式给本期有限准入，原按摩/通用跨业态冻结未过；§4.3 固定 grant域→identity升序→tenant NOKU→patient升序→角色来源→session，补图/合并/撤权/停诊/退出两序反例。
- v0.2 Sol PASS；Astra 确认 R1/R2 闭合但新增操作人 UPDATE 与合并审计 FK KEY SHARE 互等 P2，整体未放行。v0.3 复用 actor-only NOKU / patient-target UPDATE，同id去重取目标档、先定档再升序，补同一管理员兼老板并发建档/合并两序。未新造锁平台或改旧合并代码。
- 原独立代理 `/root/contract_review`（Codex/Astra `xhigh`）及 `/root/plan_review`（Codex/Sol `high`）只读复核 v0.3，**均 PASS，无新增实质问题**。复核输入哈希不变，各版本结论及送审哈希落原报告；作者仅同步状态。WP0.1 本期设计复核完成，可准备WP1.1/第一流交接，WP1.1仍需完成；开发未派发、实现未验收，身份计划/M5/dashboard不改。
- 文档链接、15任务依赖引用、7个首流未完成步骤、改动范围及历史正文 SHA-256 核对。仅 Windows 文档/源码静态检查，无 WSL 后端/PG、浏览器、DevTools、真实微信、公众号或真机测试，未提交、推送、发布或操作外部资源。原型仍v0.6，授权/通知/诊所内容/模型/试用/实际并发证据按任务保留。

### 小诊所业务文档提交交接（2026-10-10）

- 用户明确要求 commit；当前主代理接手本地 Git 写入。提交前 HEAD `e6af089`，暂存区为空，Git 作者配置已有；限定10份业务文档：术语、需求、设计、推演记录、校准补充契约/总路线/首流、独立复审、路线入口附件和本进度。既有进度及附件新增内容均为本次业务讨论/原型/校准记录，未混入其他项目或身份代码改动。
- 两份旧规格仍有此前 v18→v19/v19.1 身份契约改动，不整体代为提交；协作规划、原型及证据、代码、测试、配置和其他未跟踪文件保留工作区。当前补充契约 v0.3 的独立设计 PASS 不宣告这些旧基线已归档，也不启动开发或推送远端。
- 本地提交只检查暂存范围、文档差异及空白错误；无新业务逻辑，不重跑后端、数据库、微信或真机测试。本提交号以 Git 记录为准，不把提交成功等同实现验收或生产放行。

### 全部剩余工作区归档（2026-10-10）

- 用户授权分析全部剩余内容并提交，保持工作区干净；起点 `378ccf8`，主代理接手唯一写入权，逐项核对 58 个文件及内容。具体归属、处理和实际验证见[归档记录](2026-10-10-worktree-archive.md)。
- 已确认身份/内核基线修订、协作规划、小程序 fake 登录修复及回归、共享工程配置、原型和已有证据纳入本地分组提交；两份私人配置原样保留并精确忽略，11 张根目录早期截图原字节移入历史归档，注明中文缺字及非最终验收限制。旧规格和协作入口同步已有 v0.3 复核状态，不修改已确认业务规则。
- WSL Ubuntu-Hermes Node：T10 S0–S11、T7 S1–S10/S11a/b/c、登录语法及两份原型自检全部通过。加载时仅内存去掉 fake 守卫，新 S0 因 wx.login 实际 1/预期 0 按预期失败，源文件未变。Windows 图片读取 43 张可解码，历史截图移动哈希相同。
- 本轮为本地归档与提交，不重跑后端/DB、浏览器、DevTools、真实微信或真机，不推送、不发布、不派发下一阶段；不把 Git 干净或作者自检当独立验收。提交号以 Git 历史为准。

### WP1.1 / WP2.1 / WP3.1 首条真实业务流启动（2026-10-20）

- 用户明确目标为患者建档、推荐登记及资料回看。起点 `c3cb8b4`，工作区干净；本 Codex 当前会话（GPT-6）接手唯一实现写入权及测试执行，范围按[首流子计划](../docs/superpowers/plans/2026-10-09-dental-first-flow.md)。独立实现复审和最终放行仍须另行取得，不沿用此前文档 PASS 冒称实现通过。
- 已核验 WSL Ubuntu-Hermes、Java 17、Maven、Node，以及 compose 项目 loopbase 的专用容器 loopbase-pg/55432；测试只使用 loopbase_test，核验时没有其他测试连接。现有迁移 V1–V3，新切片使用 V4；不对开发库执行迁移/重置，不操作其他项目容器。
- 按已批准 §3/§5 的 HTTP、PG 交错与页面边界先后补断言。当前开始首个保存→新请求回读用例，尚无通过结果；WP1.1 只落实本流消费的术语与安全文案，不建后续空模块。奖励、患者授权、预约、统计和公众号仍不在本流范围。

### WP1.1 / WP2.1 / WP3.1：本地实现交接，现场验收未完成（2026-10-20）

- 当前根 Codex/GPT-6 为唯一实现写入者；从 `c3cb8b4` 交付六个真实患者接口、V4 三表、患者建档/推荐/联系及来源回看、身份合并保护、正式原生患者页及工作台入口。WP1.1 仅落实本流实际使用的术语、安全提示及日期表达，不建未来空模块。范围与[首流子计划 v0.3](../docs/superpowers/plans/2026-10-09-dental-first-flow.md)一致，未写 Point/预约/患者授权/统计/公众号。
- WSL `Ubuntu-Hermes`，仅既有 `loopbase-pg` / `loopbase_test`。`bash scripts/backend-pg-tests.sh` 最终退出 0：199 项、失败/错误/跳过均 0，16 个具体 IT 类全部实际执行，含首流 21 项、架构墙和身份回归。真实事务/PG 等待交错覆盖同号竞争、推荐环、撤权/转让/停诊/退出及合并两序；源文件临时缺保护对照完成并按原字节恢复后，最终门禁重新编译。未迁移/重置开发库或操作其他项目容器。
- 页面实际 handler 自检 11 组通过，T10/T7 相关既有 Node 自检通过；官方独立 WXML/WXSS 编译成功。网络结果未知保留同 operation/原载荷、保存成功 GET 失败只重读、单页返回、历史表单及身份/诊所切换归属均留反例。Node、官方编译器与原生现场验收分开，不据此宣称 DevTools 或真机通过。
- 独立后端 `/root/first_flow_backend_review`（Codex `gpt-6-astra` / `xhigh`）发现 PUT 重放 JSON 数字宽度 P1；根补两种红灯并修复，首流 21/21，原代理定向复核通过。独立前端 `/root/first_flow_ui_review`（Codex `gpt-6-sol` / `high`）所指出问题修复后，实际 WSL 重跑 11 组，静态+Node 定向复核通过。两者均未实现；后端代理只读源码与日志，未运行数据库；未让其最初取得的局部结论冒充完整现场放行。
- 开发者工具打开隔离项目返回“需要重新登录（code 10）”；已请求用户扫码登录，尚未收到完成信息。老板/牙医原生点击填表、重登持久化实操、真实微信与真机仍未完成；临时副本已过时，登录后须刷新到本提交。最终验收待非实现者依据完整证据裁定，不自勾计划、更新 dashboard、放行阶段或开始下一业务包。
- [证据、红绿日志、完整结果和独立结论](first-flow-evidence/README.md)。本批按批准计划仅提交明确归属的代码、测试及证据到本地，提交号以 Git 为准；提交后停止实现写入。无 push、发布、生产修改；后续先补现场验收，再准备 WP5.1 老板奖励与调整。

### 首流续轮：重启持久化补证及原生验收环境（2026-10-20）

- 起点 `e2919e5`，工作区干净；当前根仅补验收测试/证据，不改产品源码。此前实现与全量测试提交属于实际进展；本轮不重复已通过的 199 项，只为此前未覆盖的打包服务重启新增证据。
- WSL 新建独立 `loopbase_first_flow_20261020`，打包服务 18910 显式使用 fake 微信和虚构账号、不导入真实本地配置。老板/牙医均经正式 HTTP 身份/角色流程录入、重复核对、推荐与情况修改；停止原 PID 74060、启动新 PID 74224 后，全新登录两种角色回读，患者/关系/原话/日期/原表单与历史均与重启前快照完全相同。新增 `runtime-persistence-check.cjs` 的 seed/verify 两阶段实际执行退出 0，打包退出 0（明确跳过测试）。
- 刷新隔离小程序副本到 `e2919e5`，患者页源/副本哈希一致。Windows localhost 无法访问 WSL 服务，改用本轮核实的 WSL 网卡地址 172.19.154.252:18910，未认证探测返回预期 401；只改副本 fake/baseUrl/urlCheck，正式配置、开发库、原全量测试库未改。服务与虚构诊所保留供原生验收，地址后续需重核。
- 开发者工具本轮仍返回 `CONNECT_ERROR`。客户端授权已受信任并不证明工具登录或连接就绪；尚无原生实操，不将新增 HTTP 持久化结果代替 DevTools。没有可等待的登录任务句柄，未使用状态文件冒称活跃任务。仍待用户恢复工具登录/CLI 连接后验收，目标保持未完成。
- [本轮命令、原始结果、快照及后续原生录入安排](first-flow-evidence/README.md#续轮补证打包服务重启与原生验收准备)。本轮仅本地提交验收材料，无推送/发布，无计划勾选或阶段放行。
- 原后端独立代理 Codex `gpt-6-astra` / `xhigh` 对本轮指定脚本/日志/快照作只读补证检查，确认通过，无具体错误、密钥入档或越界结论；未执行测试或写文件，未代替 DevTools 或最终验收。

### 首流：开发者工具原生实操完成，提交独立最终验收（2026-10-21）

- 用户明确恢复开发者工具实操并完成最终验收。起点 `6ba39ff`、工作区干净；根 Codex/GPT-6 接手唯一实现/取证写入权。官方 CLI 改用完整安装路径后确认登录有效、版本匹配；隔离项目窗口 s2 打开，重编译后 SDK 超时经关闭重开该隔离项目恢复。
- Docker 当天未运行，启动时报两处临时 Unix socket 无法访问；只恢复经核验仅含零字节通信文件的运行目录并保留原目录备份。未读取凭证或重置数据，按 compose 标签只启动既有 LoopBase PG。原隔离库三位患者仍在，WSL 打包服务 18910 启动、Windows 连通。详见[原生实操证据](first-flow-evidence/native/README.md)，没有操作其他项目的容器/文件。
- 老板/牙医分别在真实小程序页面完成建档、输入错误、推荐查找/补记、未来日期拒绝、历史未知日期、情况编辑取消/保存、登记经过、同号异名核对、同号同名复用、空结果和返回。牙医空推荐/空情况建档期间重复点击，PG 确认只一份资料/一条历史/一笔操作；临时八秒延迟测试函数与触发器已清理。双方均正常退出重登并回看，长表单实际滚动到底部操作区，结束恢复老板工作台。
- 送审源码与隔离副本 33 个运行文件哈希一致（测试 config 按既定范围单列）。本轮产品只统一牙医称呼、补按钮无障碍名称；接口、数据库迁移、角色及业务逻辑未改。WSL 患者页 11 组、T10/T7 在最终源码自检通过；后端 199 项引用既有未变源码证据，不冒称本轮重跑。截图、官方工具响应、SQL 回读、临时测试及环境恢复记录均已落盘。
- 本轮作者实操通过，尚不自批 Task 最终验收；代码与证据本地提交后停止写入，交非实现者独立验收。没有改计划 checkbox/dashboard、派发 Point、推送或发布；真实微信/真机与生产 GO 继续分开。

### 首流最终验收：跨诊所身份复用补证（2026-10-21）

- 送审提交 `a112e18`。原独立 Codex/Astra 验收者在逐项核对中发现首流 §5 的“既有身份在两诊所分别建档、资料各自独立”缺少组合实测；此前证据仅分别覆盖单诊所复用和跨诊所拒读。未发现新产品缺陷，暂不落盘 PASS，停止写入并交回根。
- 根接回唯一写入权，仅新增 `ClinicPatientIT` 一个 PG/HTTP 场景，验证既有身份数量不增、两诊所资料同身份不同 ID、姓名原话与历史独立、修改一方不影响另一方，以及双向跨诊所详情/历史拒读。产品实现、原生副本和演示隔离库不变。
- WSL 专用测试库执行首流整类，22 项全部通过、失败/错误/跳过均 0；[命令、范围与输出](first-flow-evidence/README.md#最终验收补证既有身份在两诊所分别建档2026-10-21)。原 199 项全量结果单列，不冒称本轮重跑。提交后根停止写入，再交原独立代理定向复核与落盘最终结论；不自批、不勾计划、不推送或发布。

### 首流：独立本地 Task 最终验收通过（2026-10-21）

- 最终送审 `192aa35`，承接核心实现 `e2919e5`、重启证据 `6ba39ff`、原生实操 `a112e18`。根提交、工作区干净并停止全部写入后，将四份验收文档交给 `/root/first_flow_backend_review`（Codex `gpt-6-astra` / `xhigh`）唯一写入。该代理未参与产品或测试实现，未兼任产品经理。
- **独立结论：WP1.1 当前首流消费部分，以及 WP2.1 / WP3.1 本地 Task 验收通过。** [完整报告](2026-10-21-dental-first-flow-acceptance.md)逐项对照首流要求；此前 PUT 幂等 P1 和最终审计发现的跨诊所组合场景缺证均已关闭，当前范围无未关闭缺陷或必需证据缺口。
- 原有 WSL 全量门禁为 199 项、16 个具体 IT 类，含当时首流 21 项；补证后首流整类为 22 项。两批失败/错误/跳过均 0，分别引用日志，不相加或冒称重跑全量。新用例经真实 HTTP/PG 验证既有身份不新增、两诊所资料/历史独立、修改一方不影响另一方及双向跨租户拒读。后端生产源码与已通过门禁的版本一致。
- 验收者独立核对源码、反例、服务重启新旧 PID 与全新登录快照，重算当前源/原生副本 33 项哈希，逐条核对 182 个原生响应（177 成功、5 校准失败，非 177 项业务测试）、截图 05/06/08/13、PG 回读及 11 组/T10/T7 日志。原生两身份正常退出重登、重复点击在途、历史来源及清理零残留证据满足本流要求。
- 验收者实际执行只读 Git/文件/日志/哈希/截图检查，没有重跑后端/DB、seed、服务或 UI，没有改产品/测试/计划 checkbox/dashboard。获交接后只写本报告、主记录与两份证据 README，保留 2026-10-20 历史未就绪记录。本地提交后停止写入并交回，提交号以 Git 记录为准；无 push、部署或下一任务实施。
- 本结论不覆盖完整 WP1、真实微信授权、身份 M5、真机、患者本人入口、Point、预约、公众号、诊所试用或生产 GO。官方工具登录不等同真实患者授权；HTTP、Node、DevTools 各类证据分别成立。本地首流完成，后续状态同步及任务安排仍由对应负责人按原职责处理。

### WP5.1：实施子计划与验收用例展开（2026-10-22）

- 用户要求展开 WP5.1。起点 `22c4489`、工作区干净；当前 Codex 主会话接手唯一文档写入权，只编写计划、同步路线入口与本记录，不改产品、DDL、测试实现、原首流 checkbox 或 dashboard。
- 新增 [WP5.1 子计划 v0.1](../docs/superpowers/plans/2026-10-22-dental-point-rewards.md)：页面路径、推荐来源快照及变更核对、同次防重/另次发奖、两级同事务、补加扣减/历史未兑现、Point 查看开关、内部来源与余额、最小接口/四类记录/锁序建议，以及 P1–P7 步骤。
- 验收矩阵含 H01–H16、C01–C07、U01–U06、D01–D05，分别覆盖 HTTP/PG、真实并发/身份生命周期、正式 Page handler 和 DevTools；明确同身份跨诊所账户独立、部分写入故障全回滚、推荐纠正不改旧奖、重登与服务重启。以上全部为待执行用例，不把上一流 199/22 项或本轮静态检查写为 WP5.1 通过。
- 当前消费的 Point 只读开关随 WP5.1 实现，WP3.2 复用；患者本人入口、申请/实际兑现、公众号及智能功能仍按原后续任务。整数传输、接口/存储和 ledger 锁序为待独立核对的技术细化，不改变已确认奖励规则。
- 本轮只作文件/链接/范围及一致性静态检查，未执行 WSL 后端/PG、页面 harness、浏览器/DevTools、真实微信、真机或生产操作。文档未独立复审，实现/验收执行工具与模型及具体代理仍未指定、未派发；无推送、部署或正式放行。

### WP5.1 子计划：其他模型独立定向复审通过（2026-10-22）

- 用户明确要求其他模型和推理模式 review 子计划及用例。以 HEAD `22c4489` 上未提交 v0.1 草稿为对象，SHA-256 `98D00FCDFF7D53930A37C138D3F728635637F36D79D91C1070AC8EDE52287F5B`；主代理冻结写入，分别派发不继承历史的 Astra/xhigh 与 Sol/high，只读且均未参与计划编写。
- `/root/wp51_transaction_review`（`gpt-6-astra` / `xhigh`）核对事务/权限/幂等、H/C 及既有身份/合并/会话调用链；`/root/wp51_spec_ui_review`（`gpt-6-sol` / `high`）核对已确认需求、页面与全部 34 组场景及命令路径；**两路均计划级通过，无已确认实质阻塞**，结束时目标哈希均未变。
- 两项非阻塞建议：C05 显式覆盖等待锁时会话自然过期；D02 明确独立初始余额。尚未修改计划或用例，不因建议制造新产品待定项；[完整汇总报告](2026-10-22-wp5-1-plan-independent-review.md)保留依据、角色、核对结论及未执行边界。
- 代理均未修改文件或运行后端/PG/UI；两路结束后主代理作为唯一文档写入者仅归档报告和本摘要。未改产品/DDL/测试、计划正文、checkbox/dashboard，未派发实现、提交或推送。该结论覆盖指定草稿的计划设计，不是 WP5.1 实现/测试验收，也不改变真实微信/真机及生产状态。

### WP5.1 v0.2：落实两项建议、同步复审状态及提交（2026-10-22）

- 用户明确授权补入两项非阻塞建议、同步复审状态并 commit。根接手唯一文档写入权，将 C05 补为入口有效、锁等待期间自然过期的新写/成功重放断言及真实等待证据；D02 固定独立原奖/余额 20，扣 5 后 15，错误/取消不变，历史补 40 后 55，共 3 条账目。
- 原 Astra/xhigh、Sol/high 代理分别只读定向核对 v0.2 候选 SHA `D869FF74F7D466CB3C734140208DB663709D1F43340C4165934C0FEE0A59AA39`，均确认建议闭合、无新实质矛盾，未测试或写文件。随后根仅清理接口标题及两处待核对旧状态措辞，最终子计划 SHA `67A259CCCC2BF153E0384E1F6D562C05DEFA64D189B5ECEA368B4697D4EAC42C`；[复审记录](2026-10-22-wp5-1-plan-independent-review.md)区分原审、候选定向确认与最终状态文字同步。
- 计划头/尾、路线入口和复审报告已一致为“计划级通过、两建议已落实”；34 组用例和 P1–P7 仍待执行，实现角色未派发。仅静态检查路径、ID、余额计算、差异及空白，不运行 WSL 后端/PG/页面/DevTools，不改产品代码、DDL、测试实现或 checkbox/dashboard。
- 本次授权提交包括此前未提交的子计划、独立复审报告、路线入口和本主记录，共四份明确归属文档；提交号以 Git 为准。仅本地 commit，无 push、发布、部署或后续实现。

### WP5.1 实施启动（2026-10-22）

- 用户明确指派按已复审子计划开发、测试和 DevTools 实操完成后交独立子 Agent 验收。起点 `41af202`，工作区干净；当前根 Codex 主会话（GPT-6，执行工具 Codex，非产品经理）是唯一实现/测试/取证写入者。独立验收拟在固定实现及证据提交后派发未参与实现的 Codex/Astra（xhigh）；具体代理与最终结论届时记录，不预报通过。
- 范围为 [WP5.1 v0.2](../docs/superpowers/plans/2026-10-22-dental-point-rewards.md) 的 P1–P7：以已批准 clinic HTTP、真实 PG 及正式 Page handler 为测试边界，资料查询/账本断言沿计划，不新增未经确认的测试接口。奖励、调整、来源、只读开关之外的申请/兑现/通知/患者授权仍不开发。
- 已核验 WSL Ubuntu-Hermes Java 17、Node 22、LoopBase PG 在运行，现有迁移 V1–V4；只允许专用 `loopbase_test` 集成测试及另建本任务 fake 演示库。其他项目运行资源不操作。当前尚未运行 WP5.1 测试或 DevTools 实操；计划 checkbox/dashboard 不由实现者自勾。

### WP5.1：实现、测试与 DevTools 实操完成，提交独立验收（2026-10-22）

- 起点 `41af202`；根 Codex/GPT-6（执行工具 Codex，非产品经理）持续作为唯一实现、测试及取证作者。按已批准 v0.2 完成人工一/两级奖励、整数账本、补加扣减及历史未兑现、原奖/冻结来源/操作人时间、同次防重与另次奖励、老板控制牙医只读权限及对应原生页面。仅新增 V5 四表、ledger 服务、clinic 通道、当前 Point 页与必要入口；既有迁移和身份/患者生产服务未改。
- WSL 最终 `bash scripts/backend-pg-tests.sh` 退出 0：**243 项、失败/错误/跳过均 0，17 个具体 IT 全部实际执行**，其中 Point 43、患者 22，含身份和架构墙。最后补齐同一身份在两诊所分别补加/获奖、独立余额/历史与双向来源拒读；[最终日志](wp5-1-evidence/full-gate-final.log)与早期 241/243 阶段日志分列不相加。原迁移 inventory 精确为 V1–V5 / 16 表；只对专用测试库补未提交 V5 后作受保护 schema reset，开发库/旧首流库/其他项目未动。
- 有效缺保护反例分别覆盖同次幂等、余额保护、两级事务、推荐核对和页面流程归属，均为真实断言失败；后端源字节恢复哈希后重编译门禁通过。Point 正式 Page handler 最终 **10 组**通过，患者页 11 组及 T10/T7 既有回归也通过；修复了未知提交的患者抬头、连续新奖返回和未提交调整恢复余额三个实际问题。后者新增红灯后改为重读余额、重算预览、保留输入；新 Point 页无 timer，既有已排定 timer 回归单列。
- 官方开发者工具隔离项目 s3，老板/牙医正常登录、退出、填表和点击实际完成 D01–D05：D01 两次 20/10 后 40/20、两事项；独立 D02 20-5+40=55、三条，小数/空原因/超额及取消不新增；D03 开启只读/关闭拒读，仍可看患者；D04 在真实写入在途重复点击只记一笔 +1，临时延迟清理；D05 原奖/调整互查、原因、筛选、表单底部保存取消和返回工作台可达。最终源/副本 38 文件 SHA 一致；713 个工具响应不是测试计数。
- D02 早期 CLI 空输入没有真的清空，校准患者额外保存了一次合法扣减；未隐瞒或删除，保留患者 4/5 全部记录，修好输入事件并确认字段为空后，用独立患者 8/9 重新走完正式 D02。另一次断言读了结果页未展示的旧 balance 字段；未重存，实际结果/账户/SQL 均为 55。工具选择器、冷启动和 refresh 超时的九条失败也保留并分类，未冒充产品红灯。
- 专用 fake 库 `loopbase_wp51_20261022`，原 JVM **15421** 经命令/端口/库核验后停止，新 JVM **19052**；全新老板/牙医 HTTP 会话深比较全部账目、冻结来源、原因、原奖关联和设置历史一致，之后双方又正常 UI 退出重登回看。SQL 最终 9 患者、5 账户、5 奖励事项、4 调整事项（含校准两次）、2 设置事项、11 条目；守恒违规 0，D04 一事项，延迟函数/触发器 0，牙医开关 false。见 [证据矩阵](wp5-1-evidence/README.md)和[原生记录](wp5-1-evidence/native/README.md)。
- 作者当前只确认实施证据齐备，**不自批 Task 最终 PASS**。本地提交代码/测试/证据后停止写入及 UI/DB 操作，再拟交 `/root/wp51_acceptance`（未参与实现的 Codex/Astra / xhigh）固定提交独立复审和最终本地验收；允许其接手指定验收文档写入权，发现阻塞则交回修复。具体结论待其落盘，不修改计划 checkbox/dashboard。
- 未 push、发布、部署或开始下一工作包；未实现 Point 申请/兑现、通知、预约、患者授权或 CRM。原生未注入关系变化/丢回包恢复，HTTP/PG/Node 已测范围分别标注；真实微信、真机、身份 M5、诊所试用与生产 GO 均不包含在本批。

### WP5.1 独立首轮：来源奖励列表 P2 修复（2026-10-22）

- 首次送审 `c741174`，工作区干净后交 `/root/wp51_acceptance`（Codex `gpt-6-astra` / `xhigh`）独立复审及最终验收。其未参与产品/测试实现，实际 WSL 重跑 Point 43 项、页面 10 组、患者 11 组及 T10/T7，通过；内存删除归属守卫的迟到 401 反例实际失败；38 个运行文件哈希、713 个原始响应、关键截图与隔离库只读回读均核对。八份 `independent-*` 证据保留原样。
- **首轮结论待修复：1 项 P2。** 来源奖励列表只有时间/操作人及完整推荐链，没有计划第 29 行要求的本次实际领取人/数量，旧原生截图 07 可证；只奖一级或二级时会混淆。独立者停止写入并明确交回根，不自行改代码或落盘 PASS。
- 根接回唯一写入权，仅补来源列表实际条目呈现及回归。新增 handler 断言在修复前实际失败；修复后按 `entries` 映射实际领取人/整数数量并在模板列出，不把完整关系当成本次发放。单独一级、单独二级、两级及 64 位原值覆盖，11 组通过，患者 11 组/T10/T7 重跑通过；未改后端/DDL/演示账目，不重复未变后端 243 项。哈希说明同步为 .js/.json/.wxml/.wxss 排除 config.js，不含旧 HTML 原型。
- 最终源码 DevTools 定向实操完成：新同源码隔离副本 s4 fullMode，正常老板登录；按每张卡片实际渲染文字核对 D01 两笔均列张三20/王五10、总四行实际领取人，独立 D02 单笔仅张三20/一行，详情一致，返回工作台。新副本 38 文件哈希一致；全新会话再次深比较原快照一致，没有改账、余额或设置。见 [定向日志](wp5-1-evidence/native/source-list-walk.log)与截图 30/31/32。
- s3 SDK 再次超时后保留错误证据，尝试 Computer Use 未确认业务效果，未算通过；按独立者只读环境建议新路径 fullMode，仍一次探针超时，再仅一次官方打开 index 页面后 SDK 恢复，使用官方正常点击/输入完成以上断言。未退出整个 IDE、清缓存或操作旧主窗口业务。官方响应累计 804（791 工具成功、13 校准失败），与首次 713 分开，不是测试数量。
- 本次只提交根明确归属的 UI 修复、回归与取证文档；原独立者八份未跟踪证据保留由其在最终验收归档。提交后根停写，再交原 Astra/xhigh 定向复核及落盘最终结论，不自行勾计划或报最终 PASS。

### WP5.1：独立本地 Task 最终验收通过（2026-10-22）

- 非实现者 `/root/wp51_acceptance`（执行工具 Codex，指派 `gpt-6-astra` / `xhigh`，非产品经理）完成 `41af202 → c741174` 全面独立复审及 `c741174 → 2d3655636cef650cccf2982b931bc45d8330a6e8` 定向复核，**本地 Task 通过**。首轮来源奖励列表缺实际领取人/数量的 P2 已按真实 entries 修复，红灯、最终 handler、原生渲染文字和截图均闭合；无未关闭实际阻塞。见[正式验收报告](2026-10-22-wp5-1-acceptance.md)。
- 验收者实际在 WSL 专用 `loopbase_test` 重跑 Point 43 项，失败/错误/跳过均 0；内存去掉流程归属守卫后迟到 401 断言实际失败，恢复正式模块后通过。最终重新运行 Point 11 组、患者 11 组、T10/T7 全部通过。后端在 P2 修复中完全未改，243 项/17 个具体 IT 全量沿用作者已核验最终日志，不冒称再次重跑、不与独立 43 项相加。
- 验收者重算最终源与 s4 实际副本 38 个运行文件哈希，核对官方 804 个响应（791 成功、13 校准失败，非测试数），验证首 713 条原记录未改，实际查看首轮关键截图和最终 30/31/32；两轮只读 SQL 回读与归档深比较相同，账本守恒及延迟清理状态保持。独立证据为 `notes/wp5-1-evidence/independent-*`，首轮八份和最终定向结果分别保留。
- SDK 故障时验收者只读本机工具说明并给环境建议，没有参与产品/测试实现或 UI 操作，独立身份保持。作者完成正常登录和最终原生走查；验收者没有重跑 seed、写演示库或重启服务。原生未注入关系变化/断回包恢复仍明确属于 HTTP/PG/Node 覆盖，不冒称 DevTools 已做。
- 接回授权文档写入权后，仅新增验收报告和独立日志、同步本记录及两份 README；本地提交后停止写入，提交号以 Git 为准。未改计划 checkbox/dashboard、未 push/发布/部署或实施下一任务。本结论不覆盖真实微信、真机、身份 M5、患者授权、Point 申请/兑现、公众号、诊所试用及生产 GO；后续状态同步由对应负责人按原职责处理。

### WP5.1：Sol/high 第二路独立代码复审及修复（2026-10-22）

- 用户明确要求第二路 Sol/high review，发现问题修复复核、同步验收后 commit。起点 `179f004`，工作区干净；固定 `41af202...179f004`，按 code-review 分别派发无历史继承的 `/root/wp51_sol_standards` 与 `/root/wp51_sol_spec`，模型均 `gpt-6-sol` / `high`，未参与实现。根首轮冻结写入，双方默认只读。
- Standards 发现 SOL-S1/P2：原始表单比较与有效字段修剪/缺省不一致，语义相同重试误报 409；首轮为源码推演，未跑新 PG 反例。Spec 发现 SOL-F1/P2：消费者奖励详情缺精确原奖/关联调整入口；其首轮 WSL Point 11 组、患者 11 组/T10/T7 通过，未跑 PG/DevTools。无其他实际标准违例、范围扩张或缺陷；两轴结论分别保留在[第二路报告](2026-10-22-wp5-1-sol-review.md)。
- 两位停止后根接回唯一写入权。两个新回归在旧实现分别实际失败：HTTP/PG note 修剪重放预期200却409，Page 跳转缺 entryId。修复只在幂等比较时规范化双方有效字段，原始表单/原响应和旧数据不改；奖励详情复用领取人 Point 页直达 entryId，保留正确患者上下文、原奖关联及返回原奖励，拒显患者/条目不匹配。
- 首次 PG 因 Docker/PG 停止而出错，单列环境日志不算红灯；恢复 Docker 后核验仅启动原 `loopbase-pg`，测试均在 WSL/loopbase_test，未重置任何演示库、开发库或其他项目资源。真正红灯及定向绿灯、全量 **244项/17个具体IT、0失败/错误/跳过（Point44）**、页面13组/患者11组/T10/T7 日志已保留。未把旧243和新增结果累加，未改迁移。
- 打包当前 jar 在既有隔离库/18911 启动（PID2829），新会话深比较旧快照一致。最终源码官方 DevTools 实走消费者9→该次奖励→领取人8的原奖8及已有-5调整→扣减表单（当前55）填3后取消→原奖→原消费者同次奖励→工作台；无账务变动。新官方响应67条全部成功，独立记录于 sol-review-session，不覆盖旧804条；38文件源/副本哈希相同，截图33–36和实际断言已归档。
- 当前根只确认修复及取证完成，不代替 Sol 的定向结论；单独本地提交后停写，交回两轴定向复核，再同步最终验收归档。原 Astra 结论仍只覆盖旧固定对象，本轮新改动不冒称 Astra 再审。未勾计划/dashboard、push、发布或实施下一任务。

### WP5.1：Sol/high 第二路独立复核通过并归档（2026-10-22）

- 修复提交 `603357eff21ae249e3168c25aed0532fd1292669` 固定后，原两位非实现者分别定向复核 `179f004..603357e`，均确认工作区干净、只读且无演示库写入。**Standards PASS，SOL-S1/P2 关闭；Spec PASS，SOL-F1/P2 关闭**。完整结论及证据见[第二路独立代码复审报告](2026-10-22-wp5-1-sol-review.md)，无未关闭实际发现。
- Standards 独立在 WSL/loopbase_test 执行 Point 整类 **44 项，0 失败/错误/跳过**；Spec 独立执行 Point 页 **13 组**、患者页 **11 组**及 T10/T7 全通过，并核对原生截图33/34/35和点击记录。五份原始独立日志归档为 `wp5-1-evidence/sol-independent-*`。244 项全量与原生实操为作者证据，独立者没有重复全量或操作 UI，不混称独立执行。
- 双方结束后，根只接回文档/证据归档写入权，同步原 Astra 报告的后续范围说明和两份 README；代码相对 `603357e` 不再改变。原 Astra 仅验收 `2d36556`，当前新增修复由 Sol/high 两轴独立复核通过。本地归档 commit 以 Git 为准；不改计划 checkbox/dashboard，不 push、发布、部署或提前开发下一工作包。真实微信、真机及生产仍不包含。

### 业务称呼统一为“客户”（2026-10-22）

- 用户明确授权按已盘点范围替换，保留技术名称和历史验收证据，完成测试后commit。起点 `79814e585776935d00f2b5830241a769d977b50d`、工作区干净；根Codex是本次唯一实施/测试/归档写入者，不兼任产品经理、不自称新增独立验收。
- 正式资料页、Point页、工作台、后端中文提示及可点击原型统一称“客户”；`CONTEXT.md`说明客户包含咨询后建档、尚未消费的人，客户本人端与技术客户端区分。需求、设计、当前契约及实施计划同步；正式Page和原型自检、原生操作脚本对应断言/选择器同步。客户对应的既有技术标识仍用原英文名称，包含patientId、patient_id、既有路径/表名/类名、MEMBER及错误码，不作数据库或角色迁移。
- 历史验收报告、日志、截图、快照、manifest、立项纪要及调研原文均保留。总路线历史原文、原型推演记录的已执行检查段落保持；现有主记录仅追加本节。27份实际替换文件经逐项归一换行后审计，其中18份源码/测试/脚本严格只有中文映射变化，不将技术重命名混入本次任务。
- WSL专用LoopBase环境实际重跑全量 `bash scripts/backend-pg-tests.sh`：**244项、0失败/错误/跳过，17个具体IT实际执行（Point44、资料22）**。客户资料页11组、Point页13组、T10/T7、两份原型自检通过；四份Windows原生操作脚本仅解析语法通过。详情和独立本次日志见[称呼统一记录](customer-terminology-evidence/README.md)，不覆盖或冒用旧验收证据。
- 本次只作称呼变更，不改变业务规则、权限和范围；不修改计划checkbox/dashboard，不启动WP2.2。完成本地提交后停写，提交号以Git为准；未推送、发布或部署，未更新旧DevTools副本、未重新原生实操、未做真实微信/真机验收。

### “客户”称呼：当前源码开发者工具实操补证（2026-10-22）

- 用户明确要求重做开发者工具实操，随后要求继续收尾。源码固定 `de84ea5a1374117b530e9be3eefbea611f022c68`；根Codex是唯一实操/证据写入者，本轮没有改产品代码或测试实现、不新增独立验收结论。
- 使用官方wechatide-skill0.3.11及正常模拟身份入口、tap/input和渲染文字/截图核对。门禁equal、loginExpired=false、CLI token未要求。当前jar重新打包，在原隔离fake库/18911重启，旧PID2829核验后停止，新PID5492；38个当前小程序运行文件与新隔离副本/fullMode s5哈希一致。正式config、AppID和历史原始证据未改。
- **原生定向实操通过**：老板工作台/客户资料/来源称呼正确；空姓名及手机号12拒绝且保留输入；重复13900009609提示已有资料、点击后原名不变；取消测试号码13900009791登记后搜索0条；原消费者奖励表单10.5拒绝、取消仍原一笔；精确进入领取人8原奖8及已有-5调整，余额55、输入3后取消，正确回原奖/同次来源奖励/工作台；正常退出→牙医登录，客户入口可用、Point关闭权限拒读且无条目/写能力；再正常退出→老板工作台。
- 最终脚本退出0、32条过程断言；归档官方响应245条（241成功、4工具失败），不算245项测试。保留首次jar占用打包失败、窗口未开/SDK超时、作者脚本保留变量及选择器错误；校准均未写业务数据。只关闭本任务窗口，改用新路径副本恢复SDK，未退出IDE/清缓存或改产品迁就测试。见[完整实操记录](customer-terminology-evidence/native/README.md)。
- 新jar前后及实操后新会话深比较旧事实一致；最终SQL逐项等于旧快照：9客户、5奖励、4调整、2设置、11条目、守恒违规0、牙医开关false、延迟函数/触发器0。实际查看8张本轮截图；旧报告、日志、截图、manifest和快照均保留原样。
- 本次只提交新原生证据、上层证据说明和本主记录；提交号以Git为准。没有重跑全套D01–D05或244项，不覆盖客户真实授权、真实微信、真机或生产；不修改计划checkbox/dashboard、不push/发布/部署、不启动WP2.2。

### WP2.2实施子计划与验收用例展开（2026-10-22）

- 用户目标：先展开WP2.2子计划及验收用例，独立复审通过后再编码。起点 `b05562584ecc9ec15aaa76185926b579ac81f391`，工作区干净；根Codex是计划文档唯一写入者，不兼任产品经理或独立放行者。此次只编写文档，不启动实现、数据库或DevTools测试。
- 已核对补充契约v0.3 §3及现有Binding/AuthTokenFilter/Session/Patient/Role/PhoneChange/Unbind/Merge调用链、迁移和来源标签；新[WP2.2子计划v0.1](../docs/superpowers/plans/2026-10-22-dental-member-access.md)覆盖两个阶段、固定DTO/身份边界、服务端授权材料、scene、防重及token不可重取的恢复、MEMBER每请求/续期校验、生命周期失效、老板停止/恢复及真实本人来源。完整客户首页和Point明细仍归WP3.2。
- P1–P7分步及48组待执行用例：H01–H23、C01–C09、U01–U08、D01–D06、R01、E01；含真实PG两种提交顺序、逐点失败回滚、本人/租户裁剪、旧登录无依据拒入、同人员工关系不误撤、在途回包/已排timer所有权、原生及真实授权分层。旧244项不计为本任务已测试。
- 真实微信手机号官方页面本轮无法读取，仅保留官方核验入口及真实材料配对/能力待接通前核验的边界；不依据社区文章假定字段、费用或账号能力。本地可用明确隔离fake同契约验证，不回退声明号、不新增短信/诊所审批或收费认证前置。
- 当前计划待独立复审。固定文档提交后根停写，拟交未参与编写的独立Codex/Astra按当前协作规则复审身份/事务/生命周期/用例可执行性；实际代理、结论、修订及提交届时落盘，不提前宣称通过。实现者和实现最终验收角色尚未指定；不改checkbox/dashboard、不push或开始编码。

### WP2.2计划独立首轮及v0.2修订（2026-10-22）

- v0.1固定提交 `719d0f90df4b1c6f0e6ddc49001291d519dd825f`、哈希 `02774E7A4BB74FECC1DFDD4125ED85A536C864E029EADCEE789C5B7A32C53F6E`。根停写后交无历史继承、未参与编写的 `/root/wp22_plan_independent`（Codex/gpt-6-astra/xhigh）只读复审；审查者核对结束HEAD/干净状态/哈希一致，48组场景正确，未运行测试/DB/DevTools。
- **首轮待修订：两项P2。** 材料外部置换被放入持advisory锁事务，违背既定外部调用不持锁边界；丢响应恢复漏掉普通登录/返回平台会给管理员兼客户发PLATFORM_ADMIN而enter只准普通PLATFORM的分支。详见[独立复审报告](2026-10-22-wp2-2-plan-independent-review.md)。
- 审查者结束后根接回唯一文档写入权，v0.2改为先无锁探测/外部置换，再独立DB事务防重/锁后重验/整体提交；区分provider调用、成功材料消费与DB提交次数，不缓存token、不建长期队列；恢复按kind分支，管理员兼客户先重新授权取得普通PLATFORM，保持原入口许可范围。H08/H09/H13/C01/C02/U03同步。
- 两项非阻塞建议同步落实：访问管理沿诊所+操作者+operationId及完整有效载荷防重，H20覆盖换人/动作/原因冲突；MEMBER恢复版本必须历史最大+1，不能照用默认版本物化helper。补明确tenant状态锁与既有首次绑定提交后告警。48组数量不变，无产品代码/DDL/测试实现变化。
- 修订提交后根再次停写，交原独立者定向核对；当前不报最终通过、不编码、不改checkbox/dashboard或推送，原真实授权E01边界保留。

### WP2.2计划续轮复核及v0.3定向修订（2026-10-22）

- 原独立者对 `6252b8ff78c7e1963604a1c465bda74489a634ac` / 计划哈希 `7878856E15312A388E888A637EA3E20A48F7F451A21ECB4065C456D25F229B0D` 定向只读复核，**原两项P2及两项建议全部闭合**；48组计数及四份文档差异核验一致，结束工作区干净，无测试/DB/UI运行。
- 新发现R3/P2：authorize新增identity→tenant锁序与现有enableTenant的tenant→审计operator identity外键反向，管理员兼客户可能成环；为源码/计划推断，没有冒称实际死锁测试。根在独立者结束后接回文档写入，v0.3明确启用审计提前至tenant UPDATE前，与现有停用一致，仍同事务且版本/旧会话规则不改；H22验证失败回滚，C02/C09覆盖授权/本人读/renew与管理员本人启用两序及旧序反例。
- 只修计划必需接缝，不修改TenantService或任何产品/测试实现；提交后再冻结交原审查者定向复核R3。当前最终计划尚未通过、不编码、不改checkbox/dashboard或推送。详见[复审报告续轮](2026-10-22-wp2-2-plan-independent-review.md)。

### WP2.2子计划v0.3独立计划复审通过（2026-10-22）

- 非作者 `/root/wp22_plan_independent`（Codex/gpt-6-astra/xhigh）对固定 `1cbec4739b36d4ebec435356cdc304893a9e5127` 及计划哈希 `F519FAB09A2EFA0FBEC0C09EA1DE3EB11110E975EFF84CE30477194CF63FD292` 定向只读复核，**PASS：R1/R2/R3三项P2和两项建议全部闭合，无未关闭计划问题**。结束核验HEAD、干净状态、四份文档及48组待执行场景一致。
- 审查者确认enable审计外键先于tenant写锁，消除授权/本人读/renew反向等待，事务回滚/旧版本及失效语义保留；H22/C02/C09可定义两序与旧锁序反例，未发现实质新冲突。未跑测试/DB/UI/真实provider，未参与计划编写或修订、未写文件/提交；最终结论见[独立报告](2026-10-22-wp2-2-plan-independent-review.md)。
- 独立者结束后根只同步[子计划状态](../docs/superpowers/plans/2026-10-22-dental-member-access.md)、路线入口、本报告和本主记录，不改已审正文/用例/锁协议。实际编码尚未派发，48组不是运行通过；真实材料/账号E01仍待实际接通前核验，fake本地与真实验收分层保持。
- 本地归档提交以Git为准，提交后停止文档写入。没有产品/DDL/测试实现改动、未运行后端或DevTools；不勾计划checkbox/刷新dashboard，不push/发布/部署，不提前实现WP3.2。下一阶段可按已审P1–P7指定实施及非实现者验收角色后编码。

### WP2.2实施开始（2026-10-23）

- 用户已授权按通过的v0.3实施P1–P7；起点`a0ddc80fc391e2d960e0850b6051343f57ef9850`，开工工作区干净。根Codex会话为唯一实现及写入者，执行工具Codex，执行模型按当前会话配置；不是产品经理或本任务独立验收者。
- 后端及脚本在Ubuntu-Hermes `/mnt/d/Project/LoopBase`执行，Java17/Node22.22.2、LoopBase专用PG容器/55432及独立`loopbase_test`已预检。Windows仅用于代码审阅及后续官方微信开发者工具实操。
- HTTP入口边界、authorize身份侧零业务写入、NAME_REQUIRED零写入/补姓名原子轮换、换号旧依据失效先有失败反例再实现。当前测试仍在扩展，不能据首轮通过声称48组已验收。完成回归及DevTools后提交停写，再交未参与实现的独立Astra代理验收；尚未派发验收。
- 范围限客户授权/本人权限、必要生命周期及老板停止/恢复入口；不进入WP3.2完整首页/Point查询或后续业务。不改既有V1–V5，不更新计划checkbox/dashboard，不推送远端或部署。真实授权E01另列，不以隔离fake取代真实账号/真机证据。

### WP2.2实现与作者验证完成，提交独立验收（2026-10-23）

- 唯一实现者仍为根Codex；完成V6、两阶段授权/进入、本人依据及session校验/续期、生命周期同步失效、老板停止/恢复max+1、六字段本人回显、独立诊所元数据及原生UI。员工接口仍拒绝MEMBER，阶段1不触碰客户/Point/邀请；默认/real未接通授权失败关闭。完整范围与组别追踪见[作者证据](wp2-2-evidence/README.md)。
- WSL当前全量门禁实际**360 tests，0失败/错误/跳过，19具体IT均执行**；新增MemberAccessIT56、MemberConcurrencyIT57及模拟提供方unit3，原244项保持。新Page/访问管理/工作台、原客户/Point及T7/T10全部回归。旧enable反向锁序和移除Page所有权守卫均有实际失败负例及恢复通过，不以死锁败者判正确。
- [官方DevTools](wp2-2-evidence/native/README.md)原生点击/输入走通D01–D06的本地路径：授权/补姓名/取消/重登、真实延迟中重复点击、双客户端停止/恢复及员工身份保留、scene隔离/角色路由/390px到底；确认取消/同意与不可用503明确使用官方wx API受控结果，不伪称真实平台弹窗或真实手机号授权。断回包仅HTTP/Node覆盖。最新42源文件与s10副本逐一相同，337官方响应含7个工具错误，记录完整，不当测试数。
- 实操发现MEMBER可显示旧工作台接待入口（后端原有拒绝不变），保留失败，补工作台OWNER/FRONTDESK门并重跑Page/T7/T10及native；另补授权服务未接通的明确不可用提示及对应unit/Page/native证据。
- 同隔离库重启当前jar（SHA256 `8af8b0b48ba9bb17d2a91a5f1dcf1ce690a9bec42411310d2dd7152f1669808e`）后以新会话回读；前/后/最终三份业务快照完全相同：3客户/3授权关联、真实来源、角色版本及停止恢复经过、Point12不变，临时触发器0。旧WP5.1库未seed/重置。当前fake运行端口18922，未部署。
- 本节随实现及证据提交后，作者停止写入，交新建未参与实现的独立Astra代理验收；**当前独立结论待出，不自称已通过**。独立报告另归档；如有问题，只按交接定向修复/复核。计划checkbox/dashboard由产品经理之后另行同步，本实现者未更新。
- E01真实微信手机号能力/应用与材料归属/用户同意、真机和生产仍未验收；WP3.2及后续未开展。不推送远端。

### WP2.2独立首轮与P2修复（2026-10-23）

- 固定作者提交`9cd3da71c48d8f925706dd12358be967a34227ac`后停写。非作者Astra/xhigh `/root/wp22_implementation_acceptance`独立全量360项/19个IT通过；用量中断返回一度被根误判为未开始，恢复后核实实际已于10:27完成，状态校准。另一无历史继承Sol/high `/root/wp22_sol_independent`独立追链，12:37完成116关键项及六套Node，均通过。与Astra测试无时间重叠；Sol协调中断轮不计通过。原始独立日志和结论见[验收报告](2026-10-23-wp2-2-independent-acceptance.md)。
- **首轮待修复，唯一P2**：同scene/token下A授权→取消→B授权→A旧手机号事件迟到，会借用B的`_phoneFlow`和operation。Astra实测发现、Sol独立确认；未证明越权授权成功。原30组合强制换token掩盖该例，U05不能首轮报完整通过。未发现第二项实质代码缺陷；未逐项实测的authorize/bind/换号/merge组合保留覆盖精度说明，不杜撰已跑。
- 两位结束只读审查和测试后，根接回唯一写入，原生按钮用不可复用的渲染attempt/key，tap捕获原key，回调必须匹配且不消费其他流程；每次tap即准备下次key，覆盖拒绝后重试。新正式Page12种同token交错先在旧实现失败，修复后与旧30组合/所有Page/资料/Point/T7/T10全部通过。后端/DDL/config未改，不冒称再跑全量。
- 当前源码[官方DevTools定向补证](wp2-2-evidence/native/phone-fix/README.md)完成：fake正常重登回读本人；非fake原生按钮编译/渲染、实际tap启动及取消回entry/新key；精确迟到回调只在Node，不称真实微信。42源文件与两份新副本相同，快照与原最终事实一致、Point12不变。45官方响应含5冷启动工具错误，全部保留；实际查看截图18/19，未覆盖旧证据。
- 修复与证据本地提交后再次冻结，交原两位非作者定向复核，**当前最终独立结论仍待出**。根不是最终验收者，不改计划checkbox/dashboard、不push/发布/部署或开始WP3.2。E01真实微信/账号与材料/真机及生产边界维持未执行。

### WP2.2本地Task独立验收通过（2026-10-23）

- 非实现/修复作者`/root/wp22_implementation_acceptance`（Codex/gpt-6-astra/xhigh）对固定修复提交`8b19df002b5fd1a0d88a6e8c532345df9149fd83`定向只读复核，**P2关闭；WP2.2本地Task独立验收PASS**。第二路`/root/wp22_sol_independent`（Codex/gpt-6.1-sol/high）同范围独立确认P2关闭、无新实质回归，PASS。完整[验收报告及原始独立日志](2026-10-23-wp2-2-independent-acceptance.md)已归档。
- Astra独立重跑新12种同token/scene交错及member/owner/资料/Point/T10/T7全部通过；进程内加载旧实现、移除新事件守卫两种反例均实际exit1，而正常新事件能执行一次，非全部静默拒绝的假通过。Sol独立新12+原30及同token401/恢复分支通过。后台diff空，沿用Astra首轮实际360项/19IT及Sol116项，不相加，不重报后端执行。
- 两位均确认当前42源文件与两份副本一致、业务快照不变、45响应含5工具错误的证据准确；Sol实际查看新截图18/19。两位均未写代码或操作联调库/窗口，结束HEAD固定且工作树干净、测试结束。根之后仅接回文档/证据归档写入，产品与测试相对`8b19df0`不变；本地归档提交以Git为准。
- 无未关闭本地实质发现；首轮非阻塞补测组合与覆盖精度说明保留，不声称穷尽所有排列。E01真实手机号能力/应用与材料归属/真实回调及真机仍外部未就绪，本地PASS不代表身份M5、诊所试用或生产GO。未改计划checkbox/dashboard、未push/发布/部署、未实施WP3.2或后续工作。

### WP3.2实施子计划与验收用例展开（2026-10-23）

- 用户授权展开WP3.2并交独立子Agent复审，范围仅文档。起点`3884867071683c7a16bb05a7360aa0395ace70f1`、工作区干净；根Codex为计划唯一写入者，不兼任产品经理或独立放行者。WP5.1、WP2.2已有本地Task独立验收，真实微信/真机缺口沿原边界。
- 新[WP3.2子计划v0.1](../docs/superpowers/plans/2026-10-23-dental-member-home.md)核对当前MemberController/MemberEntry/Proof/Session、内部Point及V5/V6、member/points页与request守卫。明确三个本人只读API、源session解本人关联、严格安全投影、短事务锁序及自然过期、精确整数字符串/ID分页、首页摘要/Tab/返回/失效表达；保留旧员工API拒绝MEMBER和原手机号事件P2修复。
- P1–P7实施步骤及39组待执行用例（H18/C6/U8/D5/R1/E1）涵盖跨人/跨诊所/内部备注哨兵、生命周期及账本并发、零业务写入、源角色隔离、Page在途与timer两类所有权、原生实操及重启快照。当前奖励/补加扣减可查看，申请/兑现历史待WP5.2，通知/预约等不在本任务造空实现；复用已落地牙医查看开关。
- 本轮仅文档静态核查，不跑新后端/PG/Page/DevTools，不修改产品/测试/迁移，不勾checkbox/dashboard、不push/部署或派发编码。计划提交停写后交新建非作者Codex/Astra/xhigh只读复审，实际代理/固定提交/结论届时另落盘；当前不提前报计划通过。

### WP3.2计划独立首轮PASS与两项非阻塞建议细化（2026-10-23）

- v0.1固定`24d7dfedab373d4e9fe0334aaa966313490e4ff8`，SHA256`5828AADF68F941019E2DDB017A0F354ACD9D68F888DDAF3DF17B5CD601767444`。根停写后交无历史继承的`/root/wp32_plan_independent`（Codex/gpt-6-astra/xhigh）只读核对，**计划级PASS，无阻塞项**；39组、源码/契约/锁序/隐私及链接核对通过，开始/结束HEAD/哈希及干净状态一致。[完整报告](2026-10-23-wp3-2-plan-independent-review.md)已归档，未跑任何产品测试/DB/UI。
- 两项非阻塞P3：历史ADD同时关联原奖的label优先级，以及C04补锁后读取过程自然过期。审查者结束后根接回文档写入，v0.2明确历史补加名称优先、原奖链接仍保留，H05组合断言；C04分别对summary/list/detail真实短期服务集成等待过期，钉最终DB时钟屏障，区分过滤器正常续期。39组不变，未改旧写接口/账目/产品代码。
- 修订文档提交后再次冻结，交原独立者定向核对两项。当前v0.2最终结论待出，首轮PASS不代替实施/运行验收；不勾checkbox/dashboard，不启动编码、不push/部署或开展后续任务。

### WP3.2子计划v0.2独立计划复审通过（2026-10-23）

- 原非作者`/root/wp32_plan_independent`（Codex/gpt-6-astra/xhigh）只读定向复核固定`f20c299763839e58f3aa9213be5aebf4c2b4d016`，计划SHA256`6F3EBDC599EFE053F9BC931D82063B1B52ECFBC3C991820F2655159AD8BC767B`，**最终计划PASS；两项非阻塞P3建议S1/S2均闭合，无新的实质冲突**。结束HEAD/main/干净状态一致，四份文档、39组及diff --check核对通过。[独立完整记录](2026-10-23-wp3-2-plan-independent-review.md)。
- 独立者确认历史ADD文案优先且同账户原奖关联保留，H05组合可执行；C04锁后有效/读取屏障/真实过期/最终拒绝及三入口正反例明确，服务集成与HTTP证据不混称。独立者未参与编写/修订，未写文件或提交、未运行后端/PG/Page/UI。
- 审查结束后根仅接回计划状态、路线、报告及本主记录归档，不改已审正文/用例、不勾实现步骤/dashboard；本地提交以Git为准。本轮无产品/测试/DDL改动，39组仍待执行，不授权或启动编码，不push/发布/部署；真实微信/材料/真机及生产保持原外部边界。下一阶段可在另行授权并指定实现/独立验收角色后按v0.2实施。

### WP3.2实施开始（2026-10-23）

- 用户已授权按通过的v0.2开发、测试和官方DevTools实操后交独立子Agent验收。起点`cabc023`、工作区干净；根Codex为本任务唯一实现/证据写入者，非产品经理或最终独立验收者。工具Codex，模型沿当前会话配置（不补造未取得ID）；提交停写后交新建非作者Codex/Astra/xhigh验收。
- 已核对协作规则、子计划、当前V6/19表和源码接缝；WSL Ubuntu-Hermes专用checkout、JDK17、Node22、loopbase-pg/55432/loopbase_test可用。旧WP2.2联调进程/库/窗口保留，不在其库跑集成测试。本任务不修改V1–V6、既有内部Point鉴权或扩展申请/通知/预约。
- 先写新本人GET端点的实际HTTP失败反例，随后实施窄只读服务/安全DTO及首页/明细。39组仍待实际留证，不沿用旧360项冒称完成；不勾checkbox/dashboard、不push/部署或启动WP5.2。

### WP3.2实现、自测及原生实操完成，待独立验收（2026-10-24）

- 根为唯一实现/证据写入者，起点`cabc023`；交付本人余额/安全明细三GET及客户首页/奖励与全部变动/详情/原奖、刷新返回和退出。复用WP2.2 proof/link与锁序，SQL白名单及返回前时钟屏障，Point/ID字符串；没有新增迁移、依赖、申请/通知/预约或员工权限。详情见[本轮证据及39组追踪](wp3-2-evidence/README.md)。
- WSL定向新增MemberPointIT **87/0/0/0**，缺本人scope/污染DTO/缺最终时钟屏障三项负对照确实失败并恢复源码；最终全量 **447/0/0/0、20个具体IT防漏通过**。新Page及原WP2.2/资料/Point/T7/T10回归通过，同token在途/已排timer及隐藏动作有证据。测试修正与产品红例分开保存。
- 官方DevTools隔离fake完成老板登记、客户A74/B大整数、奖励/全部变动/原奖/50+7分页、两客户两诊所、同人员工独立、牙医开关、停止/恢复、当前401、GET失败和恢复。最终两份副本各51运行源码哈希核对；同隔离库重启后正常新登录回读，14业务表内容哈希/行数一致。原WP2.2运行资源未动。
- **边界**：390逻辑视口截图已看；scrollWidth无有效值、官方工具缺设备resize，320原生未做；真实微信/手机号材料/同意与真机E01保持外部未就绪，无生产GO。原始CLI/测试时间未重写。
- 本轮实现及证据将提交后停写，再交全新非作者Codex/Astra/xhigh独立验收；当前不是独立PASS。不勾实施计划checkbox/dashboard，不push/发布/部署或启动WP5.2。实现提交号以随后Git及独立报告为准。
### WP3.2独立实现验收通过（2026-10-24）

- 实现与完整证据提交`16157b025841467035a421fe5b2e10ea84996cf9`后根停写；全新非作者`/root/wp32_implementation_acceptance`（Codex/gpt-6-astra/xhigh）对`cabc023..16157b0`只读独立验收，**本地Task PASS，无需修复的实质缺陷**。开始/结束main、clean一致。完整结论、命令和独立日志见[验收报告](2026-10-24-wp3-2-independent-acceptance.md)。
- 独立WSL MemberPointIT **87/0/0/0**、10份新旧Page harness全部通过，进程内去owns反例预期exit1；本人权限/SQL范围/安全DTO/原奖FK、锁序/最终时钟、生命周期/路由及原事件修复逐项确认。作者全量447/20具体IT仅核对，不冒称独立全量复跑。
- 独立核对最终51源码与两副本102文件哈希一致、前后14表快照逐字一致，实际看12/14/15/17/18截图；未改文件/提交或碰原生运行资源。结束后根只接回报告/证据/主记录归档，不改实现及计划checkbox/dashboard；未push或启动后续工作包。
- 本地WP3.2完成；D02的320原生/有效scrollWidth、真实微信手机号能力/材料/同意及真机E01仍待外部验证，不代表诊所试用、身份M5或生产GO。归档提交号以Git为准。
### WP5.2实施子计划与验收用例展开，待独立复审（2026-10-24）

- 用户授权“展开WP5.2实施子计划与验收用例，再交独立子Agent复审”。起点`62b7a595d00b448ad5241b09930d47507c8bcb45`、main/clean；根为计划文档唯一写入者，工具Codex、模型沿当前会话，非产品经理或独立放行者。本轮仅文档，不授权编码。
- 新增[WP5.2子计划v0.1](../docs/superpowers/plans/2026-10-24-dental-point-redemption.md)，明确单笔不冻结、部分兑现/取消余量、现场关联核对、数量更正/结束不重开、旧新申请隔离、V7有限模型及既有账/原重放兼容、OWNER与本人锁序及DTO/幂等/未知结果恢复；54组H24/C12/U10/D6/R1/E1全部待执行。
- 计划冻结提交后交全新非作者Codex/Astra/xhigh只读独立复审，未返回前保持待审。未改应用代码/DDL/测试或运行新增用例，不碰原生资源，不勾checkbox/dashboard、不push/部署或启动WP5.3；WP5.3通知与WP4.1简报明确后置，真实微信/真机边界继续保留。
### WP5.2首轮独立计划复审修订（2026-10-24）

- 非作者`/root/wp52_plan_independent`（Codex/gpt-6-astra/xhigh）只读审查固定`50e77d69d5be2938a65778acf7a70f4270833342`、SHA256`CC96AA635AADD405A2F661D29C231300B1609CD1710602880A0711F711C09643`，结论待修订：两项P2，无其他阻塞。均为静态计划/源码核对，未实现或运行新增测试，首尾main/clean一致。
- P2-1：旧/me/客户/员工Point输出数值ID且Page有Number转换，可能在>2^53先舍入，碰撞pending分区或错跳新兑现。v0.2明确新exchange-summary/context从服务端session/proof输出规范字符串scope，pending只用当前已验证scope；纳入本期消费的旧客户/Point响应→路由→链接/游标全链精度、已知ID载荷双表示及旧重放同值兼容，H05/U08/U09用实际HTTP JSON相邻大ID验证，不重构全部身份接口。
- P2-2：REDEEM_CORRECTION长17，超V5 kind varchar(16)。v0.2统一为REDEEM_CORRECT，H23加列宽及新种类实际可存断言。54组未增加/假执行。
- 根已在独立者结束后接回文档修订；提交冻结后交原独立者定向复核，未获明确结论前仍待审。不改应用代码/DDL、不运行新增用例、不push或部署。
### WP5.2子计划v0.2独立计划复审通过（2026-10-24）

- 原非作者`/root/wp52_plan_independent`（Codex/gpt-6-astra/xhigh）只读定向复核固定`965096039661d503eff5754587ed9947547ebcbd`、SHA256`91BF0A8588EB1396B4DA23CAB2C2845E5710F3FAAE0EB2CDF1E43A0A0670B2CE`，**最终计划PASS，首轮两项P2均闭合，无剩余实质问题**。首尾HEAD/main/clean一致，54组仍全部待执行。[两轮独立报告](2026-10-24-wp5-2-plan-independent-review.md)。
- 独立确认精确scope及旧入口ID链/历史重放兼容、真实JSON相邻大ID断言已落点；REDEEM_CORRECT适配旧列宽，迁移实际可存检查明确。独立者未参与编写/修订，未写文件/提交、未运行新增测试或操作数据库/原生资源；定向复核不冒称重新全审。
- 独立者结束后根只接回计划头/路线链接/报告及主记录归档，不改已审正文和54组，不勾checkbox/dashboard。本轮文档检查通过，代码/DDL/新增测试均未改或执行，不push/发布/部署。后续可另行授权按v0.2实施并明确实现/独立验收角色；计划PASS不是实现或生产PASS。
### WP5.2实施开始（2026-10-24）

- 用户已授权按已复审v0.2开发、测试、官方DevTools实操后交独立子Agent验收。起点`ffa42ca`、main/clean；根Codex为唯一实现/证据写入者，非产品经理和最终独立验收者；执行工具Codex、模型沿会话（未取得具体ID不补造）。提交停写后交全新非作者Codex/Astra/xhigh独立验收，不沿用计划代理自称实现已验。
- 当前已核对AGENTS/协作规划、已审正文、V5/V6和源码/调用方；WSL Ubuntu-Hermes/JDK17/Node22/专用PG可用，仅loopbase_test运行测试，旧WP3.2 PID28767及其库/端口保持不动；旧WP2.2进程已不在，未擅自重启或删除资源。
- 首个真实HTTP红例`wp5-2-evidence/first-red.log`为授权本人提交申请200预期实际404；V7及窄服务/通道初接后2项通过`initial-current.log`，中间`first-green.log`是测试truncate fixture遗漏新表而失败，已补新表，不伪称产品缺陷。当前新增核心矩阵正在串行测试，54组未全部验收，不套用旧447。
- 不开发WP5.3消息/简报/预约，不改V1–V6或旧鉴权；未独立验收，不勾计划/dashboard，不push/部署。最终只按实际日志更新完成状态。

### WP5.2作者实现、测试和官方DevTools完成，待非作者验收（2026-10-24）

- 根为本轮唯一实现者；[作者证据及54组追踪索引](wp5-2-evidence/README.md)。V7增加申请/实际兑现及约束，21表；单笔不冻结/部分兑现/取消余量、现场默认关联与明确不对应、更正差额/原记录和结束事实/新旧申请隔离；本人安全DTO、OWNER写/员工开关只读、原账及旧重放兼容。实际消费的旧客户/Point ID链保留十进制字符串，新scope不读旧/me数值ID。
- 当前WSL全量 **684/0/0/0**、21具体IT防漏门禁通过：[最终日志](wp5-2-evidence/backend-final-full.log)。含原447及新增兑换回归；真实PG等待/两序、6个SQL失败点、8入口排队与8入口末尾真实过期、权限/生命周期/双领取/旧读写/合并、迁移/精确白名单。先前全量一项是两个waiter不必直接都等holder的测试屏障错误，修正为核对两条等待链后完整重跑；失败日志保留，不称业务修复。
- 去关联/结束/范围/DTO/OPEN防护5种作者临时源反例均失败，按原字节SHA恢复/测试库索引恢复后才最终全量；独立者禁止运行改源脚本。Page当前80 POST/100 GET同token交错、四表单pending恢复/本地清标记失败/精确scope/原op/版本冲突/返回分页/铃铛通过；10份既有harness含T7/T10 timer反例通过，进程内去owns预期失败。旧WP5.1两处ID期望、T10铃铛请求收集做必要兼容，旧历史日志未动。
- 官方wechatide-skill 0.3.11：独立库`loopbase_wp52_20261024`/18952、两独立项目实操双方申请/部分/全兑/取消、旧结束更正/新申请、独立现金/抵扣造成不足、缺原因/实际第二设备版本冲突、模拟500与显式核对、员工开关/同人双角色/停止恢复/A-B-乙隔离、大整数/50+6分页/来源返回。所有业务表单走实际HTTP，分页夹具是API生成而非56次原生表单；mock在finally恢复，无业务setData/callMethod/storage注入。
- 同库重启当前jar后新会话回读，16业务表完整行哈希/行数及所有Q/A/P和余额相等；A余额40/当前申请10，B余额9007199254741038/待处理5，bell2。jar161编译类/迁移逐字匹配，55源码+110副本哈希一致；最终22截图校准超长余额字号。仅重启核实归属的WP5.2 PID36093→40759，旧WP3.2 PID28767/18932/库保持原样。
- 390视口实测；官方工具不支持320 resize且scrollWidth为null，**320/有效溢出测量/真实微信手机号与同意/公众号材料/真机E01仍未验证**。本期没有真实转账/通知/诊所试用、身份M5或生产GO；不借本期日志替代WP5.3同事务业务通知事件。
- 作者代码与证据提交后停止写入和共享库测试，交全新非作者Codex/Astra/xhigh固定提交只读验收；尚未收到结论，不自报独立PASS。不勾旧计划/dashboard、不push或部署；作者提交号以Git及后续独立报告为准。

### WP5.2独立验收两项P2修复完成，待定向复核（2026-10-24）

- 实现/作者证据提交`e7b3203b4fb72248ba8dd488a8f2cad763533978`，main/clean后停写交全新 `/root/wp52_implementation_acceptance`（Codex/gpt-6-astra/xhigh）。下午首次派发usage limit无结论；用户20:17继续后实际独立全量**684/0/0/0，21具体IT**、10旧Page/真实新HTTP JSON ID链/去owns负例、jar161类/迁移、55源码+110副本/16表快照均通过，原生仅审作者证据，未自行操作。
- [独立报告](2026-10-24-wp5-2-independent-acceptance.md)首轮**待修订，2项P2**：取消未知结果当前页没有可见核对按钮（MEMBER/OWNER×500/网络/成功后清标记失败6例）；OWNER空栈返回误到本人首页（1例）。原作者JS harness可直接调用方法，未证明WXML实际可达性；独立新探针检查祖先wx:if后暴露7处失败。其余未发现实质业务/权限/事务问题。
- 独立结束交回后根唯一修复`exchanges.js`：复用原pending呈现可见核对区；角色感知goHome同时供空栈back和首页按钮消费。有栈返回不变，无后端/DDL/鉴权修改。原独立探针修后0失败、增强Page/旧10份/ID/去owns反例均通过；不重复未改后端，沿独立684证据。
- 官方DevTools补测双方真实申请取消遇500后当前页核对按钮实际可点并保存原操作；两身份空栈返回正确。正常结束隔离申请6/7，新增恰好2取消操作，完整account/entry/redemption行不变，余额A40/B9007199254741038、当前bell0；这是原D06重启证明之后的业务操作，原快照未改。55源码+110副本匹配新manifest，23/24/25截图归档。[修订索引](wp5-2-evidence/README.md)。
- 修订提交后再次停写交原非作者定向复核；未获结论前不报PASS。320/真实微信/真机外部边界不变，不勾计划/dashboard、不push/部署或开展WP5.3。

### WP5.2非作者独立最终验收通过，本地Task完成（2026-10-24）

- 修订`06e2f8e79bf72185da84a4f3a68df84bd229065e`提交/main/clean后停写；原非作者 `/root/wp52_implementation_acceptance`（Codex/gpt-6-astra/xhigh）只读定向复核e7b3203→06e2f8e，**最终WP5.2本地Task PASS，两项P2均闭合，无剩余实质阻塞**。[最终独立报告](2026-10-24-wp5-2-independent-acceptance.md#最终独立定向复核pass)。
- 独立原probe0失败/exit0，增强Page四表单及80 POST/100 GET/两身份两种返回栈、ID链、10旧harness含T7/T10通过；进程内去owns按预期exit1。只读核验两次正常取消、account/entry/redemption全行未变、OPEN0，55源码+110副本匹配；独立看23/24/25和真实操作日志，未重演原生写入。后端未改，沿首轮独立**684/0/0/0、21具体IT**，本轮不冒称又重跑全量。
- 独立首尾HEAD06e2f8e/main/clean，始终未改仓库/提交，检查结束后交回；根仅归档报告、7份定向日志和状态，不改实现，不勾计划/dashboard。[全部实际证据](wp5-2-evidence/README.md)。
- 本地WP5.2完成。320/有效scrollWidth、真实微信手机号材料/同意/公众号材料、真机E01未验证，不代表诊所试用、身份M5或生产GO；未push/部署，未开展WP5.3。

### WP5.3实施子计划与验收用例展开，待独立复审（2026-10-25）

- 用户要求“先展开WP5.3实施子计划和验收用例，交独立子Agent复审，通过后再开发”。起点`7be63452bc94a3b0bc88197841a06425364eccb0`、main/clean；根为计划唯一写入者，工具Codex、模型沿当前会话（未取得ID不补造），非产品经理或独立放行者；计划PASS前不改应用代码。
- 新增[通知子计划v0.1](../docs/superpowers/plans/2026-10-25-dental-notifications.md)，覆盖业务/事件同事务、提交后有限派发、一次兑现合并、私有冻结正文/旧消息读最新、受理与送达分离、未知禁止自动重发、老板另行联系及原生受限登录回跳；55组H24/C12/U10/D6/R1/E2均待执行。
- 已核对源码尚无通知实现、V1–V7/21业务表及原服务锁序；申请保存不在末端取owner身份锁，逻辑OWNER由派发解析；MINIAPP/电话不能冒充OFFICE_ACCOUNT与实际账号关联。真实账号材料已询问，尚未取得；本轮官方资料读取未成功，不拿旧调研当当前实证，本地fake与真实E组分列。
- 提交冻结后交全新非作者Codex/gpt-6-astra/xhigh只读独立计划复审，收到结论前维持待审。未改源码/DDL/测试、未执行新增用例或触碰旧原生资源，不勾checkbox/dashboard，不push/发布/部署。

### WP5.3首轮独立计划复审PASS，补入非阻塞建议（2026-10-25）

- 全新非作者`/root/wp53_plan_independent`（Codex/gpt-6-astra/xhigh，fork none）只读完整复审固定`2e5cf84b72df1ce911d7162b3aaf5ed16a93cb81`、计划SHA256`DE0ED8663A7EF813F11061E8460DC594E4821704C1F766A87530C2509B2A5609`，**计划PASS，无P1/P2**；起止main/clean及HEAD/SHA一致，未写仓库或运行新增测试。[报告](2026-10-25-wp5-3-plan-independent-review.md)。
- 一项非阻塞P3：OWNER未登录通知回跳在notice-context之前消费`/api/me/tenants`及select-tenant的大tenantId，可能先经Number失真。根接回后在v0.2§6/P3/H19/U07明确真实HTTP全链字符串、单诊所自动/多诊所手选组合验证，不扩大全站ID重构；同时§5/C09明确PatientMergeGuard既有合并拒绝不得放开。
- 55组仍全部待执行。修订提交后停写交原独立者定向复核；未编码/DDL/DB测试/原生操作/真实发送，不勾计划/dashboard、不push/部署。

### WP5.3子计划v0.2独立计划最终通过（2026-10-25）

- 原非作者`/root/wp53_plan_independent`（Codex/gpt-6-astra/xhigh）只读定向复核`2e5cf84..84339c5ad4ab511e6a30550fed9dca125171a3a8`、计划SHA256`C9ADA938063AC87AFFB9F5E40755B2111A188559D43945E40182C7F36B94B329`，**最终计划PASS，非阻塞P3建议与合并边界提醒均落实，无新增实质问题**。[两轮独立报告](2026-10-25-wp5-3-plan-independent-review.md)。
- 独立确认55个唯一编号H24/C12/U10/D6/R1/E2、三份文档范围及diff检查；起止main/HEAD84339c5/clean、计划SHA相同。独立者未写仓库/提交或运行DB/原生/真实发送，结束后根仅接回状态归档，不改已审正文和用例。
- 可按已审v0.2进入实现；当前55组仍全部待执行、尚未改应用代码或DDL。真实账号/当前官方能力核验/真机E组仍未就绪；计划PASS不等于本地实现、真实公众号或生产PASS。不勾旧路线/dashboard、不push/发布/部署。

### WP5.3公众号账号事实补充（2026-10-25）

- 用户补充确认：沿用已注册、尚未认证的服务号；现有可用通知模板尚未确认。根仅同步计划§1.1及报告审后补充，保留独立复审固定提交/SHA，不改已审业务规则/55组用例。
- 此信息不证明真实发送资格；当前官方能力、模板及收件关联仍须E01核验，E02真实发送/真机待执行。本地开发可继续，不新增认证支出，不执行真实发送。本轮未改源码/DDL或运行业务测试。

### WP5.3实施开始（2026-10-25）

- 用户已授权按独立通过v0.2开发、测试、官方开发者工具实操后交全新非作者子Agent验收；真实公众号发送明确暂不验收，E01/E02单独记录外部未就绪。起点`d39b726`、main/clean；根Codex为唯一实现/证据写入者，工具Codex、模型沿当前会话（不补造未知ID），非产品经理及独立放行者。
- WSL Ubuntu-Hermes专用环境JDK17/Node22及loopbase-pg/55432已核对；新增集成测试串行使用测试库，旧WP2.2/WP3.2/WP5.2原生资源保留。先建立实际HTTP/PG红例，再完成同事务通知、有限派发与两端页面/受限登录回跳；不改V1–V7、不新增真实通道/认证支出。
- 55组仍待本轮实际证据，不沿旧684项冒称通过。实现及实操完成提交停写后，交全新非作者Codex/Astra/xhigh固定提交独立验收；不勾旧计划/dashboard、不push/发布/部署。

### WP5.3实现、自测与本地原生实操完成，待独立验收（2026-10-25）

- 根唯一实现/证据写入者，起点`d39b726`；交付V8三张当前通知表、源业务同事务事件、冻结安全正文/兑现合并、锁外有限派发/三态及未知恢复、OWNER联系/核实重试、两端原生列表/详情/受限登录回跳及实际消费的大ID链。V1–V7、账本算法/身份业务不改，无真实通道或新依赖。[证据及55组追踪](wp5-3-evidence/README.md)。
- WSL完整门禁**720/0/0/0、22具体IT防漏通过**；该次NotificationIT34项。之后新增9项真实锁等待/老板转让两序/并发派发定向，当前NotificationIT **43/0/0/0**，与720有重叠不相加。新旧Page/真实HTTP精度/登录回跳/T7/T10通过；去owns负例和/tmp复制源码冻结Java期限负例均确实失败。独立者可按当前源重跑完整集合，作者不冒称已执行当前全量729。
- 新harness红例修复OWNER通知进入旧Point页首读被guard挡住；首轮新夹具和反射探针错误已区分记录。旧时钟用例全量两次失败、单跑通过，经非验收只读子Agent诊断后只加强测试夹具：真实锁等待后以数据库实际过期才放锁，保留原期限及全部HTTP/审计断言，未改登录业务。测试池minIdle0/max6解决保留多套原生服务造成的连接耗尽，旧运行资源未停。
- 官方DevTools独立库/18953、两项目真实tap/input/navigation完成奖励双收件、申请/兑现合并、取消/净更正/旧新申请不足、fake拒绝/未知/禁用、两个POST当前页500原op核对、联系原史、授权回跳/错人跨诊所/D拒绝、双方空栈及大整数50+3分页。52笔分页数据是API准备，弹窗/500 mock范围及finally恢复明确，无setData/callMethod/token注入；23截图归档。
- 同库同jar重启、新登录后12业务表快照/余额逐字相等；随后经真实API显式重试既有FAILED消息，PENDING持久化后进程重启只新增1次attempt，业务/notice内容数不变。当前A53/申请60、B9007199254741144、notice64/attempt65/action5；旧静态快照64/64/4未改写，新增管理动作另有证据。174编译类/迁移与jar、60源码+120副本匹配；旧WP3.2/WP5.2运行资源及WP2.2现场保留。
- 390截图可见检查；320原生/有效scrollWidth、真实微信/公众号/真机未验。用户明确真实公众号暂不验收，已注册未认证服务号的能力/模板/关联E01/E02单列外部未就绪，不阻断本地Task。实现及证据提交后根停写和共享库测试，交全新非作者Codex/Astra/xhigh验收；当前不是独立PASS，不勾旧计划/dashboard、不push/发布/部署。

### WP5.3独立首审发现、修复及待定向复核（2026-10-25）

- 实现提交`e994f92`停写后，全新非作者`/root/wp53_implementation_acceptance`（Codex/gpt-6-astra/xhigh）实际重跑完整**729/0/0/0、22IT防漏通过**，新旧Page/T7/T10/精度回归通过、owns负对照按预期失败；核对原生源码/副本/jar/快照，未重新点击DevTools。[独立报告](2026-10-25-wp5-3-independent-acceptance.md)。
- 独立新增真实HTTP撤权反例确认P2：MEMBER停用/旧GET401后，claim遗漏当前角色仍调用fake受理。首审**待修复**；根接回后只补现有锁前缀内ACTIVE MEMBER校验，新增实际撤权/恢复及两序真实锁等待、显式重试/旧token不复活。当前NotificationIT **46/0/0/0**，不冒称完整732项已跑。
- 修复后新jar174编译类/迁移校准并只重启WP5.3。官方DevTools原生复走停用零attempt、仍停用时手动重试受阻、恢复不自动发、恢复后手动重试一次受理；API明确准备A补加1/停恢复，原生真实点击和24/25截图留证。新快照A54/申请60、notice65/attempt66/action7，原静态快照保留。小程序源码未变，原60/120manifest适用。
- 提交修复与证据后根再次停写/共享库测试，交原独立者定向复核。真实公众号E01/E02仍外部未就绪，320原生/真机未验；不勾旧计划/dashboard，不push/发布/部署。

### WP5.3独立最终验收通过（2026-10-25）

- 原非作者`/root/wp53_implementation_acceptance`（Codex/gpt-6-astra/xhigh）对`e994f92..357d85d4eb344c9a57e131a815770008993b3d23`只读定向复核，**P2已关闭；结合首审，WP5.3本地Task PASS**。[最终独立报告](2026-10-25-wp5-3-independent-acceptance.md)。
- 独立实际执行当前NotificationIT **46/0/0/0**；保留的首审真实HTTP反例在逐字匹配当前生产源码副本 **1/0/0/0（BLOCKED/零attempt）**；/tmp副本仅移除角色检查，4项预期3失败/0错误/0跳过，三个撤权先行情形再次ACCEPTED、领取先行仍通过。真实撤权/恢复与两序、显式重试、旧token不复活均验证。首审完整729/22IT及页面通过与本轮46项定向分别留证，不虚报732项全量。
- 独立再次核对最终jar174项匹配并亲看24/25截图；原生复走为作者实操，独立者未重新点击。测试结束后根仅接回记录归档/恢复测试重写但值不变的旧JSON键序并提交，不更改产品代码、旧计划勾选或dashboard。
- 用户明确暂不验收的真实公众号E01/E02继续**外部未就绪**；320原生宽度/有效测量及真机仍未验。本地Task通过不代表真实通知、诊所试用、身份M5或生产GO；未push/发布/部署。

### WP6.1实施子计划及验收用例展开，待独立复审（2026-10-25）

- 用户要求展开WP6.1子计划及用例，交独立子Agent复审，通过后再开发。起点`47263b8`、main/clean；根为计划/证据唯一写入者，工具Codex、模型沿会话（具体ID未知不补造），非独立验收者。[子计划v0.1](../docs/superpowers/plans/2026-10-25-dental-appointments.md)。
- 当前V1–V8/24业务表，无预约正式实现；本稿覆盖开放设置/停诊、两端单次多笔预约、诊所取得同意后改约、双方确认取消、实际到诊/未到诊、首页/历史分区、结果通知及原op恢复。重点拆明V8通知只连Point来源的V9受限扩展、MEMBER与诊所两角色权限、设置/预约竞争和现有锁前缀、精确scope及通知正文/跳转。
- 55组H24/C12/U10/D6/R1/E2全部待执行。24h提醒及模板/个人计划归WP6.2；真实公众号继续按用户决定外部未就绪，本轮不核验真实发送或新增收费认证，不改旧计划/dashboard、不push/部署。
- 计划提交冻结后根停写，交全新非作者Codex/gpt-6-astra/xhigh只读复审；收到明确PASS前不编码/DDL/新增测试或触碰旧DevTools资源。实际实现及测试执行者启动时据授权如实记录，最终实现验收另用非作者代理。

### WP6.1独立计划复审通过（2026-10-25）

- 全新非作者`/root/wp61_plan_independent`（Codex/gpt-6-astra/xhigh）只读审查固定`47263b8..ad836bd729d07e326830e0490eb86f0dc862d2ac`、计划原字节SHA256`3EF9A73CC78BDC52D5C1585A4A14B9B0782748D0BA25D85EC38786D2BA16471D`，**v0.1独立计划PASS，无未闭合实质问题，不需修订再审**。[独立报告](2026-10-25-wp6-1-plan-independent-review.md)。
- 独立核对55组唯一编号/无缺号、6本地引用、2文件/225行新增、diff检查及首尾main/HEAD/clean；沿实际通知来源FK/余额WXML/OWNERcontext、本人/诊所权限/锁前缀/迁移与恢复接缝核对，未写文件/Git、运行DB测试/原生/真实发送。
- 独立者结束后根只接回报告和计划头部状态归档，已审正文/用例不改。可以按P1进入实现；当前未启动应用代码/DDL，55组仍全部待执行，不把计划PASS写成实现验收。24h提醒/模板仍归WP6.2；真实公众号继续外部未就绪，320原生/真机边界不变。不勾旧路线/dashboard、不push/发布/部署。

### WP6.1实施开始（2026-10-25）

- 用户已授权按独立PASS的v0.1实施，完成测试/官方DevTools实操后交全新非作者独立验收；真实公众号发送明确暂不验收、单列外部未就绪。起点`07509f8`、main/clean，根Codex为唯一代码/证据写入者，实际模型沿会话（未知ID不补造），非独立放行者。
- 已读协作规划、已审计划和当前实际服务/通知/页面接缝，WSL Ubuntu-Hermes JDK17/Node22及loopbase-pg/55432可用，无其他测试运行。先新增真实HTTP/PG反例，再实现V9/预约服务与通知，保留全部旧现场资源；不改V1–V8，不提前做WP6.2提醒/模板、不做真实发送或新认证费用。

### WP6.1实现、自测与本地原生实操完成，待独立验收（2026-10-25）

- 根为唯一实现/证据写入者，起点`07509f8`；交付V9开放/预约/操作三表及通知双来源约束、本人/诊所预约全链、同意改约/双方确认取消、人工到诊和未到诊、实际日期/历史、首页摘要及原op恢复。V1–V8未改、无新依赖。[证据与55组追踪](wp6-1-evidence/README.md)。
- 当前WSL完整门禁 **769/0/0/0，23具体IT全部实际执行**，其中AppointmentIT37项。页面六写恢复、120组同token POST所有权、首页摘要36组旧回包/401及新旧Point/兑换/通知/登录/T7/T10全过；去owns负例确实失败。两份旧可执行harness按端点识别新增摘要GET，旧验收日志及结果未改。首红HTTP缺入口及原生发现通知ID按文本排序均留红例，排序修复后全量通过。
- 官方DevTools隔离库`loopbase_wp61_20261025`/18961实际走完D01–D06：同时间多约、明确选客户代约、同意改约、双方取消、实际日期补记、时间过仍待来诊后人工未到诊、停诊保留原约/拒新约、当前页500原op恢复、错人/跨诊所/D通知权限、BLOCKED/UNKNOWN/旧正文最新目标及来源返回。同库新jar重启前后15表快照逐字相等。6预约/15操作、10消息/9attempt；Point/兑换全空、原铃铛0。
- 最终jar178编译类/迁移校准，64当前源码+三个任务副本192文件匹配；完整业务在owner副本顺序切换身份。customer automator不可用；最后仅角色中文标签变更后owner刷新也断连，用新verification副本原生授权/展开历史核对，业务快照未变。28截图及真实限制分别归档；没有setData/callMethod/token注入，500 mock不伪称服务端已提交。旧运行资源未操作。
- 提交实现和证据后根停止代码/文档写入及共享DB测试，交全新非作者Codex/gpt-6-astra/xhigh固定提交独立验收。真实公众号E01/E02按用户要求**外部未就绪**；320原生/有效scrollWidth/真机未验。不把作者通过写成独立Task PASS，不勾旧计划/dashboard、不push/发布/部署或进入WP6.2。

### WP6.1独立最终验收通过（2026-10-26）

- 实现及作者证据提交`803d374c15bddd41c8e4b0e3665bb5bc6aa36606`后根停写；全新非作者`/root/wp61_implementation_acceptance`（Codex/gpt-6-astra/xhigh）独立审查`07509f8..803d374`，**WP6.1本地Task PASS，无未闭合实质问题**。[最终独立报告](2026-10-26-wp6-1-independent-acceptance.md)/[独立证据与复跑](wp6-1-evidence/independent/REPRODUCE.md)。该代理未参与本次计划/实现/修复，未重新点击DevTools，结论不由根自审出具。
- 独立完整首跑769/0失败/1隔离目录错误/0跳过，AppointmentIT37通过；缺旧证据输出目录导致NotificationIT写JSON异常，补目录后46项全过。保留其他类首跑报告、替换同一Head通知类后，集合769/0/0/0，23具体IT防漏通过。不是一次全绿，不能将46项与769相加。作者先前最终全量769/0/0/0仍有独立原日志。
- 独立新增19+1项通过：同op并发、6对状态竞争、撤权/转让对代约/设置8个两序、source锁等待后实际登出/过期回滚、54条历史/影响分页、混合锁压力及真实HTTP大版本。新旧Page/T7/T10、独立HTTP精度链及所有权负例通过。临时专项首编译夹具类型错误与改正后执行分别归档，不算产品缺陷。
- 独立编译178类/迁移与现场jar匹配，64源码/192副本及15表重启快照、2026-10-26只读快照一致；亲看14/21/23/26截图。验收结束释放共享DB后，根接回原报告/168项原始证据及状态归档，仅写文档证据，不改产品或重跑已通过测试。
- 真实公众号E01/E02继续按用户要求**外部未就绪**；320原生/有效横向测量、真机、诊所试用未验。本地Task PASS不等于真实送达、M5或生产GO。未勾旧计划/dashboard、未push/发布/部署或进入WP6.2。

### WP6.2实施子计划及验收用例展开，待独立复审（2026-10-26）

- 用户要求展开WP6.2计划和验收用例，交独立子Agent复审，通过后再开发。起点`01706ff644ff7e690a07e0bea17f3f0e61f531d1`、main/clean；根为计划/证据唯一写入者，工具Codex、模型沿会话（具体ID未取得不补造），非产品经理或独立放行者。[子计划v0.1](../docs/superpowers/plans/2026-10-26-dental-visit-plans.md)。
- 按已验WP6.1当前V9/27表细化公共模板、个人快照/稳定步骤、实际完成日推算及多计划单笔预约；拟V10五张有限表/预约关联/提醒第三来源和双阶段领取，不改V1–V9。63组H28/C14/U12/D6/R1/E2均待执行；具体模板由诊所认可，中性测试例不当医学默认。
- 提醒单列保存时≥24h任务、存量未来受限补齐、到期事件与provider领取再次核对、改约/取消/到诊两序及OWNER旧版本重试防护。真发送沿用户决定外部未就绪，不新增真实适配、认证支出；320原生/真机与诊所内容核验分别留界。
- 本轮仅计划/复审，无应用/DDL/测试实现或DB/DevTools操作。提交冻结后根停写，交全新非作者Codex/gpt-6-astra/xhigh只读复审；实质问题接回修订并定向闭合，未收到独立PASS不编码。计划PASS不等于实现验收，不勾旧计划/dashboard、不push/发布/部署。

### WP6.2首审P2修订，待独立定向复核（2026-10-26）

- 全新非作者`/root/wp62_plan_independent`（Codex/gpt-6-astra/xhigh）只读审`01706ff..1c2d96b`、原SHA`EA63FF010B1E84019375EF6788ACBE23C5722E2B9BE4015B7E04498C168CF5F8`，首审1项P2、暂不PASS：[复审报告](2026-10-26-wp6-2-plan-independent-review.md)。尾部删步限制收窄原UI/UX/原型能力，H05还混淆已完成不可改与有史未完成可调参数。
- 独立者结束后根接回文档写入，修v0.2允许删任一未完成无预约史步骤、保留其他稳定ID/相对顺序/快照并重算位置与预计；细分有史步骤可改参考但不可删，H05/U04加入中间删C保留D、C03加与预约两序。其余规则不扩展，63组仍待执行。
- 修订提交后再次停写交原独立者定向复核；未收到最终结论不编码/DDL，不写作者自审PASS。无DB/后端/DevTools/真实发送运行，不勾旧计划/dashboard、不push/部署。

### WP6.2独立计划最终复审通过（2026-10-26）

- 原非作者`/root/wp62_plan_independent`（Codex/gpt-6-astra/xhigh）对`1c2d96b..447a621dea26e5d51ff0e9183707f014151f320c`定向复核，原计划SHA`F70F4065458D91FED2843C0D35F10B0527B6EC93DF437030772DEFA632D86224`，**v0.2独立计划最终PASS，唯一P2闭合、无剩余阻塞项**。[最终报告](2026-10-26-wp6-2-plan-independent-review.md)。
- 删除中间无史未完成步骤/稳定ID和相对顺序保留、已完成与有史未完成的区别、删步vs预约两序及位置唯一延迟检查均获确认；未扩展重排/事实覆盖/旧约换绑。63组编号唯一，7个原本地链接、diff/HEAD/SHA/clean均独立核对。
- 独立者结束后根只接回报告、本计划头部状态和主记录归档，新增报告链接后8个本地链接核对；已审正文/用例不变。不改应用/DDL/测试，无DB/DevTools/真实发送运行，63组仍全部待实现执行；后续可按P1–P6开展实施及全新非作者实现验收。
- 本轮本地提交以Git为准，不勾旧计划/dashboard、不push/发布/部署。诊所模板认可及真实公众号、320原生有效测量/真机/试用边界保留；计划PASS不等于功能已完成或生产GO。

### WP6.2实施开始（2026-10-26）

- 用户授权按已审v0.2实施，完成测试/官方DevTools实操后交全新非作者独立子Agent验收。起点`e50c523d4d6db944098b6a2ed75e970f9844e511`、main/clean；根Codex为唯一代码/证据写入者，工具Codex，模型沿会话（具体ID未知不补造），非产品经理或独立放行者。[本期证据](wp6-2-evidence/README.md)。
- WSL Ubuntu-Hermes JDK17/Node22及loopbase-pg/55432可用，无其他Maven/DB测试。先新增真实HTTP/PG反例，再V10/计划与关联预约/持久提醒/两端页面；V1–V9及旧现场资源保留。不把63组计划用例或既有769项当本轮已执行。
- 真实公众号按用户决定外部未就绪，无真实适配/认证费用；诊所内容、320原生/真机边界单列。实现结束提交停写后，另用全新非作者Astra/xhigh独立验收；不勾旧计划/dashboard、不push/发布/部署或进入WP4。

### WP6.2实现、作者测试及官方DevTools实操完成，待独立验收（2026-10-26）

- 用户要求继续完成实操/独立验收、发现问题修复复核并commit。根为唯一代码/证据写入者，base仍`e50c523d4d6db944098b6a2ed75e970f9844e511`，模型沿会话（具体ID未知不补造）。[实现证据/63组映射](wp6-2-evidence/README.md)。V10新增5表/总32表，模板快照、稳定中间删步、实际完成及多计划预约、24h持久任务和领取阶段再核验、两端UI已实现，旧V1–V9不改。
- WSL最终全量**818/0失败/0错误/0跳过**，24具体IT逐类防漏；VisitPlanIT48与Policy1是其中子集，不与前序62/85/49相加。新旧Page/T7/T10最终全绿，包括五写表单恢复、125同token在途POST边界、大ID真实HTTP链；去领取阶段核验及去流程owns的隔离负对照均真实失败。编译/夹具错误和产品红例分列保留。
- 官方DevTools六路径实际点击/填写/确认完成：模板v2不改个人v1、同客户双计划及单次并存、到诊与实际完成分离、中间删步保留稳定ID、临近不补提醒、取消/改约旧任务停止、UNKNOWN业务保留/OWNER核实重试与联系、D无老板管理权限/错人跨诊所拒。修复未知计划预约恢复阻断、旧提醒联系待办复活、已约仍称尚未预约及通知误称单次；对应红绿及最终原生截图留证。
- 专用DB18962/本轮两自有项目，外置测试launcher只改fake提醒扫描/领取时钟，鉴权/DB保存时钟不改，未SQL改预约/注入token/setData/callMethod。20业务表重启前后数量/行SHA完全相同；184生产class/迁移与运行jar匹配，68源码×2副本一致。原生日志、32截图及manifest单列；旧历史HTTP夹具还原。
- 提交后根停止代码/文档写入及共享DB测试，交全新非作者`/root/wp62_implementation_acceptance`（Codex/gpt-6-astra/xhigh）固定提交独立验收。当前**待独立实现验收**，不自称Task PASS；真实公众号、诊所模板认可、320有效测量/真机/试用继续外部未就绪或未验。无push/部署/下一阶段，旧计划/dashboard不勾。

### WP6.2独立最终验收通过（2026-10-26）

- 作者提交原`08521a29403e71f2de6de06f8f5491081707fae3`后停写，全新非作者`/root/wp62_implementation_acceptance`（Codex/gpt-6-astra/xhigh）审`e50c523..08521a2`，**WP6.2本地Task PASS，无未闭合实质问题**。[最终独立报告](2026-10-26-wp6-2-independent-acceptance.md)/[独立证据与复跑](wp6-2-evidence/independent/REPRODUCE.md)。该代理未参与本次计划/实现/产品修复，未重新点击DevTools，独立性以代理身份和实际职责分离为准。
- 续作因外部历史调整当前产品提交为`abd7fe68686ddb2228d661a430e75c54b9cea879`；独立和根均git diff核对相对原08521a2仅根README新增1行，本期产品/测试/计划/证据不变。旧固定对象仍可核对，不改写本期历史证据。工作区未知未跟踪`notes/2026-10-26-direction-review-and-lightweight-route.md`保留、不纳入本次提交。
- 独立完整全量**818/0失败/0错误/0跳过，一次全绿**，24具体IT防漏；Page19正向+1流程负例与本次生成大ID HTTP fixture再跑通过。独立专项首跑24/1失败/0错误/0跳过为鉴权等待误判业务先行的夹具错误，保留首版源码/XML/日志；修暂停点并加认证锁探针后**25/0/0/0**，产品代码未改。各批计数不相加冒称新全量。
- 独立专项实际PG等待/两序包含计划完成/调整/预约、6类预约变更与领取、双扫描/同op、52条模板分页、终态重约/开放设置/真实MEMBER撤权；去领取核验隔离负例1/1按预期失败且原XML明确provider误调用。负例结果解析名称错误已纠正，仅核对原结果，不把解析问题写成产品失败。
- 独立编译184类/迁移与现场jar、68源码×2副本、20业务表重启前后/当前只读快照一致；亲看8张关键截图并区分旧18/27与最终19/30–32。所有测试已结束、共享loopbase_test其他客户端0后根接回原报告/最小原始包，仅归档证据与状态，不再改产品/重跑已通过测试。
- 真实公众号发送按用户决定继续**外部未就绪/本轮暂不验收**；诊所模板认可、320有效测量/真机/试用未验。本地Task PASS不代表真实送达、身份M5或生产GO；未push/发布/部署，不进入下一阶段，不勾旧计划/dashboard。
- 独立最终归档264433字节/108条目包SHA256 `fe02deb9125a648226c97a0c8d45c40613aed3a594d59b3c583a439c557537e8`已核验后接回。[最终只读审计](wp6-2-evidence/independent/final-audit.json)确认208产品文件内容一致；外部历史调整后的Windows CRLF差异与副本历史原始SHA分开核对，未冒称当前原始字节相同。前序审计夹具/换行断言失败及最终成功日志均原样保留，无额外Maven/Node复跑。根只写本期报告/证据/状态，未知方向文档保持原状。

### 剩余工作路线同步用户确认的轻量化处理（2026-10-26）

- 用户先同意[方向复审处理反馈§0](2026-10-26-direction-review-and-lightweight-route.md)，随后要求将处理决定反映到工作计划。根接回本轮文档写入，工具Codex、具体模型ID沿会话未知；仅修改该反馈文档、[工作路线C2/C2.1/C5](../docs/superpowers/plans/2026-09-06-business-path-to-gate-one.md)及本主记录。原非本任务方向文档现已由用户明确授权处理，不再沿用前轮“未知归属不可修改”的边界；不改其余历史证据或已验收子计划。
- WP4.1仍为下一任务：先展开实施子计划及验收用例，定向独立复审通过后开发。保留累计/简单日期范围统计、历史日期与纠正口径、两个默认关闭的独立查看开关、联系约定处理的持久状态/旧页冲突及来源覆盖说明；首屏聚焦今日事项，详情分区。有限SQL及明确查询结果类型，不建通用统计平台。
- 不设前置全仓格式化/校验异常operationId抽取或DTO迁移；仅在确需修改文件时有限纯格式化、单独提交并验证受影响行为。配置安全列为WP7.1真实部署前准备项，不阻塞WP4.1；provider/预算/出站隐私在WP4.2前明确。同步模型仍绑定事实来源/哈希并拦截旧身份/旧事实回包，不静默删除备注摘要。
- WP7.1复用已有任务证据，只补关键组合/未覆盖恢复；备份恢复与提交后事实/消息恢复不互相替代。可先完成老板单边就绪子范围并进行相应两周观察，与WP4.2推进并行；完整依赖仍保留，局部试用不代表客户侧/AI/真实送达或全任务通过。不删除历史证据，不把临时目录作为唯一证据。
- 本轮仅落实用户确认意见到路线，未新增应用/DDL、运行后端或DevTools测试、部署/真实调用/试用，也未产生WP4.1子计划或独立PASS；不勾历史任务、身份M5或dashboard完成状态。下一阶段具体执行与验收角色仍待子计划指定，本轮不创建代理或派发实现。

### WP4.1实施子计划及验收用例展开，待独立复审（2026-10-26）

- 用户要求按更新后的路线展开WP4.1及用例，再交独立子Agent复审，通过后再开发。起点`47b3d29`，带入本对话已授权且根所有的路线/处理反馈/主记录改动；根为唯一计划/归档写入者，工具Codex、实际模型ID沿会话未知。[子计划v0.1](../docs/superpowers/plans/2026-10-26-dental-briefing.md)。不将计划写成实现。
- 保留累计/期间直接二级人数、C实际推荐日与未知历史口径、Point分类/实际兑现/余额与申请余量、今日变化、事实摘要及覆盖说明。首页少量主要事项，详情分区；两个独立默认关闭查看项及服务端裁剪，不能从简报漏出Point。联系约定版本、处理清当前日期及CONTACT_PROCESS历史、旧op兼容纳入；拟V11窄改动及1张设置审计表，不动账本/预约事实，不先做公共工具平台或全仓重构。
- 26组H12/C4/U6/D2/R1/E1全部待执行；真实锁等待、未知恢复、JOIN放大/精度、旧页处理新约定、权限四组合、迁移/原生与外部边界分列。WSL脚本/DB与官方DevTools各自留证，不以先前818项当本轮测试。
- 计划/路线/反馈/主记录固定提交后根停写，交全新非作者Codex/gpt-6-astra/xhigh定向独立计划复审，实质问题修改后复核，未收到PASS不写应用/DDL。实现及最终独立验收角色另行实施时指定；本轮无后端/DB/DevTools/模型/真实公众号运行、部署/付费/试用，不勾旧计划/dashboard，不push。

### WP4.1首审P2修订，待独立定向复核（2026-10-27）

- 全新非作者`/root/wp41_plan_independent`（Codex/gpt-6-astra/xhigh）上轮因用量限制中断、未给结论；用户继续后核对`3543d135b4fa3f1f85f9ce32ed2eb25f8e5f52be`/clean及原计划SHA`37D105B79F1A85E206B731BB59741BED633456579025DF308A2CE460A1FF551C`，恢复首审，给1项P2、**尚不PASS**：[原报告](2026-10-26-wp4-1-plan-independent-review.md)。26组和8个引用通过定向文档核对，不算实现执行。
- 问题为新版精确actor/tenant/role scope不能自动找到旧patients共享pending key，服务端旧CONTACT op回放本身不足。独立者停写后根接回文档修订v0.2：补旧前缀及member_access兼容、受保护精确context/原op与登记证据核对；确证才恢复原payload/op，缺版本不补号/换op，NOT_FOUND不当未提交证明；归属/role/旧大ID无法确证则保留隔离及可见提示、不回显旧私有内容、不自动发送/删除。必要时只补窄只读核对接缝，不建迁移平台。
- U03扩充升级前未知结果的已提交/未执行两类、搬移存储失败/双key、REGISTER/REFERRAL/member_access不丢及旧核对回包失效；C01原op不清后续新日期规则保留。无应用/DDL/Page/DB/DevTools测试或配置变化。修订固定提交后根再次停写，仅交原独立者定向复核；未收到最终PASS不编码、不勾旧计划/dashboard、不push。

### WP4.1独立计划最终复审通过（2026-10-27）

- 原非作者`/root/wp41_plan_independent`（Codex/gpt-6-astra/xhigh）只读定向核对`3543d13..f5a865b6f6c125e522aec2416a116237949af575`、原计划SHA `0A91A07E3852C90CF9E7012FE05BAA9F18042C0F82266127A366A2022A11902F`及首尾main/clean，**v0.2独立计划最终PASS，首审唯一P2闭合，无剩余计划阻塞项**。[首审及最终原结论](2026-10-26-wp4-1-plan-independent-review.md)。
- 确认旧pending识别、精确归属/原payload及op保留、缺版本零写、歧义隔离、搬移失败恢复和U03升级场景闭合；C01不清后续日期断言保留，未扩大成旧页全面升级平台。未重审未受影响范围，不将静态反例记成已实现故障或已跑用例。
- 独立者停写后根仅接回原结论追加报告、同步子计划头部/路线及反馈状态；已审正文固定于f5a865b，业务/用例不变。26组仍全部待实现执行，没有应用/DDL、WSL后端/DB/Page/DevTools、真实模型/公众号或部署/试用运行；计划PASS不等于实现Task/真实送达或生产GO。不勾历史任务/dashboard、不push，下一步可按子计划P1–P5另行进入实施及非作者最终验收。

### WP4.1实现与作者验证完成，待独立验收（2026-10-27）

- 根Codex为唯一实现者（具体模型ID未知），从`2a8df3891505e48dc2e48b0a6c00e3f410e7c17e`按已审v0.2完成事实简报、推荐统计/来源、独立查看开关、联系版本/处理及旧pending核对恢复；不做WP4.2或真实公众号发送。[作者证据及26组映射](2026-10-27-wp4-1-implementation-verification.md)。
- WSL最终完整集合845项、25个IT类/33报告，0失败/错误/跳过。执行通道中断后按缺失类续跑并逐类防漏；早期837项不是最新计数。新Page116项、全部受影响member-read调用页、T7/T10及隔离负对照通过。收尾scope-switch反例先失败2PUT对1预期，修复已验证scope和固定原token，存储读失败不沿用旧scope内存。
- 官方DevTools实际输入/点按：推荐图及日期、更正后原奖保留、联系处理/旧页409/500原op、四开关组合、当日预约改出/保留变更、客户申请6与实际兑现3后余量3/总余额27；另一角色不能恢复老板原op，老板新登录核对一次。当前源码/副本和Jar/编译字节一致，V11/33表；最终重启14表一致，联系版本7/设置版本5。390已测；320/真机、真实服务号认证/模板/送达外部未验。
- 固定提交后根停写/停测试，交全新非作者独立子Agent验收，未收结论不称Task PASS、不勾历史任务/dashboard、不push。

### WP4.1独立首审P2修复，待定向复核（2026-10-27）

- 全新非作者`/root/wp41_implementation_acceptance`固定`c39d487f2cacc6fa48686cfbd22c036cfca2da77`，独立49项HTTP/PG、116项Page及调用页/T7/T10通过；新反例证实REGISTER已有联系备注/日期却被简报说成未记录，首审本地Task不PASS。[原报告与26组边界](2026-10-27-wp4-1-independent-acceptance.md)。调用时指定Codex/gpt-6-astra/xhigh；代理自身无法读取模型ID，报告未补造自证信息。
- 独立者停止后根接回唯一写入，只改集合SQL的联系表达优先级：当前日期→既有联系历史→当前非空情况备注→未记录，不把普通备注说成已联系、不补写事实。HTTP四组合在原SQL下3失败，修复后BriefingIT31项全通过，Page116复核通过；旧845完整集合保留为修复前证据，未因定向测试冒称新全套。证据见[作者修复交接](2026-10-27-wp4-1-implementation-verification.md)。
- 官方DevTools旧包实际登记第4位客户后复现，再换修复包只读核对同一条：日期/原话/版本1保留、历史仅REGISTER。最新运行包/副本证明与14表重启相等快照已更新，旧包日志/证明/快照另存pre-contact-fix-*；截图31–34。无真实发送或业务SQL补写。
- 修复固定提交后根再次停写停测，交原非作者定向复核；仍待独立最终验收。真实公众号、320/真机/诊所模板认可边界保留，不push/部署、不进WP4.2、不勾历史计划/dashboard。

### WP4.1独立最终本地验收通过（2026-10-27）

- 原非作者`/root/wp41_implementation_acceptance`（调用配置Codex/gpt-6-astra/xhigh）对修复提交`0d6d005dc0cab4ee8730f75cdb5dc717720da549`定向复核，**本地Task最终PASS，唯一P2闭合，无新实质问题**。[最终独立报告](2026-10-27-wp4-1-independent-acceptance.md)/[独立原始证据](wp4-1-evidence/independent/final-check.log)。产品初次实现`c39d487f2cacc6fa48686cfbd22c036cfca2da77`，任务base仍`2a8df3891505e48dc2e48b0a6c00e3f410e7c17e`。
- 独立新副本真实HTTP/PG复跑原反例+四组合**5项全通过**；首轮独立49项、116 Page及调用页/T7/T10分别保留，不叠加冒称修后全套。作者修复后31项BriefingIT/116 Page全绿，845完整集合仍为修前分段补齐证据。
- 独立编译与当前运行Jar/仓库编译7条目逐字相同，72 UI文件与原生副本逐字相同，fake config隔离差异单独核对；14表before/after/当前单次REPEATABLE READ READ ONLY快照相同、V11/33表，客户4原话/日期/版本1/仅REGISTER历史保留；亲看31–34，未把作者点按全流程或重启动作当独立实操。
- 独立者停写停测后根仅接回报告/4份final-*证据及本期状态归档，不改产品或重复已通过测试。真实公众号依用户决定继续外部未就绪/本轮暂不验收；320、真机/真实手机号授权、诊所模板认可未验，本地Task PASS不等于真实送达、M5或生产GO。不push/发布/部署、不进WP4.2、不勾历史计划/dashboard。

### WP4.2子计划与验收用例展开，待独立计划复审（2026-10-27）

- 用户要求展开WP4.2计划/用例，交独立子Agent复审通过后再开发。本轮仅文档，起点`48476d4`、main/clean，根Codex为唯一计划/归档写入者（具体模型ID未知），不是独立验收者/产品经理。[子计划v0.1](../docs/superpowers/plans/2026-10-27-dental-ai-summary.md)。
- 本轮用户明确DeepSeek / `deepseek-flash`，每日费用上限待定，**暂不允许真实客户数据出站**；不将脱敏、统计/日期/hash等真实派生内容当获准。正常数据库来源真实出站固定拒绝；真实调用仅从零人工虚构样例，预算/凭证及当次次数/总额授权未就绪零调用，不能以mock代替真实模型验收。
- 计划涵盖客户概览备注摘要及首页/简报整理、原话/事实/建议分开、同步短事务前后来源及权限重验、一张有限V12派生/调用核对表、费用预留/未知保留、不建队列、独立Page所有权及原op只读恢复。29组H12/C4/U6/D3/R1/E3全部待执行；既有业务/Point/预约/公众号规则不改。
- 本轮核对当前源码/规格及DeepSeek官方Chat/JSON/Thinking文档，无应用/DDL/测试实现，无WSL后端/DB/Page/DevTools/真实API/密钥或付费操作。冻结提交后根停写，交全新非作者Codex/gpt-6-astra/xhigh定向计划复审；问题修订复核，未收到独立PASS不编码，不勾历史计划/dashboard、不push/部署/试用。

### WP4.2独立计划最终复审通过（2026-10-27）

- 全新非作者`/root/wp42_plan_independent`（调用配置Codex/gpt-6-astra/xhigh）核对`48476d4..7a7591afeff2b30ddd923816dedd12b319878f0b`、原计划SHA256 `F72E560A7DC67CE552B819E0A8E5BBE33D58D22847530EB72AEF53F3B468D545`和main/clean，**v0.1独立计划最终PASS，无实质P1/P2/P3**。[原报告](2026-10-27-wp4-2-plan-independent-review.md)。29组编号唯一、7个原本地引用及三份文档一致，定向核对当前接缝及官方协议；不算产品运行通过。
- 报告明确既有约束的实施含义：共享原op核对按持久kind/目标鉴权，PATIENT_NOTE不附加简报开关权限；无备注golden验证零调用/事实回退，其余有调用条件的样例才核对真实返回/usage。另确认网络等待前后来源/权限、语义校验边界及真实数据双重拒绝，无需扩大为队列/租约或公共平台。
- 独立者停写后根仅接回报告、计划头部/路线最新入口和本主记录归档，已审正文固定于`7a7591a`不变；本轮没有编码/DDL、后端/DB/Page/DevTools/真实模型运行或密钥费用操作。29组仍待实施；计划PASS不等于本地实现/真实模型/现场验收。
- DeepSeek/deepseek-flash已定，预算数值/币种及保守预留可用性、独立凭证、当次人工虚构样例次数/总额授权仍待就绪，缺失则零真实调用；真实客户及其派生值继续禁止出站。后续可另行授权本地实施，外部未齐不能报完整WP4.2 PASS；不push/部署/试用、不勾历史任务/dashboard。

### WP4.2按用户纠正改为provider可配置，待定向复审（2026-10-27）

- 用户明确不能绑定DeepSeek，应通过配置文件设置provider/BaseURL/model/api_key。根接回文档写入，起点`a5b2040`/clean，修[子计划v0.2](../docs/superpowers/plans/2026-10-27-dental-ai-summary.md)及路线；DeepSeek仅示例，首期一个Chat Completions兼容客户端，不预建厂商路由平台，不承诺跨协议只改URL。
- 通用`loopbase.ai.provider/base-url/model/api-key`及本期必要能力配置，替代口头DeepSeek专属Key字段；不给其他provider自动复用旧字段。启动加载整套配置、同请求不串URL/key，能力差异不强发DeepSeek字段；地址校验/禁重定向、来源含非秘密配置指纹、原op/旧结果及换provider不清日预算/旧预留纳入原H02/H08/H11/C04/E01/E02，29组编号不新增。
- 真实客户及其派生值对任何provider继续禁止出站；预算/对应凭证/当次调用授权仍未齐则零调用，一家通过不当全部provider通过。未读写实际密钥文件、无应用/DDL/后端/DB/Page/DevTools/API/费用操作；旧v0.1报告保留历史结论，v0.2待原非作者独立定向复核。冻结后根停写，不push/部署或进入实现。

### WP4.2可配置provider独立计划通过及本地env准备（2026-10-28）

- 原非作者`/root/wp42_plan_independent`（调用配置Codex/gpt-6-astra/xhigh）对`a5b2040..0efd597c7a9a9697355cb7b2ea8568cb5e4ac01a`独立增量复核，v0.2原SHA256 `83EE3E0EE35AC66AC66D37F9D9326629E06F46173A038C56B97C8CEAE3A0019B`，**最终计划PASS，无实质P1/P2/P3**。[增量报告](2026-10-27-wp4-2-plan-independent-review.md)。29组及8个本地引用完整，三份文档一致；未开展产品测试或真实调用。
- 独立者停写交回后根仅归档报告、计划头部/路线最新入口及本主记录，已审正文保持`0efd597`不变。用户随后明确要求将DeepSeek配置写入`D:\Project\LoopBase\loopbase-local.env`；已确认该文件忽略且未跟踪、不是链接，保留其他配置及既有Key，将旧厂商专属Key字段迁为通用`loopbase.ai.api-key`，不展示/记录值。
- 本地env设置通用provider=deepseek、base-url=https://api.deepseek.com、model=deepseek-flash及json-output=true/thinking=disabled，**mode=disabled**。只核对配置完整、Key原值保留及Git忽略，不验证凭证有效性；实际env不入Git或证据文件。不因用户要求写配置而启动应用、外发数据或产生费用。
- 本期仍只有计划及本地配置准备，无应用/DDL实现、后端/DB/Page/DevTools或真实API运行。每日预算/币种及当次调用次数/总额授权待明确，真实客户及派生数据对任何provider继续禁止；后续另行授权实施，计划PASS不等于实现或真实模型验收，不push/部署/试用、不勾历史任务/dashboard。

### WP4.2实施开始（2026-10-28）

- 用户授权按已审v0.2开发、完成测试及官方DevTools后交全新独立子Agent验收；真实LLM测试按env额度，只用从零人工虚构样例。起点`af55000`/main/clean，根Codex为唯一代码/证据写入者（实际模型ID未知），非产品经理或独立放行者。[证据入口](wp4-2-evidence/README.md)。
- 已核对JDK17/Node22/专用PG；接缝沿已批计划HTTP/PG、Page/WXML、原生及真实人工样例。初读本地env三额度仍为0，已向用户请求保存更新；不影响本地实现，正额度可读前不发真实调用。不打印/归档Key，不接触其他项目凭证、旧原生库或生产。
- 计划实现V12有限派生/核对表、受保护来源/权限、通用可配置兼容适配与双重隐私拒绝、费用及原op、独立UI所有权。完成作者证据并提交停写后另交全新非作者Astra/xhigh独立实现验收；不以计划PASS/前轮845代替，不push/部署/真实客户数据出站。

### WP4.2本地代码与测试检查点，原生及独立验收尚未完成（2026-10-28）

- 根Codex从`af55000`完成已审v0.2范围：V12一张整理/调用核对表、当前来源/权限及短事务前后重验、通用兼容provider客户端与DATABASE双重出站拒绝、费用预留/原op、三个既有页面共用只读组件；未接入对话、业务自动执行或CRM扩展。[作者核对与29组状态](2026-10-28-wp4-2-implementation-verification.md)/[原始证据](wp4-2-evidence/README.md)。这只是作者检查点，不是独立实现PASS。
- 最终冻结源码WSL完整门控**900项、37报告、27个具体IT类全部执行，0失败/错误/跳过**；此前894全套和50/56定向分别保留，不叠加计数。组件/父页面149项、既有WP4.1页面116项及受影响调用页/T7/T10通过；旧HTTP导出五份运行后恢复。红例保留：端点404、认证完成回滚500、父页面动作未同步失效、首页顺序、引用不匹配/重复保存原话。已修复并复核，引用仅存位置，当前受保护原文还原。
- 当日Point变化、推荐纠正、今日预约改出、整理中关闭权限/停诊及隔离来源时钟跨日已核对；未来日期之间的无关改约保持当日结果有效。并发争最后预留观察到两笔真实PG锁等待；未知费用不释放、换provider/币种不清旧累计。V11升级原33表逐表相等、V12/34表及架构墙通过。
- 官方DevTools隔离人工环境实际选老板身份、输入/保存客户原话及联系日期，看到“资料已保存”与独立RUNNING模拟整理。之后Windows锁屏，按computer-use锁屏规则停止鼠标操作，只读再核对仍锁定；余下老板/牙医、失败恢复及隐私禁用实操、最终视觉未验。已用WSL重建/重启仅本任务18942实例：14业务表及派生表前后相等，运行Jar/全部编译类/隔离测试替身与当前一致；UI源副本相同，**不等于已验证最终渲染**。未setData/callMethod或注入token冒充实操。
- 用户确认单位人民币；已保存env实际daily=10、当次max-calls=1/cost-limit=1，正常mode保留disabled。人工固定六例runner使用独立空建库/固定run-id、同一校验及预留链路；按当前峰值价格/保守输入上限预留2.105344元，现额度导致5例BUDGET拒绝、无备注1例零调用，**0真实调用/0费用**。这不是凭证有效或真实语义验收。已询问保留现额还是由用户改为最多10次/3元，未代改、未因等待视作同意；真实客户及其派生值对任何provider仍禁止出站。
- 本地检查点归档提交后等待桌面解锁及额度决定，再完成原生/真实人工样例；按用户指定顺序，**尚未派发独立实现验收**，不复用原计划Agent的PASS。真实公众号、真机/真实授权、诊所内容认可、试用/生产继续未验；不勾历史计划/dashboard，不push或发布，不宣告完整WP4.2通过。

### WP4.2原生与真实人工样例完成，准备独立实现验收（2026-10-28）

- 用户明确授权env更新为最多10次/3元，每日10元不变，并解锁桌面。根继续为唯一写入者；前检查点`98a4f38`。新增修改仅原文拼接标点去重（先红后绿）、组件按钮显式class、定向测试/人工真实runner及验收证据，不改变业务事实/生产隐私规则。
- 当前WSL完整门控**901项 / 37报告 / 27个具体IT全部实际执行，0失败/错误/跳过**；定向57项、当前组件149项、WP4.1页面116项、既有调用页/T7/T10包装全部通过。[全套](wp4-2-evidence/full-backend-resume.log)/[分类计数](wp4-2-evidence/full-resume-reports.json)。历史五份HTTP导出恢复。
- [原生实操](wp4-2-evidence/native/flow.md)：老板登记/空备注/校验/长原话、取消等待及同op核对、派生写失败500/重启及同op未知、老板/牙医切换、简报关闭与开放但Point关闭、默认生产适配器PRIVACY拒绝，均已实际操作并核对状态。原始事实不因整理异常/核对而回滚。390px实测；320px/真机未测。源码副本、运行包、实际渲染证据分别记录；未用setData/page方法/token注入代替实操。
- [真实六类人工样例](wp4-2-evidence/live/semantic-review.md)：共6次真实deepseek-flash调用，5条READY/1条INVALID_OUTPUT拒绝，空备注零调用。首次日期拒绝后，显式新op复测通过；原op重放账目逐字节不变、无新增调用。保守峰值计费结算0.006282元，**不是provider实际扣款账单**；在10次/3元额度内。不发送真实客户或其派生数据；正常env仍disabled，Key保持ignored/untracked。
- D01–D03、E01/E02现有证据替代旧pending/BUDGET-only状态；H/C/U/R沿当前测试与原29组映射。默认生产来源DATABASE即使real配置仍双重拒绝，原生真实API调用为0；其6条模拟记录不混入真实用量。真实公众号、真机授权、诊所认可、试用/生产继续未验。
- 本次证据提交后根停写停测，交全新非作者Astra/xhigh独立验收；**当前仍待独立结论，不自放行**。不push/发布/部署、不改历史计划/dashboard。

### WP4.2独立实现最终验收通过（2026-10-28）

- 实现/证据冻结`2d351924ad81eeb494bae6de1efa1afe88ff9a7e`（前续作`959e286`与凭证扫描归档`829f6a0`）；根停写停测后交全新非作者`/root/wp42_implementation_acceptance`，调用配置Codex/gpt-6-astra/xhigh。该代理未参加本次实现/修复，与原计划代理独立。[正式报告及29组映射](2026-10-28-wp4-2-implementation-independent-review.md)。
- 结论：**已审v0.2本次限定范围Task PASS，无实质P1/P2/P3待修复项**。独立定向后端56项/5报告0失败错误跳过，组件149项通过，去所有权保护负对照按预期退出1；全量901/37/27为冻结作者实跑，独立重新求和/核对，没有混计或声称重跑全套。
- 独立逐条核对六类真实人工样例语义、6条usage/价格账目及原op重放、原生截图/205条审计/关键检查点和当前运行包。费用保守结算0.006282元而非实际账单；独立阶段新增真实调用0。未因措辞偏好扩大修改；无需代码修复。
- 独立者报告落盘后停写停测，根仅接回新报告/independent-*证据与当前主记录/作者记录状态归档并commit；不重复通过测试、不改已审实现、不勾历史计划/dashboard，不push/部署/发布。390px已测，320px/真机/真实手机号授权/公众号发送/诊所内容认可/真实客户智能价值/试用生产继续未验；真实客户及派生值禁止出站。此Task PASS不代表外部现场或生产GO。

### WP7.1子计划与验收用例展开，待独立计划复审（2026-10-28）

- 用户要求先展开WP7.1并交独立子Agent复审，通过后再开发。起点`c44f554`/main/clean；根Codex为唯一计划/归档写入者（实际模型ID未知），不是独立验收者或产品经理。[v0.1子计划](../docs/superpowers/plans/2026-10-28-dental-workflow-readiness.md)。本轮仅文档，不改产品/DDL/env、不运行产品测试、不发真实调用/部署/试用。
- 需求§9全部21行映射既有最终报告；新增24组H6/C4/B4/U3/R3/E4，均待执行。三条组合流覆盖推荐/Point/申请与更正、计划/预约与提醒、联系/权限/事实简报；重启未派发与已派发未知分开，备份恢复不替代提交后恢复。
- 部署前显式本地fake/部署拒绝fake、必要配置及前端发布检查；只做隔离新库备份恢复，源库/旧库不覆盖。恢复先关出站、会话失效及截点后对账，不能复活旧通知/通过恢复重置AI预算；不造通用平台或重做所有既有并发矩阵。
- 部署位置已向用户异步询问，未确认则保持待定，只阻目标相关实施；老板实际入口同样须真登录/绑定，不以fake接真实资料。真实手机号/服务号通知、诊所认可/真机及真实客户AI继续单列外部边界。本地就绪子范围、实际开放范围和完整WP7.1收口分开，计划PASS不当Task PASS。
- 计划冻结后根停写，交全新非作者Codex/Astra/xhigh独立计划复审；不沿用WP4.2实现验收PASS。本轮不勾历史计划/dashboard，不push/发布；后续实施须另行明确执行工具/模型与范围。

### WP7.1云主机参考补齐，继续独立计划复审（2026-10-29）

- v0.1冻结`91d917f`后派发全新非作者`/root/wp71_plan_independent`，调用配置Codex/gpt-6-astra/xhigh；其已核对配置/需求和24组，但因用量限制中断，未落最终报告，**不能记独立PASS**。根确认其已停止后接回唯一文档写入权，未开展开发/产品测试。
- 用户回复已有云服务器，随后指定只读参考`D:\Project\sap-aura\sap-suite-delivery\scripts\deploy-to-aliyun.ps1`。[子计划v0.2§2.1](../docs/superpowers/plans/2026-10-28-dental-workflow-readiness.md#21-已确认云主机参考及loopbase隔离方案)记录来源SHA256与非凭证配置：ECS/SSH、bash/Compose、独立项目发布方法。具体Linux发行版、实时端口/资源、HTTPS域名及备份现场条件仍未验证。
- LoopBase候选独立`/opt/loopbase`/Compose `loopbase`/私有PG/loopback端口18090，均先查占用；明确不得碰SAP目录/项目/卷/网关端口，不沿用其他项目env/凭证/自动接受主机key、先down/失败仍成功等做法。备份同机不等于异机，回退须校对schema和截点后账务，不自动覆盖源库。H02/E01扩充这些判定，仍24组。
- 本轮只读指定外项目脚本，不读其环境/密钥、不执行/改动它、不连接云主机或部署。仅本仓三份计划/进度文档改动；文档校验后冻结，停写并交原非作者继续复审。计划通过后才可另行交接开发；不push/部署/启动试用、不勾历史计划/dashboard，真实客户出站及其他外部边界不变。

### WP7.1独立计划首审与唯一P2修订，待定向复核（2026-10-29）

- 原非作者`/root/wp71_plan_independent`按Codex/gpt-6-astra/xhigh复审冻结`312e6c1`，报告[首审待修订](2026-10-28-wp7-1-plan-independent-review.md)：唯一P2-1，普通业务未知提交被统一写为只读核对，与WP5.2§6.2及既有兑换/预约同op同载荷POST幂等重放协议冲突。其余范围含云隔离/备份/配置未发现实质P1/P2/P3。24编号/21需求行/17本地文件链接校验通过，非产品测试。
- 独立者落盘报告并停写，根接回后只修[v0.3§3及C04/U03](../docs/superpowers/plans/2026-10-28-dental-workflow-readiness.md)：普通业务重进不自动提交，验证当前归属且用户明确核对才原op同载荷重放，再GET；已提交不得重复，原未提交可按原规则至多执行一次；已知写成功后只GET；AI及旧资料pending沿原专用只读契约，不以未匹配证明未提交。无新端点或产品改动。
- 将首审报告连同修订文档冻结后再次停写，交同非作者定向复核；未获最终结论前保持计划待复核、不派发开发。24组均待执行，不push/SSH/部署/付费/试用、不修改历史任务checkbox/dashboard。

### WP7.1独立计划最终复核通过（2026-10-29）

- 根冻结修订`643a64ec19956c5e41327bbac13484f31700bf77`后停写，原非作者`/root/wp71_plan_independent`按Codex/gpt-6-astra/xhigh定向复核v0.3，**独立计划最终PASS，唯一P2-1闭合，无剩余实质P1/P2/P3**。[首审及最终报告](2026-10-28-wp7-1-plan-independent-review.md)/[已审v0.3子计划](../docs/superpowers/plans/2026-10-28-dental-workflow-readiness.md)。
- 独立者核对既有同op同载荷重放/已知成功只GET/专用只读三类接缝，修订前后未改产品协议；24编号唯一、H6/C4/B4/U3/R3/E4、20个本地文件引用完整，diff --check通过。归档前计划SHA256 `106b11ac8e3119e644d995011fc0ebc8893ac502aea94eafa20e9561b1e143c3`。不把静态文档校验称产品测试，24组仍全部待执行。
- 独立者仅追加报告最终结论并停写，根接回后仅同步计划头/路线最新入口/主记录及首审报告状态提示，已审正文不变，提交归档。用户指定的阿里云脚本仅只读提取配置，不执行/改外项目、不读env/凭证、不SSH或接触云资源。
- 下一步可按P1–P6另行交接本地就绪实施，执行工具/模型与负责人待明确；不是当前已派发开发。真实主机资源/端口/HTTPS/备份与真实角色入口仍待现场核验，真实服务号/真机/诊所认可及客户数据出站边界维持。计划PASS不等于WP7.1实现/完整现场收口、部署授权、WP7.2试用或生产GO；不push/发布/付费，不改历史checkbox/dashboard。

### WP7.1云部署凭据使用与执行授权补充（2026-10-29）

- 用户明确说明参考脚本注释中的密码可以用于云服务部署；已记录允许使用该凭据进行必要SSH/预检及已审条件满足后的LoopBase独立部署，不再重复索取一般部署许可。计划头部追加后续授权，首轮“仅参考/不SSH”保留为历史边界，已审技术正文及独立结论不改写。
- 凭据不在本记录、代码、日志或工具命令行重述；不照搬/执行SAP项目部署脚本，不授权改变现有SAP资源或扩大到共享代理/安全组、删卷、覆盖真实库/付费资源。部署仍先完成WP7.1必要实现、测试与主机/HTTPS/备份等就绪核验，授权不替代验收。
- 本次仅同步两份文档，不读取密码、不尝试登录或部署、不改产品/DDL/env；凭据有效性与主机身份尚未验证，尚无云环境成功证据。不push或修改历史checkbox/dashboard。

### WP7.1实施检查点，原生锁屏待继续（2026-10-29）

- 用户授权按已审v0.3实施→测试及实际DevTools→全新独立子Agent验收，部署预检通过后使用已授权ECS部署且不影响SAP。起点`300e7a3`/main/clean；根Codex为唯一实现/证据写入者（实际模型ID未知），不是独立验收者/产品经理。[当前证据及剩余门槛](wp7-1-evidence/README.md)。
- 已实施部署前RuntimeSafety（实例化数据源/Flyway前拒绝隐式fake、混合profile及缺配置）、默认real/显式local模拟、同步IT/原生测试launcher；备份CLI仅恢复全新隔离库，发布配置检查、隔离Compose/Jar镜像与授权域名新增路由片段。云路径新增所需PC共享API子路径已先红后绿，原根路径/401所有权保持；没有新业务表/恢复平台。
- WSL当前Java全套实际**915项/38报告/27具体IT，0失败错误跳过**；此运行早于PCprefix末次修改，修改后4项prefix/401及既有T7/T10/受影响调用包装重新通过。组件149、WP4.1页面116、配置定向22、新组合1、NotificationIT46分别留证不混计；最终冻结源码门控在余下实操/交接时明确结算，不把旧915冒称后续所有变化已全跑。
- 真dump/全新restore验证34业务表＋Flyway/序列一致、5项拒绝源/已有库不变，恢复库会话失效/新登录/下一个客户ID正常；仅人工数据，dump不入Git。当前Jar镜像包含PCprefix且排除fixture/密钥，实际负启动、Compose及隔离nginx语法有证据，不代表已部署。
- 原生独占人工库18971/丢响应代理18972：实际登记甲/情况及日期、补加100成功后丢回包、返回重入零自动POST、用户明确同op重放仍一账一通知；M真实本地夹具授权关联后余额100/申请60不扣款；同库重启事实digest不变，两笔合格通知各模拟一次。老板已填20但**确认框尚未提交**，Windows锁屏导致停止UI，已请求解锁。SENDING中断/UNKNOWN、A后半及B/C剩余原生组合均未验，不能用原WP自动测试替代。
- 用户确认域名`techspacex.tech`并批准新增`/loopbase/`而保留现有路由；管理员手机号仅写本地忽略env，文档尾号9536。使用既有受信任SSH主机记录完成云只读盘点：实际AliyunLinux3/Docker25/Compose2.24.1，SAP为v3且80/443已有NPM；候选目录/端口当时未占用。未执行参考脚本、未改SAP/代理/云业务、未上传配置或部署，未发模型请求。
- 仍须桌面解锁后完成实操/最终包对齐、冻结提交停写，再派全新非作者Astra/xhigh独立实现验收；按用户要求尚未提前派发。只有前置/验收及部署预检成立才执行已授权云部署，不重复索取一般部署许可；NPM持久配置/HTTPS/健康/既有资源前后校对及备份尚待落实。当前WP7.1未PASS、未开始WP7.2，不push/发布或改历史checkbox/dashboard。

### WP7.1解锁续作：发送中断恢复及最终门控通过，原生再次锁屏（2026-10-29）

- 用户解锁后从检查点`725975c`/clean继续；恢复时原20兑现已在库，余额80/余40，未重复登记。第一次中断时通知已完成，实证保留ACCEPTED，不计作UNKNOWN通过。实际确认取消余40后，原申请ENDED/余额仍80。
- 以实际取消通知的SENDING屏障重新取证，停止并重启仅本任务后端，业务digest相同、通知UNKNOWN/INTERRUPTED且需联系、4次模拟provider调用保持不变，未自动重发。[核对](wp7-1-evidence/native/sending-recovery-check.log)/[前](wp7-1-evidence/native/checkpoint-before-cancel-send-crash.json)/[后](wp7-1-evidence/native/checkpoint-recovered-cancel-send.json)。模拟屏障已移除，不含真实外发。未声称本段原生单独覆盖60秒之前边界，既有自动测试另验。
- 复用既有本人重新登录核对后填写新申请30，最终确认点击遇到第二次锁屏；不将确认框截图当保存成功，后续先读库再继续，防重复。[最新证据入口](wp7-1-evidence/README.md)。已再次请求解锁并停止所有GUI输入；A后半及B/C剩余实操、独立实现验收、云部署仍未完成。
- 当前源码含PCprefix后的完整WSL门控实际**915项/38报告/27具体IT均执行，0失败错误跳过**，见[final日志](wp7-1-evidence/full-backend-final.log)/[逐类结果](wp7-1-evidence/backend-final-reports.json)。旧生成HTTP证据恢复，前次915不叠加。新增nginx片段自身根路径跳转到既有PC登录，保留其他入口，隔离nginx语法再验；不新增产品页面。
- 云端仍仅只读：核对NPM目标记录2/既有配置hash、private bridge和证书（有效至2026-12-29）/既有HTTPS路由状态；配置原文仅私有临时目录，报告无密钥。发现目标Python3.6并改只读查询为兼容调用，无云修改。实际NPM持久更新、发布/健康/资源前后对比、备份及真实入口仍待后续，按用户顺序不提前派验或部署，不push/改历史checkbox/dashboard。

### WP7.1第三次解锁续作：申请/更正及联系实操完成，预约确认待继续（2026-10-29）

- 从`bdd5cf3`继续，根为唯一写入者。实际确认新申请30，再确认旧兑现20改10及原因，余额90；旧申请ENDED/已兑10，新申请OPEN30不变。实际处理原联系日期后保留原备注，再设2026-11-02；[只读断言](wp7-1-evidence/native/continuation-check.log)与[检查点](wp7-1-evidence/native/checkpoint-after-contact.json)一致。
- 测试断网代理漏转发PUT导致一次501/待核对；仅补测试代理PUT支持并重启其自有进程，经界面显式核对原提交成功，未另造操作编号，非业务代码缺陷。失败及恢复均保留在原生记录。
- 实际建立个人计划1、验证未设开放范围不能预约、设置周四09:00–17:00。DevTools元素/时间控件异常经一次正式刷新恢复；选16:00后点击预约，尚在确认步骤桌面再次锁屏，立即停止GUI并请求解锁。剩余B多计划/单次预约/进度提醒与D权限实操仍未完成，不将确认框算保存，不提前派最终独立实现验收。
- 新增NPM目标记录2的持久化路由处理及受限备份/摘要拒绝/精确回退；WSL[route-check](wp7-1-evidence/route-check.log)实际nginx语法及5个隔离持久化/失败场景通过。云端仍未写入或部署；现有915后端门控适用于未变的Java/PC源码，无新增LLM调用。
- [证据最新入口](wp7-1-evidence/README.md)区分已完成、剩余原生及外部未就绪；下一步解锁后从现有确认框核对数据库续作，再冻结交全新非作者Astra/xhigh，按用户顺序通过后才部署。不push、不改历史checkbox/dashboard，WP7.1尚未PASS。

### WP7.1本地实现最终送审准备：原生组合与完整恢复已取证（2026-10-29）

- 从`acec1a1`续作，完成剩余O/D/M实际操作：两计划各一笔加单次三笔并存、取得同意改约、独立计划实际完成日、完成不关原预约、诊所/本人取消、两只读权限交叉及Point裁剪/写入口缺席；未来预约提醒WAITING→取消SUPERSEDED→同库重启不复活。新登录后原申请/待办可读，14次模拟发送不增，业务digest不变。[最终原生审计](wp7-1-evidence/native/final-audit.json)/[检查](wp7-1-evidence/native/final-check.log)。390×753，未测320/真机。
- 完整人工截点再次dump/恢复到全新business3，含计划/预约/提醒/联系/Point，34表/Flyway/序列全等，5拒绝及恢复后会话失效/新登录/新id通过，源未变。[最终恢复](wp7-1-evidence/backup-restore-final-report.json)。目标Python3.6兼容所需backup输出参数修正后已重跑；当前源后端停，便于独立检查，未删库。
- [实现送审及24组/21行追踪](2026-10-29-wp7-1-implementation-handoff.md)逐项区别本轮实跑、R1–R9/915复用和E类外部未齐，不声称本轮原生逐条重演模板/时钟/并发矩阵。Java/PC源码最终915/38报告/27具体IT、0失败错误跳过仍适用；新增只在部署脚本/夹具/证据。
- 作者提交冻结后停写停测，下一位为全新非作者Codex/Astra/xhigh独立实现验收。当前仍待独立结论；真实微信角色/客户手机号授权、公众号、真机、诊所认可、备份离机责任未齐，未开始WP7.2、未部署/改云端代理、未push。独立通过后按用户既有授权核验/部署隔离后台，并实际比对原路由/SAP容器身份与启动时间。

### WP7.1首轮独立问题修复，待定向复核（2026-10-29）

- 全新非作者Astra/xhigh首轮报告提交`7582ca9`，P1=0/P2=1/P3=1，不作PASS；27项独立定向0失败错误跳过，新增C02探针30s/61s通过。额度中断后按用户继续恢复，只完成报告交回，根随后接回唯一写权。[独立报告](2026-10-29-wp7-1-implementation-independent-review.md)。
- 已按真实红反例修两处：NPM未commit回退先核对文件仍为本次值，否则保留并发管理员文件并停止；发布检查限制完整批准HTTPS origin，拒绝444/8443/18090，显式443仍允许。各原独立反例红→绿，原路由5种场景/真实隔离nginx语法及发布12项通过。[修复证据](wp7-1-evidence/README.md)。
- 恢复诊断261条约束：元数据及155条非CHECK定义一致；48条CHECK仅文本不同，106条源CHECK全部经PG自身解析到空TEMP表后与恢复定义一致，事务回滚不改持久对象。[核对](wp7-1-evidence/fix-constraint-audit.json)。修的是检查口径，没有改库/DDL。当前76文件计数及C02补证来源已校准。
- Java/PC/产品小程序未变，无需重跑915或GUI；冻结修复后交原非作者定向复核。尚无最终独立通过，不部署、不push、不启动WP7.2，外部真实入口/公众号/真机等边界保持。

### WP7.1本地独立PASS，已授权隔离后台部署与目标验证完成（2026-10-29）

- 同一非作者Astra/xhigh对修复`1b82483`定向复核，报告提交`bfb1e21`：P2/P3及恢复诊断闭合，剩余实质P1/P2/P3=0，**本地就绪子范围PASS**。原反例/现有路由5场景和真实nginx语法/发布12项/最终独立audit全过；未重跑915/GUI/dump，不混计。[独立报告](2026-10-29-wp7-1-implementation-independent-review.md)。
- 根据既有明确授权执行云隔离部署：立即核对资源/路径/端口/原配置/容器基线，校验传输镜像摘要，独立LoopBase项目启动，V12/34表、401/登录页200、用户一次性平台bootstrap、无客户夹具、私有PG/受限env和关闭通知调度/AI核实；目标受限备份成功。只新增批准NPM记录2单路由并持久化，nginx语法/reload及真实TLS核对通过。
- [云部署记录](2026-10-29-wp7-1-cloud-deployment.md)/[摘要](wp7-1-evidence/cloud-deployment-summary.json)：https://techspacex.tech/loopbase/ 。线上api.js与已审源码一致；全部26个既有容器（含8个SAP前缀）ID/启动时间/状态及原四个入口状态保持，未改SAP资源或共享镜像标签，没有down/prune/覆盖库/删卷/新增付费资源。
- 当前仅基础后台已部署，不等于开放真实角色、完整WP7.1或试用/生产GO。真实O/M入口、手机号授权/公众号、真机、诊所开放模板/人工联系责任及定时/离机备份与保留负责人尚未齐备；无真实客户/LLM出站、无小程序上传/远端push。最后将云执行证据交原非作者有界复核后归档，作者不冒充独立云重做。

### WP7.1最终归档：本地及隔离后台云目标证据独立通过（2026-10-29）

- 原非作者Astra/xhigh完成云执行证据的有界复核并提交`52702be`：本地PASS＋已授权隔离基础后台目标证据通过，新增实质P1/P2/P3=0。核对26旧容器/8个SAP前缀记录及原4入口不变、只新增2个LoopBase，脚本/镜像/健康/备份链一致；另3次独立有效TLS公开GET验证登录页200、API401/unauthorized及当前api.js一致。[独立报告第7节](2026-10-29-wp7-1-implementation-independent-review.md)/[结果](wp7-1-evidence/independent-cloud-check.json)。
- 审查者未SSH、POST、真实登录、数据库/备份重做或GUI，作者云执行与独立证据核验分开归档。最后根只同步[部署记录](2026-10-29-wp7-1-cloud-deployment.md)及证据入口，不改产品/历史计划checkbox/dashboard，不push。
- 当前访问入口：https://techspacex.tech/loopbase/ 。本期本地实施、测试、原生、问题修复、独立验收与已授权基础后台部署已完成；完整WP7.1仍有真实角色/手机号授权/公众号/真机/诊所认可及定时离机备份责任前置，未启动WP7.2或生产GO。手机号/密码/secret及备份正文均不入仓库，未新增真实LLM调用。

### 平台管理员账号登录：本地实现及独立复核通过，待私有首改（2026-10-29）

- 从 `d89114a` 开始，按用户确认实现 `admin`/初始 `123456`、数据库慢哈希、首次改密后才签发 PC 会话，完善桌面/窄屏登录与首改界面。用户随后明确选择“私有入口本人设置新密码”，不能先公开默认凭据。
- WSL 最终完整门控实际 **927 项/39 报告/28 具体 IT，0失败错误跳过**；新页面7组及表单POST、旧T7与prefix回归通过。浏览器实操与截图、本地人工库/无外发边界见[任务记录](2026-10-29-admin-password-login.md)。新增真实身份锁等待反例在修复前401预期/200实际失败，修复后完整通过；六份历史HTTP导出保留原版。
- 非作者 Astra/xhigh 独立复核给出本地应用 PASS，可进入已授权私有候选阶段；未公开部署、未替用户设置新密码。候选将不发布端口、仅通过本机SSH隧道访问；固定PG/备份、完整Docker转发规则、现有容器前后不变均须实际核验。共享代理/SAP不变，尚未切换公网版本。
- 不启动WP7.2、不更新旧checkbox/dashboard、不push；独立正式报告与私有执行证据待后续交接归档。

### 平台管理员补充：只用网页，最终930门控通过（2026-10-29）

- 用户新增明确“本期平台管理只用网页”。后端当前默认关闭管理员小程序能力，非local开启即拒绝启动；绑定/重登/返回平台不再向MINIAPP签PA，旧PA会话及六个确认端点不可用。兼任的诊所角色保留；移除三个页面入口/handler及注册。两条旧实现红例→14条当前配置账号HTTP全部通过；旧契约仅以显式local兼容模式保留回归。
- 最终完整WSL门控 **930项/39报告/28具体IT，0失败错误跳过**。[当前完整证据](admin-password-evidence/web-only-final-reports.json)。Sol/high非作者独立只读补充复核通过；主实现Astra/xhigh的927项PASS为此前截点，未冒称其重审补充（用量未就绪）。正式独立报告待单写入者交接。
- 已备份真实自有PG并启动无published ports的首改私有候选，原运行容器身份/启动时间保持；本机127.0.0.1:18930 SSH隧道、页面hash、Windows localhost访问及浏览器实际首改页均核验。**候选为补充前版本，只用于本人首改**，不可当当前web-only限制已部署；新包/公网切换另留证。目前用户首改尚未完成，公网维持旧版，不读取/代设实际密码。
- 详细实现、实际脚本错误保护/修复、截图与待执行边界见[主任务记录](2026-10-29-admin-password-login.md)。不动SAP、共享代理、旧验收证据或旧dashboard，不push。

### 平台管理员本地收口与本人设密交接（2026-10-29）

- 补充实现5ae2978、非作者Sol/high正式报告9ab5159，本地PASS。独立逐类核对930/39/28与XML一致；Astra主实现结论与后补Sol范围分别归档，未冒称重新通过Astra或生产GO。
- 当前web-only新包admin-login-5926ad4af008已在本机构建并校验最终class及默认false配置，[构建摘要](admin-password-evidence/web-only-build.json)。没有上传/运行此新包；私有首改候选仍旧87e7版本，公网仍WP7.1旧版。
- 最终数据库只读状态admin|t、私有入口HTTP200，本人首改未完成。实际首改页已交给用户，密码不发聊天/不代设；等本人完成后确认false再切换新版并保留云前后证据。原管理员微信确认被当前网页登录替代，不要求管理员再做小程序密码登录；老板/客户微信外部验收不受替代。保留必要隧道/候选，停止本机无用测试服务器。

### 平台管理员本人设密完成，网页登录正式更新（2026-10-30）

- 用户回复“已设置”，云只读验证must_change=false、身份/管理授权有效。沿既有授权备份PG后，使用已审930版本admin-login-5926ad4af008仅重建自有backend；密码哈希仅远端内部比较，保持不变，不读/代设本人密码。
- 正式HTTPS四份静态原始字节与当前代码一致、API401，浏览器账号密码界面实证已保存。独立Sol/high另做9次无凭据TLS GET并重算全28容器：仅backend更换，其余27条完整metadata一致；四旧入口/代理使用真正早于切换的归档比对，后置采样时间明确保留。[发布记录](2026-10-30-admin-password-public-deployment.md)。
- 已核对固定归属后移除私有首改候选/临时env、关闭本机SSH隧道；其余容器不变，清理后公网200/API401仍通过。平台管理只用网页，不要求小程序用户名密码；未读取/代用本人新密码进行公网登录，不把匿名校验充作本人登录实录。
- 本项网页登录发布完成，其他WP7.1真实老板/客户微信、试用和备份责任等外部边界不扩大放行；不改dashboard/历史checkbox，不push。独立Sol/high续篇f0b8ce5已核对本次发布/清理PASS，并另做清理后登录200/API401两次公开无凭据GET；本人公网登录未由代理代做。


### 平台管理员必要功能补齐，本地独立验收通过（2026-10-30）

- 按已接受范围补齐统一工作台、租户分区详情/名称维护、搜索状态筛选、可读操作记录及诊所/类型/北京时间筛选；账号与安全提供正常改密、有效网页会话信息和结束其他网页登录，保留诊所小程序会话。复用现有治理及账号协助，不引入多管理员、收费或通用 CRM。[实施与验收记录](2026-10-30-platform-admin-console.md)。
- WSL 最终全门控 942 项、29 个 PG 集成类，失败/错误/跳过均为 0；10 个 Node 脚本通过，账号 14 组、租户/审计 5 组。浏览器使用独立人工虚构库实操；390/320 账号及四主页390无横溢，临时视口恢复。最终包已移除源码静态覆盖并重启复核，不采集或代改真实密码。
- 两路既有独立非作者代理分别审查账号安全、页面/租户/审计，SQL空参、清存储、筛选快照、跨分区写、长度边界和确认取消等发现均已修复并复核，均本地PASS。[独立报告](2026-10-30-platform-admin-console-independent-review.md)。后端由root运行，独立代理核对证据并自行运行内存反例/回归，不冒称数据库复跑。
- 当前尚未将本次控制台发布到云端；已完成只读部署基线。后续只允许替换LoopBase自有后台，先备份、保留本人真实密码和现有SAP/代理，发布后单列公网证据。不改变WP7.1其他外部边界，不启动WP7.2、不push。

### 平台管理员控制台已发布并独立收口（2026-10-31）

- 实现、本地验收与首轮独立报告提交 `bba3b58`。发布前已备份固定PG库，镜像 `admin-console-94652e300f66` 仅替换 LoopBase 自有后台，现有本人密码及 `must_change=false` 保持。[发布收口](2026-10-31-admin-console-public-deployment.md)。
- 公开页面/脚本/样式与已测源码字节一致，匿名管理API401；其余26个容器完整元数据、原四入口及共享代理配置保持。正式入口 https://techspacex.tech/loopbase/login.html 已在浏览器打开，未代做本人登录。
- 原独立非作者在额度中断后完成补充发布复核：核对提交/镜像/摘要/备份/邻接服务，另实际做严格5次匿名HTTPS GET均符合预期，结论有界发布PASS。[独立报告续篇](2026-10-30-platform-admin-console-independent-review.md)。此前942项/29PG类及10脚本通过不重复混计。
- 收口时WSL启动返回Service/0x8007274c，未重启全局环境；临时测试进程清理未能执行，本机/tmp归档未再重算。Windows只读核对与公网独立GET已完成，限制明确记录，不影响既有云部署证据，不宣称真实改密/本人登录/公众号/LLM或完整WP7.1/试用GO，不push。

### WP7.1真实小程序入口余项：子计划独立PASS，尚未开发（2026-10-31）

- 从`e4cc7bc`展开[余项子计划v0.1](../docs/superpowers/plans/2026-10-31-dental-real-miniapp-entry.md)，冻结`8044874`。覆盖真实老板/牙医入口、客户两阶段手机号授权、冷暖入口/异步归属、受控构建及真机联调，共30组验收定义；全部待实施执行，不复写已验业务或旧证据。
- 用户补充《店汇客》企业服务号专供LoopBase，后续认证，预计300元预算；按认证后申请关联独立LoopBase企业小程序的路线准备，保留《随手记》/《老韩家常话》。未付费/认证/注册，最终小程序AppID与手机号权限仍待核验，不以服务号认证当全部能力已开通。
- 新非作者`/root/real_entry_plan_review`，Codex/gpt-6-astra/xhigh，只读核对冻结计划及必要源码，结论**计划级PASS，无需修订的实质P1/P2/P3**。[独立报告](2026-10-31-wp7-1-real-entry-plan-independent-review.md)。root只归档其实际结论并同步父计划/路线入口；归档只改计划头与步骤状态，不改变已审实施正文。
- 文档只读核对冻结稿7个本地引用有效、30个用例ID唯一，归档新增链接及diff检查通过；没有运行后端/DB/Page测试或仓库脚本，不把旧942项当本次执行。历史checkbox/dashboard不改，本轮不在Windows替代WSL执行。
- 官方精确接口/材料关联G0未齐时R2不开工；新账号/授权/隐私/域名与受控参与人G1–G3未齐不启用真实客户。WSL专用环境及真机待实施前再验，真实公众号发送仍单列外部未就绪。本轮未开发、外呼、上传、部署或修改微信账号，不push，不启动WP7.2或宣告完整WP7.1/生产GO。

### WP7.1余项本地子范围：实现及DevTools完成，待独立验收（2026-10-31）

- 用户随后授权先完成不依赖真实账号/权限的部分。从`d8c0a90`实施R1/R3本地接缝：scene限长/解码与冷暖入口、同步停止旧Page/组件/timer、导航失败按页面/代次/token恢复、前后端真实手机号默认关闭、日志掩码及上游安全错误、单授权请求timeout、独立小程序候选构建/校验/来源摘要。[任务记录](2026-10-31-wp7-1-real-entry-local.md)。不实施G0尚未核准的R2真实provider/token兑换，不上传、部署或改微信账号。
- WSL恢复后实际完整后端**947项/41报告/29PG类，失败错误跳过均0**；打包成功，245份原生运行主类/资源与jar逐字节一致。12个Node脚本通过，含148项组件归属/恢复；旧App暖入口及“导航失败不恢复旧页”分别有修复前失败证据，新增换身份/切后台旧回调反例通过。三份过时历史harness实际失败单列，保留原文件，本轮当前组件副本按已接受网页管理边界去掉旧入口。六份测试生成的历史HTTP导出恢复基线。
- Windows DevTools独立临时FAKE工程实操并读回独占v2库：非法入口、老板及牙医角色、旧客户复用、新客户补名/空值/双击、本人空Point、模拟暖入口换scene、再进复用、关闭能力提示；原客户未变、新客户仅一份、无自动推荐/账/计划/预约。最后暖导航失败修复为App单文件，12脚本复跑并同步最终副本，异常分支harness与原生正常旅程分别记录，不冒称真机或所有异常原生覆盖。
- 当前尚未取得非作者实现验收结论，不记Task PASS。已准备冻结后交独立Astra/xhigh子Agent；[30组逐项分层结果](wp7-1-real-entry-evidence/case-results.md)保留未执行部分。认证/新小程序/权限、G0、真实商户/手机号/真机及公众号发送继续外部未就绪；同包外部重进与普通恢复区别待真实平台核验。不启动WP7.2/完整WP7.1/生产GO、不push，历史checkbox/dashboard不改。

### WP7.1真实入口余项：本地限定子范围独立PASS（2026-10-31）

- 实现提交`4b2755e`、证据日志规范化`d63419d`，首审非作者`/root/real_entry_local_acceptance`（Codex/gpt-6-astra/xhigh）发现P2中转页双导航失败卡loading、P3候选输出父目录symlink越过隔离。作者补修复前红例，窄修index最新目标/重试及真实路径边界，冻结`50ec485a2400c3b1e604e800d9f0437eeee4a309`。[独立报告](2026-10-31-wp7-1-real-entry-independent-acceptance.md)。
- 同一非作者最终定向复核**本地限定R1/R3/R5 PASS**，两项关闭，无新增实质P1/P2/P3。亲跑13脚本（含148组件）及两页面×两失败顺序/再次重试、源alias拒绝与外部alias正常反例；核对最终App/index与隔离工程SHA。后端未再改，首审逐份核验947项/41报告/29PG类、245资源及原始日志证据有效，不冒称独立重跑Maven。
- 原生旧实例连未注入普通按钮亦不响应，用户手动确认；仅重开自有临时工程后普通按钮恢复，fresh index单次App失败注入后物理鼠标“重试”成功，路由只读核对member/clinic-b，能力仍关闭。双导航交错是Page反例，单失败点击是DevTools实操；独立者复核16–19图及journal，不冒称亲做GUI。旧输入异常根因未定，不据此扩写15页生命周期钩子。[完整任务记录](2026-10-31-wp7-1-real-entry-local.md)。
- Windows Git clean；WSL因Windows系统autocrlf=true而WSL未设置出现大量行尾差异，独立完整ignore-space-at-eol比较为0，未改Git配置或批量重写。根在独立者结束只读后接回唯一归档写权，同步计划入口/逐项结果，原历史checkbox/dashboard不改。
- 本地授权工作已完成；认证/独立小程序AppID与权限、G0、R2真实provider/token与完整网络限制、R4真实微信/手机号/真机及公众号仍外部未就绪。[30组分层结果](wp7-1-real-entry-evidence/case-results.md)保留各未执行项，不上传/部署本次代码、不开真实能力、不push、不启动WP7.2或宣告完整WP7.1/生产GO。
- G0已交报告，待Codex非作者复审，未启动R2。基线`4460758`，只写notes、未改产品/配置/规格/计划正文/checkbox/dashboard、未push。核心结论：`phonenumber.getPhoneNumber`请求体含**可选**`openid`参数，官方原文「填入后会校验openid和code的绑定关系，并在不匹配时报错」——WP2.2所需的code↔openid关联保证确由平台提供，但是单向pass/fail且返回体不含任何身份标识，故判**条件通过**：仅当R2强制传openid才成立，不得写成密码学绑定。配套事实：`40013`可拒跨AppID、两种code均5分钟且一次性、watermark仅timestamp+appid。缺口：超时后同code能否重试、watermark防伪用途、`40163`适用性、权限未开错误码、隐私强制性均为官方未写明，一律保守处理不自动重放。另需裁定号码取`purePhoneNumber`且未知countryCode拒绝（避免`locateOrCreateByPhone`跨国误匹配）、`verifiedAt`取`watermark.timestamp`而非本地时间。G1（需非个人主体+已认证，0.03元/次）、G2（https+ICP备案）仍外部未就绪，与G0分别判定。偏差如实记录：执行工具为GitHub Copilot CLI（非交接文档预期的Claude Code）、模型claude-opus-5、环境macOS非WSL、本会话web_fetch/curl被权限拦截故官方正文由research子代理读取（决定性来源经两个独立子代理逐字互校），未运行任何测试、未调真实微信、未读取任何凭据。[G0核验报告](2026-10-31-wp7-1-g0-protocol-verification.md)、[来源索引](wp7-1-real-entry-evidence/provider-contract/sources.md)。
- G0报告已按Codex要求修订，R2最小范围与测试清单已出准备稿；**G0仍未放行，R2未开发**。基线`c42f3af`，载体GitHub Copilot CLI/claude-opus-5/macOS，仓库无AGENTS.md与CLAUDE.md（记缺失）。只写notes与docs，未改产品/配置/规格/计划正文/checkbox/dashboard，未建任何环境、未装任何工具、未跑Maven或产品测试、未访问微信站点、未调真实接口、未读私有env或密钥。本次**未重新取证**：当前环境读微信官方站点被安全策略阻止，按要求不绕过，故证据级别未提升，关键依据仍为2026-10-31子代理转述、待独立正文核实。修订三处事实错误：①删除A10「一概返409」，改按实际异常映射分列——409只用于操作已完成/冲突与材料防重，非`DataIntegrityViolationException`的提交期异常与provider抛`MiniappExchangeException`均落500（`MemberController:28`只处理`MemberAccessException`），且「提交成功丢回包」当时客户端收不到任何状态码、409出现在后续同operationId重试时；②§7.6原称现有超时可沿用，实为`readTimeout(5s)`是单次读取停滞上限而非单请求≤5秒总期限，响应体上限与JSON字段校验完全缺失，均为未来开发项；③失效链接归属订正——原G0任务文档第58–61行只给四个URL且不含取令牌URL，把取令牌URL的404记成「交接文档给出的链接失效」是错误。另补实：`MemberAuthorizationService:52-54`已有verifiedAt「过去5分钟/未来30秒」窗口，若verifiedAt填本地now()该校验恒真形同虚设，故建议取`watermark.timestamp`（仍待裁定契约语义）；取令牌只`auth.getAccessToken`有依据，「稳定版接口调用凭据」仅知存在、资料不足不得默认采用；删除「域名规则证明唯一合法形态」的过度推论。待裁定扩为D-G0-1~7。R2准备稿列最小改动范围（真实provider与fake的Bean互斥、共享网络工厂补总期限/体积上限/JSON校验、按AppID进程内令牌缓存、`RuntimeSafety:21-22`守卫须以合法配置校验替换而非删除且默认仍false、小程序不改、不新增表与迁移）及8组57条测试清单，**全部待执行**，执行分工为Codex在WSL跑单测/stub/PG、Windows做DevTools、真机与真实微信另验。[G0报告（含2026-11-01修订说明）](2026-10-31-wp7-1-g0-protocol-verification.md)、[来源索引](wp7-1-real-entry-evidence/provider-contract/sources.md)、[R2准备稿](../docs/2026-11-01-wp7-1-r2-minimal-scope-and-tests.md)、[旧复审交接（已标历史）](../docs/2026-10-31-g0-report-handoff-to-codex.md)。待Codex复审，R2未开发。
- 用户当面询问「不得重新抓取微信站点」是否影响结论，并授权「若结论更准确可突破该限制」，遂解除限制一手复验；**G0仍未放行、R2仍未开发**。上一轮拦截原因是`Permission denied because no interactive user response was available`（缺交互审批，非安全策略硬阻断），本次仅用本机web_fetch读公开文档，未用浏览器/代理/镜像、未委派子代理、未涉任何凭据或隐私数据。核实结论：子代理转述与官方正文**逐字一致**，`getPhoneNumber`可选`openid`参数原文「填入后会校验openid和code的绑定关系，并在不匹配时报错」及返回体/watermark/错误码/「本接口无特殊注意事项」全部属实，**D-G0-5关闭**，证据级别升为一手。新取得事实：①四个服务端接口页明文首句「接口应在服务器端调用，不可在前端（小程序、网页、APP等）直接调用」，为后端形态提供**直接依据**，取代已删的域名推论；②`getStableAccessToken`完整规格——POST `/cgi-bin/stable_token`、普通模式有效期内不换token且平台提前5分钟更新、1万次/分钟与50万次/天、强制刷新每天20次且需间隔30秒、存储≥512字符、与`getAccessToken`完全隔离，**D-G0-6与盲区B5同时关闭**，并使令牌缓存的「并发合并刷新」由正确性必需降为调用次数优化，R2令牌实现反而更小；③取令牌错误码含**`40164`调用接口的IP地址不在白名单中**，即后端出口IP须入白名单，为原报告完全遗漏的部署硬前置，新列G2b/D-G0-9/R2前置P7；④`getPhoneNumber`框架页「平台会对号码进行验证，但**不保证是实时验证**」且另有独立的手机号实时验证组件，官方并提示必要时自行增加安全验证手段，新增D-G0-8与报告§5.3，**倾向不引入实时组件**（本项目只需身份定位与联系患者，引入即过度扩张）但**必须如实写明所得号码不是实时控制权证明**；⑤「用户可选择绑定号码，或自主添加号码」为计划§4.1「不能假定永远是微信默认绑定号」提供官方依据；⑥额度不足为**前端**`e.detail.errno === 1400001`、可用`phone-number-no-quota-toast=false`关自带提示，且**查询节点为用户点击button、扣费节点为开发者取得`bindgetphonenumber` success回调**，即扣费绑前端回调而非后端调用，B4部分关闭、新增D-G0-10；⑦`auth.code2Session`旧路径已404，现行路径`/miniprogram/dev/server/API/user-login/api_code2session.html`（由登录框架页正文链接定位）。B1、B2、B3、B6仍未解决，保守处理不变；S5域名页与S6通用错误码页仍为转述未补证。R2准备稿同步更新：P4关闭、新增P7出口IP白名单与P8实时组件裁定、§2.2令牌方案定稿为稳定版普通模式且明令不得用`force_refresh=true`、测试清单由8组57条调整为**8组61条**（新增D9令牌长度、D10 `40164`、G9前端1400001、G10措辞不得称「实时核验」，原D8改写为请求构造断言），全部仍待执行。本轮只写notes与docs，未改产品代码/配置/规格/计划正文/checkbox/dashboard，未建环境、未跑测试、未调真实微信接口、未产生任何计费调用。[G0报告（含第二次修订）](2026-10-31-wp7-1-g0-protocol-verification.md)、[来源索引](wp7-1-real-entry-evidence/provider-contract/sources.md)、[R2准备稿](../docs/2026-11-01-wp7-1-r2-minimal-scope-and-tests.md)、[复审交接（含第二次更新）](../docs/2026-10-31-g0-report-handoff-to-codex.md)。待Codex复审。
- 用户追问「B1/B2/B3/B6如何解决」，续一手取证后**四项盲区全部有解，仅剩「账号权限未开通的专用错误码」无官方依据**；G0仍未放行、R2仍未开发。**B6解决且为阻断级**：《小程序隐私协议开发指南》原文「仅有在指引中声明所处理的用户信息，才可以调用平台提供的对应接口或组件。**若未声明，对应接口或组件将直接禁用**」，《用户隐私保护指引内容介绍》对照表明确「收集你的手机号」↔`<button open-type="getPhoneNumber">`，且2023-10-17起不论app.json是否配`__usePrivacyCheck__`均无条件强制；相关错误为`errno 112`未声明（补声明5分钟生效）、`fail appid privacy api banned`（提审勾「未采集隐私」致权限被回收）、官方弹窗拒绝103/104，基础库<2.32.3不集成不拦截。原报告「不在本报告断言」属判断过度保守，现新列G1b/D-G0-12/R2前置P9。**关键是「小程序端不改代码」的结论得以保住**：官方隐私弹窗「无需开发者适配开发，自动向C端用户展示」，故采用官方弹窗、**不自行实现**`wx.getPrivacySetting`/`onNeedPrivacyAuthorization`/`agreePrivacyAuthorization`耦合按钮，前端只需在既有失败路径处理112/103/104/banned且不回退手填。**B2解决**：读「接口调用加密与签名」页确认平台防篡改机制是独立的「API安全」模块（RSAwithSHA256/SM2withSM3签名+AES256_GCM/SM4_GCM加密，后台配密钥、AAD为`urlpath|appid|timestamp|sn`），`watermark`只是业务语义字段非密码学凭证，原判断正确但现有正面依据；**本项目明确不启用该模块**（服务端直连+TLS已覆盖该威胁，启用需密钥对/平台证书/轮换/管理员扫码，属过度扩张），列D-G0-13与R2§2.6。**B3原判据被推翻但结论不变**：通用错误码页原文`40029 invalid code/无效的oauth_code`，而40029确凿适用于code2Session与getPhoneNumber，可见「标注oauth_code」是沿用OAuth时代的通用措辞而非适用范围限定，故不能据此排除`40163 code been used`或`40099 this code has consumed`；但保守处理「任何errcode≠0一律拒绝、不按码分支」本就不依赖该答案，R2明令不得新增按微信错误码分支的逻辑。**B1重新分类为设计问题并给出完整解法**：它问的是上游状态，即便官方写明也不改变「我方不知道上游是否已消费」，正解是让答案无关紧要而非查到答案；读`MemberAuthorizationService`确认`digest=hash(scene+hash(login)+hash(phone))`**把code算进摘要**，`completed()`只读不写、落库在`save()`，加上`login_digest/phone_digest`全表材料级防重，三种失败态（已消费已落库/已消费未落库/未消费未落库）**全部正确且全程不需要知道上游是否消费**。由此发现真实文档缺口：客户端必须区分两种重试语义——**明确失败（4xx/5xx）须重新取code并配新operationId**（沿用旧ID会因digest变化撞409 `operation_conflict`卡死），**结果未知（超时/断网）须原样重放原请求**（原operationId+原code，已落库则在打上游之前命中409「上次操作可能已完成」，上游零调用零扣费）；即operationId的生命周期绑定「这一份材料」而非「这一次用户意图」，现有实现已强制但契约从未写明，新列D-G0-11。盲区B4再解一项（隐私未声明112）。R2准备稿同步：新增前置P9隐私指引，§2.5补两项契约要求（官方弹窗零代码、两种重试语义），§2.6新增四项明确不做，测试清单由61条增至**8组68条**（F组新增F10旧ID配新code必得conflict、F11原样重放上游零调用零扣费、F12换新材料不被误伤并改写F8为可证伪双路径；G组新增G11 errno112、G12弹窗拒绝、G13基础库<2.32.3、G14不得按错误码分支），全部仍待执行。本轮只写notes与docs，未改产品代码/配置/规格/计划正文/checkbox/dashboard，未跑测试、未调真实微信接口、未产生计费调用。[G0报告](2026-10-31-wp7-1-g0-protocol-verification.md)、[来源索引](wp7-1-real-entry-evidence/provider-contract/sources.md)、[R2准备稿](../docs/2026-11-01-wp7-1-r2-minimal-scope-and-tests.md)。待Codex复审。

- 2026-11-01 WP7.1 G0 第三轮补充取证：补齐最后一个未一手核实的来源 S5（网络能力页），新增 S11（`wx.login`）、S12（`button` 组件）。核心收获是 D-G0-11 从原则变为可实现规则——官方明确「只要成功接收到服务器返回，无论 statusCode 是多少，都会进入 `success` 回调」，故 `success`=结果确定（含 4xx/5xx，须换新 `operationId`）、`fail`=结果未知（须原样重放）；并发现「切后台 5 秒回调 `fail interrupted` 且回前台前无法再发请求」，使「结果未知」成为常规路径且重放须等回前台。另新增 §5.9（端口陷阱、TLS/证书、默认超时 60s、官方站内部链接自身会 404 故「某路径 404」不宜作证据质量指标）与 §5.10（`watermark.timestamp` 语义未定义，与 code 的 5 分钟有效期边界重合，启用严格窗口前须先实测偏差）。报告新增 §5.8–§5.10 与 N17–N22，D-G0-3/11 与 G2 更新；R2 测试 68→71 条（新增 C7/F13/F14），P6 补端口与证书细节，§2.5 契约表补判别依据。仍只缺「账号权限未开通的专用错误码」一项官方依据。

- 2026-11-01 WP7.1 G0 取证收口：补查《服务端 API 调用指南》《AccessToken 使用指南》《手机号计费误差排查指南》及 `getAccessToken` 完整错误码表（新增来源 S13–S16），把前几轮的开放问题查完。B7 由推导升为官方正面依据——失败必返 `errcode`，但**成功时该字段可能缺失**，故须可空反序列化加正面校验业务字段（既有 `WeChatMiniappSessionExchange:72-78` 已正确，现予确认）。查出令牌失效有 `42001`/`40001`/`40014` 三个码，印证「不得按错误码分支」；并确立硬禁令：`getPhoneNumber` 失败后不得自动刷新令牌重试（code 可能已消费，重试要么必败要么二次扣费）。新识别两类扣费完整性风险：回调后未禁用按钮导致连点重复扣费、授权弹窗期间路由跳转导致收不到回调（已扣费却拿不到 code，无法靠重放补救），后者触发源常在页面之外的全局拦截器。另记合规约束：官方禁止「不合理索要手机号、中断正常使用流程」，故「不回退手填」只能限定在用户主动发起的相关业务动作内，不得作为全小程序准入门槛。方法论更正：通用错误码页抓取存在系统性丢行（`40001`/`40013`/`40014`/`45011`/`48001` 缺失而相邻码齐全，但其中多个确凿印在其他官方页），故一切「未找到」只意味「本次未取得」。报告新增 §5.11–§5.13 与 N23–N31、D-G0-14/15/16；R2 新增 P10、测试 71→78 条（D11/D12、F15/F16/F17、G15/G16），§2.2 令牌方案细则由 6 条扩为 11 条，§2.6 新增 4 项明确不做。

- 2026-11-01 WP7.1 G0 代码核对：对此前转述而未读码的断言逐条核对（含此前未纳入范围的 `miniapp/` 前端）。订正 2 条（`request.js` 已归一化失败语义，「只写 fail 分支」陷阱不成立；`member.js` 采取「不重放、引导重新登录核对」的更保守策略，「原样重放」降级为可选）；确认 6 条（D-G0-11/15/16、`errcode` 可空、30s 仅限授权端点、P10 判定通过）；新发现 1 条 P0 风险（D-G0-17：授权弹窗存续期间轮换按钮 `wx:key` 可能致回调被静默丢弃 = 已扣费无 code，本机无法验证，列为真实首次调用前的阻断项）；登记 1 组承重不变量（`enter()` 的 digest 含 name + NAME_REQUIRED 早返回 + operation 记录在最后，已由 `MemberAccessIT` 守护，不得前移）。R2 测试 78→80 条，D-G0 决议 16→17 条。只读未改码，G0 守卫未解除，未 push。

### G0 / R2交接：6.1 Terra定向复审待修订（2026-11-01）

- 按用户要求从`c42f3af`快进拉取至`50e8dd57b19a9373b4c0b2e5d5eda4a85d2cc386`，阅读Copilot最新交接、G0报告、来源及R2准备稿。实际委派非文档作者`/root/terra_r2_preparation_review`，模型`gpt-6.1-terra`，推理未另指定；只读核对准备稿与现有源码，不代G0最终放行。root为唯一归档写入者。[实际复审报告](2026-11-01-g0-r2-terra-preparation-review.md)。
- Terra结论待修订：外部账号/域名/白名单条件被误列为隔离开发阻塞；禁止按码识别失效与原计划/自身D7清缓存要求冲突；F8要求重放旧材料、F10失败后一概409不符合现有事务语义；F13遗漏结果未知例外，F16对主动取消/跳转范围过宽；F18缺SDK实证，不能定为已证实P0或预设移key修法。8组80条计数准确，Bean互斥方案静态可行，均不代表实现通过。
- Terra未跑测试/GUI/DB或写文件。root补跑现有WSL phone-event-check与entry-page-check两窄脚本均通过，确认旧事件失效与当前事件一次处理的模拟证据；不能替代真实SDK投递验证。未重跑947后端或13脚本，不混计历史结果；未配新环境、未改产品/原报告/准备稿/守卫，不push。
- 下一步先修订上述文档冲突、统一G0时间语义和放行门槛，再定向复核；G0最终协议裁定、R2方案通过及开发授权分别记录。本轮仅归档，不启动R2/R4/WP7.2，真实官方/账号/手机号/SDK与真机未因本轮通过。

### G0报告与R2准备稿：Terra修订、root复核通过（2026-11-01）

- 用户明确授权6.1 Terra按复审意见修订，root复核通过后commit，不开发R2。基线`233584c` / main / clean。原Terra子Agent接过唯一文档写权，修改G0报告、R2准备稿和交接说明；root停写。Terra成为修订作者，最终复核由未修改这些方案内容的root承担。[复核记录末节](2026-11-01-g0-r2-terra-preparation-review.md)。
- root首轮退回仍留在正文/伪代码中的旧重放与时间映射要求；Terra按定向意见完成局部修正，并同步令牌失效、HTTP/业务未知例外、主动流程失效、SDK风险证据和网络总期限表述。最终本次文档修订一致性复核通过，五类发现及时间语义冲突已关闭，不把P4等建议写成已批准定稿，不把配置检查写成实跑传输失败。
- root核对修订差异与相应已审条款/实际源码，80条用例ID唯一、分组计数一致、本地链接及diff检查通过。未运行产品/传输/Maven/PG/DevTools测试，未改代码、配置、端口、已有窗口或守卫，未安装环境或访问官方/真实API；此前两份WSL窄脚本不冒称本轮重跑。
- 仅本次文档修订通过；G0最终协议放行、材料有效性/选型等未决裁定与R2开发授权仍分别保留，不启动R2/R4/WP7.2。Terra停写后root同步复核状态/本记录/主记录并提交，不push。

### G0最终技术裁定：阶段一限定PASS，待同步稿独立复核（2026-11-01）

- 用户要求root按产品经理职责完成最终技术复审和裁定、合理安排Terra/Copilot、同步报告计划并在通过后commit，本轮先不开发R2。基线c901563。Terra作为原修订作者只读提出裁定建议后接过文档同步写权；全新非作者`/root/g0_final_independent_review`、Codex/gpt-6-astra（推理未另指定）独立负责高风险最终复审，不兼产品经理。[最终技术裁定](2026-11-01-g0-final-technical-decision.md)。
- 独立阶段一判现有S1短摘录/S2/S4足供限定隔离设计基线，G0限定PASS；不冒称本轮联网或真实接口验证。明确号码86/pure11位ASCII、verifiedAt保留服务端验证时间且provider另以整数Unix秒[-5min,+30s]保守接收、stable_token普通模式、同请求token比较失效、安全rid可选提取等。非实时号码用于本人资料/Point访问，存在号码再分配的残余隐私风险，不能降格为仅联系失败。
- Terra仅同步G0报告/R2准备稿/权威余项计划/交接，未测试或开发；root接回归档写权后同步父计划/路线入口。Copilot不重复取证或搭环境，可在后续另行指派中承担无需Docker/DevTools的窄代码/测试或非作者评审，本机未直接启动外部Copilot。
- 同步稿冻结后交原独立Astra阶段二核对，返回前不冒称最终通过或commit；真实账号/隐私/网络/IP白名单/SDK/真机未就绪，不开放真实客户、不解除守卫、不启动R2/R4/WP7.2、不push。历史checkbox未改变，当前P表及裁定正文非旧Task看板步骤，不手改旧dashboard。

### G0最终限定PASS：可后续指派R2隔离开发，本轮不开发（2026-11-01）

- 同一非作者Astra已实际完成阶段二复核：基线`c901563`、冻结8文档index tree `fc7b7797efa6fec5a8463cab55e124fa6436ad79`，最终限定PASS，无阻止后续另行指派R2隔离开发的剩余实质问题。[最终技术裁定及实际复审结论](2026-11-01-g0-final-technical-decision.md)。此前额度中断未产生最终结论；用户继续后先核对冻结状态不变，再恢复同一代理完成，不冒称中断即通过。
- 独立者确认双材料可信配对、号码范围、双时间保守接收、稳定版普通令牌、并发合并、实际token比较失效、安全日志、本人访问用途和非实时号码残余风险，与P分类及相关测试一致。允许root仅同步最终结果/状态并归档后commit，无须重复审查相同技术内容。
- root以产品经理/归档者身份同步G0报告、R2准备稿、当前权威计划及父计划/路线入口，保留历史冻结与真实未就绪项。Terra完成技术提案和文档同步，非自身最终验收者；Copilot维持原报告证据提供者身份，本机未启动外部代理或要求新环境，未来只在另行指派后承担适合其环境的窄工作。
- 实际工作仅文档技术裁定与机械检查；80条计划用例不计为测试通过，未跑Maven/PG/产品或DevTools测试，未联网真实微信、未改源码/配置/守卫或安装环境。下一阶段技术前置已闭合，本轮仍不开发R2、不部署/上传、不push；真实字段/SDK/账号/隐私/网络和客户开放风险分别验收，不等于完整WP7.1或生产GO。

### WP7.1 R2 隔离实现：补测完成，独立本地限定 PASS（2026-11-01）

- 用户后续明确授权完成 R2 隔离开发、测试、独立验收、修复复核及 commit，真实微信/手机号授权、真机与部署不开展。起点 `0efd45d` / main / clean。`/root/r2_implementation_complete` 为唯一实现及补测写入者，Codex / 委派模型 `gpt-6.1-terra`；root 仅产品经理/归档，不兼实现或独立验收。全新非作者 `/root/r2_independent_acceptance`、Codex / `gpt-6-astra` 负责独立复审与最终验收，推理等级均未另指定。
- 实现提交 `1ade62e9e768dfd725f1418707a8977b71252a0d`：新增默认关闭且与 FAKE 互斥的微信手机号适配，固定服务端 AppID/openid 配对传参，严格号码与双时间校验，stable_token 普通缓存、并发合并及比较失效，不重放一次性材料；专用传输复用既有 httpclient5（test 提升运行时），限制完整响应体、期限和重试，保留安全错误语义。端口、数据库、原授权/进入事务和页面不改。[作者逐项证据](2026-11-01-wp7-1-r2-local.md)。
- WSL Ubuntu-Hermes、既有项目 `loopbase-pg` 归属已核验；未配置新环境。冻结产品完整门控 **997/0/0/0、30 具体 PG 类**；后补第31类后作者定向69项通过。13既有Node脚本和新增拒绝模拟通过。临时LF脚本已删除，六份历史测试导出恢复，不混入历史验收证据；产品5项SHA始终不变。完整门控与补测分开记，不相加冒充一次全量。
- Astra 首审亲跑69项及13+1脚本通过，未发现产品实质缺陷，提出三组P2验收证据缺口：F3/F10成功后换材料的准确冲突及零新增外呼、E6实际HTTP5xx安全映射、G8关闭fake后拒FAKE来源并零写入。作者因额度短暂中断后按用户“继续”恢复，保留自有测试改动并完成补测，提交 `d7261335636eaab67198b03149910c201ce685ca`，仅三个测试文件和证据变化；作者最终四类定向 **71/0/0/0**。
- 原独立Astra对 `1ade62e..d726133` 定向复核，亲自重跑 **71/0/0/0，50.906秒**，三组缺口全部关闭，无剩余本地阻塞，给出 **R2独立本地限定PASS**。[独立验收及范围裁定](2026-11-01-wp7-1-r2-independent-acceptance.md)。它核验作者997项日志但未重跑全量，未写受控文件；允许root机械同步相同事实，不再重复技术复审。
- 作者和独立者停写/停测后，root接过唯一文档归档写权，同步80项证据的静态状态、余项/父计划和路线入口，刷新只读dashboard并提交。真实能力仍默认关闭；本轮未真实微信/手机号授权、SDK/隐私弹窗、DevTools/真机、官方站点取证、上传、云部署、push或WP7.2。30组/80项真实条件未全部通过，不等于完整WP7.1或生产GO。
- 归档机械校验：WSL核对7份变更Markdown的611个本地链接、两份80项表的唯一ID/分组、5份冻结产品哈希及默认关闭值均通过，Git diff检查通过。按协作规则实际运行`python3 scripts/plan-dashboard.py`（17计划、32依赖边）；未改历史Task结构，生成内容与基线一致，无HTML差异，R2新增状态以余项计划§9和本主记录为准。
- 2026-11-01 UI/UX 初稿节点（历史）：远端 `8888bbb` 新增[评估与改进方案](2026-11-01-miniapp-ui-ux-review.md)，仅文档，未实施界面。后续静态核对发现统计混用注册页面、未注册页面和组件，且卡片声明数不等于同屏数；原稿的完整设计系统、全局按钮边框例外等表述已由下方 v0.2 修订覆盖，不作为当前实施依据。

### 小程序 UI/UX 方案 v0.2：先做两页试点（2026-11-01）

- 用户接受定向意见并要求修改方案。起点 `8888bbb` / main / clean；root 为本轮唯一文档写入者，仅修改[方案](2026-11-01-miniapp-ui-ux-review.md)与本主记录，不实施 UI，不冒称独立设计验收通过。
- 在已有 WSL 按 `app.json.pages` 重新核对口径：15注册页242个按钮/143个无显式class；全目录含未注册页和组件为253/146；样式15文件682行与全目录17文件767行分列。颜色/字号/圆角/hint分别标明范围；27个预约卡片为模板声明，不能推断同时可见数量。原型只作视觉参考，不将业务提示一概定性为法律合规问题。
- 方案限定“工作台＋预约页”试点：新样式使用lb前缀及迁移范围，不全局覆盖button或旧class，也无全局button::after例外；按任务区分提示权重。首批只允许新增app.wxss及两页WXML/WXSS，不改JS/JSON、权限/事件/数据条件、其他页面或组件，不拆导入链、不搬原型、不加图标资源。后续扩展须先通过试点验证。
- Copilot仅为后续实施建议，本轮未启动外部代理；具体工具/模型和非作者验收者实施交接时登记。方案列出UI-01至UI-07待验项、WSL脚本、DevTools对照与操作证据，明确Copilot不能以静态检查代替视觉验收。不配置新环境，不进行真实微信/手机号授权、真机联调、上传或部署，不重开R2或WP7.2。
- 文档自检：已有WSL核对注册/全目录按钮及hint计数、UI-01至UI-07唯一性和516个本地链接通过；产品及脚本无改动，Git diff检查通过。仅修订两份文档，不改正式开发Task或看板状态，未重跑业务测试或作视觉验收。

### 小程序 UI/UX 方案 v0.3：试点后完成全量（2026-11-01）

- 用户澄清最终目标不是两页试点，而是试点审核后完成全部UI修改。root以`88f82c8`为起点，仅修订[方案](2026-11-01-miniapp-ui-ux-review.md)及主记录；上方v0.2“再决定迁移范围”的表述由本次全量承诺覆盖，UI代码和实际验收状态不变。
- 明确覆盖当前15注册页与1个ai-summary组件：B0工作台/预约试点，B1客户本人入口与首页，B2资料/Point/兑换，B3计划/通知/简报及组件，B4通用入口/商户/员工/个人页，B5全量收口。试点审核通过后依次接续，不把剩余页面当作可选范围；每批单写入者交接、验证、独立审核及修复复核，未过先修复。
- 增加UI-08至UI-10全量覆盖、跨角色业务路径和最终独立验收；所有页面/组件有分层证据并获“全量UI本地PASS”才可收尾，不能以试点PASS替代。样式和事件/权限/JS/JSON/后端不变边界沿用，原型/后台网页及业务新增不夹入；不读真实凭据，不配置新环境，不进行真实微信/手机号授权、真机、上传或部署。
- 本次仍仅修改文档，B0–B5均未开始，Copilot及实施验收者未启动；具体工具/模型在正式实施交接登记。用户后续发出本方案实施指令后按门槛接续派工，不需重复确认是否完成其余既定范围。
- WSL文档自检通过：批次清单对齐app.json，15页及1组件各列一次；B0–B5均未开始，UI-01至UI-10唯一，517个本地链接有效；Git diff检查通过，产品及脚本无变化。未运行UI或业务验收，不更改看板开发Task状态。

### 小程序 UI/UX 三方交接：Copilot → DSH → Codex（2026-11-01）

- 用户指定Copilot开发和代码review、DSH进行UI确认、Codex最终审核。以`fb7832e`为起点，root为唯一文档写入者，新建[三方交接文档](../docs/2026-11-01-miniapp-ui-copilot-dsh-handoff.md)，同步[方案v0.4](2026-11-01-miniapp-ui-ux-review.md)及本记录，不修改产品代码。
- 保留B0–B5的15页/1组件全量目标，逐批固定“开发及代码review→提交冻结→DSH UI确认→Codex验证/最终审核→归档→下一批”。Copilot作者review据实标自查，DSH截图确认不代替实际点击，Codex最终由非实现作者承担，产品经理不自签；工具/模型和人工身份在执行时登记。
- 文档给出Copilot B0文件白名单、代码review清单、DSH可直接使用的确认步骤和反馈格式、Codex既有WSL/DevTools验证要求，以及版本绑定、退回修复、视觉受影响重确认及每批交接记录模板。DSH无需为UI确认安装环境或使用Git，必要实际截图可先由Codex准备。
- 本次仅交付文档，未直接启动外部Copilot/DSH，也未开始UI实现或验收。不配置新环境，不读私有凭据、不进行真实微信/手机号授权、产品真实LLM接口、真机、上传、部署、push或WP7.2；历史Task和看板状态不改。
- 文档自检通过：529个本地链接、方案v0.4引用、15页/1组件完整覆盖、B0–B5未开始状态、10个唯一验收ID、三方独立指令和现有脚本/页面路径均已核对；Git diff检查通过，产品及脚本无变化。仅提交交接、方案和主记录三份文档，不将文档自检记为代码或UI验收。

## 2026-11-01 小程序 UI B0：共用样式基座 + 工作台/预约页试点（Copilot 开发与作者代码复核完成，待 DSH/Codex）
- 按[交接规则](../docs/2026-11-01-miniapp-ui-copilot-dsh-handoff.md)§4.1 白名单实现 B0，起始提交 ab33067。实际变更 4 个文件：新增 `miniapp/app.wxss`，改 `workbench.wxml`/`workbench.wxss`/`appointments.wxml`；`appointments.wxss` 实际改动 0 行（白名单允许 2 行），其被 `visit-plans.wxss` 导入，不改动以把下游回归降到零。未触碰任何 JS/JSON（含 app.json）、后端、其他 13 页、ai-summary 组件与原型文件位置。
- `app.wxss` 57 条选择器全部含 `.lb-` 类，无全局 page/button/text/input/textarea/label 规则，`::after` 边框清除仅限 `.lb-btn`/`.lb-tab`/`.lb-rowbtn`，设计令牌挂在 `.lb-ui` 而非 `page`；令牌取自仓库既有 `business-flow.prototype.html`，主色统一为 #256957，工作台原 #1e6fff 蓝已移除。全仓 grep 确认 `lb-` 仅出现在这 4 个文件，未迁移页面不含该前缀。
- 把旧页混用的 `.hint` 按语义拆为 `.lb-meta`/`.lb-hint`/`.lb-disclaimer`，4 条合规声明（不代表已联系、阅读不表示处理、模拟通道不代表已发送、此处不表示已联系）改为带主色条的独立样式，文字一字未改。状态一律用「颜色+完整文字」标签，本批不含任何图标，🔔 与全角 ＋ 按 B5 后置原样保留。
- 作者代码复核 15 项自查全部通过：类引用/定义 0 未定义，可见文本丢失 0、新增 0，事件与 data-* 逐节点签名 0 差异（appointments 46 节点、workbench 19 节点），aria-label/disabled/wx:for/wx:key 计数不变，`git diff --check` 干净；`node notes/wp7-1-real-entry-evidence/run-page-checks.cjs` 13 个脚本与 148 项组件检查全部通过。修复了 `.error`、`.appointment-row` 两处原有死类名。
- 未执行：微信开发者工具编译、真机/模拟器渲染、截图、窄屏与五类状态实际观感——本机无 DevTools/Docker/WSL，按规则不安装新环境。所有视觉项在[B0 交接记录](miniapp-ui-evidence/B0/handoff.md)中一律记为「静态核对，待 DSH/Codex 验证」，不自签视觉或最终验收通过；本次不 push。
- 提交后 Copilot 停止写入，交 DSH 做 UI 确认；B1 在取得 DSH 确认与 Codex 最终 PASS 前不开始。遗留 D-G0-17（P0，member.js 按钮归属校验时序）与本批无关且未触碰。

## 2026-11-01 小程序 UI B0 补做独立代码复审：发现并修复 6 处样式层叠缺陷
- 应要求补做了作者自查之外的独立复审：由 Copilot CLI 调度两个**不同模型**的子代理在独立上下文中执行，均未参与本批编码，并被要求独立验证而非采信作者论证。范围拆分为 WXML 行为等价性（gpt-6.1-sol）与 WXSS 层叠作用域（gemini-4-argon）。三轮复核（作者自查 + 两轮独立）均属 Copilot 侧，不能代替 DSH 的 UI 确认与 Codex 的非作者最终审核。
- WXML 轮结论通过、0 必须修复项。关键是核实了所有事件处理器一律读 `e.currentTarget.dataset` 而非 `e.target.dataset`，因此本批在可点击节点内新增 `.lb-row-body`/`.lb-chevron` 子节点不会导致点中子节点时 dataset 为空；并纠正作者一处误解：微信未把 picker 列为 label 可绑定控件，原版日期标签本就不能点标签打开 picker。
- WXSS 轮结论需修复、找出 6 处作者自查漏掉的真实缺陷：`.lb-rowbtn` 的 `border` 简写清除了 `.lb-row` 的分隔线；`.lb-rowbtn` 未写 margin 被 `member.wxss` 的 `button{margin-top:18rpx}` 命中；开放时段行由 `.row` 改 `.lb-row` 后丢失 `.row picker{flex:1}` 致时间选择器塌缩；`.lb-input`/`.lb-textarea` 未写 margin 被链上旧规则穿透；排版类未写 margin 被 `notices.wxss` 的 `text{margin-bottom:10rpx}` 穿透致工具栏标题垂直偏移；`workbench.wxss` 断点被误从 520px 改为 340px，375/390px 主流机型不再换行、商户名仅剩约 7 个汉字即截断。
- 6 项全部修复：行分隔改用相邻兄弟选择器 `.lb-row + .lb-row{border-top}`（一并消除「列表后跟按钮时末行悬空分隔线」的附注问题）；`.lb-rowbtn` 补 `box-sizing/width/margin`；新增 `.lb-inline` 横向控件组并在时段行改用；表单与排版类统一显式声明 margin 简写；断点改回 520px。`app.wxss` 选择器 57→60，仍全部含 `.lb-` 类，`::after` 仍只限三处。
- 修复后重跑全部自查：类覆盖 0 未定义、可见文本丢失 0、事件与 data-* 逐节点签名 0 差异、辅助属性与循环计数不变、`git diff --check` 干净、13 个既有脚本与 148 项组件检查仍全部通过；`appointments.wxss` 与 `app.json` 改动行数仍为 0，`lb-` 仍只出现在 4 个范围内文件。
- 教训已写入交接记录 §2.6：作者自查 15 项全过却漏掉全部 6 个缺陷，因其集中在结构/行为等价而缺少「样式实际层叠结果」的检查手段。B1 起把「新类是否显式声明会被元素选择器穿透的属性」「CSS 简写是否无意重置先声明分量」「换类名是否连带失效依赖旧类名的后代选择器」三项固化为必做，并继续使用不同模型独立复审。
- 视觉项结论不变，仍一律为「静态核对，待 DSH/Codex 验证」；本次不 push。

## 2026-11-01 小程序 UI B0 第四轮复核：平台特殊性检索，修正一处真机必然失效的死样式
- 前三轮复核（作者自查 + 两个不同模型的独立复审）用的都是标准 CSS/Web 语义，无法覆盖「微信对 CSS 的平台级裁剪」。本轮专门检索小程序与标准 Web 的差异点，再逐条回到仓库代码核实，并对关键结论取官方文档一手原文而非转述。
- 发现并修复一处本应阻断的缺陷：WXSS 官方文档明示「属性名选择器 `[...]` 不会生效」（https://developers.weixin.qq.com/miniprogram/dev/framework/view/wxss.html ），而本批次新增的 `.lb-btn[disabled]{opacity:.45}` 正是全仓唯一的属性选择器，在真机上永不生效，是死代码；开发者工具用 Chromium 内核可能「看起来正常」而掩盖该问题。已改为 `.lb-btn-off`，由模板用与 `disabled` 完全相同的表达式切换类，覆盖 15 个按钮（appointments 14 个 `busy`、workbench 1 个 `returning`），绑定数与切换点数经脚本核对一致为 15。
- 一并澄清该缺陷的性质：改造前的五层 `@import` 链与 workbench.wxss 中原本就没有任何 disabled 样式（已用 `git show ab33067:<各 wxss>` 逐个核对，命中均为 0），即「按钮禁用时外观与可用时完全相同」是既有缺陷而非 B0 引入；因作者样式优先级高于微信按钮自带的禁用态 UA 样式，主色按钮在提交中仍显示为实心绿色，用户无法判断是否正在提交，本轮顺带修复。
- 核实为本仓库不受影响、不改代码的项：无 Skyline 配置（故相邻兄弟选择器 `+` 可用，但启用 Skyline 需重评）；全仓无 `::placeholder`/`::selection`/`:nth-`/`:not(`、无 `position: fixed`、无 `background-image`；`hover-class` 全仓仅 tenants 一处且类名有定义、不在 B0 范围；`.html` 原型文件因未登记于 app.json 且后缀不在上传白名单，理论上不会被打进包（此前对其包体影响的担忧属高估）；无独立分包，故 `app.wxss` 令牌体系当前不受「独立分包不继承 app.wxss」影响，列为架构演进预警项。
- 订正既有记录：`aria-label`/`aria-live` 自基础库 2.7.1 起官方支持（项目 libVersion 3.5.0），是真实生效的无障碍支持而非无效代码，但官方限定为「非原生组件」，用在 input/textarea 上的生效情况需真机开读屏实测；另订正窄屏断点表述，app.wxss 的 340px 针对 320px 宽旧机型、workbench.wxss 的 520px 为本页折行阈值，两者不同是刻意的。
- 新增移交 DSH/Codex 的真机必验项：禁用态是否真的变半透明；原生组件（input/textarea）无法应用 CSS 动画、无法 position:fixed、父级 overflow:hidden 不裁剪，且官方明示开发者工具用 web 组件模拟原生组件、不能还原真机，故相关样式验收只看工具截图可能是假阳性；CSS 变量在旧安卓 WebView 的兼容阈值；button 与 view 的按压节奏默认值不同。
- 明确标注未取得官方来源、不作结论的三项：background-image 的 40KB 阈值说法、wx:key 误用的具体渲染后果、医疗类目专属内容审核规则。其中医疗类目规则会直接约束 B5「图标规范」能否用图标表达就诊状态，建议进入 B5 前由有 mp 后台权限者先行查明。
- 修复后重跑全部校验：app.wxss 选择器 59 条全部含 `.lb-`、括号配平、`::after` 仍只限三处；两页可见文本差异 0、事件/dataset/disabled/aria 逐节点签名差异 0、未定义类 0、`git diff --check` 干净、13 个既有脚本与 148 项组件检查全部通过。视觉项结论不变，仍一律「静态核对，待 DSH/Codex 验证」；本次不 push。

## 2026-11-01 拉取B0并补入T-POINT术语交接（仅文档）
- 已在干净main上快进拉取`ab33067..3ac8173`，收到`f04812a`的B0开发、`b8e07b7`的层叠修复及`3ac8173`的禁用样式修复，包含[B0交接材料](miniapp-ui-evidence/B0/handoff.md)。Copilot侧开发/复核按原报告记录，DSH确认与Codex最终审核仍待完成；本次没有独立复验其测试或平台判断。
- 按用户要求在[三方交接§8](../docs/2026-11-01-miniapp-ui-copilot-dsh-handoff.md)增加T-POINT：可见Point改为“积分”，数量单位用“分”，覆盖页面、标题、无障碍提示、JS弹窗、服务端提示、通知和简报来源。技术名、协议、数据库、历史证据及客户原文保留；旧系统通知只做限定标签展示映射，不迁移存储或重发。
- 明确执行顺序为B0完成DSH/Codex验收→Copilot独立实施T-POINT并review→DSH确认→Codex测试及非作者最终验收→B1–B5；修订[UI方案v0.5](2026-11-01-miniapp-ui-ux-review.md)，让术语任务的JS/JSON/服务端展示文案例外与样式白名单一致。T-POINT列出PT-01至PT-05验收用例、交付路径和责任，未开始开发或预建空报告。
- 本次只改三份文档，未修改产品代码、B0历史交接或测试证据，未执行WSL回归、DevTools、截图/真机、真实微信/LLM或部署；不将拉取及文档核对记为B0验收通过，不默认push。
- 文档核对通过：536个本地链接、v0.5引用、B0/T-POINT状态和前后依赖、PT-01至PT-05唯一用例及所引源码路径均有效，`git diff --check`通过；只提交交接文档、UI方案和进度主记录。

## 2026-11-02 B0三方交付后的独立审核（待补证，不放行下一项）
- 收到DSH已停止写入的[B0 §3与证据包](miniapp-ui-evidence/B0/handoff.md)，其实际工具为DSH Desktop/deepseek-flash，使用Node合成fixture及开发者工具，覆盖范围内UI确认通过；未把这些画面当Java FAKE后端写操作证明。原DSH材料与43项哈希清单保留，未改写作者历史证据。
- 按用户“安排合适的大模型和推理”委派独立Sol/high审Standards、Astra/high审Spec。Sol静态通过：四个白名单文件、预约46/工作台19事件节点等价、lb作用域及旧导入链无已证实回归。Astra首轮判定待补证，补证复核因usage limit中断；随后独立Terra/high接续，给最终待补证，未发现可复现产品违例。具体代理身份、结论和边界见[审核记录](miniapp-ui-evidence/B0/codex-evidence/review.md)，产品经理只归档，不代签独立验收。
- root在已有WSL运行13脚本（含148组件）及R2拒绝模拟，另补预约/计划Page检查，均通过；跨日继续为留完整日志重新执行同范围四组，命令/时间/退出码及日志见[验证结果](miniapp-ui-evidence/B0/codex-evidence/validation-results.json)。这些是Page/模拟证据，非DevTools真实保存，也未重跑997项后端全量。
- 从3ac8173创建隔离开发者工具副本，79文件manifest、除config外78文件字节比对通过；仅FAKE配置/独立storage及本地项目设置覆盖。DevTools2.02.2609231 RC、SDK3.17.5实际连接既有FAKE后端，完成老板工作台与员工预约入口/选客户/表单、390及320x568基本画面。未提交业务写入或重置专用DB。恢复现场后取消点击未观察到跳转，UIA树不可用，尚未定位，不误判产品缺陷或记取消通过；[实操边界](miniapp-ui-evidence/B0/codex-evidence/README.md)。
- 门禁：B0仍待客户预约各视图、完整写入及错误保留/取消/返回/重复操作、320长文本、同FAKE数据旧页迁移前后对照，以及补充画面的DSH确认。DSH“327更窄”不成立，327比320宽7像素；对比度与64rpx触控建议非仓库硬门槛，单独列为改善项。
- 同步UI方案、三方交接和B0记录；下一项先在现有FAKE环境补验并定向独立复核，不开发T-POINT/B1、不新增环境、不调用真实微信/手机号/LLM、不真机/上传/部署、不默认push。
- 归档自检：572个本地链接、DSH原43项SHA及冻结副本78项非配置源文件哈希通过，四组正式命令退出0。Codex七张截图按实际JPEG格式命名，文件字节未变，另存21项SHA；B0目录增加局部`.gitattributes`只为保留两份证据包字节，防止跨平台换行转换破坏校验。产品、后端及脚本无变更。

## 2026-11-02 B0补验、DSH收尾及独立最终验收（本地限定PASS）

- 本轮归档起点`bd857e2`，产品持续冻结在`3ac8173`；Copilot原B0四文件之外无产品改动。Terra执行者`/root/b0_remaining_validation_terra`（Codex / gpt-6.1-terra / high）先完成[首次补验](miniapp-ui-evidence/B0/supplement-evidence/README.md)，已提交`bd857e2`，后补[320长内容及重复提交](miniapp-ui-evidence/B0/final-supplement-evidence/README.md)，16项已暂存未提交。用户要求改由DSH执行后Terra明确全部停写，保留证据及暂存，未复启其开发工作；[收尾交接](../docs/2026-11-02-b0-dsh-completion-handoff.md)记录切换。
- 取消异常先复核：旧过夜现场有UIA空树、后续401；有效FAKE会话下实际取消返回、重进均成功。前次具体根因仍不能证明，不将工具异常改写为产品缺陷。老板在320保存开放范围、错误保留输入、预约并沟通同意改约，客户本人取消与历史查看均有实际GUI/库读回。重复提交双击只出现一个原生框，确认一次仅新增appointment id3和OWNER BOOK操作id6；日期2026-11-09由用户在原生picker手选，不能写成代理自动完成。
- DSH Desktop界面实际模型为DeepSeek-V4.1-Flash / High（报告沿用会话别名deepseek-flash）。[补充确认](miniapp-ui-evidence/B0/dsh-supplement-confirmation/README.md)亲测390、看图确认Terra320；[收尾报告](miniapp-ui-evidence/B0/dsh-completion/README.md)在用户处理工具授权、打开final工程后完成320客户本人18位余额和同库同OWNER的patients/有数据notices前后对照，不重做已过写流程。两版CSS视口320×500（设备320×568含导航），基础库3.17.5/3.17.6、截图缩放不同，作为所记录环境的视觉对照，不称像素相等或真机。DSH已停GUI/DB/文件写入，未修改产品或暂存。
- 按协作规则由全新非作者`/root/b0_final_acceptance_after_dsh`（Codex / gpt-6.1-terra / high）单次定向审核；未参与B0实现/修复/补验，产品经理不兼验收。审核实际查看关键320/390图、库前后记录、来源及日志，明确引用执行者测试、没有亲跑GUI/DB或重跑全套，给出[独立最终B0本地限定PASS](miniapp-ui-evidence/B0/final-independent-acceptance.md)：UI-01至UI-07闭合，无需退修的产品问题。保留原Sol静态PASS、Astra首轮/旧Terra待补证历史，不冒称原审查者已认可新增证据。
- root接回唯一文档写权，在WSL只读核对六包**146项SHA全部匹配**；两份来源清单159项Git原字节均匹配，baseline运行79/79、final79/80，唯一差异为已在[来源附录](miniapp-ui-evidence/B0/final-supplement-evidence/source-appendix.md)登记的允许覆盖`project.config.json`。原报告/清单/图及SHA均保留；DSH收尾首段链接少一级目录在归档入口勘误，人工长姓名实际29字（原报称26）亦登记，不据此改产品。已有四组WSL日志沿用，不无故重跑997项后端全量或已过交互。
- 同步[B0交接](miniapp-ui-evidence/B0/handoff.md)、[UI方案v0.5](2026-11-01-miniapp-ui-ux-review.md)及[三方任务交接](../docs/2026-11-01-miniapp-ui-copilot-dsh-handoff.md)，仅增加证据目录的局部字节保护。下一项T-POINT已具备接手条件但未开发，B1–B5均未开始；本次只做验收归档与commit，不自动push。真实微信、真实手机号授权、产品真实LLM、真机、上传、部署和WP7.2仍暂停；B0通过不等于全量UI或生产GO，既有D-G0-17等跨任务遗留不由本次结案关闭。
- 归档检查按Windows Git确定本次实际改动范围，WSL验证12份Markdown的583个本地链接：无新增断链，保留DSH原文中的一处已登记链接勘误。首次WSL直接枚举diff因跨平台行尾统计混入历史文件，检查范围已纠正，未修改历史文件；人工长姓名字符数亦实际复核为29。
- 按协作规则实际运行`python3 scripts/plan-dashboard.py`（17计划、32依赖边）；本次未改正式Task结构，生成HTML与基线相同，无看板差异，B0最终状态以UI方案和本主记录为准。
- 提交前核对Git暂存对象：146项证据哈希及6份哈希清单字节与交付原件一致，112份图片扩展名与实际JPEG/PNG格式一致；74个暂存文件均在本轮授权范围，产品目录无改动，格式检查通过。旧证据没有因行尾转换改变。

## 2026-11-02 T-POINT交接给Copilot（仅执行单）

- 用户要求给Copilot交接并push。以`5941276`的B0本地限定PASS为基线，新建[Copilot执行单](../docs/2026-11-02-t-point-copilot-handoff.md)，在[三方交接§8](../docs/2026-11-01-miniapp-ui-copilot-dsh-handoff.md)增加接手入口。T-POINT现有范围及PT-01至PT-05不变，不重开B0或开始B1。
- Copilot负责可见术语、必要的旧系统标题展示映射、测试代码及代码review；当前工具为GitHub Copilot，实际模型/推理由执行者填写，不沿用上批配置。无DevTools/Docker/WSL环境时不安装新环境，实际运行验收交已有DSH/Codex环境；作者自查、独立review、UI确认和最终验收分别记录。
- 本次仅创建交接文档及入口，未启动或冒称Copilot已执行，未改产品、测试或历史证据；交付后按“Copilot提交停写→DSH确认→Codex验证与非作者验收”推进。真实微信、手机号授权、产品LLM、真机与部署继续暂停。远端推送在本文档提交后按用户本轮授权执行，以Git实际结果为准。
- 文档检查：WSL核对三份文档551个本地链接、四个现有测试入口及五个唯一PT用例均通过；Git格式检查通过。未改正式Task/步骤或看板，不重复运行业务回归；本轮只提交这三份交接相关文档。

## 2026-11-03 T-POINT技术核验与B1联合验收安排

- 已按用户要求快进拉取`f34b703..3f89442`，读取[Copilot交接](miniapp-ui-evidence/T-POINT/handoff.md)及实际差异。Copilot CLI 1.0.103 / Claude Opus 5.5实现，非作者gpt-6.1-sol代码review为PASS with notes；属于Copilot侧代码review，不代替DSH或Codex最终验收。本轮Codex主代理执行技术检查与归档，未新启子Agent、未改产品。
- 用户确认先技术核验再开发B1，T-POINT+B1的UI实操/最终验收合并、分别结论；仅调整这两项时点，PT-01至PT-05与UI-03至UI-07要求保留，两项均PASS才能进入B2。同步UI方案v0.6、三方交接及原T-POINT执行单状态；新建[B1 Copilot执行单](../docs/2026-11-03-b1-copilot-handoff.md)，只允许member/member-home/member-points的WXML/WXSS及必要限定共用样式，保留导入消费者和B0回归。
- [技术核验已通过](miniapp-ui-evidence/T-POINT/technical-gate/README.md)：WSL实际重跑13脚本（含148组件）、R2拒绝模拟、新增旧标题行为测试、积分页及通知页定向检查，全部退出0。两个旧脚本分别在当前版和`git archive f34b703`基线复现相同断言失败；静态核清旧脚本未跟进briefing-context等页面接口，作为既有测试缺口保留，不冒称全部脚本PASS，也未夹带修复或删断言。
- 在已核验归属的loopbase-pg/loopbase_test执行8类定向服务端测试，显式开启PG门控，**484/0/0/0**，各指定类非零且无跳过，耗时486.677秒；含当前源码编译。AI用例注入SyntheticOrganizer，公众号通道为FAKE，不访问真实模型或微信。未重置当前UI演示库；自身测试生成的wp4-1/wp4-2/wp5-3三份历史id-http导出已恢复原件。完整命令、退出码、日志及结果在技术核验目录，未重跑997项全量。
- 状态：T-POINT为“技术通过，联合UI/最终验收待完成”；B1可交Copilot接手但本轮尚未开发/启动外部执行；B2–B5仍未开始。Copilot原报告和B0证据保留，新门禁由本次已授权安排覆盖；真实微信、手机号授权、产品真实LLM、真机、上传、部署与WP7.2仍暂停。当前未作T-POINT最终PASS，不关闭跨任务遗留。
- 归档检查：六份本轮文档580个本地链接全部有效；8份服务端XML报告均属于本次运行，484项由470项PG集成与14项纯单元组成。14份技术证据保留SHA清单及局部字节保护。实际刷新dashboard（17计划、32依赖边），正式Task未改、HTML无差异；仅提交本轮交接/方案/主记录及技术证据，不改产品或历史证据，不默认push。

## 2026-11-03 T-POINT+B1联合实操、补证与独立最终验收（两项本地限定PASS）

- 从干净main快进拉取`7aa2d12..72a11c1`，接收Copilot的B1六个WXML/WXSS及结构/13变异检查；作者Claude Opus5.5、非作者Gemini/Sol review按[B1原报告](miniapp-ui-evidence/B1/handoff.md)保留。T-POINT产品仍3f89442，本轮没有产品修复或JS/JSON/app.wxss/后端源码变动。B1追加规则只命中本页前缀，保留旧导入消费者。
- root在原WSL环境重跑九组受影响检查（含13脚本/148组件、13变异、R2、积分/通知/预约/计划/旧标题），均退出0；挂载目录CRLF导致的初次结构误报保留，在原生LF detached副本通过。T-POINT既有484项（470 PG+14 unit）沿用；exchange-page/id-page两个旧脚本仍为基线同断言失败，不改称通过，不无故再跑997项全量。见[B1技术材料](miniapp-ui-evidence/B1/codex-evidence/README.md)。
- root为两工程从3f89442/72a11c1各准备80文件manifest，仅config.js/project.config.json允许本地覆盖；将18981隔离Java FAKE更新到当前源码JAR，沿用原人工库、不影响其他服务。人工身份配置重载后PID47869，旧runtime.json的46695为历史；JAR SHA及实际配置来源另存，私有运行配置和令牌未归档。最终156个非覆盖源码哈希全部匹配。
- DSH Desktop界面实际模型DeepSeek-V4.1-Flash/high（报告会话别名deepseek-flash），分轮完成320/390基础页、四个320旧消费者同OWNER同数据对照、姓名空值/保存、积分Tab/分页、0/小数及超余额错误、新标题与原文。详见[联合索引](miniapp-ui-evidence/T-POINT-B1/README.md)。各轮pending报告/原图/SHA保留；三页场景、工具导航、实际点击与受控画面分别标注。
- 本人余额100、申请60→老板兑现20后80/40→取消余量后仍80，已结束申请保留兑现/取消经过。两个wx.showModal原生确定均由用户亲点，自动工具点击失败没有冒称成功。root只读确认及后续历史回看已留证，不将API样本准备当作GUI写入证明。
- DSH选择器和查询参数受阻后明确停写，root接管现有IDE自带wechatide.cmd，未安装新环境。改用args-file保住choose=1与CSS单引号选择器，实际走完entry4→原奖2→返回4、申请历史、多诊所甲乙首页、上界输入保留、牙医权限拒绝与简报概况；受控error/unknown/busy/未开通/长文本/旧Point扣减响应及来源标签有注入、恢复和方法边界。旧标题经原fetch/display正常映射，不造历史数据；真实模型关闭。见[root补验](miniapp-ui-evidence/T-POINT-B1/codex-completion-evidence/README.md)。
- 为查看正常生成的额外奖励通知，root仅通过正常业务API追加人工patient9及direct1/indirect5（operation59、entries56/57）；patient4在原申请结束80之后另收5分，最终正常余额85、无活动申请。此为API样本设置，不是GUI奖励登记、真实消费/付款/微信发送；原申请不重开。真实直接/额外奖励通知详情无第三方姓名、手机号或消费金额，受控映射不代替这些正常读取。
- 独立非作者`/root/tpoint_b1_final_acceptance`（Codex/gpt-6.1-terra/high）首轮pending、针对新增证据复核后分别T-POINT/PT-01至05与B1/UI-03至07本地限定PASS。DSH随后[最终只读看图确认](miniapp-ui-evidence/T-POINT-B1/dsh-final-visual-confirmation.md)，同一验收者最后定向核对后维持PASS；产品经理只归档，不兼独立验收。见[最终报告](miniapp-ui-evidence/T-POINT-B1/final-independent-acceptance.md)。
- 原报告勘误由新索引登记，不改原件：baseline已中文；IDE实际2.02.2609240 Stable、SDK3.17.5；姓名保存也是业务写入；部分DSH相对链接少一级；01/03同字节是返回同页的画面，往返另依02与日志；DSH长文本实际看10/13，36由独立代理看过，不扩大其声明。图13受控空卡片并存仅为非自然注入局限。
- 同步UI方案v0.7、三方交接、两执行单和本记录。B2具备接手条件但本轮未开始，不自动push。真实微信、手机号授权、产品真实LLM、真机、上传、部署及WP7.2继续暂停；D-G0-17不因本批结案关闭，两批PASS不等于全量UI或生产GO。
- 归档核对：24份Markdown的675个本地链接，无新增断链；三处DSH原报告链接少一级目录已在当前索引勘误，原件保留。十包153项SHA全部匹配；实际刷新dashboard（17计划、32依赖边），正式Task结构未改，HTML与基线相同。所有参与者已停写，root接回唯一归档/Git写权。
- 提交前再核对暂存对象：153项工作区/暂存SHA一致，10份SHA清单字节未变，99张图片扩展名与JPEG/PNG实际格式一致，176个暂存文件全部为授权文档/证据，产品文件为0。首次格式检查将原始CRLF证据判作行尾空白，已仅在本证据目录设置cr-at-eol及字节保护后通过，不改原文件或关闭产品检查。

## 2026-11-03 B0/B1经验整理及B2–B4合并交接Copilot（仅文档）

- 用户要求整理B0/B1注意点，将B2、B3、B4作为一个任务交给Copilot并push。起点5f75818，工作区干净；已fetch确认本地仅领先远端1个已验收归档提交，远端无新增分歧。原B0/T-POINT/B1产品及报告不改。
- 新增[B0/B1注意点](../docs/2026-11-03-miniapp-ui-b0-b1-lessons.md)，提炼导入链和属性穿透、简写重置、后代选择器/断点、WXSS禁用与平台差异、WXML结构/裸else/动态Tab、组件隔离、精度/原文、非作者review及证据分层；现场CLI/查询参数/选择器/原生框/来源与SHA经验单独按需查阅，不要求Copilot配置验证环境。
- 新增[Copilot B2–B4单一执行单](../docs/2026-11-03-b2-b4-copilot-handoff.md)：10注册页面+ai-summary组件，22个WXML/WXSS为白名单，必要app.wxss最小扩展须说明影响。任务内部可按B2→B3→B4分提交，但不逐子范围等待UI放行；全部开发及代码review后一次冻结交接，统一DSH/Codex验证，保留B2/B3/B4三栏覆盖及结论，全部通过再进入独立B5。
- 同步UI方案v0.8及三方交接，取消旧B3须等B2验收、B4须等B3验收的开发前置，B5范围/门槛保持。Copilot工具确定为GitHub Copilot，实际开发及非作者review模型/推理由执行者登记；单写入者、纯WXML/WXSS、既有5个已验页面回归、UI-03至UI-07不弱化。
- 当前仅交接文档完成，尚未启动Copilot、未写产品代码或新测试，未配置环境或执行UI/后端验收。真实微信、手机号、LLM、真机、上传/部署、WP7.2及D-G0-17边界不变。本次commit后按用户授权推送归档与新交接提交，以实际Git结果为准。
- 文档验证：原WSL检查五份文档601个本地链接全部有效，10待迁移页面+5已验页面与app.json的15页完全对应，组件1个、白名单22文件及4个现成命令入口全部存在。实际刷新dashboard（17计划、32依赖边），正式Task结构未变、HTML无差异；本轮没有运行产品测试或新增验收声明。


## 2026-11-03 B2–B4 代码交付、技术核对与 DSH 准备（待实操）

- 干净 main 接收 Copilot 至 `0f53be9`，产品改动止于 `a62e6e2`，相对 `d82d4a4` 为10页面与1组件共22个WXML/WXSS；JS/JSON、app.wxss 和后端未改。[Copilot交接](miniapp-ui-evidence/B2-B4/handoff.md)中非作者代码复审及经验补审为静态结论，不代替 UI。
- root 在 WSL 原生 LF 隔离副本执行12组检查均退出0，24变异全部检出并恢复；旧 booked 脚本旧类锚点预期退出1，伴随检查对照基线通过；旧 exchange/id 基线失败保留。[技术日志及样本准备](miniapp-ui-evidence/B2-B4/codex-preparation/README.md)。不重跑后端484/997项。
- 新建独立前后运行副本与人工样本，校准[场景表](miniapp-ui-evidence/B2-B4/dsh-scenario-sheet.md)并签发[DSH执行单](../docs/2026-11-03-b2-b4-dsh-execution.md)；本轮样本设置不算 GUI 操作。B2/B3/B4分别待DSH实操及非作者最终验收，不标PASS，不开始B5。真实微信、手机号授权、LLM、真机、上传和部署均未开展。
- 本轮准备由唯一执行者`/root/b234_dsh_preparation`（Codex/gpt-6.1-terra/high）完成，root只做交接定向复核。新人工patient10初始100/无申请仅跑兑换；正常API另备13→12→11奖励链、专用员工entry-b234-staff甲乙角色14/15及隔离换号/邀请用号，旧patient1/4余额保持。计划样本已备，未预约不冒称覆盖。
- root复核后修正了申请前先兑现、其他积分操作污染100起始余额的执行依赖，并发现Windows archive的CRLF转换；执行者以WSL Git blob重写两运行副本非覆盖文件。root复算160项来源/运行哈希、156项非覆盖原字节、21项准备材料SHA和619本地链接均通过；局部原字节保护纳入SHA后共22项，后续暂存对象再次核对。不进行真实微信/手机号/LLM/真机/部署，不向DSH提前宣称最终通过。

## 2026-11-03 DSH入口停写交回及新短会话接力

- DSH交回[B2–B4环境尝试](miniapp-ui-evidence/B2-B4/dsh-evidence/README.md)，仅环境截图，业务场景全部未覆盖；旧DSH会话上下文/交互额度接近上限，已停GUI/DB/文件写入，后续使用新的短会话接力，不复用旧对话。原报告/图保留，所谓“零写入”仅指未做客户/积分/预约/员工业务写入；已产生登录/诊所选择会话，不将其“未登录、未建会话”字面陈述当实际数据库证明。
- root只读核对后交同一准备执行者`/root/b234_dsh_preparation`（gpt-6.1-terra/high）做有界诊断：十次现成CLI操作，仅会话选择和读取。tenants原state=ready、kind=PLATFORM、甲乙商户均OWNER；该页本无顶层roleType。实际tap完整button[data-tenant-id='1']后进入workbench，roleType=OWNER、aiScope=1:1:OWNER，租户为1。见[诊断与脱敏记录](miniapp-ui-evidence/B2-B4/codex-preparation/entry-diagnostic/README.md)。此前具体点击为何没跳转未证实，不据此次成功认定原产品缺陷或给任何UI PASS。
- 更新[正式执行单](../docs/2026-11-03-b2-b4-dsh-execution.md)，新增[DSH首个短会话卡](../docs/2026-11-03-b2-b4-dsh-fresh-session.md)：先核对并复用当前OWNER甲工作台，仅老板入口/R-01/B2资料和独立推荐链积分；暂不做patient10兑换或员工撤权/换号。后续按实际检查点接力覆盖兑换/计划、B4管理及剩余项，仍同一B2–B4联合任务，全部完成后新非作者统一最终复核。
- 诊断没有产品修复、新业务样本写入、全量测试或真实能力调用；执行者已停写。root仅归档当前材料并给用户新会话提示词，不自动操作DSH旧会话、不push、不进入B5。


## 2026-11-03 B2–B4 DSH 首轮接力与会话02准备（未验收）

- DSH Desktop/deepseek-flash 首轮[报告及原图](miniapp-ui-evidence/B2-B4/dsh-evidence/session-01/README.md)已停GUI/DB/文件；唯一准备执行者 `/root/b234_dsh_preparation`（Codex/gpt-6.1-terra/high）核验4项SHA并实看3图。工作台复用、B2-01客户列表与B2-03客户13详情只覆盖部分；R-01未覆盖，详情虽出现AI关闭提示仍不足关闭B2-04，其他B2写入未做。B4-03本轮未重走选诊所，不能称完整覆盖。
- WSL隔离FAKE正常会话后只读核验：patient10=100/无活动申请，patient4=85/历史申请1已结束，patient1长余额不变；13→12→11及余额0/3/2、reward61/entry59/60、员工甲乙role14/15不变；患者13无计划或预约，patient10计划1/2存在。模板1及现有周一营业时段可用，具体预约现场核对。[起始只读记录](miniapp-ui-evidence/B2-B4/codex-preparation/session-02/README.md)。本次仅会话建立及GET、无业务写入/环境重启，不重跑既有技术日志。
- 新建[DSH会话02执行卡](../docs/2026-11-03-b2-b4-dsh-session-02.md)：只做patient10兑换、客户13计划/预约及patient10计划本人只读；其他剩余场景留后续。原DSH证据不改，B2/B3/B4整体均未PASS；不启动DSH、不进入B5、不push，真实能力仍暂停。

## 2026-11-04 B2–B4 三轮交回与会话04准备（未验收）

- 直接读取工作区[会话02](miniapp-ui-evidence/B2-B4/dsh-evidence/session-02/README.md)及[会话03](miniapp-ui-evidence/B2-B4/dsh-evidence/session-03/README.md)，原报告、原图及SHA保持。三轮34项SHA均匹配；Terra实看关键图，root独立复算SHA。兑换申请2从60经兑现20、取消40、更正15后余额85且申请不重开；客户13计划3、预约4已产生。图片及GET支持的范围与用户实际确认报告分别记录，不据局部结果签整体PASS。
- 证据限制：S2-16/17同字节且均为简报列表，不能单独证明B3-13跳转；B2-15原路径为积分变动详情到兑现记录，上轮兑现记录与申请往返不能替代。资料余项、通知/组件/简报分区、权限、员工管理、W/D及共享回归仍有未覆盖，后续按原编号接力，不为补图重建已结束申请。
- 唯一准备者`/root/b234_dsh_preparation`（Codex/gpt-6.1-terra/high）在既有WSL隔离FAKE正常会话后21个GET核验：patient10=85、申请2 ENDED/CANCELLED、兑现2现15；patient13计划3当前步骤8、预约4 BOOKED；原样本、13→12→11及余额0/3/2、员工甲乙role14/15不变，两项牙医查看权限false。[读回及静态切身份依据](miniapp-ui-evidence/B2-B4/codex-preparation/session-04/README.md)。没有业务写入、重启或全量重测。Terra完成文件后触及用量限制退出，root接作文档负责人复核并归档，不重复其读回。
- [会话04执行卡](../docs/2026-11-04-b2-b4-dsh-session-04.md)优先通知、简报、组件及牙医只读。静态核实正常退出到`index?loggedOut=1`后应直接选择模拟身份；无参数index会自动续登，尚未GUI复现session03的唯一原因。不实际清storage；仅授权下一DSH在正常退出无法使用且无未知提交时，清final工程两个明确登录键，禁止全局清理。权限如正常UI暂开须恢复原值false。
- root未启动DSH或改产品；归档后停止写入，下一轮由用户向新DSH会话发送卡片。B4管理另安排，全部覆盖后再由新非作者统一验收并分别给B2/B3/B4结论；真实微信、手机号、LLM、真机、上传、部署和B5继续暂停，不push。

## 2026-11-04 DSH会话04交回及通知/简报补验卡（未验收）

- 直接读取工作区[会话04原报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-04/README.md)，12项SHA匹配，定向查看六图。正常退出到loggedOut=1后选择牙医已有实际现场记录，不再需要清storage；当前身份FRONTDESK。B3-07只有入口和CONTACT空态，S4-09支持积分拒绝，另S4-10支持简报拒绝画面，不能以一处拒绝代替两项权限。原报告/图保持，未将局部画面计为全部覆盖。
- [复核记录](miniapp-ui-evidence/B2-B4/codex-preparation/session-05/README.md)明确本次未重复API/数据库和全量来源检查；样本未变依DSH无业务写入声明，上一读回仍是历史快照。没有新增产品测试或根因修复，未改变两项权限。
- [会话05执行卡](../docs/2026-11-04-b2-b4-dsh-session-05.md)缩小为老板通知全部筛选/详情/返回和简报分区/统计/来源，只读不提交；给精确选择器及失败重试上限，正常退出切回老板，不重新做已完成的核心链。权限开启恢复、组件、B4管理及其他余项留后续，最终新非作者统一验收仍待执行。归档后交用户向新DSH会话发送；不push，真实能力/部署/B5仍暂停。

## 2026-11-04 DSH会话05交回与来源/分页补证（未验收）

- 直接读取工作区[会话05报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-05/README.md)，9项SHA匹配；root定向实看S5-02/03/07三图。通知72更正及71取消均PENDING，历史内容分别显示登记后85/80分，不将快照差异当余额错误。筛选ALL返回保留、CONTACT切换、简报contacts/appointments/requests与统计切换有DSH报告，未补称分页/来源已验。本轮回工作台和进入简报包含工具导航，按原报告保留，不统称全程按钮点击。
- 源码与统计原图核对：briefing的列表字段为items，非rows；S5-07下方可见推荐记录，rows=0不能认定无来源。原报告相对链接有误，原件不改；本段链接及新卡提供有效入口。只读交付声明与上一API快照分开，本轮未重复数据库/样本实时核验、全量副本哈希或产品测试。
- 新建[会话06卡](../docs/2026-11-04-b2-b4-dsh-session-06.md)：复用甲OWNER，不再切身份；四检查点为今日变更、正确字段下的直接/二级来源及返回/累计刷新、通知更多、处理入口canManage自然边界。给精确选择器及按实际items选行规则，要求关键字段落盘，避免再因错误字段停止。权限/业务仍不提交，不能为补B3-13重开申请2。其他余项及新非作者统一最终验收均待执行，真实能力/部署/B5继续暂停，不push。

## 2026-11-04 DSH会话06交回与B4只读接力（未验收）

- 直接读取工作区[会话06报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-06/README.md)，6项SHA均匹配；实际是README、4图、systemInfo六个目标（另有SHA清单），用户摘要中的3图不作目录事实。root实看今日变更空态、间接推荐人11来源及通知72边界三图。systemInfo原始CLI输出证实390 CSS宽、基础库3.17.5，不补称320或真机验证。
- 来源及返回有DSH操作读回，间接来源页有图；统计刷新和通知加载更多原图未生成，只有报告读回。通知用正则计嵌套id的数量无效，首尾仍在也不能证明全前缀保持/无重复；exact length、完整顶层ID断言及统计directCount/indirectCount仍待补。canManage=false的PENDING自然边界不代替B3-09处理表单验收。原报告/图/哈希不改，B2/B3/B4整体保持未验收。
- [会话07卡](../docs/2026-11-04-b2-b4-dsh-session-07.md)固定CLI带-c Codex，要求保存getData原始封装及结构化数组，不正则数ID；先补两处图/字段，再推进老板员工列表、专用员工甲乙FRONTDESK、非老板拒绝、账号页并恢复OWNER，只读不邀请/撤权/换号或改权限。准备没有新API/DB/GUI实操、产品改动或产品测试，待用户向新DSH会话派发。全部覆盖后新非作者统一验收不变，真实能力/部署/B5仍暂停，不push。

## 2026-11-04 DSH会话07交回与员工管理接力（未验收）

- 直接读取[会话07报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-07/README.md)，14项SHA匹配（README+9图+2原始JSON+2派生ID文本）。root在WSL独立解析before/after的result.data并比对两份ID文本：50→72、追加22、完整前缀保持、顶层ID唯一均成立。原始文件仅含items数组，不独立证明报告中nextCursor={}的真实类型；不把{}当null，也不据此认定产品异常。
- root定向看统计刷新/覆盖、专用员工双租户和phoneTail9742三图；统计四行全部计数来源于DSH报告，未提供单独原始统计JSON，不声称root重新核验每一数值。甲乙FRONTDESK及恢复OWNER依DSH读回和对应图记录，B4-04已有局部证据，B4-10账号展示部分；B2/B3/B4最终PASS仍待新非作者统一验收。
- 源码确认员工管理按钮没有aria-label，上轮button[aria-label='员工管理']不匹配，不是产品导航缺陷证据；workbench无staff/pendingInvitations/me.phone字段，读到{}不能视为空列表。新[会话08卡](../docs/2026-11-04-b2-b4-dsh-session-08.md)要求只读确认实际按钮文本/唯一匹配，路由到staff才读真实字段；工具导航只作页面验证，不冒称入口已验。
- 下一轮按原正式执行单使用预留743邀请及专用员工742，仅动甲角色并正常邀请/重新登录恢复，乙保持；同时补非老板staff拒绝。写操作前后留目标、实际用户原生确认及状态；时间不足不启动撤权链。换号、权限/组件及其他余项另安排。root本轮未GUI/业务写入、未调用真实能力或部署、未重跑产品测试；归档后交新DSH，不push。

## 2026-11-04 DSH会话08邀请异常与原生提交对照（待续跑）

- 直接读取[会话08报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-08/README.md)，6项SHA匹配；08-03/05同字节，原证据保留。staff实际列表roles1/3/14及pending=[]已有报告，入口用工具导航不计按钮点击；B4-07未验证成功，B4-08/09未执行，未将未提交误算后端拒绝。原报告的743→742恢复建议校准为743独立邀请，恢复专用员工只邀请742。
- root接手唯一诊断写入，在同一FAKE final工程OWNER staff上运行Windows DevTools短号探针两次均退出1：实际input123+CLI tap后errorMessage为空。按钮运行态form-type=submit、disabled=false且文本正确，未修改formType或添加bindtap。再用computer-use @oai/sky真实鼠标点击同按钮两次，均出现页面校验“请输入正确的手机号”；第二次先正常输入清空反馈才点击。[重放/读回/原图及范围](miniapp-ui-evidence/B2-B4/codex-preparation/staff-submit-diagnostic/README.md)。无合法邀请、撤权、改号、改权限或产品写入；未抓取网络，不称服务端合法路径已验。
- 对照支持当前CLI tap未触发与原生点击相同的form submit行为，CLI探针仍红，桥内部未修复/未审计，不泛化其他版本。根因处置为更换真实输入通道后继续验业务，不改产品迎合工具。更新[原会话08卡](../docs/2026-11-04-b2-b4-dsh-session-08.md)，复用当前OWNER staff，续跑只写session-08-resume并先真实提交743；不会再发一张重复摸索的执行卡。邀请/重复、非老板拒绝、撤甲及742恢复均待正常结果，时间不足不启撤权。
- root诊断后停止GUI/业务操作，当前phone123及校验、pending=[]。只归档文档及证据，不重跑后端/全量产品测试，不启动真实能力或部署，不push；最终B2/B3/B4仍待新非作者统一验收。

## 2026-11-04 DSH会话08续跑交回与换号闭环准备（未验收）

- 直接读取[08续跑原报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-08-resume/README.md)，16项SHA匹配；root实看重复邀请、staff非老板拒绝、撤甲后列表、乙工作台及恢复后甲列表五图。09-05/07同图是同样确认框、09-14/15同图是同一末态，不重复计独立覆盖；原件保留。实际提交/确认按报告为用户现场点击，不写成root本轮执行。
- 743正常邀请/重复拒绝后保留一条待加入；9742甲role14取消撤销后保留、确认撤销后移除，专用员工重登仅乙，正常邀请742并登录消费后甲恢复为**role19**。末态甲OWNER staff roles1/3/19、pending743；乙原15未操作声明与乙工作台画面分开，未实时重查乙角色ID。B4-06列表部分、07/08/09实操证据已归档，入口仍待真实点击，B4整体及B2/B3仍待独立最终裁定。
- [会话09卡](../docs/2026-11-04-b2-b4-dsh-session-09.md)只做专用员工B4-11错误/同号/742→744→742及角色读回，并用原生点击补OWNER员工管理入口。源代码核对profile字段和IdentityService.changePhoneOwn，未改产品；新卡明确form提交真实输入、未知结果先读回、恢复优先，不再使用旧role14、不触碰743或其他角色。root本轮未GUI/API/业务操作，未重跑产品测试；归档后交新DSH，不push。真实能力、部署及B5继续暂停。

## 2026-11-04 DSH会话09交回与牙医查看权限闭环准备（未验收）

- 直接读取[会话09报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-09/README.md)，8项SHA匹配；root定向看10-04最终9742成功页、10-07员工列表两图。短号/同号反馈、用户实际点击换号及真实员工管理入口按报告记录；最终roles1/3/19、pending743。DSH给B4-11通过是执行者结论，744中间态没有独立截图/读回，未将其写成root已验证；保留现场成功反馈及最终恢复证据供新非作者裁定，不立即重跑整链。
- B4-06真实入口已有现场记录，账号显示和最终手机号恢复已有图；未重新查询数据库、乙角色ID或两项查看设置，不将“未操作”声明当实时完整数据库核查。旧卡标记已交回防止重复换号/撤权，当前角色仍按19定位。
- 新[会话10卡](../docs/2026-11-04-b2-b4-dsh-session-10.md)按原正式范围开展B2-17/18、B3-15/16：OWNER读取false原值，真实开启两项，entry-dentist只读真实页面且无写入口，OWNER正常恢复双false并保存typed boolean/历史/版本。核对points保存无原生模态、briefing保存有模态，switch须真实点击并核草稿/实际设置区别。C段恢复前不开始其他场景；额度不足不启A段。root只准备文档，未修改权限或产品，未重跑产品测试；归档后交DSH，不push。真实能力/部署/B5及最终独立验收边界保持。

## 2026-11-04 DSH会话10交回与积分业务余项准备（未验收）

- 直接读取[会话10报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-10/README.md)，11项SHA匹配；root定向看牙医积分、简报统计和最终双false三图。积分可读/余额3/canWrite=false及简报FRONTDESK统计可读依报告和对应图，工具导航不计入口点击；最终设置页有双关闭及关闭→开放→关闭历史，version2依报告读回。未重复GUI/API/DB核验、未扩写牙医今日事项开启态或所有写入口逐一受测，B2/B3/B4最终放行仍待新非作者。
- 标原会话10卡已交回，不重复权限切换。新[会话11卡](../docs/2026-11-04-b2-b4-dsh-session-11.md)限定人工链13→12→11，先查当前余额/奖励记录，再正常UI新增7/4奖励、12关联原奖59补加2/扣减1、13历史补录1，错误/取消/来源往返逐项留证；从0/3/2开始的预期最终1/11/6仅是未来预期，不是已产生事实。新operation/entry按实测记录，接力不重复写；关系纠正留奖励之后，客户10仅可选B2-15正确路径只读。
- 源码核对point-number的有符号64位上限9223372036854775807，新卡上限错误用9223372036854775808；points保存为bindtap且无模态，不把staff/profile的form工具限制推广到全部按钮。不改产品/种子/配置、不增加测试代码；准备阶段没有发奖/调整或新测试，归档后交DSH，不push。真实能力/部署/B5及后续资料、组件、未绑定、W/D/R和最终验收边界保持。

## 2026-11-04 DSH会话11奖励交回与原奖导航实测（待续跑）

- 直接读取[会话11报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-11/README.md)，4项SHA匹配；root实看12-02（实际账户页，不按文件名当表单）及12-03结果图，奖励7/4、登记后10/6可见。operation68及entry63/64依报告读回，未另做数据库核验。起点已从13/12/11的0/3/2变成0/10/6；A错误/过滤、C补加扣减/原奖往返、D历史补录、E只读均未完成，禁止重复新奖励。
- root取得唯一准备写入权，仅正常CLI导航/读取：对象args-file被桥拒为expected array，外层仍ok=true；改为参数数组后reLaunch:ok，完整query同时patientId12/entryId59、view=entry、detail.id59/operation.id61、canWrite=true、unknown=false。[现成文件/完整命令/原始读回及原图](miniapp-ui-evidence/B2-B4/codex-preparation/point-entry-navigation/README.md)。未改产品/运行副本或发奖调整，未清storage/重启，未调用真实能力；不把工具传参异常当产品缺陷。
- 更新[原会话11卡](../docs/2026-11-04-b2-b4-dsh-session-11.md)及正式单公用CLI规则：当前wx API args-file须数组，优先现成文件；外层ok不等于内部成功。准备者已停GUI/业务操作，目前在原奖59详情；续跑只写session-11-resume，从C/D接力再A/E。entry视图balance未加载、原奖余额为历史，当前余额正常账户/调整表单读回，不将默认0当数据丢失。新记录逐笔记ID/余额，最终1/11/6仍是未完成预期，不提前勾选。最终独立验收及其他余项保持待执行，不push。

## 2026-11-04 DSH会话11续跑交回与拒绝/只读补验（未验收）

- 直接读取[11续跑报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-11-resume/README.md)，7项SHA匹配；root实看补加结果、原奖及历史补录三图。op69/entry65为12+2、op70/entry66为12-1且关联原奖59，op71/entry67给13历史+1；最终UI余额13/12/11=1/11/6依报告记录，未独立API/DB核验。原奖delta3保留，补加往返有图/读回；扣减关联字段有读回，扣减独立往返未单独记录。
- 覆盖校正：原报告将成功奖励/调整归入B2-08并给通过不准确；其对应B2-09成功分支已有证据，但错误分支仍缺，B2-08的Tab/过滤未做仍部分。B2-16保留补加往返及扣减关联的具体范围，不扩写未做动作。原报告/图不改；补加多行原因未正确读入/读回，不能据此断言系统存储截断，W-02仍待。
- 交付nav-entry59.json为单对象，与本机已测数组协议不同，不复用；实际业务图/记录不因参数文件而否认，亦不把该文件当导航成功的独立证明。新[会话12卡](../docs/2026-11-04-b2-b4-dsh-session-12.md)只用Codex已测数组文件，补错误输入/999拒绝/取消、过滤及66/59和积分变动/兑现只读往返，不新造正常账目。原11卡标记已交回，正式样本当前值改为1/11/6；未知结果先核对，非法项意外成功立即停、不自行对齐余额。root本轮未GUI/业务操作或产品测试，不push；最终独立验收及真实能力/部署/B5边界保持。

## 2026-11-04 DSH会话12交回与资料实操准备（未验收）

- 直接读取[会话12报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-12/README.md)，15项SHA匹配；root定向看超上限、余额不足及兑现2详情三图。空原因/小数/零/超上限/999拒绝、取消及UI账户未新增entry依报告；两过滤、66→59→返回与62→兑现2→返回有实操记录，不扩写未执行“全部”或13两Tab。余额1/11/6及10=85为UI读回声明，未独立API/DB核验，未重跑产品测试。nav-entry66.json为正确参数数组，原件保留。
- 新[会话13卡](../docs/2026-11-04-b2-b4-dsh-session-13.md)先补B2-08剩余读取，再做资料查询/登记749/重复姓名核对、13详情/访问只读及联系非法日期取消；推荐关系12→11→12仅在完整恢复窗口开始，旧奖励不转移，临时统计未查不得称人数变化已验。正常新资料只允许新增人工749、实际ID记录且不绑定本人/造计划/奖励；正式样本规则补此B2-02必要例外，不扩展其他业务。
- [客户导航参数](miniapp-ui-evidence/B2-B4/codex-preparation/patient-form-navigation/README.md)四数组文件只校验JSON/注册路由，本轮未新GUI导航或业务写入。新卡针对原生picker需真实选择、原因/日期选填不误作必填，现有计划3/预约4、积分、员工和权限均保护。旧12卡标已交回，归档后交DSH，不push；其他余项及最终新非作者验收待执行，真实能力/部署/B5暂停。

## 2026-11-04 DSH会话13同值保存判定与非法日期补验（待关系续跑）

- 直接读取[会话13报告及后附偏差](miniapp-ui-evidence/B2-B4/dsh-evidence/session-13/README.md)，10项SHA匹配；实际写入为patient14/749基本资料（备注空）及13一次同值联系保存版本1→2，前段“唯一写入”已被后附偏差替代。root决定全部保留、不回滚版本；备注选填不补写，不把工具未填入备注当产品丢失。原报告提到15-06但无该图，不补称已提供；A完成与搜索/部分Tab未测均按实际记录，不签全批通过。
- 原测试误找日期picker且未写入非法值，不能据同值保存判系统接受非法日期。root取得唯一GUI/文档权，用真实`input[aria-label='下次联系日期']`输入“非日期”，保存前校验view=form/mode=contact/expectedContactVersion2/unknown=false，确认实际form值后正常tap保存一次。提示“请填写有效日期（年-月-日）”、unknown=false/busy=false；取消后正常loadDetail重读，id/date/note/contactVersion与before完全一致、仍2。[原始守卫/拒绝/正常重读及原图](miniapp-ui-evidence/B2-B4/codex-preparation/contact-date-diagnostic/README.md)。这是root定向实操，不写成DSH亲测或独立最终验收；无新增成功版本、无产品修复/私有env/API直写/回滚。
- 更新[原会话13卡](../docs/2026-11-04-b2-b4-dsh-session-13.md)：当前甲OWNER13详情，续跑只D临时关系12→11→12，原生picker核真实ID，临时态只读原奖/余额后优先恢复；contactVersion2/note/date和积分保持，客户14备注空保留。临时统计没采不称人数变化已验，剩余搜索/访问态及其他余项继续保留。root已停GUI/业务操作，归档后新DSH只写session-13-resume，不push；最终独立验收与真实能力/部署/B5仍待。


## 2026-11-04 DSH会话13续跑与有界进度确认（未验收）

- 用户要求仅确认进度；唯一文档执行者 `/root/b234_dsh_preparation`（Codex/gpt-6.1-terra/high）读取[续跑原报告](miniapp-ui-evidence/B2-B4/dsh-evidence/session-13-resume/README.md)，6项SHA匹配并实看4图。DSH报告用户实际选择及保存13推荐关系12→11→12、日期不变、contactVersion2及余额1/11/6；03/04两图同字节，均未显示推荐人，不能独立证明两次关系状态；无原始独立读回文件，本轮未调用GUI/API/DB。
- 临时态原奖op68未重读，推荐人数变化未测，不能扩写为全部通过。新[进度确认](miniapp-ui-evidence/B2-B4/codex-preparation/session-13-progress-confirmation.md)按B2/B3/B4及横切列实际证据边界和剩余项；建议下一项只读13登记经过及两笔REFERRAL前后值/最终关系作为最小补证，不重新执行或写入关系。原报告、历史SHA及产品未改，不签整体PASS、不重跑测试或dashboard；最终新非作者验收、真实能力、部署及B5仍待。

## 2026-11-04 Terra客户13推荐历史只读补证（非最终验收）

- 用户询问Terra能否完成该操作后，委派同一 `/root/b234_dsh_preparation`（Codex/gpt-6.1-terra/high）作为唯一只读GUI/证据执行者；通过既有数组工具导航客户13，实际点history/overview并正常读取，无业务保存或重跑关系。[原始JSON、断言、原图和调用记录](miniapp-ui-evidence/B2-B4/codex-preparation/referral-history-readonly/README.md)共14项SHA匹配，已停GUI/DB/文件。
- 原始history共4项，REFERRAL仅两条：记录15（13:09:49）before12→after11、记录16（13:10:56）before11→after12，actorId1/OWNER，两次原因对应原执行说明；推荐日期均2026-11-03。before/after均contactVersion2、contactDate2026-11-04及同一两行note。概览正常重读当前referrerId12、日期/版本/note一致，补足此前重复截图不能独立证明的历史字段范围，不声称补出了两次保存当时的视频证据。
- 未查临时op68领取人、临时推荐人数或积分，不将历史补证扩成这些项目通过；B2/B3/B4整体及其余缺口仍待新非作者最终验收。root只做归档/结构化复核，未重复GUI或修改业务，未运行产品测试/dashboard，不启动真实能力/部署/B5，不push。

## 2026-11-04 B2–B4 Codex 单人收尾检查点（未完成、未验收）

- 从干净 `19dd8fe` 接手，未重读或修改客户13推荐历史。详见[收尾检查点与原始证据](miniapp-ui-evidence/B2-B4/terra-closeout/README.md)。
- 实测B2姓名/号码搜索、空结果及原生清空后12条；本人访问自然读到13未关联、10已关联，两者历史为空。B4专用FAKE `entry-b234-unbound` 已绑定预留9745并进入商户空态，该号码与身份不再可作首次绑定样本；退出恢复甲OWNER。B4登录失败画面是受控注入，重试真实到租户ready。
- B3通知77真实跳至积分entry67；通知UNKNOWN处理表单仅受控展示和取消、正常刷新恢复。组件READY示例受控、原生展开及来源到14、返回后自然UNAVAILABLE；不代表模型输出或真实通知处理。未改产品，真实微信、真实手机号、LLM、真机、上传、部署及B5均未执行。
- 环境两副本各80项前后匹配；390 CSS，320及D/R等仍未齐。B2/B3/B4各自仍有明确缺口，尤其访问关闭/历史、自然通知处理、组件状态、窄屏对照及原有临时关系时期限制；不签整批PASS，后续仍需非作者独立验收。原始失败工具调用及重复图保留并标注，不将其计为通过。
- Codex调度续接：只读核对`3e6179f`的124项SHA全部匹配；修正总执行单9745仍称未占用的旧指令。后续沿用原Terra会话和[同一检查点的续接顺序](miniapp-ui-evidence/B2-B4/terra-closeout/README.md)，优先窄屏/前后对照，再合并受控状态与自然只读缺口，不再拆逐会话任务卡、不重做成功写入。本次未重跑GUI或独立验收，外部真实能力、部署及B5继续暂停。

## 2026-11-04 B2–B4 双宽及受控补证（非最终验收）

- 干净 `2bdd025` 接续，原有124项SHA先核对无差异；使用现成B0-320设备，baseline/final各在320与390 CSS同甲OWNER、同数据采集9类页面首屏与工作台，系统宽度、截图和可见范围见[覆盖表](miniapp-ui-evidence/B2-B4/terra-closeout/COVERAGE.md)。设备切换后重新登录并验证作用域；无工作台上下文时的错误图不计正常覆盖。预约空列表及双宽预约表单所见前后未发现明显意外差异，picker等仍缺。
- 客户、计划、商户、账号、组件若干错误/busy/unknown受控画面留证并恢复；通知77受控UNKNOWN空依据校验后取消，正常读回PENDING。组件受控busy经原生停止等待，返回后正常UNAVAILABLE；没有真实LLM或通知发送。工具误点返回及disabled属性null按原结果保留，不写成成功。
- 通知共77条、ID唯一、hasMore=false，全部PENDING且不可处理；12个可见客户（含上轮10/13）均ACTIVE且本人访问历史空，关闭态/历史无自然样本，不更改制造样本。客户13推荐历史未再次读取或修改。两套manifest各80项后核对一致；没有产品代码修改或后端全套测试。预留9745上轮已绑定，本轮未重做。
- 本轮仅补上述范围；W/D/R及部分受控状态、自然处理样本、历史限制仍按覆盖表保留。当前final甲OWNER；其它业务样本未全面核验。独立非作者验收仍待，不签整批PASS、不push；真实微信、真实手机号授权、LLM、真机、上传、部署及B5暂停。

## 2026-11-04 B2 / B3 / B4 非作者最终验收、D-05修复复核

- 从干净`8d761c0`接手，root核对407项原证据SHA及两份冻结副本各80项无差异。新非作者`/root/b234_final_acceptance`（Codex / gpt-6-astra / high）独立看图、源码与JSON，分别裁定 **B2 NOT PASS、B3 NOT PASS、B4 NOT PASS（剩余原门槛证据不足）**；[最终验收及最小余项](miniapp-ui-evidence/B2-B4/final-acceptance/README.md)为续接依据，不因已补多轮就升级PASS。
- 已验证D-05：共用禁用样式仅透明度，实际“正在查找/退出中”文字过浅。root仅修`miniapp/app.wxss`；独立复核指出首版漏Tab/记录行后，修订覆盖15个WXML消费者98处off节点，保留Tab选中底边，不改WXML/disabled/JS/API。新副本320实际渲染及computed颜色经同一非作者复核，**D-05关闭**。B0/B1五页影响抽查通过，R-03按原抽看一次关闭；不是重跑全部业务链。
- 追加客户13 received/source实际点击读回entry67及op68/61，B2-08这一个缺口关闭；未重做奖励或其它业务写入。正常重新读取客户/账号ready、busy/loggingOut=false；最后OWNER工作台ready、scope1:1:OWNER。仅读过的余额12=11、13=1、本人10=85有本轮证据，其他保护样本仍是交接值，不称全面核验。
- 最终WSL原生11单位结构、预约标签、B1三页结构检查退出0，原始日志及CRLF初次失败/规范化结果保留。修复副本80项来源与哈希单列，原冻结副本未改；本次SDK3.17.6/320，旧SDK3.17.5限制保留，未重新跑390或后端全套。
- 独立复核明确不追加全部角色/Tab/宽度全排列、原生picker弹层、指定网络日志格式，不为自然缺样本制造成功业务操作。已同步总执行单、UI方案和检查点；三批步骤不勾完成，B5及真实微信/手机号授权/LLM/真机/上传/部署继续暂停。本轮仅提交获授权修复与证据，不push。

## 2026-11-04 B2 / B3 / B4 最小补证及独立限定PASS

- 从干净`716f3e9`接续，唯一补验执行者`/root/b234_minimum_evidence_terra`（Codex / gpt-6.1-terra / high）仅写[最小补证目录](miniapp-ui-evidence/B2-B4/minimum-supplement/README.md)，未改产品代码、服务端权限或业务台账；未重跑兑换/奖励/关系/绑定/员工成功链。受控长内容、关闭历史、忙态、定向拒绝与自然只读分别登记，不将模拟数量当合法业务结果。
- 非作者`/root/b234_final_acceptance`（Codex / gpt-6-astra / high）首次复核B2通过，指出B3原生放弃核对记录和B4失效恢复各一处证据不足；Terra定向补原生按钮/确认框/恢复图，以及只读GET `/api/me`一次受控401后实际自动回index，再正常FAKE重进。复核者核对原图、JSON和实际钩子原文后最终分别裁定 **B2 PASS、B3 PASS、B4 PASS，限定本地FAKE UI**，最小清单关闭，无新产品缺陷。D-05修复与R-03抽查通过保持。
- 更正/绑定代表入口实际重复点击各仅捕获1次请求，未转发后端；更正受控400后busy/pending/本地标记清除。401仅限一次只读请求，暂挂随后自动登录以观察中间落页，撤钩后OWNER ready、scope1:1:OWNER、两类钩子false；非人工跳转、非模拟业务成功。原确认框缺图的第一次记录及各失败选择器保留，不计作成功。
- Terra交回209项SHA，root核对全部匹配；修复运行副本80项匹配。客户10正常读回余额85、兑现15、申请2 ENDED/CANCELLED/pending0；计划3所读字段有本轮证据，其余保护样本未全面重核。SDK3.17.5/3.17.6、历史关系/换号中间态等既有证据限制保留。本轮无代码变化，不重复后端全套或既已通过的结构测试；仅验当前余项及归档完整性。
- root接回写入权后同步最新验收入口、UI方案及执行单，旧NOT PASS过程保留为历史并指向最新PASS，不再派发原最小清单；统一提交，不push。**B5、真实微信/手机号授权/LLM、真机、上传及部署继续暂停**；局部本地PASS不勾全局WP/生产门控完成。

## 2026-11-04 B5实施子计划与验收用例独立复审通过

- 起始`ed9917e`，用户仅安排先展开B5计划/用例并独立复审、通过后再开发。`/root/b5_plan_terra`（Codex / gpt-6.1-terra / high）独占编写[子计划](../docs/superpowers/plans/2026-11-04-miniapp-ui-b5-closeout.md)，6项顺序任务、C01–C16覆盖及N01–N03/S01–S04七组场景，停写交回；无产品、脚本或GUI/DB操作。
- 新非作者`/root/b5_plan_independent_review`（Codex / gpt-6-astra / high）核对权威范围、实际15页/9导入/3组件宿主、旧证据和必要检查入口，结论 **计划与验收用例PASS，无阻塞**。root落实两项非阻塞建议：明确甲乙实际切换步骤、包含铃铛计数与aria的图标盘点；并澄清旧归档80项副本核验边界。定向复核确认原PASS保持，见[独立复审记录](2026-11-04-b5-plan-independent-review.md)。
- P0仅计划复审完成，P1–P5尚未实施；允许审计后零必要产品变更，旧证据按影响及证明范围复用，不重跑成功业务链，不新增全排列或重建环境。UI方案已同步本轮计划门禁，真实微信/手机号授权/LLM、真机、上传、部署继续暂停，不把计划PASS写成全量UI或生产GO。
- 本轮仅文档链接/范围及归档检查，没有产品测试、开发者工具实操、新运行副本或验收数据；统一文档提交，不push。

## 2026-11-05 B5全量UI收口及非作者本地限定PASS

- 从干净`6e44b0b`按已审B5子计划实施，执行者`/root/b5_implementation_terra`（Codex / gpt-6.1-terra / high）独占清点/证据/GUI，停写后交回。当前产品与`716f3e9`无差异，15页、组件、九条导入及模板条件有[逐页覆盖与具体保留审计](miniapp-ui-evidence/B5/COVERAGE.md)，不为清理强行删除遗留规则；图标含铃铛/计数/aria、术语及技术/原文分类有依据，产品零修改。
- N01实际甲→乙`1:2:OWNER`→甲`1:1:OWNER`及资料/积分/原奖/已结束申请/来诊/通知/简报主要只读段；N02真实退出切牙医，简报关闭及积分拒绝、预约返回；N03明确工具到本人入口起点，FAKE guard后实际重新登录、积分/申请2/预约/计划1/通知72及返回。旧子详情及关键状态按具体原件和源码影响复用，不当作本轮全组合重测，不重跑成功保存链，最终OWNER ready/hook=false。
- 运行清单80项对照当前HEAD Git blob，非配置项全部相同、两既有本地配置覆盖单列。WSL现有检出`8d761c0`加已验证app修复，不冒称6e；本次旧标题脚本及依赖blob与当前一致，退出0，适用旧结构/防重检查复用，无代码或后端变更不重复服务端全套。Terra交回127项SHA，root核对无差异，源码/运行与新增归档字节在提交前复核。
- 新非作者`/root/b5_final_acceptance`（Codex / gpt-6-astra / high）实际审阅源码/矩阵/原始JSON/代表图/日志，明确 **P3静态审查PASS、UI-08 PASS、UI-09 PASS、UI-10 PASS；全量UI本地PASS（FAKE限定）**，见[最终独立记录](miniapp-ui-evidence/B5/final-independent-acceptance.md)。组件三宿主原证足够，不新增全组合GUI；无必须修复的产品缺陷。root按该验收直接修正C09/C16成功文件引用及旧组件类保留理由，无原证改写。
- B5子计划P1–P5、UI方案及当前主记录已同步完成，派生看板刷新；历史SDK差异、390禁用未单独重测、临时关系/换号中途及未全面重核样本限制保留。真实微信、手机号授权、真实LLM、真机、上传及部署继续暂停，不以全量UI本地PASS勾完整WP7.1/生产门控。统一归档commit，不push。

## 2026-11-10 WP5.3 真实公众号 E01/E02 子计划独立复审通过

- 从 `be0aa6a` 起草[《店汇客》接入子计划](../docs/superpowers/plans/2026-11-10-wp5-3-real-official-account.md)，区分用户后台材料与真机收件、Codex 的核验及定向测试。复用 WP5.3、WP6.1/6.2、B5 已有证据，按实际模板、收件规则及路由差异安排实测。
- 两名非作者独立只读复审。规格无阻塞；执行性首审 P2 要求发送前强制白名单、停发及重启后的零调用断言，修订后两轴均复核通过。见[独立复审记录](2026-11-10-wp5-3-real-official-account-plan-review.md)。
- 仅 P0 计划通过。E01 需用户准备 A1–A3 脱敏后台材料，真实能力未核验；E02 实发和真机未执行。本轮仅文档，没有开发、应用测试、凭证读取、账号变更、发送、上传或部署。WP5.3 本地通过及 WP7.1 R4 外部状态维持各自原结论。


## 2026-11-30 小诊所演进分批实施及本地开发自测

- 用户授权新建实施分支、逐批自测后继续并最终推送。分支 `codex/small-clinic-implementation-20261130`，基线 `307131c`；没有合并 main 或部署服务器。
- P1 家属联系人/无身份客户、P2 回访与今天工作台、P3 待确认文字草稿、P4 对象级本人/代理访问及 P5 本地通知状态/恢复已实施，逐批结果见[实施记录](../docs/superpowers/plans/2026-11-30-small-clinic-implementation.md)。旧客户 ID、推荐和积分账本保留，不按电话合并客户。
- 最终 PostgreSQL/HTTP 全量 1033 项、51 份报告，0 失败/错误/跳过；37 个具体集成测试类无漏跑。三组页面 harness、30 个 JS/CJS 语法及 5 项备份保护测试通过。两套新本地 PostgreSQL 实例完成真实 dump/restore，43 张业务表及迁移历史、序列一致，原库不变；Docker 仅测试适配器。统计、源码校验和与恢复记录见[本轮证据](small-clinic-evidence/README.md)。
- 本次环境 Linux、JDK21 编译目标17、PostgreSQL17.12，与历史 WSL/目标部署条件分别记录；没有把开发自测写成非作者或真机验收。历史测试自动导出的旧 evidence 保留原版本，未用新随机夹具覆盖历史结论。
- 真实模型外发、真实微信 sender/可信收件绑定、服务器、真机及诊所试点仍待实际条件；E01 未完成，不将本地路径通过等同生产 GO。发布模板继续关闭通知调度和真实外发，本地草稿不产生模型费用。下一次联调材料与恢复步骤见[联调说明](../docs/superpowers/plans/2026-11-30-small-clinic-release-readiness.md)。


## 2026-11-30 小诊所 UI/UX 改善及本地回归

- 用户要求简洁、操作清晰、区域分离，不做炫酷特效；在原实施分支继续。工作台区分今天/客户/更多，客户详情区分来诊回访、联系人、记录和访问管理；建档收起选填资料，回访区分手工与可选整理，家属入口持续标示当前就诊人。见[本轮说明](../docs/superpowers/plans/2026-11-30-small-clinic-ui-ux.md)。
- 原操作核对和对象授权边界保留；原生日期选择不补造日期，拨号/复制不写业务事实，联系结果必须明确选择。新增 20 组交互场景、13 组模板/事件/区域显隐检查及原三组页面回归通过；语法、JSON 和 diff 检查通过，具体统计及源码 SHA 见[验证记录](small-clinic-ui-evidence/verification.json)。
- 本轮只改小程序及验证/说明，未改后端、迁移、部署或真实通道，不把旧 1033 项后端结果写成新跑。浏览器预览连接受限，未完成浏览器布局检查、微信开发者工具编译、手机视觉或实际客户易用性验收。原生 320/390、键盘/选择器、家属切换、拨号返回和实际任务耗时仍待现场核验。


## 2026-12-19 小诊所分支复审定向修复、UI/UX 收口与合并到 `main`

- 针对 `codex/small-clinic-design-20261130` 与 `codex/small-clinic-implementation-20261130`（`307131c..ec3dad9`）完成独立工程复审与产品经理视角 UI/UX 评审，并按用户确认在实施分支上完成全部阻断项修复与 UI 收口后合入本地 `main`（未推送远端）。
- **后端修复**：
  - 修复 `PatientAccessService.create`/`revoke` 与读路径之间的锁序反转（`VisitAccess.actor` 纳入目标 `viewer` 身份 ID 升序锁定，统一保持 `identity → tenant → clinic_patient` 锁序，消除 AB-BA 死锁隐患）。
  - 修复 `ContactService.attachForRegistration` 在软解除（`active=false`）后永久报 409 无法重连同一联系人的缺陷；重连时恢复 `active=true` 并递增 `version`，保持旧 `PROXY` 授权不自动复活的安全边界。
  - 新增 `FamilyContactIT` 软解除重连及非主联系人保留回归，与 `PatientSubjectIT` 重连不复活旧代理授权及并发读写无死锁集成测试。
- **小程序修复与 UI/UX 收口**：
  - `pages/followups`：时段与精确时间改为互斥联动，防止提交命中后端 400；`_loadBooking()` 补齐 `busy` 保护；前置校验 `RECONTACT` 必填日期与 `BOOKED` 新建预约必填日期时间。
  - `pages/patients`：详情页添加联系人接入已有联系人查找与“设为主要联系人”开关（已有联系人时默认 `false` 不静默覆盖）；修复 `saveFamily` 删除本地存储失败静默吞错；老板授权表单增加常用核对原因快捷选择；概览区明确区隔“固定备注与旧联系约定”与上方“回访事项”；访问管理 Tab 整合“本人入口总状态”消除双卡片重叠。
  - `pages/workbench`：顶部区域分段器收敛为纯本地双 Tab（`今天 / 更多`），返回时同会话保留所选区域；`loadBriefing` 失败或无简报权限时调用 `loadExchangeBell` 兜底老板兑换待办数。
  - `pages/member`：当可访问列表已含 `SELF` 授权时隐藏重复的“进入我本人的资料”按钮。
- **实测结果**：
  - 后端隔离 PostgreSQL 17.5 实例（JDK 17.0.2）：12 个受影响核心集成测试类（`FamilyContactIT`、`PatientSubjectIT`、`FollowupIT`、`FollowupDraftIT`、`FollowupDraftProviderIT`、`NotificationReadinessIT`、`IdentityMigrationIT`、`ClinicPatientIT`、`AppointmentIT`、`VisitPlanIT`、`MemberAccessIT`、`MemberConcurrencyIT`）共 **259 项全部通过，0 失败、0 错误、0 跳过**。
  - WSL Ubuntu（JDK 17.0.21.1）：全量编译 + 129 项非 PG 单元测试（含 `ArchitectureWallTest`、`FollowupDraftRulesTest`、`RuntimeSafetyTest`）全部通过；`test_backup_guards.py` 5/5 通过。
  - 小程序校验：新增 5 项行为回归，`ui-ux-page-check.cjs` 共 **25 项通过**，原三组页面 harness 全部通过，`miniapp-ui-preview.cjs` 13 项模板/事件绑定/区域显隐检查通过，全仓 JS/CJS 语法与 `git diff --check` 通过。
- **仍保留的外部/真机缺口**：本机 Docker Desktop 未启动，未在 WSL `loopbase-pg`（PostgreSQL 16）容器重跑全量 37 个 IT 类；微信开发者工具编译、320/390 真机视觉与键盘交互、E01 公众号能力与服务器部署仍待实际环境完成。
