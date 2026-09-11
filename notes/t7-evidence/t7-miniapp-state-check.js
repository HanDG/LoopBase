#!/usr/bin/env node
/* T7 修复轮：miniapp index 状态机最小自检（node 直跑，mock wx/Page）。
 * 钉死 Sol/Terra 复审各项（微信开发者工具外的可运行检查）：
 *   1) 阻断——初态 loading 不得挡首次 onShow 的 autoLogin（修复后首次必发起）；
 *   3) 高——身份切换后旧代次回调不写回旧 token（切换清 token 后立即以新身份发起）；
 *   5) 中——绑定前重取 code 失败复位 binding（按钮不残留 disabled）；
 *   Terra P1——request.js 401 只清「本请求实际使用的 token」：旧身份请求迟到的
 *      401 不清已切换的新身份 token；当前 token 的 401 正常清除（S5）。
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

function makePage() {
  const page = Object.assign({}, pageDef, {
    data: JSON.parse(JSON.stringify(pageDef.data))
  });
  page.setData = function (patch) { Object.assign(this.data, patch); };
  return page;
}

/* --- 场景 1：首次 onShow 必发起 autoLogin（finding 1） --- */
let loginCalls = 0, sessionCalls = 0;
wx.login = opts => { loginCalls++; opts.success({ code: 'mock-code' }); };
wx.request = opts => { if (opts.url.endsWith('/api/auth/miniapp/session')) sessionCalls++; };
const p1 = makePage();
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
const p2 = makePage();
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
const p3 = makePage();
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
const p4 = makePage();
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

console.log('\n全部通过：T7 修复轮 miniapp 状态机五项自检 OK');
