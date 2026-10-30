#!/usr/bin/env node
/* T7 修复轮：PC 轮询逻辑最小自检（node + vm，mock fetch/localStorage/DOM）。
 * 钉死 Sol/Terra 复审各项（浏览器外的可运行检查）：
 *   2) 高——串行自续轮询：慢响应期间不得有第二个 status 请求在途，complete 恰一次
 *      （旧实现 setInterval + 立即轮询在响应 >2.5s 时会并发 complete）；
 *   4) 中——非瞬时 4xx（403 多标签页）→ 停止轮询、显示「登录确认已不可用」，
 *      不永久等待；
 *   Sol P1-1——跨代次反例×3：旧 status 迟到 VOIDED / 401 / 旧 complete 迟到回包，
 *      均不得影响新流程的 token、attemptId 与视图；complete 成功应跳转 tenants.html；
 *   Sol P1-2——flowSeq 贯穿 start/cancel/logout：旧发起迟到失败、迟到取消，
 *      均不得覆盖/清除期间建立的新流程；
 *   Terra P1——tenants 占位页会话守卫×2：迟到退出不清换入的新 token（T-H）、
 *      迟到 /api/me 成功响应不覆盖新会话信息（T-I）。
 *   Sol P1-B——跨标签 token 归属（独立 JS state、共享 localStorage）：旧标签 A 轮询
 *      迟到 401/VOIDED/CANCELLED 的失效收口只清自己的 attempt/timer/视图，不得删除
 *      B 标签已换入的新 token（T-J×3）；正向对照：本标签 token 未被替换时正常清除（T-K）。
 *   Sol 累计 P1——旧 tab 越权请求守卫：B 换入新 token 后，旧 A 的下一轮 status /
 *      complete / cancel 不得携带它发出（401 会让 api.js 合法清掉 B-token），守卫失守
 *      → 零新请求、B-token 保留、A 只收口本标签 attempt/timer/失效视图（T-L/T-M/T-N）。
 *   Sol 轮 11 P1——complete 在途换入：A 的 complete 成功回包到达时若 B 已换入新 token，
 *      不得覆盖 B-token、不得跳转，只本标签失效收口（T-O）。
 *   Sol 轮 12 P1（自查发现）——tenants 退出归属：本页载入后共享 token 被其他标签页换入
 *      新会话，再点「退出登录」→ 不得携带新 token 注销（服务端会吊销别人会话）、不得
 *      清除它，只回登录页（T-P）；迟到退出/迟到 /api/me 回包守卫不变（T-H/T-I 重构为
 *      本页拥有点击 token 的形态）。
 *   Terra 轮 13 P1——轮询代次：status 在途时用户点取消（cancel 回包延迟），旧 status
 *      返回 CONFIRMED 不得触发 complete——pollOnce 发起时捕获 flowSeq，回包副作用前
 *      核对代次+attemptId；completeLogin 发请求前与成功回包后同核对（T-Q）；
 *      取消在途时 PENDING 也不得再排下一轮（串行轮询在代次失配时干净停转）。
 *   Sol 轮 14 P1——取消点击即停已排定轮询：上一轮 PENDING 已排 timer → 点击取消
 *      （cancel 回包延迟）→ timer 到点不得发起新 status——否则该轮以点击后代次
 *      发起、守卫全过，CONFIRMED 仍可换发全权 token 并跳转（T-R）。
 *   Astra M1 P2——发起免鉴权：共享存储已有其他标签页的全权 token 时，本标签以未注册
 *      手机号发起登录（login/pc 三查失败 401 统一文案）→ 请求不得携带 Authorization
 *      头（needAuth:false）、401 不得清除既有 token、只显示统一失败文案（T-S）——
 *      旧实现携带 token 发出且 api.js 按「本请求使用的 token」合法清除它。
 *   M2 里程碑复审 P1——开通提交归属：本页载入后共享 token 被其他标签页换入新管理员
 *      会话，再提交开通表单 → 不得以新会话身份发出 POST（载荷仍是旧页填写的诊所/
 *      老板信息）、不得清除它，只回登录页（T-V）；同 token 正向对照：正常开通，
 *      POST 携带本页持有的 token。
 *   Sol 复审收口——开通 POST 二次读取：守卫以 pageToken 通过后、api() 读 Authorization
 *      前共享 token 中途变值 → POST Authorization 仍须锚定本页 pageToken，不随重读
 *      漂移（api() 可选显式 token，归属锚由调用方传入；真实浏览器跨标签写入只落
 *      任务边界，本反例以按读取次序变值的 getItem 钉构造级契约）（T-W）。
 * 用法：node notes/t7-evidence/t7-pc-poll-check.js
 */
const assert = require('assert');
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const apiSrc = fs.readFileSync(
  path.join(__dirname, '../../backend/src/main/resources/static/api.js'), 'utf8');
const appSrc = fs.readFileSync(
  path.join(__dirname, '../../backend/src/main/resources/static/app.js'), 'utf8');
const tenantsSrc = fs.readFileSync(
  path.join(__dirname, '../../backend/src/main/resources/static/tenants.js'), 'utf8');

const els = {};
const store = {};
// 定时器追踪：任何场景结束后残留定时器（双轮询链等）→ 进程挂起 → 尾部断言失败
const rawSetTimeout = setTimeout, rawClearTimeout = clearTimeout;
const rawSetInterval = setInterval, rawClearInterval = clearInterval;
const activeTimers = new Set();
const sandbox = {
  document: { getElementById: id => (els[id] || (els[id] = {
    hidden: true, textContent: '', value: '',
    listeners: {},
    addEventListener(type, fn) { this.listeners[type] = fn; }
  })) },
  localStorage: {
    getItem: k => (k in store ? store[k] : null),
    setItem: (k, v) => { store[k] = String(v); },
    removeItem: k => { delete store[k]; }
  },
  window: { addEventListener() {} },
  location: { href: '' },
  fetch: null,
  setTimeout: (fn, ms) => { const id = rawSetTimeout(() => { activeTimers.delete(id); fn(); }, ms); activeTimers.add(id); return id; },
  clearTimeout: id => { if (activeTimers.delete(id)) rawClearTimeout(id); },
  setInterval: (fn, ms) => { const id = rawSetInterval(fn, ms); activeTimers.add(id); return id; },
  clearInterval: id => { if (activeTimers.delete(id)) rawClearInterval(id); },
  Date, console, encodeURIComponent, Math, Promise, JSON
};
vm.createContext(sandbox);
vm.runInContext(apiSrc, sandbox);
vm.runInContext(appSrc, sandbox);

const sleep = ms => new Promise(r => setTimeout(r, ms));

