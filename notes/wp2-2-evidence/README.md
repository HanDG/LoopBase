# WP2.2 实施与作者验证证据

日期：2026-10-23。起点 `a0ddc80fc391e2d960e0850b6051343f57ef9850`。依据[已通过子计划v0.3](../../docs/superpowers/plans/2026-10-22-dental-member-access.md)。根Codex为唯一实现者，非产品经理、非独立验收者；执行模型沿当前会话配置，工具未提供具体模型ID，不补造。**作者实现、本地测试和官方DevTools实操已完成，提交后交未参与实现的独立代理；本节不自授独立PASS。**

后续状态：Astra/xhigh及Sol/high首轮独立复审发现一项U05/P2，原30组合未覆盖同token重开旧手机号事件。已补修复、先红后绿的12种回归、全套页面回归及[当前源码原生补证](native/phone-fix/README.md)；本页原日志/42文件清单及s10是作者首版固定证据，当前两文件清单另在补证目录。最终独立结论以[验收报告](../2026-10-23-wp2-2-independent-acceptance.md)后续条目为准，不把首轮绿色日志当U05完整通过。

最终：固定修复提交`8b19df002b5fd1a0d88a6e8c532345df9149fd83`已获非作者Astra/xhigh **本地Task PASS**，第二路Sol/high **定向PASS**，P2关闭。独立页面正例及旧实现/移除新守卫负例已归档；本地通过不含E01/真实微信/真机/生产，计划与dashboard仍交对应负责人另行同步。

## 交付范围

- 两阶段客户入口：服务端scene→可信双材料授权→普通MINIAPP PLATFORM→复用资料/仅补姓名→原子MEMBER TENANT轮换→六字段本人身份回显。
- V6新增授权依据、操作引用、本人资料关联及session依据字段；旧V1–V5不改。旧无依据MEMBER失败关闭；每次本人读取/续期检查当前依据、凭证、号码、角色、诊所及关联。
- 当前号更改、解绑、合并在原事务使依据失效；有客户资料仍拒绝合并。老板停止只撤目标诊所MEMBER，不撤员工角色；明确恢复建历史最大版本+1，旧会话不复活。
- 最小原生客户页、独立“我的诊所”、老板客户资料的“本人访问”tab、本人登记来源。员工工作台直接拒绝MEMBER。
- 默认关闭模拟授权；只有显式fake模式及受控双材料夹具可用。真实适配器未接通时503 `authorization_unavailable`，不退回声明手机号。

没有实现WP3.2完整客户首页/Point查询、兑换、预约、通知或CRM。现有Point仅作为访问管理不破坏旧账的测试基线。

## 实际测试

| 证据 | 实际结果 |
|---|---|
| [backend-current.log](backend-current.log)，WSL `bash scripts/backend-pg-tests.sh` | **360 tests，0 failures/errors/skips；19个具体IT逐类门禁通过**。MemberAccessIT 56、MemberConcurrencyIT 57、LocalMemberPhoneAuthorizationTest 3；其余既有244项回归。含架构墙、白名单、迁移、身份/角色/租户、客户与Point |
| [pages-current.log](pages-current.log)，`bash notes/wp2-2-evidence/run-pages.sh` | 新客户Page、老板访问管理/工作台、原客户/Point、T7/T10实际handler自检全部通过。含30种已在途阶段×边界交错、同token迟到401、未知提交原客户归属、管理员恢复分支 |
| [negative-controls.sh](negative-controls.sh) | 旧enable锁序实际出现tenant行锁NOWAIT冲突；恢复源码后通过，SHA256 `d94ca9bf06d41101113747c0cef254341ecc7df7978e037d4c8119f28a0fc7f6`完全还原。见[负例](enable-old-order-negative.log)/[正例](enable-restored-positive.log) |
| Page流程守卫负例 | 移除正式Page `_owns`判定后断言失败，见[当前负例](member-current-unsafe-negative.log)。不是只对照静态文本 |
| 先失败后实现 | [入口](first-boundary-red.log)、[授权](authorize-red.log)、[进入](enter-red.log)、[换号](phone-red.log)、[不可用提示](unavailable-ui-red.log)、[MEMBER工作台](member-workbench-red.log)保留失败；对应正例均进入当前回归 |
| [官方DevTools记录](native/README.md) | 正常原生点击/输入、受控平台确认、真实隔离后端HTTP、双客户端撤权、重启持久化及当前42文件哈希；与Node证据分层 |

HTTP/DB用例在Ubuntu-Hermes原生JDK17、Node22.22.2执行，专用loopbase-pg/55432的`loopbase_test`；没有Windows Maven替代。并发用例使用Held事务、Latch和`pg_blocking_pids`确认等待；轮询仅等权威条件，不以固定sleep冒充交错。自然过期用例等待数据库真实时钟越过到期点；native六秒延迟只用于观察真实保存中的重复点击，已移除。

