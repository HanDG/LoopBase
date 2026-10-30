#!/usr/bin/env node
/* T13：admins / audit 页面最小自检（node + vm，mock fetch/localStorage/DOM）。
 * 覆盖（AGENTS.md 异步流程验收）：异步在途回包 + 登出/身份切换归属守卫；
 * 反例形态沿用 T7 证据既有同型（T-I 迟到渲染 / T-P 退出归属 / T-V 提交归属 /
 * T-W 守卫后中途变值 Authorization 锚），针对本任务两页面的入口面：
 *   A 组（admins.js）：授予/停用两个 POST 入口 + /api/me + 退出；
 *     A1 载入渲染；A2 授予正向（POST 携带本页 token、成功反馈含授权编号、表单重置）；
 *     A3/A4 换入后提交授予/停用（零 POST、B-token 保留、只回登录页）；
 *     A5 停用 409「至少一名在位」提示可见（功能性断言，非反例）；
 *     A6 迟到 /api/me 不覆盖；A7 换入后点退出（零 logout）；
 *     A8 授予在途迟到成功回包不落地；A9 守卫后中途变值 → Authorization 锚定 pageToken。
 *   B 组（audit.js）：查询（GET + AUDIT_QUERY 留痕→操作人归属敏点）+ 分页 + /api/me + 退出；
 *     B1/B2 两域查询正向（URL/渲染/分页指示）；B3 迟到查询回包不渲染旧会话数据；
 *     B4 换入后点查询（零请求——留痕操作人随 token 错置）；B5 换入后点退出；
 *     B6 迟到 /api/me；B7 稳定分页翻页（prev/next 禁用态与页码）；
 *     B8 租户域缺编号本地校验、零请求；B9 查询 401 → token 清除 + 回登录页。
 * 两页均无 timer 面（查询由用户点击驱动，无轮询/倒计时）——尾部断言零残留定时器。
 * 逐场景独立运行、失败不中断：RED 证据须完整列出修复前失败的反例集。
 * 用法：node notes/t13-evidence/t13-pc-pages-check.js
 */
const assert = require('assert');
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const staticDir = path.join(__dirname, '../../backend/src/main/resources/static');
const apiSrc = fs.readFileSync(path.join(staticDir, 'api.js'), 'utf8');
const adminsSrc = fs.readFileSync(path.join(staticDir, 'admins.js'), 'utf8');
const auditSrc = fs.readFileSync(path.join(staticDir, 'audit.js'), 'utf8');

const sleep = ms => new Promise(r => setTimeout(r, ms));

// 定时器追踪：两页声明无 timer 面——任何意外 setTimeout 都会在尾部断言暴露
const rawSetTimeout = setTimeout, rawClearTimeout = clearTimeout;
const activeTimers = new Set();
const trackedSetTimeout = (fn, ms) => {
  const id = rawSetTimeout(() => { activeTimers.delete(id); fn(); }, ms);
  activeTimers.add(id);
  return id;
};
const trackedClearTimeout = id => { if (activeTimers.delete(id)) rawClearTimeout(id); };

/** 独立页面上下文（api.js + 指定页 JS，各自独立 localStorage/DOM）。 */
const makePage = (pageSrc, initialToken, fetchMock) => {
  const els = {}, queryEls = {}, store = {};
  const makeNode = () => ({
    hidden: true, textContent: '', value: '', disabled: false, colSpan: 0,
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
      createElement: () => makeNode()
    },
    localStorage: {
      getItem: k => (k in store ? store[k] : null),
      setItem: (k, v) => { store[k] = String(v); },
      removeItem: k => { delete store[k]; }
    },
    window: { addEventListener() {} },
    location: { href: '' },
    fetch: fetchMock,
    FormData: class { constructor(form) { return form.values; } },
    setTimeout: trackedSetTimeout, clearTimeout: trackedClearTimeout,
    Date, console, encodeURIComponent, Math, Promise, JSON
  };
  vm.createContext(sandbox);
  store.loopbase_token = initialToken;
  vm.runInContext(apiSrc, sandbox);
  vm.runInContext(pageSrc, sandbox);
  return { sandbox, els, queryEls, store, location: sandbox.location };
};