(async () => {
  /* --- T-A：串行轮询，慢响应下无并发 status、complete 恰一次（finding 2）+ 跳转占位页（Terra P3） --- */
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
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  vm.runInContext('resetFlow(); state.attemptId = "TA1"; localStorage.setItem("loopbase_token", "T"); ownedToken = "T"; pollOnce();', sandbox);
  await sleep(6000);                // 覆盖 4000ms 慢响应 + 2500ms 间隔窗口
  assert.strictEqual(maxInFlight, 1, 'T-A: 慢响应期间不得有并发 status 请求');
  assert.strictEqual(completeCount, 1, 'T-A: complete 必须恰执行一次');
  assert.strictEqual(sandbox.location.href, 'tenants.html', 'T-A: complete 成功应跳转 tenants.html（Terra P3）');
  sandbox.location.href = '';
  console.log('T-A OK  串行轮询：maxInFlight=1, completeCount=1（旧实现会 2 并发 2 complete）→ 跳转 tenants.html');

  /* --- T-B：status 403 → 停止轮询并提示「登录确认已不可用」（finding 4） --- */
  sandbox.fetch = () => Promise.resolve({
    ok: false, status: 403, json: async () => ({ error: 'forbidden', message: '需要有效会话' })
  });
  vm.runInContext('resetFlow(); state.attemptId = "TB1"; localStorage.setItem("loopbase_token", "T"); ownedToken = "T"; pollOnce();', sandbox);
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

  /* --- T-C：旧 status 迟到 VOIDED 不得破坏新流程（Sol P1-1 反例 1） --- */
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'B-token', attemptId: 'TB', confirmCode: '111222', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
    if (u.includes('login-confirmation/status')) {
      if (u.includes('attemptId=TA'))
        return new Promise(res => setTimeout(() => res({ ok: true, status: 200, json: async () => ({ status: 'VOIDED' }) }), 3000));
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'PENDING' }) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  vm.runInContext('resetFlow(); state.attemptId = "TA"; localStorage.setItem("loopbase_token", "A-token"); ownedToken = "A-token"; pollOnce();', sandbox);
  await sleep(100);
  els.phone.value = '13800138000';
  vm.runInContext('startLogin()', sandbox);      // B 接管：store=B-token, attemptId=TB
  await sleep(3400);                             // 旧 A VOIDED（3s）已到达
  const afterC = vm.runInContext(`({
    attemptId: state.attemptId,
    token: localStorage.getItem('loopbase_token'),
    invalid: !document.getElementById('view-invalid').hidden
  })`, sandbox);
  assert.strictEqual(afterC.attemptId, 'TB', 'T-C: 旧 VOIDED 不得清除新流程 attemptId');
  assert.strictEqual(afterC.token, 'B-token', 'T-C: 旧 VOIDED 不得清除新 token');
  assert.strictEqual(afterC.invalid, false, 'T-C: 不得切到失效视图');
  vm.runInContext('stopTimers()', sandbox);
  console.log('T-C OK  旧 status VOIDED 迟到 → 新流程（B-token/TB/等待视图）不受影响');

  /* --- T-D：旧 status 迟到 401 不得删除新 token（Sol P1-1 反例 2） --- */
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'B-token', attemptId: 'TB', confirmCode: '111222', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
    if (u.includes('login-confirmation/status')) {
      if (u.includes('attemptId=TA'))
        return new Promise(res => setTimeout(() => res({ ok: false, status: 401, json: async () => ({ error: 'unauthorized' }) }), 3000));
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'PENDING' }) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  vm.runInContext('resetFlow(); state.attemptId = "TA"; localStorage.setItem("loopbase_token", "A-token"); ownedToken = "A-token"; pollOnce();', sandbox);
  await sleep(100);
  vm.runInContext('startLogin()', sandbox);
  await sleep(3400);
  const afterD = vm.runInContext(`({
    attemptId: state.attemptId,
    token: localStorage.getItem('loopbase_token'),
    invalid: !document.getElementById('view-invalid').hidden
  })`, sandbox);
  assert.strictEqual(afterD.token, 'B-token', 'T-D: 旧 401 不得删除新 token（api 按捕获 token 清理）');
  assert.strictEqual(afterD.attemptId, 'TB', 'T-D: 旧 401 不得失效新流程');
  assert.strictEqual(afterD.invalid, false, 'T-D: 不得切到失效视图');
  vm.runInContext('stopTimers()', sandbox);
  console.log('T-D OK  旧 status 401 迟到 → 新 token 保留、新流程继续');

  /* --- T-E：旧 complete 迟到回包不得覆盖新流程 / 不得跳转（Sol P1-1 反例 3） --- */
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'B-token', attemptId: 'TB', confirmCode: '111222', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
    if (u.includes('login-confirmation/complete'))
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200, json: async () => ({ token: 'A-full-token', kind: 'PLATFORM_ADMIN', expiresAt: '2026-09-11T02:00:00Z' }) }), 4000));
    if (u.includes('login-confirmation/status')) {
      if (u.includes('attemptId=TA'))
        return new Promise(res => setTimeout(() => res({ ok: true, status: 200, json: async () => ({ status: 'CONFIRMED' }) }), 1500));
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'PENDING' }) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  vm.runInContext('resetFlow(); state.attemptId = "TA"; localStorage.setItem("loopbase_token", "A-token"); ownedToken = "A-token"; pollOnce();', sandbox);
  await sleep(1700);                             // TA CONFIRMED（1.5s）→ completeLogin('TA') 在途（4s）
  vm.runInContext('startLogin()', sandbox);      // B 接管
  await sleep(4500);                             // 共 6.2s：旧 complete 回包（5.5s）已到达
  const afterE = vm.runInContext(`({
    attemptId: state.attemptId,
    token: localStorage.getItem('loopbase_token'),
    done: !document.getElementById('view-done').hidden
  })`, sandbox);
  assert.strictEqual(afterE.token, 'B-token', 'T-E: 旧 complete 不得覆盖新 token');
  assert.strictEqual(afterE.attemptId, 'TB', 'T-E: 旧 complete 不得改写新 attemptId');
  assert.strictEqual(afterE.done, false, 'T-E: 不得切到完成视图');
  assert.strictEqual(sandbox.location.href, '', 'T-E: 旧 complete 不得跳转 tenants.html');
  vm.runInContext('stopTimers()', sandbox);
  console.log('T-E OK  旧 complete 迟到回包 → 新流程 token/attemptId/视图不变、不跳转');

  /* --- T-F：旧发起迟到失败不得遮蔽新流程（flowSeq 守卫 catch 分支） --- */
  let pcCalls = 0;
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc')) {
      pcCalls++;
      if (pcCalls === 1)
        return new Promise(res => setTimeout(() => res({ ok: false, status: 500, json: async () => ({ message: 'boom' }) }), 3000));
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'B-token', attemptId: 'TB', confirmCode: '111222', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
    }
    if (u.includes('login-confirmation/status'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'PENDING' }) });
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  vm.runInContext('resetFlow()', sandbox);
  els.phone.value = '13800138000';
  vm.runInContext('startLogin()', sandbox);      // A（延迟 500）
  await sleep(100);
  vm.runInContext('startLogin()', sandbox);      // B（立即成功）→ waiting
  await sleep(3400);                             // A 的 500 已到达
  const afterF = vm.runInContext(`({
    attemptId: state.attemptId,
    token: localStorage.getItem('loopbase_token'),
    waiting: !document.getElementById('view-waiting').hidden,
    failed: !document.getElementById('view-failed').hidden
  })`, sandbox);
  assert.strictEqual(afterF.attemptId, 'TB', 'T-F: 旧发起失败不得改动新 attemptId');
  assert.strictEqual(afterF.token, 'B-token', 'T-F: 旧发起失败不得改动新 token');
  assert.strictEqual(afterF.waiting, true, 'T-F: 等待视图保持');
  assert.strictEqual(afterF.failed, false, 'T-F: 不得被旧失败覆盖为 failed');
  vm.runInContext('stopTimers()', sandbox);
  console.log('T-F OK  旧发起迟到 500 → 新流程保持 waiting，不被覆盖为 failed');

  /* --- T-G：迟到取消不得清空新流程 --- */
  pcCalls = 0;
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc')) {
      pcCalls++;
      const second = pcCalls >= 2;
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: second ? 'C-token' : 'B-token', attemptId: second ? 'TC' : 'TB', confirmCode: '111222', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
    }
    if (u.includes('login-confirmation/cancel'))
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200, json: async () => ({}) }), 3000));
    if (u.includes('login-confirmation/status'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'PENDING' }) });
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  vm.runInContext('resetFlow()', sandbox);
  vm.runInContext('startLogin()', sandbox);      // 先到等待（TB）
  await sleep(100);
  els['btn-cancel'].listeners.click();           // 取消在途（3s）
  await sleep(100);
  vm.runInContext('startLogin()', sandbox);      // 新发起 C（TC）
  await sleep(3400);                             // 旧取消回包（3s）已到达
  const afterG = vm.runInContext(`({
    attemptId: state.attemptId,
    token: localStorage.getItem('loopbase_token'),
    waiting: !document.getElementById('view-waiting').hidden,
    idle: !document.getElementById('view-idle').hidden
  })`, sandbox);
  assert.strictEqual(afterG.attemptId, 'TC', 'T-G: 迟到取消不得清空新 attemptId');
  assert.strictEqual(afterG.token, 'C-token', 'T-G: 迟到取消不得清空新 token');
  assert.strictEqual(afterG.waiting, true, 'T-G: 新流程等待视图保持');
  assert.strictEqual(afterG.idle, false, 'T-G: 不得被旧取消带回表单');
  vm.runInContext('stopTimers()', sandbox);
  console.log('T-G OK  迟到取消回包 → 新流程 token/attemptId/视图保持');

  assert.strictEqual(activeTimers.size, 0, '全部场景后不得残留定时器（串行轮询纪律）');

  /* --- T-H/T-I：tenants 页（api.js + tenants.js 沙箱）会话守卫（Terra P1） --- */
  const tEls = {}, tStore = {};
  const tSandbox = {
    document: { getElementById: id => (tEls[id] || (tEls[id] = {
      hidden: true, textContent: '', value: '',
      listeners: {},
      addEventListener(type, fn) { this.listeners[type] = fn; }
    })) },
    localStorage: {
      getItem: k => (k in tStore ? tStore[k] : null),
      setItem: (k, v) => { tStore[k] = String(v); },
      removeItem: k => { delete tStore[k]; }
    },
    window: { addEventListener() {} },
    location: { href: '' },
    fetch: null,
    setTimeout, clearTimeout, Date, console, encodeURIComponent, Math, Promise, JSON
  };
  vm.createContext(tSandbox);
  tStore.loopbase_token = 'seed-token';            // 页载入即 loadPage()：预置会话避免误跳登录
  tSandbox.fetch = () => Promise.resolve({ ok: true, status: 200,
    json: async () => ({ kind: 'PLATFORM_ADMIN', restricted: false, phoneTail: '8000' }) });
  vm.runInContext(apiSrc, tSandbox);
  vm.runInContext(tenantsSrc, tSandbox);
  await sleep(100);   // 等载入时 loadPage() 的异步渲染完成（vm 上下文微任务排干；真实浏览器无此约束）
  assert.strictEqual(tSandbox.location.href, '', 'T-H: 载入时带会话不得跳回登录页');
  assert.ok(tEls['me'].textContent.includes('平台管理员'), 'T-H: 载入即渲染当前会话信息');

  /* --- T-H：tenants 迟到退出不得清除期间换入的新 token（Terra P1-1 会话隔离） ---
   * 轮 12 重构：退出守卫新增「点击时归属核对」后，测迟到回包侧须让本页拥有点击时的
   * token——原写法（载入 seed 后 setItem A）在新守卫下请求根本不会发出，迟到回包
   * 侧失义。改为独立页面上下文载入 A-token（pageToken=A），退出在途期间换入 B。 */
  const makeTenantsPage = (initialToken, fetchMock) => {
    const pEls = {}, pQueryEls = {}, pStore = {};
    const pSandbox = {
      document: { getElementById: id => (pEls[id] || (pEls[id] = {
        hidden: true, textContent: '', value: '',
        listeners: {},
        addEventListener(type, fn) { this.listeners[type] = fn; },
        reset() {}
      })), querySelector: selector => (pQueryEls[selector] || (pQueryEls[selector] = {
        hidden: true, textContent: '', disabled: false
      })) },
      localStorage: {
        getItem: k => (k in pStore ? pStore[k] : null),
        setItem: (k, v) => { pStore[k] = String(v); },
        removeItem: k => { delete pStore[k]; }
      },
      window: { addEventListener() {} },
      location: { href: '' },
      fetch: fetchMock,
      FormData: class { constructor(form) { return form.values; } },
      setTimeout, clearTimeout, Date, console, encodeURIComponent, Math, Promise, JSON
    };
    vm.createContext(pSandbox);
    pStore.loopbase_token = initialToken;
    vm.runInContext(apiSrc, pSandbox);
    vm.runInContext(tenantsSrc, pSandbox);
    return { pSandbox, pEls, pStore };
  };

  let hLogouts = 0;
  const hPage = makeTenantsPage('A-token', (url) => {
    const u = String(url);
    if (u.includes('/api/session/logout')) {
      hLogouts++;
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200, json: async () => ({}) }), 3000));
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  });
  hPage.pEls['btn-logout'].listeners.click();      // A 退出在途（3s）——点击时本页拥有 A-token
  hPage.pStore.loopbase_token = 'B-token';         // 期间另一标签页换入新会话 B
  await sleep(3400);                               // 旧退出回包（3s）已到达
  assert.strictEqual(hLogouts, 1, 'T-H: 退出请求确已发出（点击时归属成立，守卫断言非空）');
  assert.strictEqual(hPage.pStore.loopbase_token, 'B-token', 'T-H: 迟到退出不得清除换入的新 token');
  assert.strictEqual(hPage.pSandbox.location.href, '', 'T-H: 不得因旧退出跳回登录页');
  // 正向对照：同 token 退出（无换入）→ 正常清除并回登录页（证明退出异步续行确实运行）
  let h2Logouts = 0;
  const h2Page = makeTenantsPage('D-token', (url) => {
    const u = String(url);
    if (u.includes('/api/session/logout')) {
      h2Logouts++;
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200, json: async () => ({}) }), 500));
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  });
  h2Page.pEls['btn-logout'].listeners.click();
  await sleep(1000);
  assert.strictEqual(h2Logouts, 1, 'T-H: 正向退出请求已发出');
  assert.strictEqual(h2Page.pStore.loopbase_token, undefined, 'T-H: 同 token 退出正常清除 token');
  assert.strictEqual(h2Page.pSandbox.location.href, 'login.html', 'T-H: 同 token 退出正常跳回登录页');
  console.log('T-H OK  tenants 迟到退出 → 期间换入的新 token 保留、不跳转；同 token 退出正常清除');

  /* --- T-I：tenants 迟到 /api/me 成功响应不得覆盖新会话信息（Terra P1-2 反例） --- */
  tSandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/me'))
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200,
        json: async () => ({ kind: 'PLATFORM', restricted: true, phoneTail: '1111' }) }), 3000));
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  const beforeMe = tEls['me'].textContent;         // 载入渲染的会话信息（基线）
  vm.runInContext('localStorage.setItem("loopbase_token", "A-token"); loadPage();', tSandbox);  // A 的 /api/me 在途
  tStore.loopbase_token = 'B-token';               // 期间换入新会话 B
  await sleep(3400);                               // 旧 A 的 /api/me 成功回包已到达
  assert.strictEqual(tEls['me'].textContent, beforeMe, 'T-I: 迟到 /api/me 不得把页面信息覆盖回旧会话');
  // 正向对照：当前 token 的 /api/me（延迟回包）到点正常渲染（证明 /api/me 异步续行确实运行）
  tSandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/me'))
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200,
        json: async () => ({ kind: 'PLATFORM_ADMIN', restricted: false, phoneTail: '8000' }) }), 1000));
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  vm.runInContext('localStorage.setItem("loopbase_token", "C-token"); loadPage();', tSandbox);
  await sleep(1500);
  assert.ok(tEls['me'].textContent.includes('平台管理员') && tEls['me'].textContent.includes('8000'), 'T-I: 当前会话 /api/me（延迟回包）正常渲染');
  console.log('T-I OK  tenants 迟到 /api/me 不覆盖新会话信息；当前会话（延迟回包）正常渲染');

  /* --- T-P：tenants 退出归属守卫（Sol 轮 12 P1，自查发现）——本页载入后共享 token
   *     被其他标签页换入新会话，再点「退出登录」：不得携带新 token 注销（服务端会
   *     吊销别人会话）、不得清除它，只回登录页。与 T-H 互补：T-H 钉「发出后换入」
   *     （迟到回包守卫），本轮钉「换入后才点」（点击时归属守卫）。 --- */
  let pLogouts = 0;
  const pPage = makeTenantsPage('A-full-token', (url) => {
    const u = String(url);
    if (u.includes('/api/session/logout')) {
      pLogouts++;
      return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
    }
    return Promise.resolve({ ok: true, status: 200,
      json: async () => ({ kind: 'PLATFORM_ADMIN', restricted: false, phoneTail: '8000' }) });
  });
  await sleep(100);                                 // 等载入 loadPage() 排干
  pPage.pStore.loopbase_token = 'B-token';          // 期间另一标签页完成新登录换入 B-token
  pPage.pEls['btn-logout'].listeners.click();       // 旧 A 页面点「退出登录」
  await sleep(200);                                 // 异步 handler 微任务排干
  assert.strictEqual(pLogouts, 0, 'T-P: 不得携带 B-token 发出 logout（会吊销 B 的服务端会话）');
  assert.strictEqual(pPage.pStore.loopbase_token, 'B-token', 'T-P: B-token 保留（不清共享 token）');
  assert.strictEqual(pPage.pSandbox.location.href, 'login.html', 'T-P: 本页只回登录页');
  console.log('T-P OK  换入后点退出 → 零 logout 请求、B-token 保留、只回登录页');

  /* --- T-U：同页开通接管在途退出（Terra T10 P1）——A 退出请求在途；同页提交开通
   * B（token 未变但 flowSeq 递增）；A 成功回包不得清 token 或跳登录。判别力：473c2f9
   * 的退出回包只检查 token，因 token 未变会清除 B 正在使用的会话并跳登录。 --- */
  let uLogout = 0, uCreate = 0, finishLogout;
  const uPage = makeTenantsPage('same-token', (url, options) => {
    const u = String(url);
    if (u.includes('/api/session/logout')) {
      uLogout++;
      return new Promise(resolve => { finishLogout = resolve; });
    }
    if (u.includes('/api/admin/tenants') && options && options.method === 'POST') {
      uCreate++;
      return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => (
      u.includes('/api/me')
        ? { kind: 'PLATFORM_ADMIN', restricted: false, phoneTail: '8000' }
        : []
    ) });
  });
  await sleep(50);                                 // 首次 /api/me 与列表加载排干
  uPage.pEls['btn-logout'].listeners.click();      // A：退出在途
  const uForm = uPage.pEls['tenant-create-form'];
  uForm.values = [['name', 'B诊所'], ['businessType', 'CLINIC'], ['ownerPhone', '13800138000']];
  uForm.listeners.submit({ preventDefault() {}, currentTarget: uForm }); // B：同 token 的新流程接管
  await sleep(50);
  assert.strictEqual(uLogout, 1, 'T-U: A 退出请求已在途（前提）');
  assert.strictEqual(uCreate, 1, 'T-U: B 开通请求已发出并接管流程（前提）');
  finishLogout({ ok: true, status: 200, json: async () => ({}) });
  await sleep(50);
  assert.strictEqual(uPage.pStore.loopbase_token, 'same-token', 'T-U: 旧退出回包不得清除 B 仍使用的 token');
  assert.strictEqual(uPage.pSandbox.location.href, '', 'T-U: 旧退出回包不得跳登录页');
  console.log('T-U OK 同页开通接管在途退出 → 同 token 保留、不跳登录');

  /* --- T-V：换入后提交开通（M2 里程碑复审 P1，独立复现）——本页载入后共享 token 被
   *     其他标签页换入新管理员会话，再提交开通表单：不得以新会话身份发出 POST（载荷
   *     是旧页填写的诊所/老板信息，开通与审计操作人随之错置）、不得清除它，只回登录页。
   *     与 T-P 互补（T-P 钉 logout 入口的点击时归属，本轮钉 create 提交入口）。
   *     判别力：9ee5576 的 create 提交重读共享 token → 实测以 Bearer admin-B 发出
   *     POST 1 次，且事后 owns(token, seq) 因捕获即 B 而放行 → 零 POST 断言失败。
   *     正向对照：本页 token 未被替换 → 正常开通（POST 携带本页 token、成功反馈、
   *     表单重置）。 --- */
  let vCreate = 0;
  const vPage = makeTenantsPage('admin-A', (url, options) => {
    const u = String(url);
    if (u.includes('/api/admin/tenants') && options && options.method === 'POST') {
      vCreate++;
      return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => (
      u.includes('/api/me')
        ? { kind: 'PLATFORM_ADMIN', restricted: false, phoneTail: '8000' }
        : []
    ) });
  });
  await sleep(50);                                 // 载入 loadPage() 排干
  vPage.pStore.loopbase_token = 'admin-B';         // 另一标签页以管理员 B 登录换入新会话
  const vForm = vPage.pEls['tenant-create-form'];
  vForm.values = [['name', '旧页诊所'], ['businessType', 'CLINIC'], ['ownerPhone', '13800138000']];
  vForm.listeners.submit({ preventDefault() {}, currentTarget: vForm });   // 旧 A 页提交开通表单
  await sleep(200);
  assert.strictEqual(vCreate, 0, 'T-V: 旧页不得以换入的 B 会话发出开通 POST');
  assert.strictEqual(vPage.pStore.loopbase_token, 'admin-B', 'T-V: B-token 保留（不清共享 token）');
  assert.strictEqual(vPage.pSandbox.location.href, 'login.html', 'T-V: 旧页只回登录页');
  // 正向对照：本页 token 未被替换 → 正常开通（POST 携带本页 token、成功反馈、表单重置）
  let v2Create = 0, v2Auth = null, v2Reset = false;
  const v2Page = makeTenantsPage('admin-C', (url, options) => {
    const u = String(url);
    if (u.includes('/api/admin/tenants') && options && options.method === 'POST') {
      v2Create++;
      v2Auth = options.headers.Authorization;
      return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => (
      u.includes('/api/me')
        ? { kind: 'PLATFORM_ADMIN', restricted: false, phoneTail: '8000' }
        : []
    ) });
  });
  const v2Form = v2Page.pEls['tenant-create-form'];
  v2Form.reset = () => { v2Reset = true; };
  v2Form.values = [['name', 'C诊所'], ['businessType', 'CLINIC'], ['ownerPhone', '13800138001']];
  v2Form.listeners.submit({ preventDefault() {}, currentTarget: v2Form });
  await sleep(200);
  assert.strictEqual(v2Create, 1, 'T-V: 同 token 提交正常发出开通 POST（正向对照）');
  assert.strictEqual(v2Auth, 'Bearer admin-C', 'T-V: POST 携带本页持有的 token（归属锚 = pageToken）');
  assert.strictEqual(v2Reset, true, 'T-V: 成功后表单重置');
  assert.strictEqual(
    v2Page.pSandbox.document.querySelector('[data-tenant-feedback="success"]').textContent,
    '诊所已开通', 'T-V: 成功反馈如实展示');
  console.log('T-V OK 换入后提交开通 → 零 POST、B-token 保留、只回登录页；同 token 正常开通（POST 携带本页 token）');

  /* --- T-W：守卫后、Authorization 读取前的中途变值（Sol 复审收口）——守卫以本页
   *     pageToken 通过后、api() 读 Authorization 前共享 token 被换入 B：POST 的
   *     Authorization 必须仍锚定本页 pageToken，不得随重读漂移（载荷是本页填写的
   *     诊所/老板信息，身份随 token 漂移即开通与审计操作人错置）。
   *     构造说明：真实浏览器跨标签 localStorage 写入只在本页任务/微任务边界生效
   *     （storage 事件异步派发），同步块内两次读取必得同值；本反例以「按读取次序
   *     变值」的 getItem 钉构造级契约——POST 归属锚由调用方传入而非重读共享存储，
   *     与 T-V（任务边界换入 → 守卫拦截）互补。
   *     判别力：f6ec43f 的 api() 在守卫后重读共享 token → 实测 Authorization=
   *     Bearer admin-B（守卫读 admin-A 通过、POST 已发出）→ 归属锚断言失败。 --- */
  let wCreate = 0, wAuth = null, wReset = false;
  const wPage = makeTenantsPage('admin-A', (url, options) => {
    const u = String(url);
    if (u.includes('/api/admin/tenants') && options && options.method === 'POST') {
      wCreate++;
      wAuth = options.headers.Authorization;
      return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => (
      u.includes('/api/me')
        ? { kind: 'PLATFORM_ADMIN', restricted: false, phoneTail: '8000' }
        : []
    ) });
  });
  await sleep(50);                                 // 载入 loadPage() 排干（此前均为诚实读取）
  const wForm = wPage.pEls['tenant-create-form'];
  wForm.reset = () => { wReset = true; };
  // 「按读取次序变值」的 getItem：提交同步块内第 1 次读（守卫）返回本页 admin-A，
  // 其后读取（api() 的 Authorization 重读、事后 owns）返回换入的 admin-B
  let wReads = 0;
  wPage.pSandbox.localStorage.getItem = () => {
    wReads++;
    return wReads === 1 ? 'admin-A' : 'admin-B';
  };
  wForm.values = [['name', 'A页诊所'], ['businessType', 'CLINIC'], ['ownerPhone', '13800138002']];
  wForm.listeners.submit({ preventDefault() {}, currentTarget: wForm });   // 守卫读 A 通过后提交
  await sleep(200);
  assert.strictEqual(wCreate, 1, 'T-W: 守卫通过 → POST 已发出（本反例钉请求身份，非拦截）');
  assert.strictEqual(wAuth, 'Bearer admin-A', 'T-W: POST Authorization 锚定本页 pageToken（不随守卫后的重读漂移）');
  assert.strictEqual(wReset, false, 'T-W: 事后 owns 失配（token 已变）→ 迟到成功回包不落地');
  assert.strictEqual(
    wPage.pSandbox.document.querySelector('[data-tenant-feedback="success"]').textContent,
    '', 'T-W: 迟到成功回包不写成功反馈');
  assert.strictEqual(wPage.pSandbox.location.href, '', 'T-W: 守卫通过时不误跳登录页');
  console.log('T-W OK 守卫后中途变值 → POST Authorization 仍锚定本页 pageToken；迟到回包不落地、不误跳登录');

  /* --- T-J：跨标签——旧标签 A 的失效收口不得删除 B 标签的新 token（Sol P1-B 反例×3） --- */
  // B 标签：独立 JS state（独立 vm 上下文 + app.js 副本），与 A 共享同一 localStorage store
  const bEls = {};
  const bSandbox = {
    document: { getElementById: id => (bEls[id] || (bEls[id] = {
      hidden: true, textContent: '', value: '',
      listeners: {},
      addEventListener(type, fn) { this.listeners[type] = fn; }
    })) },
    localStorage: {
      getItem: k => (k in store ? store[k] : null),
      setItem: (k, v) => { store[k] = String(v); },
      removeItem: k => { delete store[k]; }
    },
    window: { addEventListener() {} },
    location: { href: '' },
    fetch: null,
    setTimeout, clearTimeout, setInterval, clearInterval,   // 原始定时器（B 尾部 stopTimers 收口）
    Date, console, encodeURIComponent, Math, Promise, JSON
  };
  vm.createContext(bSandbox);
  vm.runInContext(apiSrc, bSandbox);
  vm.runInContext(appSrc, bSandbox);

  /* 公共装配：A 发起并轮询（status 延迟终态），B 新登录换入 B-token */
  async function runTabJ(terminalSetup, label) {
    delete store.loopbase_token;
    vm.runInContext('resetFlow();', sandbox);               // A 清场
    vm.runInContext('resetFlow();', bSandbox);              // B 清场
    sandbox.fetch = (url) => {
      const u = String(url);
      if (u.includes('/api/auth/login/pc'))
        return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'A-token', attemptId: 'TA', confirmCode: '111111', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
      if (u.includes('login-confirmation/status'))
        return new Promise(res => setTimeout(() => res(terminalSetup), 3000));   // A 轮询迟到终态
      return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
    };
    bSandbox.fetch = (url) => {
      const u = String(url);
      if (u.includes('/api/auth/login/pc'))
        return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'B-token', attemptId: 'TB', confirmCode: '222222', phoneTail: '8001', expiresAt: '2026-09-11T01:00:00Z' }) });
      if (u.includes('login-confirmation/status'))
        return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'PENDING' }) });
      return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
    };
    els.phone.value = '13800138000';
    vm.runInContext('startLogin()', sandbox);               // A：获得并持有 A-token，开始轮询
    bEls.phone.value = '13900139000';
    vm.runInContext('startLogin()', bSandbox);              // B：新登录写入 B-token（共享 localStorage）
    await sleep(100);
    assert.strictEqual(store.loopbase_token, 'B-token', 'T-J: B 新登录已写入 B-token（前提成立）');
    await sleep(3300);                                      // A 的迟到终态（3s）已到达
    const afterJ = vm.runInContext(`({
      attemptId: state.attemptId,
      invalid: !document.getElementById('view-invalid').hidden,
      msg: document.getElementById('invalid-message').textContent,
      pollTimer: state.pollTimer
    })`, sandbox);
    assert.strictEqual(afterJ.attemptId, null, 'T-J: A 失效收口清自己的 attempt');
    assert.strictEqual(afterJ.invalid, true, 'T-J: A 显示失效视图');
    assert.ok(afterJ.msg.includes('该确认已失效'), 'T-J: A 失效文案符合既有页面语义');
    assert.strictEqual(afterJ.pollTimer, null, 'T-J: A 停止轮询');
    assert.strictEqual(store.loopbase_token, 'B-token', 'T-J: A 失效收口不得删除 B-token（Sol P1-B）');
    assert.strictEqual(vm.runInContext('state.attemptId', bSandbox), 'TB', 'T-J: B 流程不受影响');
    vm.runInContext('stopTimers()', bSandbox);
    console.log(label + ' OK  A 迟到 ' + label + ' 收口 → B-token 保留、A 显示失效视图');
  }
  await runTabJ({ ok: false, status: 401, json: async () => ({ error: 'unauthorized' }) }, '401');
  await runTabJ({ ok: true, status: 200, json: async () => ({ status: 'VOIDED' }) }, 'VOIDED');
  await runTabJ({ ok: true, status: 200, json: async () => ({ status: 'CANCELLED' }) }, 'CANCELLED');

  /* --- T-K：正向对照——本标签 token 未被替换时，失效收口仍正常清除它（Sol P1-B） --- */
  delete store.loopbase_token;
  vm.runInContext('resetFlow();', sandbox);
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'D-token', attemptId: 'TD', confirmCode: '333333', phoneTail: '8002', expiresAt: '2026-09-11T01:00:00Z' }) });
    if (u.includes('login-confirmation/status'))
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200, json: async () => ({ status: 'VOIDED' }) }), 1500));
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  els.phone.value = '13800138000';
  vm.runInContext('startLogin()', sandbox);                 // D：获得并持有 D-token
  await sleep(100);
  assert.strictEqual(store.loopbase_token, 'D-token', 'T-K: 本标签 token 已写入');
  await sleep(1700);                                        // VOIDED（1.5s）→ 失效收口
  assert.strictEqual(store.loopbase_token, undefined, 'T-K: 本标签 token 未被替换 → clearOwnedToken 正常清除');
  const afterK = vm.runInContext(`({
    attemptId: state.attemptId,
    invalid: !document.getElementById('view-invalid').hidden
  })`, sandbox);
  assert.strictEqual(afterK.attemptId, null, 'T-K: 流程复位');
  assert.strictEqual(afterK.invalid, true, 'T-K: 失效视图');
  console.log('T-K OK  本标签 token 未被替换 → VOIDED 收口正常清除（正向对照）');

  /* --- T-L/T-M/T-N：跨标签越权请求守卫（Sol 累计 P1）——B 换入新 token 后，旧 A 的
   *     下一轮 status / complete / cancel 不得携带 B-token 发出（401 会让 api.js 按
   *     「本请求使用的 token」合法清掉它）；守卫失守 → 零新请求、B-token 保留、A 只收口
   *     自己的 attempt/timer 并显示失效视图。与 T-J 互补：T-J 钉「请求在途时 B 换入」
   *     （api.js 捕获 token 守卫负责），本轮钉「请求发出前 B 已换入」（归属守卫负责）。 --- */
  const bLoginFetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'B-token', attemptId: 'TB', confirmCode: '222222', phoneTail: '8001', expiresAt: '2026-09-11T01:00:00Z' }) });
    if (u.includes('login-confirmation/status'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'PENDING' }) });
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  const bTakeOver = async () => {
    bSandbox.fetch = bLoginFetch;
    bEls.phone.value = '13900139000';
    vm.runInContext('startLogin()', bSandbox);   // B 标签完成新登录 → 共享 localStorage 写入 B-token
    await sleep(100);                            // 等异步 startLogin 写入完成（回包续行在微任务）
  };

  /* --- T-L：A 首轮 PENDING 排下一轮后 B 换入——A 下一轮不得发第二个旧 status 请求 --- */
  let aStatusCalls = 0;
  delete store.loopbase_token;
  vm.runInContext('resetFlow();', sandbox);
  vm.runInContext('resetFlow();', bSandbox);
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'A-token', attemptId: 'TA', confirmCode: '111111', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
    if (u.includes('login-confirmation/status')) {
      aStatusCalls++;
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'PENDING' }) });   // 首轮 PENDING → 排定 2500ms 后下一轮
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  els.phone.value = '13800138000';
  vm.runInContext('startLogin()', sandbox);      // A：获得 A-token / TA，首轮 PENDING，下一轮已排定
  await sleep(100);
  assert.strictEqual(aStatusCalls, 1, 'T-L: 首轮 status 已发出（前提）');
  await bTakeOver();
  assert.strictEqual(store.loopbase_token, 'B-token', 'T-L: B-token 已换入（前提成立）');
  await sleep(3000);                             // A 的下一轮（2500ms）已触发
  const afterL = vm.runInContext(`({
    attemptId: state.attemptId,
    invalid: !document.getElementById('view-invalid').hidden,
    msg: document.getElementById('invalid-message').textContent,
    pollTimer: state.pollTimer
  })`, sandbox);
  assert.strictEqual(aStatusCalls, 1, 'T-L: A 下一轮不得携带 B-token 发第二个旧 status 请求');
  assert.strictEqual(afterL.attemptId, null, 'T-L: A 清自己的 attempt');
  assert.strictEqual(afterL.pollTimer, null, 'T-L: A 停止轮询定时器');
  assert.strictEqual(afterL.invalid, true, 'T-L: A 显示既有失效视图');
  assert.ok(afterL.msg.includes('该确认已失效'), 'T-L: A 失效文案符合既有页面语义');
  assert.strictEqual(store.loopbase_token, 'B-token', 'T-L: B-token 保留');
  assert.strictEqual(vm.runInContext('state.attemptId', bSandbox), 'TB', 'T-L: B 流程不受影响');
  vm.runInContext('stopTimers()', bSandbox);
  console.log('T-L OK  B 换入后 A 下一轮 → 零新 status 请求、B-token 保留、A 失效收口');

  /* --- T-M：A 已 CONFIRMED、B 在 complete 请求前换入——不得发 complete 请求 --- */
  let mComplete = 0;
  delete store.loopbase_token;
  vm.runInContext('resetFlow();', sandbox);
  vm.runInContext('resetFlow();', bSandbox);
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'A-token', attemptId: 'TA', confirmCode: '111111', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
    if (u.includes('login-confirmation/status'))
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200, json: async () => ({ status: 'CONFIRMED' }) }), 1500));   // CONFIRMED 在 B 换入之后到达
    if (u.includes('login-confirmation/complete')) {
      mComplete++;
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'A-full-token', kind: 'PLATFORM_ADMIN', expiresAt: '2026-09-11T02:00:00Z' }) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  els.phone.value = '13800138000';
  vm.runInContext('startLogin()', sandbox);      // A：A-token / TA，status 在途（1.5s → CONFIRMED）
  await sleep(100);
  await bTakeOver();
  assert.strictEqual(store.loopbase_token, 'B-token', 'T-M: B-token 在 complete 前已换入（前提成立）');
  await sleep(1700);                             // A 的 CONFIRMED 到达 → completeLogin 守卫
  const afterM = vm.runInContext(`({
    attemptId: state.attemptId,
    invalid: !document.getElementById('view-invalid').hidden,
    pollTimer: state.pollTimer
  })`, sandbox);
  assert.strictEqual(mComplete, 0, 'T-M: 不得发出 complete 请求（守卫先于 api()）');
  assert.strictEqual(afterM.attemptId, null, 'T-M: A 清自己的 attempt');
  assert.strictEqual(afterM.pollTimer, null, 'T-M: A 定时器已停');
  assert.strictEqual(afterM.invalid, true, 'T-M: A 显示既有失效视图');
  assert.strictEqual(store.loopbase_token, 'B-token', 'T-M: B-token 保留');
  assert.strictEqual(sandbox.location.href, '', 'T-M: 不得跳转 tenants.html');
  assert.strictEqual(vm.runInContext('state.attemptId', bSandbox), 'TB', 'T-M: B 流程不受影响');
  vm.runInContext('stopTimers()', bSandbox);
  console.log('T-M OK  CONFIRMED 后 B 换入 → 零 complete 请求、B-token 保留、A 失效收口、不跳转');

  /* --- T-N：B 在旧 A 点击 cancel 前已换入——不得发 cancel 请求 --- */
  let nCancel = 0;
  delete store.loopbase_token;
  vm.runInContext('resetFlow();', sandbox);
  vm.runInContext('resetFlow();', bSandbox);
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'A-token', attemptId: 'TA', confirmCode: '111111', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
    if (u.includes('login-confirmation/status'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'PENDING' }) });
    if (u.includes('login-confirmation/cancel')) {
      nCancel++;
      return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  els.phone.value = '13800138000';
  vm.runInContext('startLogin()', sandbox);      // A：等待中（PENDING 轮询 + 倒计时）
  await sleep(100);
  await bTakeOver();
  await sleep(100);
  els['btn-cancel'].listeners.click();           // 旧 A 点击取消
  await sleep(200);                              // 异步 handler 微任务排干
  const afterN = vm.runInContext(`({
    attemptId: state.attemptId,
    invalid: !document.getElementById('view-invalid').hidden,
    msg: document.getElementById('invalid-message').textContent,
    pollTimer: state.pollTimer
  })`, sandbox);
  assert.strictEqual(nCancel, 0, 'T-N: 不得发出 cancel 请求（守卫先于 api()）');
  assert.strictEqual(afterN.attemptId, null, 'T-N: A 清自己的 attempt');
  assert.strictEqual(afterN.pollTimer, null, 'T-N: A 停止轮询/倒计时定时器');
  assert.strictEqual(afterN.invalid, true, 'T-N: A 显示既有失效视图');
  assert.ok(afterN.msg.includes('该确认已失效'), 'T-N: A 失效文案符合既有页面语义');
  assert.strictEqual(store.loopbase_token, 'B-token', 'T-N: B-token 保留');
  assert.strictEqual(vm.runInContext('state.attemptId', bSandbox), 'TB', 'T-N: B 流程不受影响');
  vm.runInContext('stopTimers()', bSandbox);
  console.log('T-N OK  B 换入后旧 A 点取消 → 零 cancel 请求、B-token 保留、A 失效收口');

  /* --- T-O：complete 在途换入（Sol 轮 11 P1）——A 的 complete 已发出（用 A-token），
   *     期间 B 换入 B-token，A 成功回包到达：不得把 B-token 覆盖成 A-full-token、
   *     不得跳转，只本标签失效收口；B 流程不受影响。与 T-M 互补：T-M 钉「发 complete
   *     前换入」（请求都不发），本轮钉「发出去之后换入」（回包不落地写）。 --- */
  let oComplete = 0;
  delete store.loopbase_token;
  vm.runInContext('resetFlow();', sandbox);
  vm.runInContext('resetFlow();', bSandbox);
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'A-token', attemptId: 'TA', confirmCode: '111111', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
    if (u.includes('login-confirmation/status'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'CONFIRMED' }) });   // 立即 CONFIRMED → complete 用 A-token 发出
    if (u.includes('login-confirmation/complete')) {
      oComplete++;
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200,
        json: async () => ({ token: 'A-full-token', kind: 'PLATFORM_ADMIN', expiresAt: '2026-09-11T02:00:00Z' }) }), 1500));   // 在途期间 B 换入
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  els.phone.value = '13800138000';
  vm.runInContext('startLogin()', sandbox);      // A：A-token / TA → CONFIRMED → complete 在途（1.5s）
  await sleep(100);
  assert.strictEqual(oComplete, 1, 'T-O: complete 已用 A-token 发出（前提）');
  await bTakeOver();                             // 在途期间 B 标签换入 B-token
  assert.strictEqual(store.loopbase_token, 'B-token', 'T-O: B-token 在 complete 回包前已换入（前提成立）');
  await sleep(1700);                             // A 的 complete 成功回包到达
  const afterO = vm.runInContext(`({
    attemptId: state.attemptId,
    invalid: !document.getElementById('view-invalid').hidden,
    msg: document.getElementById('invalid-message').textContent,
    pollTimer: state.pollTimer
  })`, sandbox);
  assert.strictEqual(oComplete, 1, 'T-O: complete 恰一次（无重试）');
  assert.strictEqual(afterO.attemptId, null, 'T-O: A 清自己的 attempt');
  assert.strictEqual(afterO.pollTimer, null, 'T-O: A 定时器已停');
  assert.strictEqual(afterO.invalid, true, 'T-O: A 显示既有失效视图');
  assert.ok(afterO.msg.includes('该确认已失效'), 'T-O: A 失效文案符合既有页面语义');
  assert.strictEqual(store.loopbase_token, 'B-token', 'T-O: complete 成功回包不得覆盖 B-token');
  assert.strictEqual(sandbox.location.href, '', 'T-O: 不得跳转 tenants.html');
  assert.strictEqual(vm.runInContext('state.attemptId', bSandbox), 'TB', 'T-O: B 流程不受影响');
  vm.runInContext('stopTimers()', bSandbox);
  console.log('T-O OK  complete 在途换入 → 成功回包不覆盖 B-token、不跳转、A 失效收口');

  /* --- T-Q：取消在途时旧 status CONFIRMED 不得触发 complete（Terra 轮 13 P1）——
   *     A 处于等待态、status(A) 在途；用户点取消（cancel 回包 3s 延迟未返回）；status(A)
   *     返回 CONFIRMED → 不得调 /complete、不得写入全权 token、不得跳转 tenants.html；
   *     cancel 回包到达后旧流程正常收口回表单。判别力：旧基线（5801687）status 回包只核
   *     attemptId（取消只增 flowSeq 不改 attemptId）→ completeLogin 被调 → complete 发出、
   *     全权 token 写入、跳转——三条主断言全失败。 --- */
  let qComplete = 0, qCancel = 0;
  delete store.loopbase_token;
  vm.runInContext('resetFlow();', sandbox);
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'A-token', attemptId: 'TA', confirmCode: '111111', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
    if (u.includes('login-confirmation/status'))
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200, json: async () => ({ status: 'CONFIRMED' }) }), 1500));   // status 在途期间用户点取消
    if (u.includes('login-confirmation/cancel')) {
      qCancel++;
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200, json: async () => ({}) }), 3000));   // cancel 回包延迟（3s）未返回
    }
    if (u.includes('login-confirmation/complete')) {
      qComplete++;
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'A-full-token', kind: 'PLATFORM_ADMIN', expiresAt: '2026-09-11T02:00:00Z' }) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  els.phone.value = '13800138000';
  vm.runInContext('startLogin()', sandbox);      // A：等待态，首轮 status 在途（1.5s → CONFIRMED）
  await sleep(100);
  assert.strictEqual(qCancel, 0, 'T-Q: 前提——点击前无 cancel 请求');
  els['btn-cancel'].listeners.click();           // 用户点取消（cancel 3s 延迟在途）
  await sleep(100);
  assert.strictEqual(qCancel, 1, 'T-Q: cancel 请求已发出（前提）');
  await sleep(1600);                             // status(A) 返回 CONFIRMED（t≈1.7s，cancel 3s 未返回）
  assert.strictEqual(qComplete, 0, 'T-Q: 取消在途时旧 status CONFIRMED 不得调 /complete');
  assert.strictEqual(store.loopbase_token, 'A-token', 'T-Q: 不得写入全权 token（本标签受限会话保持不变）');
  assert.strictEqual(sandbox.location.href, '', 'T-Q: 不得跳转 tenants.html');
  await sleep(1500);                             // cancel 回包（3s）到达 → restart 收口回表单
  const afterQ = vm.runInContext(`({
    attemptId: state.attemptId,
    idle: !document.getElementById('view-idle').hidden,
    invalid: !document.getElementById('view-invalid').hidden,
    pollTimer: state.pollTimer
  })`, sandbox);
  assert.strictEqual(qComplete, 0, 'T-Q: 全程零 complete 请求');
  assert.strictEqual(afterQ.attemptId, null, 'T-Q: cancel 回包后旧流程正常收口（attempt 清空）');
  assert.strictEqual(afterQ.idle, true, 'T-Q: 收口后回到表单视图（用户点取消的诚实结果）');
  assert.strictEqual(afterQ.invalid, false, 'T-Q: 不得切失效视图（用户主动取消，非失效）');
  assert.strictEqual(afterQ.pollTimer, null, 'T-Q: 轮询定时器已停（不再排下一轮）');
  assert.strictEqual(store.loopbase_token, undefined, 'T-Q: 本标签受限 token 随收口正常清除');
  console.log('T-Q OK  取消在途 status CONFIRMED → 零 complete、无全权 token 写入、不跳转；cancel 回包后正常回表单');

  /* --- T-R：取消点击即停已排定轮询（Sol 轮 14 P1）——上一轮 PENDING 已排定下一轮
   *     timer（2500ms）→ 点击取消（cancel 回包 3s 延迟）→ timer 到点不得发第二个
   *     status 请求：旧实现（3f79ede）该轮以点击后代次发起（守卫不拦）、读到
   *     CONFIRMED 即 complete → 全权 token 写入 + 跳转；修复 = cancel 点击在 ++flowSeq
   *     后立即 stopTimers()。cancel 回包到达后正常收口回表单。 --- */
  let rStatus = 0, rComplete = 0;
  delete store.loopbase_token;
  vm.runInContext('resetFlow();', sandbox);
  sandbox.fetch = (url) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc'))
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'A-token', attemptId: 'TA', confirmCode: '111111', phoneTail: '8000', expiresAt: '2026-09-11T01:00:00Z' }) });
    if (u.includes('login-confirmation/status')) {
      rStatus++;
      if (rStatus === 1)
        return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'PENDING' }) });   // 首轮 PENDING → 排定 2500ms 下一轮
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ status: 'CONFIRMED' }) });   // 取消后 timer 若触发 → CONFIRMED（危险诱因）
    }
    if (u.includes('login-confirmation/cancel'))
      return new Promise(res => setTimeout(() => res({ ok: true, status: 200, json: async () => ({}) }), 3000));   // cancel 回包延迟（3s）未返回
    if (u.includes('login-confirmation/complete')) {
      rComplete++;
      return Promise.resolve({ ok: true, status: 200, json: async () => ({ token: 'A-full-token', kind: 'PLATFORM_ADMIN', expiresAt: '2026-09-11T02:00:00Z' }) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  els.phone.value = '13800138000';
  vm.runInContext('startLogin()', sandbox);      // A：首轮 status PENDING，下一轮 timer 已排定（2500ms）
  await sleep(100);
  assert.strictEqual(rStatus, 1, 'T-R: 首轮 status 已发出且 PENDING（前提）');
  els['btn-cancel'].listeners.click();           // 用户点取消——已排定 timer 须立即停
  await sleep(2700);                             // 已排定的下一轮到点（~2.6s）已过、cancel 回包（~3.1s）未返
  assert.strictEqual(rStatus, 1, 'T-R: 取消后已排定 timer 到点不得发第二个 status 请求');
  assert.strictEqual(rComplete, 0, 'T-R: 零 complete 请求');
  assert.strictEqual(store.loopbase_token, 'A-token', 'T-R: 不得写入全权 token（本标签受限会话保持）');
  assert.strictEqual(sandbox.location.href, '', 'T-R: 不得跳转 tenants.html');
  await sleep(700);                              // cancel 回包到达 → restart 收口回表单
  const afterR = vm.runInContext(`({
    attemptId: state.attemptId,
    idle: !document.getElementById('view-idle').hidden,
    pollTimer: state.pollTimer
  })`, sandbox);
  assert.strictEqual(afterR.attemptId, null, 'T-R: cancel 回包后流程正常收口（attempt 清空）');
  assert.strictEqual(afterR.idle, true, 'T-R: 收口后回到表单视图');
  assert.strictEqual(afterR.pollTimer, null, 'T-R: 轮询定时器已停');
  assert.strictEqual(store.loopbase_token, undefined, 'T-R: 本标签受限 token 随收口正常清除');
  console.log('T-R OK  取消点击即停已排定轮询 → timer 到点零 status/零 complete、无 token 写入、不跳转；cancel 回包后回表单');

  /* --- T-S：发起免鉴权（Astra M1 P2）——共享存储预置其他标签页的全权 token
   *     （B 已完成登录）；本标签以未注册手机号发起登录 → login/pc 三查失败 401
   *     （统一文案）→ 请求不得携带 Authorization 头、不得清除 B 的全权 token、
   *     只显示统一失败文案。判别力：旧实现（f994ad5 的 app.js 未设 needAuth）携带
   *     B-token 发出，且 api.js 按「本请求实际使用的 token」把 401 解释为失效并
   *     清除它 → 头断言与 token 保留断言均失败。 --- */
  let sAuth = 'SENTINEL';
  vm.runInContext('resetFlow();', sandbox);
  delete store.loopbase_token;
  store.loopbase_token = 'B-full-token';   // 其他标签页已换入的全权会话（共享 localStorage）
  sandbox.fetch = (url, opts) => {
    const u = String(url);
    if (u.includes('/api/auth/login/pc')) {
      sAuth = (opts && opts.headers && opts.headers.Authorization) || null;
      return Promise.resolve({ ok: false, status: 401, json: async () => (
        { error: 'unauthorized', message: '登录失败：请确认手机号正确且已完成小程序绑定' }) });
    }
    return Promise.resolve({ ok: true, status: 200, json: async () => ({}) });
  };
  els.phone.value = '13900000000';         // 未注册手机号 → 三查失败 401（防枚举统一文案）
  vm.runInContext('startLogin()', sandbox);
  await sleep(200);
  assert.strictEqual(sAuth, null, 'T-S: 发起请求不得携带 Authorization 头（needAuth:false，不携带他标签 token）');
  assert.strictEqual(store.loopbase_token, 'B-full-token', 'T-S: 业务 401 不得清除其他标签页的全权 token');
  const afterS = vm.runInContext(`({
    failed: !document.getElementById('view-failed').hidden,
    msg: document.getElementById('fail-message').textContent,
    attemptId: state.attemptId,
    pollTimer: state.pollTimer
  })`, sandbox);
  assert.strictEqual(afterS.failed, true, 'T-S: 显示失败视图');
  assert.strictEqual(afterS.msg, '登录失败：请确认手机号正确且已完成小程序绑定', 'T-S: 统一拒绝文案（不得泄露具体失败原因）');
  assert.strictEqual(afterS.attemptId, null, 'T-S: 未建立 attempt（发起即失败）');
  assert.strictEqual(afterS.pollTimer, null, 'T-S: 无轮询定时器（发起即失败）');
  assert.strictEqual(sandbox.location.href, '', 'T-S: 不跳转');
  delete store.loopbase_token;
  console.log('T-S OK  发起免鉴权：零 Authorization 头、他标签全权 token 保留、只显示统一失败文案');

  assert.strictEqual(activeTimers.size, 0, 'T-L..T-S 后不得残留定时器（守卫收口纪律）');

  console.log('\n全部通过：T7 修复轮 PC 自检 OK（T-A..T-I + T-J 跨标签三收口 + T-K 正向对照 + T-L/T-M/T-N 越权请求守卫 + T-O complete 在途换入 + T-P tenants 退出归属 + T-Q 取消在途旧 CONFIRMED 不 complete + T-R 取消即停已排定轮询 + T-S 发起免鉴权 + T-U 同 token 开通接管在途退出 + T-V 换入后开通提交归属守卫 + T-W 守卫后中途变值 POST 归属锚不漂移；无残留定时器）');
})().catch(e => { console.error(e); process.exit(1); });
