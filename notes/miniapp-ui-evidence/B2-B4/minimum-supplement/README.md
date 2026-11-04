# B2–B4 最小补证（本地限定PASS）

最新门禁：2026-11-04，新非作者复核者 `/root/b234_final_acceptance`（Codex / gpt-6-astra / high）确认 **B2、B3、B4均PASS，限定本地FAKE UI**。以下执行报告保留Terra交回时的边界；作者不自签，独立结论及定向补证闭环见本页末。真实能力、真机、部署及B5继续暂停。

2026-11-04，执行者 Codex/Terra；起始 HEAD `716f3e9`，工作树干净。仅本目录新增证据；不签批次 PASS、不提交或推送。本轮 320 CSS 模拟器、SDK 3.17.6，运行副本取自 `../final-acceptance/runtime-path.txt`；该副本的来源与 80 文件校验以 `../final-acceptance/runtime-manifest.json` 为准。本次未重算冻结副本全量哈希。所有 `patch-*` 是临时展示参数，不是服务端事实；以原始 JSON 的内层 success、实际 data 为准。

| 原编号 | 本轮证据与范围 |
|---|---|
| B2-10–15, W-02/03 | `b2-redemption-data.json` / `b2-redemption.jpg` 为真实只读兑换 2；`b2-form-tap.json` / `b2-form.jpg` 为实际点击更正按钮。`b2-long-form-retry.jpg` 为受控长原因、长数表单；`b2-long-history-scrolled.jpg` 为受控正负长数及长原因处理经过，数字不代表合法业务结果。首次 `b2-long-form-patch.json` 参数非数组失败，保留；以 `b2-long-form-patch-retry.json` 为准。 |
| B2-05 | `b2-access-history.jpg` 展示受控 REVOKED 与非空历史；未更改业务访问状态。`b2-access-recovery-data.json` 正常读回客户10 ACTIVE、历史空。 |
| B2-09–15, W-04/05 | `b2-disabled-tap1/2.json` 是受控 busy 状态两次实际点；更强证据 `b2-repeat-*`：真实点更正表单、原生确认后定向拦截 corrections，第2次点击时 count=1、busy/pending=true，服务端未收到请求。受控 400 后 busy/pending/本地标记均 false，钩子已撤。没有模拟成功。`final-redemption-read.json` 再读余额85、兑现15、申请2 ENDED/CANCELLED/pending0。 |
| B2-04 / B3-14 | `b3-ai-before-retry.json` 实际 UNAVAILABLE、status 存在、待核对存储键空；`b3-ai-controlled.json` 仅在内存设置 pending 和 unknown，保留原 status。组件内部选择器首试 `b3-ai-abandon-tap.json` 失败；随后在 Windows 模拟器中真实点击“放弃本地核对”和原生确认框中的确定，未伪造 modal 回调；追加 `ai-recheck-button2.jpg`、`ai-recheck-confirm-dialog.jpg` 为本次重做时原始模拟器截图，实际按钮和确认各通过 Windows UI 点击；`ai-recheck-after.json` 与 `ai-recheck-after.jpg` 记录恢复。`b3-ai-after.json` 正常读取，unknown/pending/keyOccupied=false。没有真实整理请求。 |
| B3-01–05 | `b3-plan-data.json` 只读计划3，步骤8及预约4；`b3-plan.jpg`、`b3-plan-form-tap.json` / `b3-plan-form.jpg` 分别是详情和实际点调整后的表单；未提交。 |
| B3-09 | `b3-notices-data.json` 自然待联系列表为空。`patch-b3-notice.json` 设置模拟 UNKNOWN、需联系及长内容；`b3-notice-unknown.jpg`、`b3-notice-form-tap.json` / `b3-notice-form-scrolled.jpg` 是受控详情和实际进入重试表单，未发送。 |
| B3-11–13 | `b3-briefing-long-scrolled.jpg` 是受控事项长姓名/长数；因只替换 items 未同步真实汇总，空态和总数与受控行并存，不能作为自然数据一致性证据；目标行绑定申请2，仅用于导航，未把申请变为OPEN。首个 selector `b3-briefing-original-tap.json` no such element，保留；`b3-original-retry-tap.json` 实际点 data-id=2 成功，`b3-original-retry-data.json` 读回 view=request、id2、ENDED/CANCELLED/pending0；对应截图 `b3-original-retry.jpg`。最初 `b3-original-request-data.json` 仍为简报页，不计成功。 |
| B3-15–16 / R-01 | 经 profile 实际退出并选 FAKE entry-dentist；`b3-dentist-workbench.json` 显示 FRONTDESK、briefingAllowed=false、组件自然不存在，`b3-dentist-workbench.jpg` 为对照；未更改权限。该身份自动进入唯一诊所，之后多余 `b3-dentist-tenant-select.json` 失败，不计成功。 |
| B4-01–05, W-02/04/05, D-04 | `b4-binding.jpg` 是受控 binding busy；`b4-repeat-*` 在受控 unbound 页面输入合成号码，定向拦截 bind 请求，真实首点和重复点仅捕获1次，未进入服务端、未创建绑定，之后撤钩。`b4-index-long.jpg` / `b4-tenant-long.jpg` 是受控长名，`b4-press-start/end.json` 和 `b4-press.jpg` 为受控行触摸按压；图可见浅色按压底。`b4-tenants-normal.json` 直接进入时为会话类型不符（不是会话失效），随后从工作台实际返回：`b4-return-retry-data.json` 为正常 PLATFORM 两诊所，选择甲后恢复。首个 `b4-return-tap.json` 选择器错误保留。 |

