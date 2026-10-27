# WP4.1 独立实现验收

最新状态：**原独立代理定向最终验收已 PASS，唯一 P2 已闭合**，详见末节“定向复核与最终结论”。以下首审失败及当时证据边界按原貌保留，不作为当前未解决状态。

**最终更新（2026-10-27）：本地 Task 最终 PASS，唯一 P2 已定向闭合。** 最终验收提交 `0d6d005dc0cab4ee8730f75cdb5dc717720da549`；详细定向执行、原生证据补核与外部边界见文末“定向复核与最终结论”。以下保留首审记录和当时26组结论，不将首审失败或未执行项改写成当时已经通过。

首审日期：2026-10-27。首审结论：**本地 Task 不 PASS，待修复 1 个 P2**。这不是外部账号或真机阻塞；已经发现可重复的本地事实摘要错误。按交接要求，确认反例后停止测试和扩大审查，将修复权交回作者。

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

## 定向复核与最终结论（2026-10-27）

**最终结论：WP4.1 本地 Task PASS。唯一 P2 已闭合；本次定向复核未发现新的实质问题。** 结论覆盖已批准的统计、联系提醒和只读事实简报本地范围，不表示真实公众号发送、真实微信/真机、WP4.2、生产或试用 GO。

### 本轮基线、独立性与范围

- 仍由首审独立代理 `/root/wp41_implementation_acceptance` 执行，未参与修复。具体模型ID/推理档位仍未向本代理暴露，不补造。
- 首审提交 `c39d487f2cacc6fa48686cfbd22c036cfca2da77`；本次冻结、实际核验 HEAD 均为 `0d6d005dc0cab4ee8730f75cdb5dc717720da549`。开始工作树 clean，根作者已停止写入与测试。
- 读过原报告、本轮 backend diff、作者“独立首审及P2修复交回”节和证据 README。产品修复仅 `briefing.sql` 的 CASE 一行，测试增加四组合；没有改变到期筛选、版本、历史、Point或预约事实。
- 本代理只更新本报告并新增 `notes/wp4-1-evidence/independent/final-*` 四份最小脚本/日志/JSON证据；其余应用与原证据只读，没有 commit、push、部署、改写原生数据库或重启其进程。

### P2 闭合与真实执行计数

修复表达顺序为：当前有明确日期→显示下次联系日期；已有 CONTACT/CONTACT_PROCESS→说明已有联系记录且当前无约定；当前非空备注→说明已有情况备注；其余→尚未记录联系情况。当前备注没有被说成实际已联系，空 REGISTER 也没有一律变成有联系记录。查询仍只读，无回填/补写 CONTACT。

本轮创建新的独立临时副本 `/tmp/loopbase-wp41-independent-final-20261027`，从最终 HEAD 复制 `pom.xml` 和 `src`，将首审原独立反例原样迁入测试类，再执行原反例和作者四组合：

```sh
cd /tmp/loopbase-wp41-independent-final-20261027/backend
mvn -ntp test -Dtest=BriefingIT#independentRegisteredContactDetailsMustNotBeReportedAsUnrecorded+registeredContactDetailsAreReportedWithoutInventingContactHistory -Dloopbase.postgres.enabled=true
```

**独立实际执行：5 项，0 失败、0 错误、0 跳过。** 包含原独立反例1项、备注/日期四组合4项；四组合同时断言来源文案、到期数量、历史只有 REGISTER，以及有日期的处理后原话保留、日期结束、CONTACT_PROCESS表达正确。Maven用授权 `loopbase_test`，原生库不参与写测试。

执行入口与证据：

