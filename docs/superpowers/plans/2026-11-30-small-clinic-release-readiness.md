# 小诊所版本：本地验收与下一次联调

本轮目标：没有管理系统、1～2 位医生的小诊所。实现分支为 `codex/small-clinic-implementation-20261130`，按批开发并自测。本文件不代表生产放行。

## 已实现的使用路径

1. 老板或牙医登记客户，只填姓名也能保存。联系人可独立登记，两位孩子可以共用同一位母亲的联系记录。
2. 从客户详情进入回访，或在工作台点“记一笔”。每个事项独立处理；未接通、约定再联系不会自动结束。
3. 记录“已建立预约”时，选择这位客户的已有预约，或同时新建预约；保存失败不会留下半份“已预约”结果。到诊仍由诊所另行登记。
4. 在回访创建页输入一句原话，先做本地整理，编辑、核对后点“确认草稿并保存”。不明确的日期不补造，草稿不会自动创建预约或发积分。
5. 老板在客户详情的“本人 / 家属访问”中，核对已登记联系人及当前手机号授权，明确确认关系和范围。联系人标签本身不授权。
6. 已授权访问者在入口或首页明确选择当前客户。家属范围仅为来诊安排；积分、兑现和通知入口不对代理开放。停止某个对象授权不转移账本或撤销另一客户的授权。

真实手机号授权、公众号及真机尚未完成本轮现场验收。上面的家属授权流程已在本地模拟身份与真实 PostgreSQL/HTTP 下验证，不能把 FAKE 身份用于实际诊所。

## 当前开关及实际边界

| 能力 | 当前默认 | 已证明的范围 |
|---|---|---|
| 客户、联系人、计划、预约、回访、积分 | 现有诊所权限内可用 | 数据库、HTTP、权限、并发及页面异步场景 |
| 文字草稿 | `loopbase.followup-drafts.mode=local` | 纯本地整理，无模型费用；不是模型返回 |
| 模型整理 | 真实数据禁止策略保留 | 替换端口及本地协议服务测试；没有真实模型调用或隐私准入结论 |
| 微信通知 | `disabled`，部署配置关闭调度 | 无资格、通道关闭、未知结果及人工联系；零真实发送 |
| 真实通知 sender / 可信公众号收件绑定 | 尚未选定及实现所选实际通道 | 先完成 E01，不能把小程序 OpenID 当公众号标识 |
| 服务器部署、真实收件、真机回跳、诊所试点 | 未执行 | 本轮没有使用服务器访问凭证或发布体验版 |

模型的 `provider` 路径不会把原话改标为人工样例来绕过来源政策。未知调用保留预算预留，同操作不二次调用。`mode` 开关不代表真实数据使用已获准。

## 本地验证入口

后端沿用 `scripts/backend-pg-tests.sh` 对专用测试库的门控；本轮实际执行在隔离 Linux、JDK 21（编译目标 17）、PostgreSQL 17.12，未冒充 WSL。

```bash
cd backend
mvn -Dloopbase.postgres.enabled=true test
cd ..
node scripts/small-clinic-page-check.cjs
node scripts/followup-page-check.cjs
node scripts/patient-subject-page-check.cjs
python -m unittest discover -s scripts -p test_backup_guards.py
```

不支持 JVM 动态 attach 的环境需在测试 JVM 启动时预加载仓库现有 Byte Buddy agent；这不是生产参数。页面 harness 不证明微信开发者工具编译、实际版式或真机权限。

## 数据迁移及发布顺序

新增迁移为 V14～V17。旧客户 ID、注册原号、原话、推荐、账本、申请、兑现、预约和计划保留。当前非空联系日期只迁为对应的 `LEGACY_CONTACT` 事项。既有 SELF 授权仅从有效的本人 proof 建立，不从共享电话或预建档案推导。

下一次服务器操作前先核对实际运行提交、数据库版本、容器身份及配置。当前部署模板仍为 PostgreSQL 16、JDK 17；本轮 PostgreSQL 17 的本地结果不能替代目标服务器版本的迁移和恢复验证。不要顺便升级生产数据库大版本。

