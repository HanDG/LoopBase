# WP4.1 独立实现验收

日期：2026-10-27。结论：**本地 Task 不 PASS，待修复 1 个 P2**。这不是外部账号或真机阻塞；已经发现可重复的本地事实摘要错误。按交接要求，确认反例后停止测试和扩大审查，将修复权交回作者。

## 身份、基线和权限

- 验收者：全新子 Agent `/root/wp41_implementation_acceptance`，工具 Codex；未参与本次计划、实现或修复，也不是产品经理。具体模型 ID 与推理档位没有向本代理暴露，故不补造 Astra/档位标识。
- 固定 base：`2a8df3891505e48dc2e48b0a6c00e3f410e7c17e`；待验 HEAD：`c39d487f2cacc6fa48686cfbd22c036cfca2da77`。实际 `git rev-parse HEAD` 一致，二者间仅本次实施提交。
- 已读 `AGENTS.md`、协作规划、WP4.1 v0.2、方向反馈 §0、业务需求 §3/7/9、业务设计 §3、补充契约 §3.1。以已审正文 `f5a865b6f6c125e522aec2416a116237949af575` 的口径为准，未采用方向反馈中被否定的简化建议。
- 开始 `git status --short` 为空；测试完成后、写本报告前仍为空。结束仅新增本报告，应用、测试、既有日志/截图未改，HEAD 未变；未 commit、push、部署。
- 唯一仓库写入是本报告。独立测试源码/日志位于 WSL `/tmp/loopbase-wp41-independent-20261027`；后端使用授权的 `localhost:55432/loopbase_test`，未触碰原生验收数据库/进程、其他项目或前轮原生资源。

## P2：登记时已保存的联系情况被简报说成“尚未记录”

**定位**：`backend/src/main/resources/briefing.sql:14`、`:47`。

`contacts` CTE 只认可 `CONTACT`、`CONTACT_PROCESS` 历史，生成 `contactText` 时先判断是否命中该 CTE，再判断当前 `contact_date`。但现有登记入口会把备注和联系日期保存到客户行，并以 `REGISTER` 保存完整表单/结果（`PatientService.java:142–145`）。因此，刚登记时已经记录的联系情况会被排除。

**实际反例，真实 HTTP + PostgreSQL，非代码推断**：

1. 老板通过 `POST /api/clinic/patients` 登记客户，填写 `note="客户约定当天晚饭后再联系"`、`contactDate="2026-10-27"`，请求成功。
2. `GET /api/clinic/patients/{id}` 确认上述原话确已保存；`GET /api/clinic/briefing` 返回同一客户与原约定日。
3. 同一 DTO 却返回以下矛盾字段：

```json
{"id":"1","name":"登记时已填写联系情况","contactDate":"2026-10-27","contactText":"尚未记录联系情况","contactVersion":"1"}
```

独立测试 `BriefingIT#independentRegisteredContactDetailsMustNotBeReportedAsUnrecorded` 在当前 HEAD 的临时副本运行：**1 项、1 失败、0 错误、0 跳过**。失败断言：`expected: not equal but was: <尚未记录联系情况>`。同一测试先断言详情中的原话和简报中的日期准确，排除了“其实未保存”的解释。

**实际影响**：到期联系卡片显示“约定联系：日期”和“尚未记录联系情况”两句矛盾内容。相同 `contactText` 也被统计/来源页和首页关注区直接消费（`miniapp/pages/briefing/briefing.wxml:24–25`、`miniapp/pages/workbench/workbench.wxml:37`），有推荐人的登记记录同样会得到错误的关注依据。不是文字偏好问题，而是把已经存在的联系记录说成不存在；不涉及 Point、约定状态或历史被改写。

**依据**：WP4.1 §2 要求关注依据带出已有联系情况、缺少记录时才说尚未记录；业务需求 §3.1、§7 和业务设计 §3.1 要求按已有记录表达，不补造或误报事实。登记入口中的联系备注/明确约定不能因为保存动作为 REGISTER 而被否认。

**最小修复方向**：在这一条汇总 SQL 内按当前明确日期、已存联系备注/包含联系字段的登记依据判断“已有记录”；当前日期应优先显示。保留 CONTACT/CONTACT_PROCESS 历史的原有含义；不能把没有备注/日期的空 REGISTER 一律当成已有联系，更不能为统计回填 CONTACT 或“已联系”事实。补最小回归：登记有备注、有日期、两者都有、两者均无，以及处理后保留原话的表达。修复后定向跑相关 HTTP/SQL/Page 断言，无需因为这一处文本判定重跑整套 845 项。

### 可复跑的独立反例

