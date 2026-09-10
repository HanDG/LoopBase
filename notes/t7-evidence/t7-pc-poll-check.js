#!/usr/bin/env node
/* T7 修复轮：PC 轮询逻辑最小自检（node + vm，mock fetch/localStorage/DOM）。
 * 钉死 Sol 复审两项（浏览器外的可运行检查）：
 *   2) 高——串行自续轮询：慢响应期间不得有第二个 status 请求在途，complete 恰一次
 *      （旧实现 setInterval + 立即轮询在响应 >2.5s 时会并发 complete）；
 *   4) 中——非瞬时 4xx（403 多标签页）→ 停止轮询、显示「登录确认已不可用」，
 *      不永久等待。
 * 用法：node notes/t7-evidence/t7-pc-poll-check.js
 */
const assert = require('assert');
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const appSrc = fs.readFileSync(
  path.join(__dirname, '../../backend/src/main/resources/static/app.js'), 'utf8');

const els = {};
const store = {};
const sandbox = {
  document: { getElementById: id => (els[id] || (els[id] = {
    hidden: true, textContent: '', value: '', addEventListener() {}
  })) },
  localStorage: {
    getItem: k => (k in store ? store[k] : null),
    setItem: (k, v) => { store[k] = String(v); },
    removeItem: k => { delete store[k]; }
  },
  window: { addEventListener() {} },
  fetch: null,
  setTimeout, clearTimeout, setInterval, clearInterval,
  Date, console, encodeURIComponent, Math, Promise, JSON
};
vm.createContext(sandbox);
vm.runInContext(appSrc, sandbox);

const sleep = ms => new Promise(r => setTimeout(r, ms));

(async () => {
  /* --- T-A：串行轮询，慢响应下无并发 status、complete 恰一次（finding 2） --- */
  let statusInFlight = 0, maxInFlight = 0, completeCount = 0;
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('login-confirmation/status')) {
      statusInFlight++;
      maxInFlight = Math.max(maxInFlight, statusInFlight);
      return new Promise(res => setTimeout(() => {
        statusInFlight--;
        res({ ok: true, status: 200, json: async () => ({ status: 'CONFIRMED' }) });
      }, 4000));                    // 响应慢于轮询间隔 2500ms
    }
    if (u.includes('login-confirmation/complete')) {
      completeCount++;
      return Promise.resolve({ ok: true, status: 200,
        json: async () => ({ token: 'T', kind: 'PLATFORM_ADMIN', expiresAt: '2026-09-11T00:00:00Z' }) });
    }
    if (u.includes('/api/me')) {
      return Promise.resolve({ ok: true, status: 200,
        json: async () => ({ kind: 'PLATFORM_ADMIN', restricted: false, phoneTail: '8000' }) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  vm.runInContext('resetFlow(); state.attemptId = "TA1"; pollOnce();', sandbox);
  await sleep(6000);                // 覆盖 4000ms 慢响应 + 2500ms 间隔窗口
  assert.strictEqual(maxInFlight, 1, 'T-A: 慢响应期间不得有并发 status 请求');
  assert.strictEqual(completeCount, 1, 'T-A: complete 必须恰执行一次');
  console.log('T-A OK  串行轮询：maxInFlight=1, completeCount=1（旧实现会 2 并发 2 complete）');

  /* --- T-B：status 403 → 停止轮询并提示「登录确认已不可用」（finding 4） --- */
  sandbox.fetch = () => Promise.resolve({
    ok: false, status: 403, json: async () => ({ error: 'forbidden', message: '需要有效会话' })
  });
  vm.runInContext('resetFlow(); state.attemptId = "TB1"; pollOnce();', sandbox);
  await sleep(200);
  const after403 = vm.runInContext(`({
    invalidShown: !document.getElementById('view-invalid').hidden,
    msg: document.getElementById('invalid-message').textContent,
    pollTimer: state.pollTimer,
    attemptId: state.attemptId
  })`, sandbox);
  assert.strictEqual(after403.invalidShown, true, 'T-B: 403 应切到失效视图');
  assert.strictEqual(after403.msg, '登录确认已不可用，请重新发起登录', 'T-B: 失效文案');
  assert.strictEqual(after403.pollTimer, null, 'T-B: 轮询必须停止（不再排下次）');
  assert.strictEqual(after403.attemptId, null, 'T-B: 流程已复位');
  console.log('T-B OK  status 403 → 停止轮询 + 「登录确认已不可用」提示');

  console.log('\n全部通过：T7 修复轮 PC 轮询两项自检 OK');
})().catch(e => { console.error(e); process.exit(1); });