## 恢复和限制

页面受控数据均通过重新导航销毁；两处 wx.request 定向拦截均恢复，`final-last.json` 为 workbench ready、OWNER、scope `1:1:OWNER`、hook=false，组件 UNAVAILABLE 且 busy/unknown=false。仅按实际读回的客户10和计划3字段报告，其他保护样本未全面重核。受控 400 是明确拒绝测试，不证明真实后台拒绝。没有修改业务代码、执行成功业务链、重跑后端全套、重建申请/绑定，亦未验证真实微信、手机号授权、LLM、真机、上传或部署。无本轮锁屏阻塞。实际状态与截图待非作者独立复核，旧证据的历史限制继续有效。



## 定向 401 与钩子执行原文

B4-05 追加：在 OWNER 工作台安装下列钩子，正常导航 profile 触发其 `GET /api/me`。第一个精确后缀且方法 GET 的请求返回受控 401；客户端 request 层按既有逻辑清除当前 token，profile 自行 reLaunch 到 index。index 会自动登录，因而钩子仅挂起随后 `/api/auth/miniapp/session` POST，以保留中间画面，并非响应成功。`expired-result.json` 记录 route=`pages/index/index`、options `{}`、state=`loading`、GET计数1、挂起登录计数1；`expired-index.jpg` 为当时画面。未用 setData 或直接导航伪造该跳转。撤钩后实际点击 `entry-owner`、再选甲诊所，`expired-final-owner.json` 为正常 OWNER ready、scope `1:1:OWNER`，两类钩子均 false；没有真正撤销服务端会话或清空所有 storage。该测试仅覆盖这一条客户端 401 路径。

以下为本轮实际传给 `automation_evaluate --fn-source` 的原始代码及 `--args-file` 参数，保留原样；相关文件是工具返回，不是凭空补写计数。

B2 更正拦截，参数 `patch-b2-repeat.json`，值为 URL 后缀 `/api/clinic/redemptions/2/corrections` 与受控表单：
```js
function(path,patch){var a=getApp(),p=getCurrentPages().slice(-1)[0];if(a.__captureOriginal||p._pending||wx.getStorageSync(p._scope))return false;a.__captureOriginal=wx.request;a.__captureCount=0;wx.request=function(o){if(o.url.endsWith(path)){a.__captureCount++;a.__captureRequest=o;return {abort:function(){}};}return a.__captureOriginal(o);};p.setData(patch);return true;}
```
真实表单点击和原生确认后第二次点击，`b2-repeat-result.json` 返回 count 1。定向返回 400 的实际代码：
```js
function(){var a=getApp();if(!a.__captureRequest||a.__captureCount!==1)return false;a.__captureRequest.success({statusCode:400,data:{}});return true;}
```
`b2-repeat-after-reject.json` 表明原有失败路径清理 pending 和本地存储。撤销代码：
```js
function(){var a=getApp();if(!a.__captureOriginal)return false;wx.request=a.__captureOriginal;delete a.__captureOriginal;delete a.__captureCount;delete a.__captureRequest;return true;}
```

