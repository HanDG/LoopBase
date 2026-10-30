#!/usr/bin/env node
/* M3 修复轮 harness：PC roles 页（roles.js）三副作用入口的会话归属自检（node + vm，
 * mock fetch/localStorage/DOM）。反例形态沿用 T7/T10 证据既有同型：
 *   T-V 换入后触发（fire-time 归属）/ T-U 在途回包迟到落地 / T-W 守卫后中途变值
 *   Authorization 锚 / T-P 退出归属 / T-I 迟到 /api/me。
 * 场景（Astra M3 P1 最小 harness 要求：四动作失配 + 同 token 正向对照 +
 * 在途成功/401 遇 logout 或切身份不得落旧状态或清新 token）：
 *   R-0  载入正向（租户摘要/在册成员/撤前台按钮/me）
 *   R-P1..R-P4  同 token 正向对照：撤前台/转让/停用/启用 → POST 恰 1 次、
 *               Authorization=Bearer admin-A（pageToken）、成功反馈、转让表单重置
 *   R-V1..R-V4  换入后触发四动作 → 零 POST、成功反馈不写回旧页、B-token 保留、只回登录页
 *   R-U1  在途撤前台成功遇切身份 → 迟到回包不写反馈、不清 B、不跳转
 *   R-U2  在途撤前台 401 遇切身份 → 不清 B token（api 401 清除锚定请求 token）、不跳转
 *   R-U3  在途撤前台成功遇本页 logout → 迟到回包不写反馈、token 已清、已在登录页
 *   R-U4  在途撤前台 401 遇本页 logout → 不复活 token、不写错误反馈、留在登录页
 *   R-W   守卫通过后 api 读取前中途变值 → POST Authorization 仍锚定 pageToken；回包不落地
 *   R-L   换入后点退出 → 零 logout、B-token 保留、只回登录页（Sol 轮 12 既有守卫钉住）
 *   R-I   迟到 /api/me → 不覆盖换入后的新会话信息（Terra P1-2 既有守卫钉住）
 * roles 页无 timer（无轮询/倒计时）——不虚构 timer 面，尾部断言零残留定时器。
 * 逐场景独立运行、失败不中断：RED 证据须完整列出修复前失败的反例集。
 * 用法：node notes/t12-evidence/t12-roles-ownership-check.js
 */
const assert = require('assert');
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const staticDir = path.join(__dirname, '../../backend/src/main/resources/static');
const apiSrc = fs.readFileSync(path.join(staticDir, 'api.js'), 'utf8');
const rolesSrc = fs.readFileSync(path.join(staticDir, 'roles.js'), 'utf8');

const sleep = ms => new Promise(r => setTimeout(r, ms));

// 定时器追踪：roles 页声明无 timer 面——任何意外 setTimeout 都会在尾部断言暴露
const rawSetTimeout = setTimeout, rawClearTimeout = clearTimeout;
const activeTimers = new Set();
const trackedSetTimeout = (fn, ms) => {
  const id = rawSetTimeout(() => { activeTimers.delete(id); fn(); }, ms);
  activeTimers.add(id);
  return id;
};
const trackedClearTimeout = id => { if (activeTimers.delete(id)) rawClearTimeout(id); };

/** 独立页面上下文（api.js + roles.js，各自独立 localStorage/DOM；tenantId=3）。 */
const makePage = (initialToken, fetchMock) => {
  const els = {}, queryEls = {}, store = {};
  const makeNode = () => ({
    hidden: true, textContent: '', value: '', disabled: false, colSpan: 0, tagName: '',
    children: [], listeners: {},
    addEventListener(type, fn) { this.listeners[type] = fn; },
    reset() {},
    append(...nodes) { this.children.push(...nodes); },
    replaceChildren(...nodes) { this.children = nodes; }
  });
  const sandbox = {
    document: {
      getElementById: id => els[id] || (els[id] = makeNode()),
      querySelector: selector => queryEls[selector] || (queryEls[selector] = makeNode()),
      createElement: tag => Object.assign(makeNode(), { tagName: tag })
    },
    localStorage: {
      getItem: k => (k in store ? store[k] : null),
      setItem: (k, v) => { store[k] = String(v); },
      removeItem: k => { delete store[k]; }
    },
    window: { addEventListener() {} }, confirm:()=>true,
    location: { href: '', search: '?tenantId=3' },
    fetch: fetchMock,
    FormData: class { constructor(form) { return form.values; } },
    setTimeout: trackedSetTimeout, clearTimeout: trackedClearTimeout,
    URLSearchParams, Date, console, encodeURIComponent, Math, Promise, JSON
  };
  vm.createContext(sandbox);
  store.loopbase_token = initialToken;
  vm.runInContext(apiSrc, sandbox);
  vm.runInContext(rolesSrc, sandbox);
  return { sandbox, els, queryEls, store, location: sandbox.location };
};

