#!/usr/bin/env node
/* T7 修复轮：miniapp 状态机最小自检（node 直跑，mock wx/Page）。
 * 钉死 Sol/Terra 复审各项（微信开发者工具外的可运行检查）：
 *   1) 阻断——初态 loading 不得挡首次 onShow 的 autoLogin（修复后首次必发起）；
 *   3) 高——身份切换后旧代次回调不写回旧 token（切换清 token 后立即以新身份发起）；
 *   5) 中——绑定前重取 code 失败复位 binding（按钮不残留 disabled）；
 *   Terra P1——request.js 401 只清「本请求实际使用的 token」：旧身份请求迟到的
 *      401 不清已切换的新身份 token；当前 token 的 401 正常清除（S5）；
 *   Sol P1——logout 在途切换身份：旧退出回包（迟到 200/401）不清新身份 token、
 *      不触发重登（S6，真实 logout 调用方，非仅封装层）；
 *   Sol P2——confirm 400 复核后事务已收口 → 进入 failed 终态而非通用空态（S7）；
 *   Sol P1——错码复核 GET 在途时用户完成确认/拒绝（终态变化）→ 旧复核迟到回包
 *     不得覆盖终态、不得重新展示旧快照（S8，请求代次守卫）；
 *   Sol P1——confirm/reject 共用动作代次 + confirm 在途阻止 reject：乱序回包
 *     不覆盖终态（S9）。
 * 用法：node notes/t7-evidence/t7-miniapp-state-check.js
 */
const assert = require('assert');

const store = {};
global.wx = {
  login: () => { throw new Error('mock wx.login 需按场景替换'); },
  request: () => { throw new Error('mock wx.request 需按场景替换'); },
  getStorageSync: k => store[k] || '',
  setStorageSync: (k, v) => { store[k] = v; },
  removeStorageSync: k => { delete store[k]; },
  navigateTo: () => {},
  reLaunch: () => {},
  showToast: () => {}
};

let pageDef = null;
global.Page = def => { pageDef = def; };

const config = require('../../miniapp/config.js');
const request = require('../../miniapp/utils/request.js');
require('../../miniapp/pages/index/index.js');
assert(pageDef, 'Page 定义未捕获');
const indexDef = pageDef;
require('../../miniapp/pages/login-confirm/login-confirm.js');
const lcDef = pageDef;

function makePage(def) {
  const page = Object.assign({}, def, {
    data: JSON.parse(JSON.stringify(def.data))
  });
  page.setData = function (patch) { Object.assign(this.data, patch); };
  return page;
}

/* --- 场景 1：首次 onShow 必发起 autoLogin（finding 1） --- */
let loginCalls = 0, sessionCalls = 0;
wx.login = opts => { loginCalls++; opts.success({ code: 'mock-code' }); };
wx.request = opts => { if (opts.url.endsWith('/api/auth/miniapp/session')) sessionCalls++; };
const p1 = makePage(indexDef);
p1.onLoad();
p1.onShow();
assert.strictEqual(loginCalls, 1, 'S1: 首次 onShow 应发起 1 次 wx.login');
assert.strictEqual(sessionCalls, 1, 'S1: 首次 onShow 应发起 1 次 session 请求');
console.log('S1 OK  首次 onShow 发起 autoLogin（loginCalls=1, sessionCalls=1）');