B4 绑定拦截，参数 `patch-b4-repeat.json`，值为 URL 后缀 `/api/auth/miniapp/bind` 与受控 unbound 表单：
```js
function(path,patch){var a=getApp(),p=getCurrentPages().slice(-1)[0];if(a.__captureOriginal)return false;a.__captureOriginal=wx.request;a.__captureCount=0;wx.request=function(o){if(o.url.endsWith(path)){a.__captureCount++;return {abort:function(){}};}return a.__captureOriginal(o);};p.setData(patch);return true;}
```
首点和重复点后 `b4-repeat-result.json` 返回 count 1；请求保持挂起，未到后端。撤钩和重新进入工作台使该页面失效：
```js
function(){var a=getApp();if(!a.__captureOriginal)return false;wx.request=a.__captureOriginal;delete a.__captureOriginal;delete a.__captureCount;return true;}
```

401 钩子，参数 `expired-hook-args.json` 依次为 `/api/me`、`/api/auth/miniapp/session`、`GET`、`POST`：
```js
function(me,session,get,post){var a=getApp();if(a.__expiredOriginal)return false;a.__expiredOriginal=wx.request;a.__expiredGet=0;a.__expiredSession=0;wx.request=function(o){if(o.url.endsWith(me)&&o.method===get&&a.__expiredGet===0){a.__expiredGet++;setTimeout(function(){o.success({statusCode:401,data:{}})},0);return {abort:function(){}};}if(o.url.endsWith(session)&&o.method===post){a.__expiredSession++;return {abort:function(){}};}return a.__expiredOriginal(o);};return true;}
```
撤钩：
```js
function(){var a=getApp();if(!a.__expiredOriginal)return false;wx.request=a.__expiredOriginal;delete a.__expiredOriginal;delete a.__expiredGet;delete a.__expiredSession;return true;}
```
上述三处钩子只由本地工具控制，其他 URL 交给原请求。B2/B4 以 endsWith 后缀匹配，B2/B4 未额外限定方法；401 测试额外限定方法及一次 GET。三次测试均未模拟成功业务响应。

## 非作者独立复核及关闭记录

执行者为 `/root/b234_minimum_evidence_terra`，Codex / gpt-6.1-terra / high；其停写后由非作者Astra/high只读检查代表原图、原始JSON及相关源码。root只负责调度、归档及Git，不兼任独立验收签署人。

| 批次 | 最终结论 | 关闭依据 |
|---|---|---|
| B2 | **PASS：本地FAKE UI限定** | 兑换真实只读详情/实际打开表单、受控长原因及正负长数、REVOKED/历史画面满足代表布局检查；实际重复点击后拦截count=1、受控拒绝后busy/pending/stored均false；正常读回余额85、兑现15、申请2结束且余量0。成功业务链复用既有证据，未重做 |
| B3 | **PASS：本地FAKE UI限定** | 计划/通知/简报代表画面、原申请实际跳转和牙医关闭态代表对照通过；首次复核仅放弃核对的原生操作缺证据，补存按钮、原生确认框及恢复原图/JSON后通过 |
| B4 | **PASS：本地FAKE UI限定** | 代表窄屏/长名、绑定忙态/防重、按压通过；首次复核指出会话类型不符不等于失效，追加一次只读GET 401、实际自动回index及正常FAKE重新进入后通过 |

B3定向复核实看 [放弃按钮](ai-recheck-button2.jpg)、[原生确认框](ai-recheck-confirm-dialog.jpg)、[恢复画面](ai-recheck-after.jpg)；`ai-recheck-own.json`为owns/pending/unknown均true，`ai-recheck-after.json`为pending/unknown/keyOccupied均false、组件正常UNAVAILABLE。不代表真实模型生成、取消模型请求或费用撤回。

B4定向复核核对 `request.js:28–32`、`profile.js:68–72`的既有失效处理，以及 [自动落页读回](expired-result.json)和[正常恢复](expired-final-owner.json)：GET 401计数1、自动登录挂起计数1，落在index且options为空；撤钩后OWNER ready、scope `1:1:OWNER`，expiredHook/captureHook均false。挂起自动登录仅为观察中间画面，不是人工跳转或模拟成功。

独立复核最终确认最小待补清单闭合、未发现新的产品缺陷；D-05修复及R-03抽查通过结论保持。受控显示、受控拒绝/失效、旧业务成功证据各自只支持对应范围；历史中间态限制、SDK3.17.5/3.17.6差异和未全面重核的保护样本不被抹去。本次没有产品代码变化，不重跑后端全套；不代表B5、全量收口、真机或生产GO。