中间[354项](backend-full.log)、[360项首次](backend-full-final.log)、[116项定向](member-extended.log)保留原次结果；最终以后续`backend-current.log`为准，不相加。

## 计划组别追踪

本表是已执行路径到计划组的索引，参数化JUnit次数、平台工具调用数均不等于计划组数；不宣称穷尽所有输入排列。主断言见[MemberAccessIT](../../backend/src/test/java/com/loopbase/channel/member/MemberAccessIT.java)、[MemberConcurrencyIT](../../backend/src/test/java/com/loopbase/channel/member/MemberConcurrencyIT.java)。

| 组 | 实际路径/证据 |
|---|---|
| H01–H03 | 精确免会话白名单、会话kind/channel/restricted矩阵、客户端伪证字段、scene/停诊拒绝、旧声明号无依据；受控材料错配/重复/错应用/default/real关闭及端口失败 |
| H04 | 升级V6、空库clean→migrate重放、19表inventory、授权/客户复合关联FK反例、MEMBER写CONTACT拒绝 |
| H05–H07 | 预建资料阶段1不关联/不改姓名、不消费PENDING员工邀请；绑定冲突与当前号不一致拒绝；管理员授权仍普通PLATFORM，商户不含MEMBER |
| H08–H09 | 完成同ID不重新交换/不重取token，换载荷409，消费材料不能重放；四处authorize故障回滚；首次绑定告警在提交后且失败不回滚 |
| H10–H13 | 复用姓名/员工重叠身份、NAME_REQUIRED及同op补姓名、七处enter故障全回滚；源撤销后401，普通/管理员重新登录恢复分支及多次进入不重复资料 |
| H14–H17 | 固定六字段本人DTO、第三方参数不能改本人、staff/history/Point拒读；无依据旧会话拒绝；依据/关联/凭证/当前号/角色/诊所各维度失效及renew零延长；clinic元数据和merchant分离 |
| H18–H19 | MEMBER合法换号自失效不回滚、A→B→A不复活；解绑及无资料合并的依据失效与审计故障回滚；已有资料合并保护回归 |
| H20–H23 | 老板原因必填、规范化重放/冲突、目标MEMBER撤销而FRONTDESK不变、max+1恢复及旧token不复活；tenant启用更新/审计各自故障回滚；真实MEMBER/OWNER来源、时间及内部历史权限 |
| C01 | 两次provider返回同验证结果仍一DB提交；真实同enter操作等待、两平台并发一资料；fake端口并发调用2/成功消费1单列，不把provider调用冒充提交 |
| C02 | provider在无事务区、授权与enable两序、管理员兼客户；旧enable反向边有效负例及恢复正例 |
| C03 | 两独立平台会话及工作人员建档/本人进入两序，一资料一REGISTER且保留实际创建人 |
| C04–C05 | enter与换号/解绑/依据失效/停止/停诊/退出两序，源自然过期排队后零写入；已提交后恢复与旧源重放分层 |
| C06–C07 | MEMBER读取/renew与停止、解绑、换号、停诊、退出两序；老板管理与转让/停诊/退出两序及自然过期后零保存；明确恢复顺序另由HTTP/双客户端验证 |
| C08 | 合并与本人建档两序，operator=keep且ID顺序高低变化，有资料拒合并/合并先则旧资格不迁移 |
| C09 | 本人read/renew与生命周期两序；管理员本人兼客户的enable审计两序，不接受死锁选败者作为正确结果 |
| U01–U08 | 两个正式Page harness及workbench反例；原T7/T10已排timer/retry回归。本次新页面没有新增timer |
| D01–D06 | [原生操作分步记录](native/README.md)，其中真实断回包仅以HTTP/Node覆盖，不伪称native断网实测；390px模拟器及到底，非真机 |
| R01 | 当前全量360/19类门禁及全部Page/T7/T10回归 |
| E01 | **外部未执行**：真实手机号能力、实际应用归属/材料配对策略、账号能力、真实同意/取消/重登/失效及真机。真实provider保持不可用，不以fake验收替代 |

## 实操发现与修复

1. 客户MEMBER直接打开旧工作台会出现接待入口。后端客户/Point权限本来拒绝，但前端入口语义不合要求。正式Page反例先失败，再使工作台只接受OWNER/FRONTDESK，清空员工上下文；T7/T10、原客户/Point回归和native重新进入该路均通过。
2. 未接通授权服务原先走通用未知结果提示。补明确`authorization_unavailable`及“手机号授权暂不可用”，默认/real模式失败关闭不变；unit、Page及官方受控503视图通过。

独立验收结论另落盘，作者不把本文作为独立批准。用户最终真实账号/真机及生产状态保持未放行；未推送远端。