/* --- 场景 2：身份切换丢弃旧代次回调（finding 3） --- */
const calls = [];
wx.login = () => {};
wx.request = opts => calls.push(opts);   // 捕获请求，不自动回包
config.fakeIdentity = true;              // 打开 fake 面板（getCode 运行时读 config.fakeIdentity）
const p2 = makePage(indexDef);
p2.data.fakeIdentity = true;             // 面板渲染标志
const origGet = wx.getStorageSync;
wx.getStorageSync = k => (k === 'loopbase_sim_identity' ? 'sim-admin' : store[k]);
p2.onLoad();
p2.onShow();                             // gen=1，请求 R1（sim-admin）
assert.strictEqual(calls.length, 1, 'S2: 首次登录应发出 R1');
p2.onSelectIdentity({ currentTarget: { dataset: { id: 'sim-boss' } } });   // 切换 → gen=2，请求 R2
assert.strictEqual(calls.length, 2, 'S2: 切换应立即发出 R2（force 覆盖在途请求）');
assert.strictEqual(store.loopbase_token, undefined, 'S2: 切换瞬间应已清 token');
// 旧请求 R1 迟到回包（携带 sim-admin token）→ 必须被丢弃（request 封装层取 res.data）
calls[0].success({ statusCode: 200, data: { token: 'token-for-sim-admin' } });
assert.strictEqual(store.loopbase_token, undefined, 'S2: 旧代次回调不得写回旧 token');
// 新请求 R2 回包 → 写新 token
calls[1].success({ statusCode: 200, data: { token: 'token-for-sim-boss' } });
assert.strictEqual(store.loopbase_token, 'token-for-sim-boss', 'S2: 新代次回调写新 token');
console.log('S2 OK  切换身份丢弃旧回调（存储最终 = token-for-sim-boss，非旧身份）');
wx.getStorageSync = origGet;
config.fakeIdentity = false;             // 还原默认（false 不接管 wx.login）

/* --- 场景 3：绑定前重取 code 失败复位 binding（finding 5） --- */
wx.login = opts => opts.fail({ errMsg: 'login:fail' });
wx.request = () => { throw new Error('不应发出请求'); };
const p3 = makePage(indexDef);
p3.data.state = 'unbound';               // 到达绑定表单
p3.data.phone = '13800138000';
p3.submitBind();                         // binding=true → getCode → wx.login 失败
assert.strictEqual(p3.data.binding, false, 'S3: getCode 失败后 binding 必须复位');
assert.strictEqual(p3.data.state, 'failed', 'S3: 失败态展示');
console.log('S3 OK  getCode 失败后 binding=false（按钮不再残留 disabled）');

/* --- 场景 4：绑定取码在途时切换身份 → 旧取码成功也不发起绑定（finding P1-2） --- */
const loginOpts = [], reqs = [];
wx.login = opts => { loginOpts.push(opts); };
wx.request = opts => { reqs.push(opts); };
const p4 = makePage(indexDef);
p4.data.state = 'unbound';               // 到达绑定表单
p4.data.phone = '13800138000';
p4.submitBind();                         // gen=G：wx.login[0] 在途（绑定取码）
assert.strictEqual(loginOpts.length, 1, 'S4: submitBind 应取码');
p4.onSelectIdentity({ currentTarget: { dataset: { id: 'sim-boss' } } });   // 切换 → gen+1 新取码
assert.strictEqual(loginOpts.length, 2, 'S4: 切换应立即以新身份取码');
loginOpts[0].success({ code: 'old-code' });   // 旧取码迟到成功 → 必须丢弃
assert.strictEqual(reqs.filter(r => r.url.endsWith('/api/auth/miniapp/bind')).length, 0,
  'S4: 旧取码成功不得发起 /bind（不得把手机号绑给旧身份）');
loginOpts[1].success({ code: 'new-code' });
assert.strictEqual(reqs.filter(r => r.url.endsWith('/api/auth/miniapp/session')).length, 1,
  'S4: 新代次正常发起登录');
console.log('S4 OK  切换后旧取码成功不发 /bind（防服务端副作用）');