临时副本 `backend/src/test/java/com/loopbase/channel/clinic/BriefingIT.java` 仅增加以下测试；应用源码保持 HEAD 原样：

```java
@Test void independentRegisteredContactDetailsMustNotBeReportedAsUnrecorded() {
    String today=get("briefing",owner).path("today").asText();
    var created=ok(HttpMethod.POST,"patients",owner,form(
        "operationId",op(),"name","登记时已填写联系情况","phone","13800004177",
        "note","客户约定当天晚饭后再联系","contactDate",today));
    var due=get("briefing",owner).path("contacts").get(0);
    assertEquals(created.path("id").asText(),due.path("id").asText());
    assertEquals("客户约定当天晚饭后再联系",
        get("patients/"+created.path("id").asText(),owner).path("note").asText());
    assertEquals(today,due.path("contactDate").asText());
    assertNotEquals("尚未记录联系情况",due.path("contactText").asText());
}
```

```sh
cd /tmp/loopbase-wp41-independent-20261027/backend
mvn test -Dtest=BriefingIT#independentRegisteredContactDetailsMustNotBeReportedAsUnrecorded -Dloopbase.postgres.enabled=true
```

原始失败日志：`/tmp/loopbase-wp41-independent-20261027/registered-contact-counterexample.log`。报告保留了完整最小反例和实际 DTO，临时目录不是唯一依据。

## 26 组核对结论

以下“通过”是该组已审范围内的代码/证据结论，不表示独立重演了该行所有组合；独立执行与作者证据明确分列。整体 Task 仍因上述 P2 不 PASS。

| 组 | 本次结论与核对基础 |
|---|---|
| H01 | 已审范围通过：控制器 query 白名单/重复参数、规范来源 ID、404、no-store；独立重跑 strictQueriesAndReadOnlyPermissionsDoNotCreateFacts 等。未新增独立平台/受限身份全矩阵。 |
| H02 | 已审范围通过：CTE 当前图按不同 child 去重、仅两层；独立重跑 correctedGraph，静态确认没有修改旧 Point；原生旧奖励不变引用作者证据。 |
| H03 | 已审范围通过：边使用末端 C.referral_date，NULL 只计累计；独立重跑期间边界、补日期/跨租户用例。 |
| H04 | 已审范围通过：账项、当前兑现、余额、申请独立聚合，无 JOIN 放大；独立重跑分类、超过 bigint、低余额保原余量测试。 |
| H05 | 已审范围通过：当前预约与当日变化分离、BOOKED 不按时间自动结束；独立重跑 todayShowsCurrentBookings；多计划沿作者完整回归。 |
| H06 | **不通过：状态/版本测试通过，但登记已有联系信息被表示成未记录，见 P2。** |
| H07 | 已审范围通过：独立重跑 contactProcessing、oldSavedContact、committedRegisterReferralAndAccessRecovery；旧已保存原载荷回放、缺版本新写拒绝。 |
| H08 | 已审范围通过：独立重跑四组合；代码按服务端权限省略 points/requests/数量，统计 DTO 不含 Point；原 Point API 保持旧权限。 |
| H09 | 已审范围通过：独立重跑 setting version/replay；旧 Point 更新只自己的列，新设置独立版本/审计。 |
| H10 | 已审范围通过：独立重跑统计 50+2、事实指纹/范围冲突、大 ID；来源绑定 actor/tenant/role/筛选/层级/root。未新增独立 51+ 历史原生实操。 |
| H11 | 已审范围通过：独立重跑 V10→V11 保留 date/note/Point 开关、V11/33 表和迁移幂等；完整空库墙证据来自作者。 |
| H12 | 已审范围通过：独立重跑审计失败回滚、最终 source 失效；读聚合无写通知/历史；读锁不取 grant，写锁与最终 source 顺序可追溯。 |
| C01 | 已审范围通过：独立重跑 processAndNewContact 两序，真实 source 锁屏障，旧版本 409，新约定不被旧处理清掉。 |
| C02 | 代码/作者证据支持：两个设置与读均用 tenant 协议序列化，独立复跑四组合与列隔离；没有新增独立双事务关闭开关屏障。 |
| C03 | 已审范围通过：独立重跑 9 个实际 source 等锁后的 EXPIRE/LOGOUT/REVOKE 状态变化案例；确认最终查询用 clock_timestamp。角色转让与真实身份 API 交错沿旧身份回归，本次未重新穷尽。 |
| C04 | 已审范围通过：独立重跑并发 Point 聚合一致性，集合 SQL 共享单次 MVCC；读过作者去版本/去所有权负对照及原始失败，未重新运行两项负对照。 |
| U01 | **不通过：卡片/Tab/只读入口存在，P2 使当前联系及关注依据不真实。** |
| U02 | 已审范围通过：独立 Page 验证版本字符串、取消、409 保输入、显式核对新版本；原生409截图确有草稿与核对按钮。 |
| U03 | 已审范围通过：独立 Page 复跑 network/500/本地清理失败、成功后只读重试、旧共享key核对/隔离/双key/存储失败；逐读恢复接口和规范路径构造，NOT_FOUND 不构成重发授权。 |
| U04 | 已审范围通过：独立复跑 116 项中所有权相关组合及调用页/T7/T10；复核 verifiedToken、capturedToken、同token代次、隐藏/取消/权限失败。未对所有事件排列重新编写第二套 harness。 |
| U05 | 已审范围通过：真实 HTTP 大 ID 导出与 Page 字符串/来源路由；简报来源返回保存 tab/筛选/scroll；未额外原生重演返回栈。 |
| U06 | 作者390原生截图抽查通过，未给320/真机结论。实际看过01首页、09牙医非Point、17联系冲突截图；大标题、分区、状态及主要按钮可见。 |
| D01 | 官方session原始调用链和截图可追溯；本次读过session首尾、工具包装、runtime-proof结构，并抽查01/09。没有独立重演全部tap/input或重新计算运行包/副本全部哈希；本轮发现P2后停止扩大检查。 |
| D02 | 作者原生证据可追溯；抽查17真实冲突及最终30截图的session条目。14表重启相等、当前Jar/UI哈希为作者证明，本次未自行重新计算；不能写成本代理已经再次重启/回读。 |
| R01 | 独立49项后端、116 Page组合、6个member-read调用页及T7/T10均通过。作者最终845/25 IT类/33报告集记录为中断后补齐，不冒称本代理完整执行；没有重复整套。 |
| E01 | 边界通过：真实公众号、真机/320、真实手机号授权/模板认可、模型/WP4.2与生产GO均未纳入本地通过结论，不将其变成本次P2的阻塞理由。 |