- [final-check.py](wp4-1-evidence/independent/final-check.py)：独立副本、原反例迁入、定向执行和只读原生核对代码。实际在 Ubuntu-Hermes 运行；为保护已有证据，重复执行前需要另选一个新的临时目录，而不是覆盖原目录。
- [final-focused-tests.log](wp4-1-evidence/independent/final-focused-tests.log)：Maven命令和5项完整原始结果。
- [final-check.log](wp4-1-evidence/independent/final-check.log)：后端及原生证据核对摘要。
- [final-runtime-and-db-proof.json](wp4-1-evidence/independent/final-runtime-and-db-proof.json)：独立编译/运行包、全部页面文件、14表逐表摘要和本轮测试名/计数。

已读作者 red/green 原始输出：旧SQL四组合4项3失败，修后 BriefingIT 31项全通过；`contact-fix-page.log` 116项及额外断言通过。作者数据与本代理独立5项分开记录，不相加成“修后全套849/850”。首轮独立49项、Page116及调用页/T7/T10保留为首轮证据；本轮SQL文本判定未更动这些调用链，故未重复执行。

### 原生链路与持久事实的独立补核

本代理没有再次点按全流程或重启，而是亲看31–34实际截图并沿原始session条目和当前文件/数据库核对：

1. **截图与记录**：31清楚显示同一客户的约定日期与“尚未记录联系情况”矛盾；32已显示“下次联系 2026-10-27”；33保留原话“客户约定当天晚饭后再联系”与日期；34只显示接待登记及原表单。session记录中的客户为 `id=4`、`contactVersion="1"`，历史只有 REGISTER，与下述当前库一致。
2. **运行包**：从当前 HEAD 在独立临时副本重新编译。运行PID `111241` 的命令行指向本轮专用Jar与properties；Jar内5个关键class及 `briefing.sql`、V11共7个条目，逐字等于本代理独立编译结果，也等于仓库当前编译结果。Jar整体SHA256、PID与当前作者 `runtime-proof.json` 一致。
3. **UI副本**：仓库 miniapp 的72个 `.js/.json/.wxml/.wxss` 文件（除环境专用 `config.js`）逐字等于当前原生工程副本，重新计算的哈希集合与作者proof一致。另单独检查 `config.js`：共享storage键一致，仅隔离本轮18941地址、fake身份/授权及固定模拟材料配置不同，不能把该文件说成逐字相同或真实微信配置。
4. **数据库**：仅对 `loopbase_wp41_20261027` 开启一次 `REPEATABLE READ READ ONLY` 事务，确认 `transaction_read_only=on`、V11和33业务表。14张业务事实表在单个只读快照中读取；逐表内容同时等于保存的 snapshot-before 和 snapshot-after，两份快照文件字节也相等。JSON证据保存逐表行数与SHA256，没有修改数据。
5. **P2相关事实**：当前客户4的原话、2026-10-27日期、版本1仍在；该客户恰好一条 REGISTER 历史，无额外CONTACT。证明修复是显示口径变化，不是靠补业务事实消除原反例。

这补齐了首审 D01/D02 中尚未独立重算的运行包、UI副本及14表证据；不把作者的全部tap/input、身份切换或重启动作改称本代理独立实操。

### 对26组结论的最终增量与交回

- H06、U01：首审由唯一P2造成的“不通过”现改为**已定向闭合/通过**；其余状态/版本/只读交互证据沿首审记录。
- D01、D02：补充上述独立运行字节、UI副本、当前只读DB和31–34截图核验。全旅程动作仍采用作者官方工具实操证据。
- H01–H05、H07–H12、C01–C04、U02–U06、R01：沿首审逐项结论和已记录证据，没有新增阻塞、没有重开全仓/全套检查；R01另增加本轮独立5项定向通过。
- E01：外部边界不变。真实服务号尚未认证/模板未就绪，真实发送不验收；保存和fake不等于送达。320、真机、真实手机号授权/模板认可、真实模型与WP4.2、部署/生产GO均仍未验收。

收尾 HEAD 仍为 `0d6d005dc0cab4ee8730f75cdb5dc717720da549`。工作树仅本报告修改和四份 `independent/final-*` 新文件；未发现残留Maven/Surefire进程。**本代理现已停止写入和测试，写入权交回根作者/归档者。**
