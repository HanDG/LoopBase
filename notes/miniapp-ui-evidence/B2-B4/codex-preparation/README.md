# B2–B4 Codex 准备记录

2026-11-03。仅准备，未做 DSH 整轮 UI、最终验收、B5 或 push。详见[正式执行单](../../../../docs/2026-11-03-b2-b4-dsh-execution.md)。

## 版本与运行环境

起始 main/HEAD 及本地 origin/main 均 `0f53be96cd167206ee154c3afd21c1d6b56529fb`，工作区干净；基线 `d82d4a4`。两份全新工程的路径：

- baseline `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b234-baseline-9uwjzxti`；
- final `C:/Users/HanDianGuang/AppData/Local/Temp/loopbase-b234-final-59bp9h5l`。

manifest 所记 Windows 短路径与上述路径为同一实际目录。初次 Windows `git archive` 受自动行尾转换影响，不能作为 Git 原字节证据；DSH 使用前已通过 WSL `git ls-tree` 与 `git cat-file --batch` 按提交读取 blob，重写两个已指定副本的非覆盖源文件并逐项重算。每份80文件中78项非覆盖文件的 runtime SHA-256 与各自 Git blob SHA-256 全部一致；仅 `miniapp/config.js`、`project.config.json` 保留本地覆盖，各文件 sourceSha256/runtimeSha256 与快照见 manifest。两版 `miniapp/app.wxss` 的原 blob SHA-256 均为 `7c1a97f5ebcf9bd364c74c3e5bb72ea300d0e034873564de01e592045f2490e5`。config 中会话 key 分开；同一后端数据和部分按身份作用域的待核对 storage，禁止同时操作在途事务；逐项恢复后再切工程。

WSL `172.19.154.252:18981` 原专用 Java FAKE，运行 Jar `/tmp/loopbase-b1-joint-20261103-ng292v6n/app.jar` SHA256 `21baf7964fa78927dcb176c37be7da1fb0475086563eed61d06ee3fe1ff27ec1`；原 PID 47869 的命令/JAR/监听先核对。为增加一个人工会员授权映射，对该进程专用配置追加单条人工映射并仅重载此进程，新 PID 51997；原配置私有备份保存在同一临时运行目录，未归档或输出。重载前读取允许公开的安全字段：local、wechat=fake、notifications=disabled、scheduled=false、member.fake=true、phone-authorization=false、ai=disabled（缺省 disabled）。重载后监听正常，FAKE 登录与业务读取实测成功；执行前应再核对以防环境漂移。未读/归档密钥、令牌或数据库连接配置。数据库沿用 `loopbase_entry_20261031_v2`，未清库或改原始台账。

## 人工样本及 API 设置