## 实际执行和证据边界

执行环境：Ubuntu-Hermes，Java `17.0.20.1`、Node `v22.22.2`。启动前与收尾均未发现其他 Maven/Surefire 进程。测试期间根作者已停写停测；本轮没有运行任何原生环境启动/停止脚本。

1. 复制 `backend/pom.xml`、`backend/src` 到独立 `/tmp` 根，并预建各历史测试需要的 `notes/wp*-evidence` 输出目录。运行：

   ```sh
   cd /tmp/loopbase-wp41-independent-20261027/backend
   mvn test -Dtest=BriefingIT,ClinicPatientIT -Dloopbase.postgres.enabled=true
   ```

   结果：**49 项，0 失败/错误/跳过**（BriefingIT 27、ClinicPatientIT 22），日志 `focused-tests.log`。此时临时测试源码尚未添加独立反例。

2. 仓库只读运行 `node notes/wp4-1-evidence/page-check.cjs`；再将 `page-regressions.sh` 的 CRLF 仅在 `/tmp` 副本规范化并运行。结果：**116 项组合及其额外断言通过**；member-home/member-points/exchanges/notices/appointments/visit-plans、T7/T10回归通过。日志在临时根 `page-check.log`、`page-regressions.log`，没有覆盖仓库日志。

3. 增加并执行上述单个独立 HTTP 反例，**1 项失败**。失败后未修应用、未改既有测试/证据、未继续新一轮测试。

4. 固定 diff 的应用源码、miniapp、计划范围 `git diff --check` 通过；全 diff 检查提示若干原始 Maven 日志尾空白，属于保留原始输出，不作为业务缺陷、不清理日志。

作者 `backend-final-report-index.json` 声明 845 项、25 IT 类、33 报告；本次对照过两段原始日志中 BriefingIT=27、ClinicPatientIT=22 及续跑完成标识。未把较早837/前轮818计成本次独立结果，也未重新计算全部报告集或逐张审完所有截图。

## 外部未就绪与交回

- 真实服务号未认证/模板未就绪，真实公众号发送不验收；保存事实和 fake 返回不等于真实送达。
- 390为作者已实测原生逻辑宽度；320、真机和真实手机号授权未测，仍单列后续边界，不新增本地阻塞。
- WP4.2 智能整理、真实模型、模板临床认可、部署/生产GO均不在本次实现验收。

**已停止应用/测试写入与测试执行；仅新增本报告，未提交。根作者可在接回写入权后修复 P2。** 修复后先定向闭合该反例；尚未独立重算的原生哈希/持久事实证据可由后续复核补核，不能把本报告直接改为全项 PASS。