1. 选维护窗口，停止写入，保存旧发布包、镜像标识和一致备份，确认备份可恢复。
2. 在隔离新库执行升级与回归，核对表、序列、原操作重放、余额、对象授权和通知队列。
3. 后端与小程序按同一候选版本联调。真实通知、调度、模型继续关闭，核验登录和访问边界。
4. 新增无身份客户后，不能假定旧 jar 仍兼容新数据。优先前向修复；需要恢复时单独核对截点后的业务及外部结果，禁止自动覆盖实际库。
5. 恢复库不直接开应用或发送。先核对旧会话、授权、排队通知、未知发送和费用记录，再按明确的维护流程处理会话与运行开关。

## 新目标恢复

`loopbase-backup.py` 仍要求 LoopBase 容器标签、备份完整性、专用新库名，且从不 DROP 或覆盖数据库。另一个容器必须同时明确匹配原备份清单的来源 ID 和当前目标的完整 ID。

```bash
python scripts/loopbase-backup.py restore \
  --container NEW_LOOPBASE_PG \
  --database loopbase_restore_20261130_r1 \
  --backup /var/backups/loopbase/SELECTED_BACKUP.dump \
  --expected-source-container-id SOURCE_ID_FROM_MANIFEST \
  --expected-target-container-id TARGET_ID_FROM_INSPECT
```

备份、私有配置、完整真实 OpenID、token 和手机号不进 Git。备份留存周期、离机副本和实际恢复责任仍需在真实部署时落实。

本地恢复演练可复现：先从已验证的专用测试库导出 `pg_dump --schema-only --no-owner --no-acl` 和 `pg_dump --data-only --table=flyway_schema_history --no-owner --no-acl`，再运行：

```bash
python scripts/small-clinic-recovery-drill.py \
  --pg-bin /PATH/TO/POSTGRESQL/bin \
  --schema /PATH/TO/validated-schema.sql \
  --history /PATH/TO/validated-history.sql \
  --output /PATH/TO/NEW-recovery-report.json
```

它只创建两个新的本地 PostgreSQL 实例与虚构业务，实际执行 dump、建库和 restore；Docker 调用由测试适配器映射。它不验证真实 Docker 引擎、远程服务器、生产备份或应用外发。

本次执行结果：[恢复记录](../../../notes/small-clinic-evidence/recovery-drill.json)。43 张业务表及 Flyway 历史的逐表行数与内容校验和、序列状态均一致；缺少目标身份与已有目标的恢复被拒绝，原库保持不变。全部记录采用人工夹具。

## E01 先补实际事实，再选择真实通道

按既有 [E01/E02 计划](2026-11-10-wp5-3-real-official-account.md) 推进：

| 项目 | 下一次需要的实际证据 | 当前状态 |
|---|---|---|
| A1 服务号能力 | 认证后实际账号类型、权限和主体 | 待核验 |
| A2 模板 | 实际可用模板、字段、类目和事件映射 | 待核验，未假定模板可用 |
| A3 小程序 | 独立 AppID、关联、域名、体验成员及候选版本 | 待核验 |
| A4 收件对象 | 公众号标识与当前身份、实际客户授权的可信绑定 | 待设计并验证所选方式；不从电话、关注或小程序 OpenID 猜测 |
| A5 运行环境 | 实际所需凭证、出口/IP、回调与测试窗口 | 待核验与私密配置 |

E01 冻结所选通道后才实现真实 sender、模板映射和收件关联，并验证领取路径、attempt 账号/通道/对象快照。实发采用指定诊所、参与人、事件白名单与短测试窗口；接口受理、手机收件、点击后对象鉴权分别记录。未知尝试不换人盲重发，历史积压不充当实发样本。

建议在内部演示可用后接触 3～5 家符合条件的诊所，收集最近一次漏跟进、家属联系与预约安排的实际做法；首家试用先观察医生能否独立记录、找回事项和处理冲突。没有现场证据前，不宣称提高复诊率或收入。
