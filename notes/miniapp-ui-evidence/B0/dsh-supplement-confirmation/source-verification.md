# B0 补充 UI 确认：源码/副本来源核验

2026-11-02，DSH 执行。仅读校验与渲染观察，不改产品、不跑后端测试、不 commit。

## 1. 被核验对象

| 角色 | manifest commit | 本地运行副本 |
|---|---|---|
| baseline | `ab330676f75064d43db2bafdf578603d8fd8872c` | `C:\Users\HanDianGuang\AppData\Local\Temp\loopbase-b0-supplement-baseline-h01f29x8` |
| final | `3ac817305e7b583d1304128efe256376d6296ec0` | `C:\Users\HanDianGuang\AppData\Local\Temp\loopbase-b0-supplement-final-s0teexcn` |

manifest：`notes/miniapp-ui-evidence/B0/supplement-evidence/comparison-manifest.json`（baseline 79 项、final 80 项）。

## 2. 运行副本 vs manifest.runtimeSha256

- baseline：79/79 检查，缺失 0，**哈希不符 0**。
- final：80/80 检查，缺失 0，**哈希不符 0**。

## 3. 允许的本地覆盖

| 角色 | override 文件 | 说明 |
|---|---|---|
| baseline | `miniapp/config.js`、`project.config.json` | 指向 18981 Java FAKE、模拟身份、关闭本地域名校验 |
| final | `miniapp/config.js`、`project.config.json` | 同上 |

除上述 2 项外，**没有**其他文件出现 source≠runtime；即其余 77/78 项运行副本与 manifest 记录的源码哈希逐一相等。

`config.js` 实测内容：`baseUrl=http://172.19.154.252:18981`、`fakeIdentity=true`、`fakeMemberAuthorization=true`、`simIdentities=[entry-owner, entry-dentist]`、`memberFixtures=[人工客户甲]`，两版本一致。

## 4. 与声明提交的对应关系

- 两个 commit 均存在：
  - `ab33067` = `docs: define Copilot DSH Codex UI delivery handoff`
  - `3ac8173` = `fix(miniapp): replace dead [disabled] attribute selector with class toggle (B0)`
- 抽样 blobs（`git cat-file blob <commit>:<path>` 原字节 SHA-256）与 manifest.sourceSha256 一致：
  - baseline `miniapp/pages/workbench/workbench.wxml`：MATCH
  - final `miniapp/pages/workbench/workbench.wxml`：MATCH
  - final `miniapp/app.wxss`：MATCH
  - final `miniapp/pages/appointments/appointments.wxml`：MATCH
  - baseline `miniapp/pages/appointments/appointments.wxml`：MATCH
- 结构差异符合 B0：final 比 baseline 多 `miniapp/app.wxss`（80 vs 79）。

## 5. 方法说明（避免误读）

第一次用 `git archive` 解包后逐文件比对，出现 79/79、80/80 全量不一致；排查为归档/解包在 Windows 上对文本做了换行转换，导致 SHA-256 变化，并非副本被改。随后改用二进制安全的 `git cat-file blob` 直接计算原字节哈希，抽样全部 MATCH；运行副本本身的哈希校验（第 2 节）不受该问题影响。

## 6. 结论

**两份临时副本与 manifest 及声明提交一一对应；唯一差异是允许的 2 个本地覆盖文件。** 未发现越权覆盖或来源不明文件。