/* --- 场景 5：request.js 401 只清本请求实际使用的 token（Terra P1-1 反例） --- */
const s5Reqs = [];
wx.request = opts => s5Reqs.push(opts);
store.loopbase_token = 'A-token';
request({ url: '/api/a', success: () => {}, fail: () => {} });   // 旧身份 A 的请求在途
store.loopbase_token = 'B-token';                                // 身份已切换到 B
s5Reqs[0].success({ statusCode: 401, data: null });              // A 的迟到 401
assert.strictEqual(store.loopbase_token, 'B-token', 'S5: 旧请求迟到 401 不得清除新身份 token');
s5Reqs.length = 0;
request({ url: '/api/b', success: () => {}, fail: () => {} });   // 当前 B 的请求
s5Reqs[0].success({ statusCode: 401, data: null });              // B 自身 401 → 正常清除
assert.strictEqual(store.loopbase_token, undefined, 'S5: 当前 token 的 401 正常清除');
console.log('S5 OK  request.js 401 按捕获 token 守卫（旧 A 迟到不清 B；当前 401 正常清）');

/* --- 场景 6：logout 在途切换身份 → 旧退出回包不清新 token、不重登（Sol P1 反例） --- */
const l6Reqs = [];
let login6 = 0;
wx.login = opts => { login6++; opts.success({ code: 'code-' + login6 }); };
wx.request = opts => l6Reqs.push(opts);
config.fakeIdentity = true;              // 切换后走 dev:openid 假身份，session 请求同步发出
const p6 = makePage(indexDef);
store.loopbase_token = 'A-token';
p6.logout();                             // gen=G：A 身份退出请求在途（l6Reqs[0]）
assert.strictEqual(l6Reqs.length, 1, 'S6: logout 应发出退出请求');
p6.onSelectIdentity({ currentTarget: { dataset: { id: 'sim-boss' } } });   // 切换到 B → gen=G+1，session 请求 l6Reqs[1]
assert.strictEqual(l6Reqs.length, 2, 'S6: 切换应即以新身份发起登录');
assert.strictEqual(store.loopbase_token, undefined, 'S6: 切换瞬间已清 A token');
l6Reqs[1].success({ statusCode: 200, data: { token: 'B-token', kind: 'admin' } });   // B 登录成功
assert.strictEqual(store.loopbase_token, 'B-token', 'S6: 新身份 token 已写入');
const login6AfterSwitch = login6;
l6Reqs[0].success({ statusCode: 200, data: null });   // A 的退出迟到 200 → 必须被丢弃
assert.strictEqual(store.loopbase_token, 'B-token', 'S6: 旧退出迟到 200 不得清除新身份 token');
assert.strictEqual(login6, login6AfterSwitch, 'S6: 旧退出迟到 200 不得触发重登');
store.loopbase_token = 'A-token';
p6.logout();                             // gen=G+1：再次退出在途（l6Reqs[2]）
p6.onSelectIdentity({ currentTarget: { dataset: { id: 'sim-admin' } } });   // 切到 C → gen=G+2（l6Reqs[3]）
l6Reqs[3].success({ statusCode: 200, data: { token: 'C-token', kind: 'admin' } });
assert.strictEqual(store.loopbase_token, 'C-token', 'S6: 二次切换新 token 已写入');
l6Reqs[2].success({ statusCode: 401, data: null });   // A 的退出迟到 401 → 封装不清 C、回调被代次守卫丢弃
assert.strictEqual(store.loopbase_token, 'C-token', 'S6: 旧退出迟到 401 不得清除新身份 token');
assert.strictEqual(login6, login6AfterSwitch, 'S6: 旧退出迟到 401 不得触发重登');
config.fakeIdentity = false;
console.log('S6 OK  logout 在途切换：迟到 200/401 均不清新 token、不重登（真实 logout 调用方）');

/* --- 场景 7：confirm 400 复核后事务已收口 → failed 终态且消息保留（Sol P2 反例） --- */
const l7Reqs = [];
wx.request = opts => l7Reqs.push(opts);
const p7 = makePage(lcDef);
p7.onShow();                             // 拉取待确认（l7Reqs[0]）
l7Reqs[0].success({ statusCode: 200, data: {
  attemptId: 'att-1', phoneTail: '8000',
  createdAt: '2026-09-11T10:00:00', expiresAt: '2026-09-11T10:05:00' } });