- 通过 owner 的正常 `POST /api/clinic/patients` 新增 patient10 / identity11，名称 B234兑换人工样本，号码 `13800009741`，无推荐关系；正常 `point-adjustments` ADD 100，operation60 / entry58，读回余额100。没有申请。此为样本设置，不是 GUI 成功证据。
- 追加本地 FAKE 材料 `b234-flow-login` / `b234-flow-phone`、openid `entry-b234-flow`，通过正常 `/api/member/authorize` 关联，状态 AUTHORIZED；随后一次重复授权得到401（一次性材料，未重复成功），通过 `dev:openid:entry-b234-flow` 正常重新登录、`/api/member/enter-clinic` 返回 ENTERED，`/api/member/me` 读回 patient10 和甲诊所。后续选择该材料点**重新登录核对**，不能重复用一次性授权。无真实手机号授权。
- 正常 API 建立独立三人推荐链：客户13（identity15，`13800009748`，长姓名含 Point、备注两行、联系日期2026-11-04）→ 直接推荐人12（identity14，`13800009747`）→ 间接推荐人11（identity13，`13800009746`）。创建后 `reward-context` 核验关系；正常 API 种子奖励 operation61，entry59 向12加3、entry60 向11加2，读回余额客户13=0、12=3、11=2。新增奖励及关联调整留给 DSH 在该链 GUI 实操；不重跑本次设置。创建前后只读确认 patient1=123456789012345678、patient4=85、patient10=100。
- patient10 本轮写入仅兑换：初始100、申请60、兑现20后余额80余量40、取消余量后余额80且结束；若把兑现20更正为15则余额85、申请不重开。其他资料、积分及计划预约写入由独立链承担；patient10 已有计划只读。
- owner 正常邀请 `13800009742`，新 openid `entry-b234-staff` 以声明号码 FAKE 绑定；甲 FRONTDESK role14。owner 在乙诊所正常邀请同号，再次登录读取租户列表，甲/乙均 FRONTDESK，乙 role15。可仅撤甲 role14，恢复方法见执行单。此设置不证明 GUI 邀请/撤权；老板、旧牙医和平台账号未撤权换号。预留邀请、换号、无绑定号码分别为 `13800009743`、`13800009744`、`13800009745`，尚未写入，操作前查冲突。无绑定 openid `entry-b234-unbound` 未建立账号。
- 正常 API 创建公共模板1、patient10 的个人计划1和2，各3步骤；计划1按正常接口确认首步骤于2026-11-03完成，现 version2、当前步骤2；尚无预约，patient10计划只读；预约写入用独立链客户13，未预约不冒称已覆盖。本人入口可读取该客户计划；这些都是样本设置，不是 UI 证明。
- 只读正常 API 核验 patient4 余额85、patient1余额 `123456789012345678`。patient4 原申请1已结束（历史20兑现、40取消），后额外奖励5；不再把 patient1 或 patient4 当当前100/60活动样本。旧申请状态依据[原历史记录](../../T-POINT-B1/codex-completion-evidence/README.md)，本次余额有实时只读核验；随后正常读取 exchange-context：patient4 和 patient10 的 activeRequest 均为 null；现场仍应再读。

## 技术证据

root 的 WSL Ubuntu-Hermes 原生 LF 临时工作树 `0f53be9`，Node v22.22.2；取回完整原始 [results.json](technical-intake/results.json) 与 [logs](technical-intake/logs)。12组检查退出0：结构、24变异（全部检出，源码恢复）、booked伴随、13脚本（含148组件）、R2、B1结构、旧标题、points、notices、plans、briefing、profile。旧 booked-label 脚本硬编码旧类锚点退出1为预期；伴随检查按相同表达式比较基线及当前退出0。旧 exchange/id 失败按[既有基线说明](../../T-POINT/technical-gate/README.md)保留，不称全脚本通过。归档前只读核验原 source HEAD 与 clean；未重跑整套或后端484/997。技术检查不证明视觉或真机。

## 完成边界

场景表定向校准保留编号；两个覆盖版本和人工样本供 DSH 按单现场验证。须分别记录 B2、B3、B4 覆盖及未覆盖，DSH 不代签最终 PASS。真实微信、手机号授权、真实 LLM、真机、上传和部署均未执行；不改变原人工数据/账号。原截图和历史 SHA 未覆盖。

## root 交接复核

准备执行者为 `/root/b234_dsh_preparation`，Codex / gpt-6.1-terra / high；执行者两次定向补齐后已停写。root在WSL只读复核160项Git原blob及运行哈希、156项非覆盖原字节、21项既有准备证据SHA、619个本地链接全部通过；前后storage不同且真实手机号能力关闭。新增局部.gitattributes仅保护本证据目录字节和原日志，不改变产品目录或旧证据。归档SHA包含此属性文件后为22项。

已明确执行依赖：patient10只做兑换写链；资料、联系、推荐纠正、奖励和调整使用13→12→11独立链，先奖励/原奖往返后纠正。本人申请60后才进入部分兑现/取消/更正及简报原申请查看；不把样本设置或技术检查当UI PASS。DSH下一步按正式单实操，结束停写再交新的非作者最终复核。