/** 取（必要时先物化）页面元素。 */
const elOf = (page, id) => page.sandbox.document.getElementById(id);

/** 递归找 createElement 生成的撤前台按钮（showRoles 动态渲染）。 */
const findButtons = node => (node.children || []).reduce(
  (acc, child) => acc.concat(child.tagName === 'button' ? [child] : [], findButtons(child)), []);
const revokeButton = page => findButtons(elOf(page, 'role-list-body'))[0];

/** 渲染文本（递归拼接 children 的 textContent）。 */
const textOf = node =>
  [node.textContent].concat((node.children || []).map(textOf)).join('');

/** 逐场景运行：失败记录并继续，末尾汇总退出码（RED 证据须列全失败反例）。 */
const failures = [];
const step = async (label, detail, fn) => {
  try {
    await fn();
    console.log(label + ' OK  ' + detail);
  } catch (e) {
    failures.push(label);
    console.log(label + ' FAIL  ' + e.message);
  }
};

const meOk = { kind: 'PLATFORM_ADMIN', restricted: false, phoneTail: '8000' };
const okJson = body => ({ ok: true, status: 200, json: async () => body });
const e401 = { ok: false, status: 401, json: async () => ({ error: 'unauthorized', message: '需要有效会话' }) };
const roleEntries = [
  { roleId: 1, phone: '13800007777', roleType: 'OWNER' },
  { roleId: 5, phone: '13911112222', roleType: 'FRONTDESK' }
];

/**
 * roles 页工厂：默认正向数据（ACTIVE 租户 + OWNER/FRONTDESK 各一），
 * opts.tenantStatus 控制停用/启用态；opts.revoke/transfer/toggle 覆盖对应
 * 写端点响应（默认立即 200）；state.posts/logouts/tenantGets 记录写请求。
 */
const makeRolesPage = (opts = {}) => {
  const state = { posts: [], logouts: 0, tenantGets: 0 };
  const tenant = { id: 3, name: '示例诊所', businessType: 'DENTAL', status: opts.tenantStatus || 'ACTIVE' };
  const fetchMock = (url, options) => {
    const u = String(url);
    const method = (options && options.method) || 'GET';
    if (u.includes('/api/me')) return opts.me ? opts.me() : okJson(meOk);
    if (u.includes('/api/session/logout')) { state.logouts++; return okJson({}); }
    if (method === 'POST' && u.includes('/revoke')) {
      state.posts.push({ url: u, auth: options.headers.Authorization });
      return opts.revoke ? opts.revoke() : okJson({ ok: true });
    }
    if (method === 'POST' && u.includes('/transfer-owner')) {
      state.posts.push({ url: u, auth: options.headers.Authorization });
      return opts.transfer ? opts.transfer() : okJson({ ok: true });
    }
    if (method === 'POST' && (u.includes('/disable') || u.includes('/enable'))) {
      state.posts.push({ url: u, auth: options.headers.Authorization });
      return opts.toggle ? opts.toggle() : okJson({ ok: true });
    }
    if (u.includes('/api/admin/tenants/3/roles')) return okJson(roleEntries);
    if (u.includes('/api/admin/tenants')) { state.tenantGets++; return okJson([tenant]); }
    throw new Error('unexpected fetch: ' + method + ' ' + u);
  };
  const page = makePage('admin-A', fetchMock);
  return Object.assign(page, { state });
};

const submitTransfer = (page, phone) => {
  const form = page.els['transfer-owner-form'];
  form.values = [['newOwnerPhone', phone]];
  form.listeners.submit({ preventDefault() {}, currentTarget: form });
};
const successOf = page => page.queryEls['[data-roles-feedback="success"]'];
const errorOf = page => page.queryEls['[data-roles-feedback="error"]'];
/** 先物化反馈节点——守卫生效（零 POST 即返回）时页面不再触碰它们。 */
const materializeFeedback = page => {
  page.sandbox.document.querySelector('[data-roles-feedback="success"]');
  page.sandbox.document.querySelector('[data-roles-feedback="error"]');
};