assert.strictEqual(p7.data.card && p7.data.card.attemptId, 'att-1', 'S7: 待确认卡片已渲染');
assert.strictEqual(p7.data.terminal, '', 'S7: 卡片态 terminal 为空');
p7.data.code = '111111';
p7.confirm();                            // 提交确认码（l7Reqs[1]）
assert.strictEqual(p7.data.confirming, true, 'S7: 确认请求在途 confirming=true');
l7Reqs[1].success({ statusCode: 400, data: { message: '确认码错误次数过多，该请求已作废' } });
assert.strictEqual(p7.data.confirming, false, 'S7: 400 后 confirming 复位');
assert.strictEqual(p7.data.message, '确认码错误次数过多，该请求已作废', 'S7: 错误消息已展示');
assert.strictEqual(l7Reqs.length, 3, 'S7: 400 后应自动复核待确认');
l7Reqs[2].success({ statusCode: 200, data: {} });   // 复核：无待确认 → 事务已收口
assert.strictEqual(p7.data.card, null, 'S7: 复核无待确认 → 卡片移除');
assert.strictEqual(p7.data.terminal, 'failed', 'S7: 进入 failed 终态而非通用空态');
assert.strictEqual(p7.data.message, '确认码错误次数过多，该请求已作废', 'S7: 终态消息保留（未被复核清空）');
console.log('S7 OK  confirm 400 复核收口 → failed 终态卡片 + 消息保留');

/* --- 场景 8：错码复核 GET 在途 → 用户完成确认/拒绝 → 旧复核迟到不得覆盖终态（Sol P1 反例） --- */
const l8Reqs = [];
wx.request = opts => l8Reqs.push(opts);
const p8 = makePage(lcDef);
p8.onShow();                             // 拉取待确认（l8Reqs[0]）
l8Reqs[0].success({ statusCode: 200, data: {
  attemptId: 'att-1', phoneTail: '8000',
  createdAt: '2026-09-11T10:00:00', expiresAt: '2026-09-11T10:05:00' } });
assert.strictEqual(p8.data.card && p8.data.card.attemptId, 'att-1', 'S8: 待确认卡片已渲染');
p8.data.code = '111111';
p8.confirm();                            // 错码提交（l8Reqs[1]）
l8Reqs[1].success({ statusCode: 400, data: { message: '确认码错误' } });   // 400 → 复核 GET 在途（l8Reqs[2]）
assert.strictEqual(l8Reqs.length, 3, 'S8: 错码 400 后发起复核');
p8.data.code = '222222';
p8.confirm();                            // 用户输入正确码再确认（l8Reqs[3]）→ 成功
l8Reqs[3].success({ statusCode: 200, data: {} });
assert.strictEqual(p8.data.terminal, 'confirmed', 'S8: 正确确认成功进入 confirmed 终态');
assert.strictEqual(p8.data.card, null, 'S8: 终态卡片移除');
l8Reqs[2].success({ statusCode: 200, data: {} });   // 旧复核迟到：无待确认（若无守卫 → 覆盖为 failed）
assert.strictEqual(p8.data.terminal, 'confirmed', 'S8: 旧复核迟到不得把已确认覆盖为 failed');
assert.strictEqual(p8.data.card, null, 'S8: 旧复核迟到不得重新展示卡片');

/* 变体 A：旧复核迟到带回旧快照（attemptId）→ 不得重新展示待确认卡覆盖终态 */
const s8aStart = l8Reqs.length;
const p8a = makePage(lcDef);
p8a.onShow();                            // l8Reqs[s8aStart]
l8Reqs[s8aStart].success({ statusCode: 200, data: {
  attemptId: 'att-2', phoneTail: '8001',
  createdAt: '2026-09-11T10:00:00', expiresAt: '2026-09-11T10:05:00' } });