/** 取（必要时先物化）页面元素——页面 JS 未及触达的节点由本侧 getElementById 物化。 */
const elOf = (page, id) => page.sandbox.document.getElementById(id);

/** 渲染文本（递归拼接 children 的 textContent——表格行断言用）。 */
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
const grantOk = id => okJson({ grantId: id, identityId: 3, phone: '13900001234', status: 'ACTIVE' });
const submitForm = (page, formId, values) => {
  const form = page.els[formId];
  form.values = values;
  form.listeners.submit({ preventDefault() {}, currentTarget: form });
};

(async () => {
  /* ================= A 组：admins.js ================= */

  await step('A1', '载入渲染会话信息', async () => {
    const a1 = makePage(adminsSrc, 'admin-A', () => okJson(meOk));
    await sleep(50);
    assert.strictEqual(a1.location.href, '', '载入时带会话不得跳回登录页');
    assert.ok(a1.els['me'].textContent.includes('PLATFORM_ADMIN'), '载入即渲染当前会话信息');
  });

  await step('A2', '授予正向 → POST 携带本页 token、反馈含授权 #7、表单重置', async () => {
    let grants = 0, auth = null, url = null, reset = false;
    const a2 = makePage(adminsSrc, 'admin-A', (u, options) => {
      if (String(u).includes('/api/admin/grants') && options && options.method === 'POST') {
        grants++; auth = options.headers.Authorization; url = String(u);
        return grantOk(7);
      }
      return okJson(meOk);
    });
    await sleep(50);
    a2.els['admin-grant-form'].reset = () => { reset = true; };
    submitForm(a2, 'admin-grant-form', [['phone', '13900001234']]);
    await sleep(100);
    assert.strictEqual(grants, 1, '授予 POST 已发出（正向对照）');
    assert.strictEqual(url, '/api/admin/grants', '授予端点');
    assert.strictEqual(auth, 'Bearer admin-A', 'POST 携带本页持有的 token（归属锚 = pageToken）');
    assert.strictEqual(reset, true, '成功后表单重置');
    const success = a2.queryEls['[data-admins-feedback="grant-success"]'];
    assert.ok(success.textContent.includes('授权 #7'),
      '成功反馈含授权编号（停用入口的凭据）: ' + success.textContent);
    assert.strictEqual(success.hidden, false, '成功反馈可见');
  });

  await step('A3', '换入后提交授予 → 零 POST、B-token 保留、只回登录页（T-V 型）', async () => {
    let grants = 0;
    const a3 = makePage(adminsSrc, 'admin-A', (u, options) => {
      if (String(u).includes('/api/admin/grants') && options && options.method === 'POST') {
        grants++;
        return grantOk(8);
      }
      return okJson(meOk);
    });
    await sleep(50);
    a3.store.loopbase_token = 'admin-B';               // 另一标签页换入新管理员会话
    submitForm(a3, 'admin-grant-form', [['phone', '13900001111']]);
    await sleep(100);
    assert.strictEqual(grants, 0, '旧页不得以换入的 B 会话发出授予 POST（载荷与审计操作人随 token 错置）');
    assert.strictEqual(a3.store.loopbase_token, 'admin-B', 'B-token 保留（不清共享 token）');
    assert.strictEqual(a3.location.href, 'login.html', '旧页只回登录页');
  });

  await step('A4', '换入后提交停用 → 零 POST、B-token 保留、只回登录页（同型第二入口）', async () => {
    let revokes = 0;
    const a4 = makePage(adminsSrc, 'admin-A', (u, options) => {
      if (String(u).includes('/revoke') && options && options.method === 'POST') {
        revokes++;
        return okJson({ ok: true });
      }
      return okJson(meOk);
    });
    await sleep(50);
    a4.store.loopbase_token = 'admin-B';
    submitForm(a4, 'admin-revoke-form', [['grantId', '42']]);
    await sleep(100);
    assert.strictEqual(revokes, 0, '旧页不得以换入的 B 会话发出停用 POST');
    assert.strictEqual(a4.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(a4.location.href, 'login.html', '旧页只回登录页');
  });

  await step('A5', '停用 409 →「至少一名在位平台管理员，拒绝停用最后一名」可见、不跳转（功能性断言）', async () => {
    let url = null;
    const a5 = makePage(adminsSrc, 'admin-A', (u, options) => {
      if (String(u).includes('/revoke') && options && options.method === 'POST') {
        url = String(u);
        return { ok: false, status: 409, json: async () => (
          { error: 'conflict', message: '至少一名在位平台管理员，拒绝停用最后一名' }) };
      }
      return okJson(meOk);
    });
    await sleep(50);
    submitForm(a5, 'admin-revoke-form', [['grantId', '1']]);
    await sleep(100);
    assert.strictEqual(url, '/api/admin/grants/1/revoke', '停用端点带授权编号');
    const error = a5.queryEls['[data-admins-feedback="revoke-error"]'];
    assert.strictEqual(error.textContent, '至少一名在位平台管理员，拒绝停用最后一名',
      '409 在位约束文案如实展示');
    assert.strictEqual(error.hidden, false, '拒绝提示可见');
    assert.strictEqual(a5.location.href, '', '409 非会话失效，不跳登录');
  });

  await step('A6', '迟到 /api/me → 不覆盖换入后的新会话信息（T-I 型）', async () => {
    const a6 = makePage(adminsSrc, 'admin-A', u => {
      if (String(u).includes('/api/me'))
        return new Promise(res => setTimeout(() => res(okJson(
          { kind: 'PLATFORM', restricted: true, phoneTail: '1111' })), 1500));
      return okJson(meOk);
    });
    elOf(a6, 'me').textContent = 'BASE';              // 独立标记载入后状态
    a6.store.loopbase_token = 'admin-B';               // 期间换入新会话
    await sleep(1700);                                 // 旧 A 的 /api/me 成功回包已到达
    assert.strictEqual(a6.els['me'].textContent, 'BASE', '迟到 /api/me 不得覆盖新会话信息');
  });

  await step('A7', '换入后点退出 → 零 logout、B-token 保留、只回登录页（T-P 型）', async () => {
    let logouts = 0;
    const a7 = makePage(adminsSrc, 'admin-A', u => {
      if (String(u).includes('/api/session/logout')) {
        logouts++;
        return okJson({});
      }
      return okJson(meOk);
    });
    await sleep(50);
    a7.store.loopbase_token = 'admin-B';
    a7.els['btn-logout'].listeners.click();
    await sleep(100);
    assert.strictEqual(logouts, 0, '不得携带 B-token 注销（服务端会吊销别人会话）');
    assert.strictEqual(a7.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(a7.location.href, 'login.html', '本页只回登录页');
  });

  await step('A8', '授予在途换入 → 迟到成功回包不落地（不写反馈/不重置）、B-token 保留', async () => {
    let reset = false;
    const a8 = makePage(adminsSrc, 'admin-A', (u, options) => {
      if (String(u).includes('/api/admin/grants') && options && options.method === 'POST')
        return new Promise(res => setTimeout(() => res(grantOk(9)), 1500));
      return okJson(meOk);
    });
    await sleep(50);
    a8.els['admin-grant-form'].reset = () => { reset = true; };
    submitForm(a8, 'admin-grant-form', [['phone', '13900001234']]);   // A 的 POST 在途
    a8.store.loopbase_token = 'admin-B';               // 在途期间换入
    await sleep(1700);                                 // 迟到成功回包已到达
    assert.strictEqual(reset, false, '迟到成功回包不重置表单（归属已失）');
    assert.strictEqual(a8.queryEls['[data-admins-feedback="grant-success"]'].textContent, '',
      '迟到成功回包不写成功反馈');
    assert.strictEqual(a8.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(a8.location.href, '', '200 回包不触发跳转');
  });

  await step('A9', '守卫后中途变值 → POST Authorization 仍锚定 pageToken；回包不落地（T-W 型）', async () => {
    let auth = null, reset = false;
    const a9 = makePage(adminsSrc, 'admin-A', (u, options) => {
      if (String(u).includes('/api/admin/grants') && options && options.method === 'POST') {
        auth = options.headers.Authorization;
        return grantOk(10);
      }
      return okJson(meOk);
    });
    await sleep(50);                                   // 载入排干（此前均为诚实读取）
    a9.els['admin-grant-form'].reset = () => { reset = true; };
    let reads = 0;
    a9.sandbox.localStorage.getItem = () => {          // 按读取次序变值：守卫读 A，其后读 B
      reads++;
      return reads === 1 ? 'admin-A' : 'admin-B';
    };
    submitForm(a9, 'admin-grant-form', [['phone', '13900001234']]);
    await sleep(100);
    assert.strictEqual(auth, 'Bearer admin-A',
      'POST Authorization 锚定本页 pageToken（不随守卫后的重读漂移）');
    assert.strictEqual(reset, false, '事后 owns 失配（token 已变）→ 成功回包不落地');
    assert.strictEqual(a9.queryEls['[data-admins-feedback="grant-success"]'].textContent, '',
      '迟到成功回包不写成功反馈');
  });

  /* ================= B 组：audit.js ================= */

  const auditRows = (marker, op) => ({
    page: 0, pageSize: 20, hasMore: false,
    rows: [{
      id: 1, createdAt: '2026-09-17T10:00:00+08:00', operatorKind: 'IDENTITY',
      operatorIdentityId: 3, operatorPhone: '13900001234', scope: 'TENANT', opCode: op,
      targetTenantId: 3, affectedTenantIds: [3], targetIdentityId: null, targetIdentityPhone: null,
      paramsSummary: marker, evidenceType: null, evidenceDescription: null
    }]
  });

  await step('B1', '租户域查询 → URL tenantId=3&page=0、行渲染、分页指示', async () => {
    let url = null;
    const b1 = makePage(auditSrc, 'admin-A', u => {
      if (String(u).includes('/api/admin/audit')) {
        url = String(u);
        return okJson(auditRows('B1-素材', 'TENANT_DISABLE'));
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(b1, 'audit-scope').value = 'TENANT';
    elOf(b1, 'audit-tenant-id').value = '3';
    submitForm(b1, 'audit-query-form', [['scope', 'TENANT'], ['tenantId', '3']]);
    await sleep(100);
    assert.strictEqual(url, '/api/admin/audit?tenantId=3&page=0', '租户域查询 URL（显式 target + 页码）');
    const text = textOf(b1.els['audit-list-body']);
    assert.ok(text.includes('TENANT_DISABLE'), '渲染操作码');
    assert.ok(text.includes('13900001234'), '渲染操作人手机号');
    assert.ok(text.includes('2026-09-17 10:00'), '渲染时间（ISO→可读）');
    assert.ok(text.includes('租户 3'), '渲染目标租户');
    assert.ok(text.includes('B1-素材'), '渲染参数摘要');
    assert.strictEqual(b1.els['audit-page-indicator'].textContent, '第 1 页', '页指示从第 1 页起');
    assert.strictEqual(b1.els['audit-prev'].disabled, true, '第 0 页上一页禁用');
    assert.strictEqual(b1.els['audit-next'].disabled, true, 'hasMore=false 下一页禁用');
    assert.ok(b1.els['audit-list-status'].textContent.includes('1 条'), '计数状态行');
  });

  await step('B2', '平台域查询 → URL scope=PLATFORM&page=0', async () => {
    let url = null;
    const b2 = makePage(auditSrc, 'admin-A', u => {
      if (String(u).includes('/api/admin/audit')) {
        url = String(u);
        return okJson(auditRows('B2-素材', 'ADMIN_GRANT'));
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(b2, 'audit-scope').value = 'PLATFORM';
    submitForm(b2, 'audit-query-form', [['scope', 'PLATFORM'], ['tenantId', '']]);
    await sleep(100);
    assert.strictEqual(url, '/api/admin/audit?scope=PLATFORM&page=0', '平台域查询 URL');
    assert.ok(textOf(b2.els['audit-list-body']).includes('ADMIN_GRANT'), '渲染平台级行');
  });

  await step('B3', '迟到查询回包 → 不渲染旧会话数据、不覆盖状态行（T-I 型变体）', async () => {
    const b3 = makePage(auditSrc, 'admin-A', u => {
      if (String(u).includes('/api/admin/audit'))
        return new Promise(res => setTimeout(() => res(okJson(
          auditRows('旧页数据', 'ADMIN_BOOTSTRAP'))), 1500));
      return okJson(meOk);
    });
    await sleep(50);
    elOf(b3, 'audit-list-body');                      // 先物化断言目标（守卫生效时页面不再触碰它们）
    elOf(b3, 'audit-list-status');
    elOf(b3, 'audit-scope').value = 'PLATFORM';
    submitForm(b3, 'audit-query-form', [['scope', 'PLATFORM'], ['tenantId', '']]);   // A 的查询在途
    b3.store.loopbase_token = 'admin-B';               // 在途期间换入新会话
    await sleep(1700);                                 // 迟到回包已到达
    assert.strictEqual(textOf(b3.els['audit-list-body']).includes('旧页数据'), false,
      '迟到查询回包不得把旧会话数据渲染到已换入的新会话页面');
    assert.strictEqual(b3.els['audit-list-status'].textContent.includes('旧页数据'), false,
      '迟到回包不得覆盖状态行');
    assert.strictEqual(b3.location.href, '', '200 回包不触发跳转');
    assert.strictEqual(b3.store.loopbase_token, 'admin-B', 'B-token 保留');
  });

  await step('B4', '换入后点查询 → 零查询请求、B-token 保留、只回登录页（T-V 型，留痕操作人敏点）', async () => {
    let queries = 0;
    const b4 = makePage(auditSrc, 'admin-A', u => {
      if (String(u).includes('/api/admin/audit')) {
        queries++;
        return okJson(auditRows('x', 'TENANT_CREATE'));
      }
      return okJson(meOk);
    });
    await sleep(50);
    b4.store.loopbase_token = 'admin-B';
    elOf(b4, 'audit-scope').value = 'PLATFORM';
    submitForm(b4, 'audit-query-form', [['scope', 'PLATFORM'], ['tenantId', '']]);
    await sleep(100);
    assert.strictEqual(queries, 0, '旧页不得以换入的 B 会话发出查询（AUDIT_QUERY 留痕操作人随 token 错置）');
    assert.strictEqual(b4.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(b4.location.href, 'login.html', '旧页只回登录页');
  });

  await step('B5', '换入后点退出 → 零 logout、B-token 保留、只回登录页（T-P 型）', async () => {
    let logouts = 0;
    const b5 = makePage(auditSrc, 'admin-A', u => {
      if (String(u).includes('/api/session/logout')) {
        logouts++;
        return okJson({});
      }
      return okJson(meOk);
    });
    await sleep(50);
    b5.store.loopbase_token = 'admin-B';
    b5.els['btn-logout'].listeners.click();
    await sleep(100);
    assert.strictEqual(logouts, 0, '不得携带 B-token 注销');
    assert.strictEqual(b5.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(b5.location.href, 'login.html', '本页只回登录页');
  });

  await step('B6', '迟到 /api/me → 不覆盖换入后的新会话信息（T-I 型）', async () => {
    const b6 = makePage(auditSrc, 'admin-A', u => {
      if (String(u).includes('/api/me'))
        return new Promise(res => setTimeout(() => res(okJson(
          { kind: 'PLATFORM', restricted: true, phoneTail: '1111' })), 1500));
      return okJson(meOk);
    });
    elOf(b6, 'me').textContent = 'BASE';
    b6.store.loopbase_token = 'admin-B';
    await sleep(1700);
    assert.strictEqual(b6.els['me'].textContent, 'BASE', '迟到 /api/me 不得覆盖新会话信息');
  });

  await step('B7', '分页 → next/prev 禁用态与页码递进正确（page=0 → 1 → 0）', async () => {
    const urls = [];
    const b7 = makePage(auditSrc, 'admin-A', u => {
      const s = String(u);
      if (s.includes('/api/admin/audit')) {
        urls.push(s);
        const page = Number(new URLSearchParams(s.slice(s.indexOf('?'))).get('page') || '0');
        return okJson(page === 0
          ? { page: 0, pageSize: 20, hasMore: true, rows: Array.from({ length: 20 }, (_, i) => (
              { id: 20 - i, createdAt: '2026-09-17T10:00:00+08:00', operatorKind: 'IDENTITY',
                operatorIdentityId: 3, operatorPhone: '13900001234', scope: 'PLATFORM',
                opCode: 'AUDIT_QUERY', targetTenantId: null, affectedTenantIds: [],
                targetIdentityId: null, targetIdentityPhone: null, paramsSummary: 'p' + i,
                evidenceType: null, evidenceDescription: null })) }
          : { page: 1, pageSize: 20, hasMore: false, rows: [] });
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(b7, 'audit-scope').value = 'PLATFORM';
    submitForm(b7, 'audit-query-form', [['scope', 'PLATFORM'], ['tenantId', '']]);
    await sleep(100);
    assert.strictEqual(b7.els['audit-next'].disabled, false, 'hasMore=true 下一页可用');
    assert.strictEqual(b7.els['audit-prev'].disabled, true, '第 0 页上一页禁用');
    assert.strictEqual(b7.els['audit-page-indicator'].textContent, '第 1 页', '页指示第 1 页');
    b7.els['audit-next'].listeners.click();
    await sleep(100);
    assert.strictEqual(urls[urls.length - 1], '/api/admin/audit?scope=PLATFORM&page=1', '下一页 → page=1');
    assert.strictEqual(b7.els['audit-next'].disabled, true, '末页下一页禁用');
    assert.strictEqual(b7.els['audit-prev'].disabled, false, '第 2 页上一页可用');
    assert.strictEqual(b7.els['audit-page-indicator'].textContent, '第 2 页', '页指示第 2 页');
    b7.els['audit-prev'].listeners.click();
    await sleep(100);
    assert.strictEqual(urls[urls.length - 1], '/api/admin/audit?scope=PLATFORM&page=0', '上一页 → page=0');
  });

  await step('B8', '租户域缺编号 → 本地校验、零请求', async () => {
    let queries = 0;
    const b8 = makePage(auditSrc, 'admin-A', u => {
      if (String(u).includes('/api/admin/audit')) {
        queries++;
        return okJson(auditRows('x', 'TENANT_CREATE'));
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(b8, 'audit-scope').value = 'TENANT';
    elOf(b8, 'audit-tenant-id').value = '';
    submitForm(b8, 'audit-query-form', [['scope', 'TENANT'], ['tenantId', '']]);
    await sleep(100);
    assert.strictEqual(queries, 0, '缺租户编号不得发请求（服务端也会 400，本地先拦）');
    const error = b8.queryEls['[data-audit-field-error="tenantId"]'];
    assert.strictEqual(error.hidden, false, '字段错误可见');
    assert.ok(error.textContent.includes('选择') && error.textContent.includes('诊所'), '校验文案: ' + error.textContent);
  });

  await step('B9', '查询 401（本会话失效）→ token 清除、回登录页', async () => {
    const b9 = makePage(auditSrc, 'admin-A', u => {
      if (String(u).includes('/api/admin/audit'))
        return { ok: false, status: 401, json: async () => ({ error: 'unauthorized', message: '需要有效会话' }) };
      return okJson(meOk);
    });
    await sleep(50);
    elOf(b9, 'audit-scope').value = 'PLATFORM';
    submitForm(b9, 'audit-query-form', [['scope', 'PLATFORM'], ['tenantId', '']]);
    await sleep(100);
    assert.strictEqual(b9.store.loopbase_token, undefined, 'api 按本请求 token 清除失效会话');
    assert.strictEqual(b9.location.href, 'login.html', '本会话失效 → 回登录页');
  });

  if (activeTimers.size !== 0) failures.push('TIMERS');
  assert.deepStrictEqual(activeTimers.size, 0, '两页均无 timer 面——不得残留任何定时器');

  if (failures.length) {
    console.log('\n失败场景：' + failures.join('、'));
    console.log('T13 页面自检未通过（RED 或回归）');
    process.exit(1);
  }
  console.log('\n全部通过：T13 页面自检 OK（A 组 admins：A1-A9；B 组 audit：B1-B9；零残留定时器）');
})().catch(e => { console.error(e); process.exit(1); });