(async () => {
  await step('R-0', '载入正向：租户摘要/在册成员/撤前台按钮/me', async () => {
    const p = makeRolesPage();
    await sleep(50);
    assert.strictEqual(p.location.href, '', '载入时带会话不得跳转');
    assert.ok(elOf(p, 'me').textContent.includes('PLATFORM_ADMIN'), '渲染当前会话信息');
    assert.ok(elOf(p, 'tenant-summary').textContent.includes('启用中'), '渲染租户摘要');
    assert.ok(textOf(elOf(p, 'role-list-body')).includes('13911112222'), '渲染在册成员行');
    assert.ok(revokeButton(p), 'FRONTDESK 行渲染撤前台按钮');
    assert.strictEqual(elOf(p, 'btn-toggle-tenant').hidden, false, '治理按钮可见');
  });

  await step('R-P1', '同 token 正向：撤前台 → POST 1 次、Bearer admin-A、成功反馈', async () => {
    const p = makeRolesPage();
    await sleep(50);
    revokeButton(p).listeners.click();
    await sleep(100);
    assert.strictEqual(p.state.posts.length, 1, '撤前台 POST 恰 1 次');
    assert.strictEqual(p.state.posts[0].url, '/api/admin/tenants/3/roles/5/revoke', '撤前台端点');
    assert.strictEqual(p.state.posts[0].auth, 'Bearer admin-A', 'Authorization 锚定本页 pageToken');
    assert.strictEqual(successOf(p).textContent, '前台权已撤销', '成功反馈');
    assert.strictEqual(successOf(p).hidden, false, '成功反馈可见');
  });

  await step('R-P2', '同 token 正向：转让 → POST 1 次、Bearer admin-A、表单重置、成功反馈', async () => {
    const p = makeRolesPage();
    await sleep(50);
    let reset = false;
    p.els['transfer-owner-form'].reset = () => { reset = true; };
    submitTransfer(p, '13900005555');
    await sleep(100);
    assert.strictEqual(p.state.posts.length, 1, '转让 POST 恰 1 次');
    assert.strictEqual(p.state.posts[0].url, '/api/admin/tenants/3/transfer-owner', '转让端点');
    assert.strictEqual(p.state.posts[0].auth, 'Bearer admin-A', 'Authorization 锚定本页 pageToken');
    assert.strictEqual(reset, true, '成功后表单重置');
    assert.strictEqual(successOf(p).textContent, '老板已转让', '成功反馈');
  });

  await step('R-P3', '同 token 正向：停用（ACTIVE）→ POST .../disable、Bearer admin-A', async () => {
    const p = makeRolesPage();
    await sleep(50);
    elOf(p, 'btn-toggle-tenant').listeners.click();
    await sleep(100);
    assert.strictEqual(p.state.posts.length, 1, '停用 POST 恰 1 次');
    assert.strictEqual(p.state.posts[0].url, '/api/admin/tenants/3/disable', '停用端点');
    assert.strictEqual(p.state.posts[0].auth, 'Bearer admin-A', 'Authorization 锚定本页 pageToken');
    assert.strictEqual(successOf(p).textContent, '租户已停用', '成功反馈');
  });

  await step('R-P4', '同 token 正向：启用（DISABLED）→ POST .../enable、Bearer admin-A', async () => {
    const p = makeRolesPage({ tenantStatus: 'DISABLED' });
    await sleep(50);
    assert.ok(elOf(p, 'tenant-summary').textContent.includes('已停用'), '停用态载入');
    elOf(p, 'btn-toggle-tenant').listeners.click();
    await sleep(100);
    assert.strictEqual(p.state.posts.length, 1, '启用 POST 恰 1 次');
    assert.strictEqual(p.state.posts[0].url, '/api/admin/tenants/3/enable', '启用端点');
    assert.strictEqual(p.state.posts[0].auth, 'Bearer admin-A', 'Authorization 锚定本页 pageToken');
    assert.strictEqual(successOf(p).textContent, '租户已启用', '成功反馈');
  });

  await step('R-V1', '换入后撤前台 → 零 POST、反馈不写回、B 保留、只回登录页（T-V 型）', async () => {
    const p = makeRolesPage();
    await sleep(50);
    materializeFeedback(p);
    p.store.loopbase_token = 'admin-B';               // 另一标签页换入新管理员会话
    revokeButton(p).listeners.click();
    await sleep(100);
    assert.strictEqual(p.state.posts.length, 0, '旧页不得以换入的 B 会话发出撤前台 POST（治理与审计操作人随 token 错置）');
    assert.strictEqual(successOf(p).textContent, '', '成功反馈不得写回旧页');
    assert.strictEqual(p.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(p.location.href, 'login.html', '旧页只回登录页');
  });

  await step('R-V2', '换入后转让 → 零 POST、反馈不写回、B 保留、只回登录页（T-V 型）', async () => {
    const p = makeRolesPage();
    await sleep(50);
    materializeFeedback(p);
    p.store.loopbase_token = 'admin-B';
    submitTransfer(p, '13900005555');
    await sleep(100);
    assert.strictEqual(p.state.posts.length, 0, '旧页不得以换入的 B 会话发出转让 POST');
    assert.strictEqual(successOf(p).textContent, '', '成功反馈不得写回旧页');
    assert.strictEqual(p.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(p.location.href, 'login.html', '旧页只回登录页');
  });

  await step('R-V3', '换入后停用 → 零 POST、反馈不写回、B 保留、只回登录页（T-V 型）', async () => {
    const p = makeRolesPage();
    await sleep(50);
    materializeFeedback(p);
    p.store.loopbase_token = 'admin-B';
    elOf(p, 'btn-toggle-tenant').listeners.click();
    await sleep(100);
    assert.strictEqual(p.state.posts.length, 0, '旧页不得以换入的 B 会话发出停用 POST');
    assert.strictEqual(successOf(p).textContent, '', '成功反馈不得写回旧页');
    assert.strictEqual(p.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(p.location.href, 'login.html', '旧页只回登录页');
  });

  await step('R-V4', '换入后启用 → 零 POST、反馈不写回、B 保留、只回登录页（T-V 型）', async () => {
    const p = makeRolesPage({ tenantStatus: 'DISABLED' });
    await sleep(50);
    materializeFeedback(p);
    p.store.loopbase_token = 'admin-B';
    elOf(p, 'btn-toggle-tenant').listeners.click();
    await sleep(100);
    assert.strictEqual(p.state.posts.length, 0, '旧页不得以换入的 B 会话发出启用 POST');
    assert.strictEqual(successOf(p).textContent, '', '成功反馈不得写回旧页');
    assert.strictEqual(p.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(p.location.href, 'login.html', '旧页只回登录页');
  });

  await step('R-U1', '在途撤前台成功遇切身份 → 迟到回包不写反馈、不清 B、不跳转（T-U 型）', async () => {
    const p = makeRolesPage({ revoke: () => new Promise(res => setTimeout(() => res(okJson({ ok: true })), 1500)) });
    await sleep(50);
    revokeButton(p).listeners.click();                // A 的 POST 在途
    p.store.loopbase_token = 'admin-B';               // 在途期间换入新会话
    await sleep(1700);                                // 迟到成功回包已到达
    assert.strictEqual(successOf(p).textContent, '', '迟到成功回包不写成功反馈');
    assert.strictEqual(p.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(p.location.href, '', '200 回包不触发跳转');
  });

  await step('R-U2', '在途撤前台 401 遇切身份 → 不清 B token、不跳转、不写错误反馈', async () => {
    const p = makeRolesPage({ revoke: () => new Promise(res => setTimeout(() => res(e401), 1500)) });
    await sleep(50);
    revokeButton(p).listeners.click();                // A 的 POST 在途
    p.store.loopbase_token = 'admin-B';
    await sleep(1700);                                // 迟到 401 已到达
    assert.strictEqual(p.store.loopbase_token, 'admin-B',
      'api 401 清除锚定本请求 token（A）——不得清掉换入的 B');
    assert.strictEqual(p.location.href, '', '迟到 401 不得把已换入新会话的页面踢回登录');
    assert.strictEqual(errorOf(p).textContent, '', '迟到 401 不写错误反馈');
  });

  await step('R-U3', '在途撤前台成功遇本页 logout → 迟到回包不写反馈、token 已清、已在登录页', async () => {
    const p = makeRolesPage({ revoke: () => new Promise(res => setTimeout(() => res(okJson({ ok: true })), 1500)) });
    await sleep(50);
    revokeButton(p).listeners.click();                // A 的 POST 在途
    elOf(p, 'btn-logout').listeners.click();          // 本页随后登出（logout 立即回包）
    await sleep(100);
    assert.strictEqual(p.state.logouts, 1, 'logout 正常发出（同 token 正向）');
    assert.strictEqual(p.store.loopbase_token, undefined, '登出清除本页 token');
    assert.strictEqual(p.location.href, 'login.html', '登出回登录页');
    await sleep(1700);                                // 在途撤前台成功回包后到
    assert.strictEqual(successOf(p).textContent, '', '登出后迟到的成功回包不写反馈');
  });

  await step('R-U4', '在途撤前台 401 遇本页 logout → 不复活 token、不写错误反馈、留在登录页', async () => {
    const p = makeRolesPage({ revoke: () => new Promise(res => setTimeout(() => res(e401), 1500)) });
    await sleep(50);
    revokeButton(p).listeners.click();                // A 的 POST 在途
    elOf(p, 'btn-logout').listeners.click();
    await sleep(100);
    assert.strictEqual(p.store.loopbase_token, undefined, '登出清除本页 token');
    await sleep(1700);                                // 在途 401 后到
    assert.strictEqual(p.store.loopbase_token, undefined, '迟到 401 不得复活/篡改 token 状态');
    assert.strictEqual(p.location.href, 'login.html', '留在登录页');
    assert.strictEqual(errorOf(p).textContent, '', '迟到 401 不写错误反馈');
  });

  await step('R-W', '守卫后中途变值 → POST Authorization 仍锚定 pageToken；回包不落地（T-W 型）', async () => {
    let reset = false;
    const p = makeRolesPage();
    await sleep(50);                                  // 载入排干（此前均为诚实读取）
    p.els['transfer-owner-form'].reset = () => { reset = true; };
    let reads = 0;
    p.sandbox.localStorage.getItem = () => {          // 确认前后两次守卫读 A，发出请求后读 B
      reads++;
      return reads <= 2 ? 'admin-A' : 'admin-B';
    };
    submitTransfer(p, '13900005555');
    await sleep(100);
    assert.strictEqual(p.state.posts.length, 1, '守卫通过 → POST 已发出');
    assert.strictEqual(p.state.posts[0].auth, 'Bearer admin-A',
      'POST Authorization 锚定本页 pageToken（不随守卫后的重读漂移）');
    assert.strictEqual(reset, false, '事后 owns 失配（token 已变）→ 成功回包不落地');
    assert.strictEqual(successOf(p).textContent, '', '迟到成功回包不写成功反馈');
  });

  await step('R-L', '换入后点退出 → 零 logout、B 保留、只回登录页（T-P 型，既有守卫钉住）', async () => {
    const p = makeRolesPage();
    await sleep(50);
    p.store.loopbase_token = 'admin-B';
    elOf(p, 'btn-logout').listeners.click();
    await sleep(100);
    assert.strictEqual(p.state.logouts, 0, '不得携带 B-token 注销');
    assert.strictEqual(p.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(p.location.href, 'login.html', '本页只回登录页');
  });

  await step('R-I', '迟到 /api/me → 不覆盖换入后的新会话信息（T-I 型，既有守卫钉住）', async () => {
    const p = makeRolesPage({ me: () => new Promise(res => setTimeout(() => res(okJson(
      { kind: 'PLATFORM', restricted: true, phoneTail: '1111' })), 1500)) });
    elOf(p, 'me').textContent = 'BASE';
    p.store.loopbase_token = 'admin-B';
    await sleep(1700);
    assert.strictEqual(elOf(p, 'me').textContent, 'BASE', '迟到 /api/me 不得覆盖新会话信息');
  });

  if (activeTimers.size !== 0) failures.push('TIMERS');
  assert.deepStrictEqual(activeTimers.size, 0, 'roles 页无 timer 面——不得残留任何定时器');

  if (failures.length) {
    console.log('\n失败场景：' + failures.join('、'));
    console.log('M3 roles 页归属自检未通过（RED 或回归）');
    process.exit(1);
  }
  console.log('\n全部通过：M3 roles 页归属自检 OK（R-0 / R-P1-P4 / R-V1-V4 / R-U1-U4 / R-W / R-L / R-I；零残留定时器）');
})().catch(e => { console.error(e); process.exit(1); });