p8a.data.code = '111111';
p8a.confirm();                           // l8Reqs[s8aStart+1]
l8Reqs[s8aStart + 1].success({ statusCode: 400, data: { message: '确认码错误' } });
p8a.data.code = '222222';
p8a.confirm();                           // l8Reqs[s8aStart+3] 成功
l8Reqs[s8aStart + 3].success({ statusCode: 200, data: {} });
l8Reqs[s8aStart + 2].success({ statusCode: 200, data: {
  attemptId: 'att-2', phoneTail: '8001',
  createdAt: '2026-09-11T10:00:00', expiresAt: '2026-09-11T10:05:00' } });   // 旧复核迟到带旧快照
assert.strictEqual(p8a.data.terminal, 'confirmed', 'S8: 旧复核带旧快照迟到不得覆盖 confirmed 终态');
assert.strictEqual(p8a.data.card, null, 'S8: 旧复核带旧快照迟到不得重新展示卡片');

/* 变体 B：复核在途时用户改为拒绝成功 → 旧复核迟到不得覆盖 rejected 终态 */
const s8bStart = l8Reqs.length;
const p8b = makePage(lcDef);
p8b.onShow();                            // l8Reqs[s8bStart]
l8Reqs[s8bStart].success({ statusCode: 200, data: {
  attemptId: 'att-3', phoneTail: '8002',
  createdAt: '2026-09-11T10:00:00', expiresAt: '2026-09-11T10:05:00' } });
p8b.data.code = '111111';
p8b.confirm();                           // l8Reqs[s8bStart+1]
l8Reqs[s8bStart + 1].success({ statusCode: 400, data: { message: '确认码错误' } });
p8b.reject();                            // l8Reqs[s8bStart+3] 拒绝成功
l8Reqs[s8bStart + 3].success({ statusCode: 200, data: { rejected: true } });
assert.strictEqual(p8b.data.terminal, 'rejected', 'S8: 拒绝成功进入 rejected 终态');
l8Reqs[s8bStart + 2].success({ statusCode: 200, data: {} });   // 旧复核迟到
assert.strictEqual(p8b.data.terminal, 'rejected', 'S8: 旧复核迟到不得覆盖 rejected 终态');
assert.strictEqual(p8b.data.card, null, 'S8: 旧复核迟到不得重新展示卡片');
// 注：上述成功 confirm/reject 各挂了 1500ms 回空态的 setTimeout（真实页面行为），
// 断言已全部完成，进程随定时器触发后自然退出。
console.log('S8 OK  错码复核在途 → 确认/拒绝成功：旧复核迟到（空/旧快照）均不覆盖终态');

/* --- 场景 9：confirm/reject 动作代次——乱序回包不覆盖终态（Sol P1 反例） --- */
const l9Reqs = [];
wx.request = opts => l9Reqs.push(opts);

/* 9a：confirm 在途时 reject 被阻止（方法守卫 + 按钮 disabled），请求不发出；
 *  confirm 400 迟到（当前动作）→ 复核收口 → failed 终态（无 rejected 闪现/覆盖） */
const p9 = makePage(lcDef);
p9.onShow();                             // l9Reqs[0]
l9Reqs[0].success({ statusCode: 200, data: {
  attemptId: 'att-1', phoneTail: '8000',
  createdAt: '2026-09-11T10:00:00', expiresAt: '2026-09-11T10:05:00' } });
p9.data.code = '111111';
p9.confirm();                            // l9Reqs[1]（confirming=true）
assert.strictEqual(l9Reqs.length, 2, 'S9: confirm 请求已发出');
p9.reject();                             // confirming 中 → 阻止
assert.strictEqual(l9Reqs.length, 2, 'S9: confirm 在途时 reject 不发出请求');
l9Reqs[1].success({ statusCode: 400, data: { message: '确认码错误' } });   // 当前动作 400 → 复核（l9Reqs[2]）
assert.strictEqual(l9Reqs.length, 3, 'S9: 当前动作 confirm 400 正常触发复核');
l9Reqs[2].success({ statusCode: 200, data: {} });
assert.strictEqual(p9.data.terminal, 'failed', 'S9: 复核收口 → failed 终态');

/* 9b：reject 先发（gen=G）→ confirm 后发（gen=G+1）→ confirm 成功先到 → confirmed；
 *  reject no-op 迟到（旧代次）→ 丢弃，不得把 confirmed 改成 none */
const s9bStart = l9Reqs.length;
const p9b = makePage(lcDef);
p9b.onShow();                            // l9Reqs[s9bStart]
l9Reqs[s9bStart].success({ statusCode: 200, data: {
  attemptId: 'att-2', phoneTail: '8001',
  createdAt: '2026-09-11T10:00:00', expiresAt: '2026-09-11T10:05:00' } });
p9b.reject();                            // l9Reqs[s9bStart+1]（gen=G）
p9b.data.code = '222222';
p9b.confirm();                           // l9Reqs[s9bStart+2]（gen=G+1，当前动作）
l9Reqs[s9bStart + 2].success({ statusCode: 200, data: {} });   // confirm 成功先到
assert.strictEqual(p9b.data.terminal, 'confirmed', 'S9: confirm 成功（当前动作）→ confirmed');
l9Reqs[s9bStart + 1].success({ statusCode: 200, data: { rejected: false } });   // reject no-op 迟到
assert.strictEqual(p9b.data.terminal, 'confirmed', 'S9: 迟到 reject no-op 不得把 confirmed 改成 none');
assert.strictEqual(p9b.data.card, null, 'S9: 迟到 reject no-op 不写页面状态');

/* 9c：reject 先发（gen=G）→ confirm 后发（gen=G+1）→ reject 成功先到（旧代次）→ 丢弃，
 *  不显示 rejected；confirm 400 迟到（当前动作）→ 复核 → failed */
const s9cStart = l9Reqs.length;
const p9c = makePage(lcDef);
p9c.onShow();                            // l9Reqs[s9cStart]
l9Reqs[s9cStart].success({ statusCode: 200, data: {
  attemptId: 'att-3', phoneTail: '8002',
  createdAt: '2026-09-11T10:00:00', expiresAt: '2026-09-11T10:05:00' } });
p9c.reject();                            // l9Reqs[s9cStart+1]（gen=G）
p9c.data.code = '111111';
p9c.confirm();                           // l9Reqs[s9cStart+2]（gen=G+1，当前动作）
l9Reqs[s9cStart + 1].success({ statusCode: 200, data: { rejected: true } });   // reject 成功先到（旧代次）
assert.strictEqual(p9c.data.terminal, '', 'S9: 非当前动作 reject 回包不写 rejected 终态');
assert.strictEqual(p9c.data.card && p9c.data.card.attemptId, 'att-3', 'S9: 页面保持卡片态');
l9Reqs[s9cStart + 2].success({ statusCode: 400, data: { message: '确认码错误' } });   // confirm 400 迟到（当前动作）
assert.strictEqual(l9Reqs.length, s9cStart + 4, 'S9: 当前动作 confirm 400 正常触发复核');
l9Reqs[s9cStart + 3].success({ statusCode: 200, data: {} });   // 复核：无待确认
assert.strictEqual(p9c.data.terminal, 'failed', 'S9: 复核收口 → failed 终态');
// 注：成功 confirm/reject 的 1500ms 回空态 setTimeout 同 S8，进程随定时器触发后退出。
console.log('S9 OK  confirm/reject 动作代次：乱序回包不覆盖终态、confirm 在途阻止 reject');

console.log('\n全部通过：T7 修复轮 miniapp 状态机九项自检 OK');
