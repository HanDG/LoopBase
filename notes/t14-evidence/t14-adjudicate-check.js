#!/usr/bin/env node
/* T14：adjudicate 页面最小自检（node + vm，mock fetch/localStorage/DOM）。
 * 覆盖（AGENTS.md 异步流程验收）：异步在途回包 + 登出/身份切换归属守卫；
 * 反例形态沿用 T13 既有同型（T-I 迟到渲染 / T-P 退出归属 / T-V 提交归属 /
 * T-W 守卫后中途变值 Authorization 锚），针对本任务页面入口面：
 *   C1 载入渲染会话信息（/api/me）；
 *   C2 查询正向（GET /api/admin/identities?phone=… 携带本页 token、身份摘要/凭证行渲染、
 *      ACTIVE 行给「解绑」按钮、UNBOUND 行只展示）；
 *   C3 换入后点查询（零请求、B-token 保留、只回登录页）；
 *   C4 查询在途换入 → 迟到成功回包不渲染（不写结果区、不展开解绑区）；
 *   C5 解绑正向（点「解绑」展开表单 → POST /api/admin/credentials/{id}/unbind 携带
 *      本页 token、载荷正确、成功反馈、列表刷新为 UNBOUND）；
 *   C6 换入后点「解绑」（零请求、B-token 保留、只回登录页）；
 *   C7 解绑在途换入 → 迟到成功回包不落地（不写成功反馈、不刷新列表）；
 *   C8 空证据描述 → 本地校验、零 POST；
 *   C9 解绑 409（凭证已解绑）→ 文案可见、刷新视图、不跳转；
 *   C10/C11 查询/解绑 401 → token 清除 + 回登录页；
 *   C12 换入后点退出（零 logout）；
 *   C13 守卫后中途变值 → POST Authorization 锚定 pageToken；
 *   C14 迟到 /api/me 不覆盖。
 * 页面无 timer 面（查询与解绑由用户点击驱动，无轮询/倒计时）——尾部断言零残留定时器。
 * 逐场景独立运行、失败不中断：RED 证据须完整列出修复前失败的反例集。
 * 用法：node notes/t14-evidence/t14-adjudicate-check.js
 */
const assert = require('assert');
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const staticDir = path.join(__dirname, '../../backend/src/main/resources/static');
const apiSrc = fs.readFileSync(path.join(staticDir, 'api.js'), 'utf8');
// RED 基线（守卫前形态）覆盖：T14_ADJUDICATE_SRC=<path> 指向无守卫变体（仅用于反例判别，不随任务提交）
const adjudicateSrc = fs.readFileSync(
  process.env.T14_ADJUDICATE_SRC || path.join(staticDir, 'adjudicate.js'), 'utf8');

const sleep = ms => new Promise(r => setTimeout(r, ms));

// 定时器追踪：页面声明无 timer 面——任何意外 setTimeout 都会在尾部断言暴露
const rawSetTimeout = setTimeout, rawClearTimeout = clearTimeout;
const activeTimers = new Set();
const trackedSetTimeout = (fn, ms) => {
  const id = rawSetTimeout(() => { activeTimers.delete(id); fn(); }, ms);
  activeTimers.add(id);
  return id;
};
const trackedClearTimeout = id => { if (activeTimers.delete(id)) rawClearTimeout(id); };

/** 独立页面上下文（api.js + adjudicate.js，各自独立 localStorage/DOM）。 */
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

/** 在渲染树中找第一个含指定文本的按钮（凭证行「解绑」按钮定位）。 */
const findButton = (node, label) => {
  if (node.textContent === label) return node;
  for (const child of node.children || []) {
    const found = findButton(child, label);
    if (found) return found;
  }
  return null;
};

/** 逐场景运行：失败记录并继续，末尾汇总退出码（RED 证据须列全失败反例）。 */
const failures = [];
const step = async (label, detail, fn) => {
  try {
    await fn();
    console.log(label + ' OK  ' + detail);
  } catch (e) {
    failures.push(label);
    console.log(label + ' FAIL  ' + e.stack.split('\n').slice(0, 3).join(' | '));
  }
};

const meOk = { kind: 'PLATFORM_ADMIN', restricted: false, phoneTail: '8000' };
const okJson = body => ({ ok: true, status: 200, json: async () => body });
const unbindOk = () => okJson({ ok: true });
const viewOk = (status, marker) => okJson({
  identity: { id: 5, phone: '13900000001', status: 'ACTIVE' },
  affectedTenantIds: [3, 7],
  credentials: [{
    id: 9, application: 'MINIAPP', openid: 'o-' + marker, status,
    boundAt: '2026-09-17T10:00:00+08:00', unboundAt: status === 'UNBOUND' ? '2026-09-18T11:00:00+08:00' : null
  }]
});
const submitForm = (page, formId, values) => {
  const form = page.els[formId];
  form.values = values;
  form.listeners.submit({ preventDefault() {}, currentTarget: form });
};

(async () => {
  /* ================= C 组：adjudicate.js ================= */

  await step('C1', '载入渲染会话信息（带会话不跳登录页）', async () => {
    const c1 = makePage(adjudicateSrc, 'admin-A', () => okJson(meOk));
    await sleep(50);
    assert.strictEqual(c1.location.href, '', '载入时带会话不得跳回登录页');
    assert.ok(c1.els['me'].textContent.includes('PLATFORM_ADMIN'), '载入即渲染当前会话信息');
  });

  await step('C2', '查询正向 → GET 携带本页 token、身份摘要/凭证行/解绑按钮渲染', async () => {
    let url = null, auth = null;
    const c2 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      if (String(u).includes('/api/admin/identities')) {
        url = String(u);
        auth = options.headers.Authorization;
        return viewOk('ACTIVE', 'c2');
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(c2, 'adjudicate-phone').value = '13900000001';
    submitForm(c2, 'adjudicate-query-form', [['phone', '13900000001']]);
    await sleep(100);
    assert.strictEqual(url, '/api/admin/identities?phone=13900000001', '查询 URL（显式 target = 手机号）');
    assert.strictEqual(auth, 'Bearer admin-A', '查询携带本页持有的 token（归属锚 = pageToken）');
    const summary = c2.els['adjudicate-identity-summary'];
    assert.ok(summary.textContent.includes('身份 #5'), '渲染身份编号');
    assert.ok(summary.textContent.includes('受影响租户 3,7'), '渲染受影响租户清单');
    const bodyText = textOf(c2.els['adjudicate-credential-body']);
    assert.ok(bodyText.includes('#9'), '渲染凭证编号');
    assert.ok(bodyText.includes('o-c2'), '渲染 openid');
    assert.ok(bodyText.includes('ACTIVE'), '渲染凭证状态');
    assert.ok(bodyText.includes('2026-09-17 10:00'), '渲染绑定时间（ISO→可读）');
    assert.strictEqual(c2.els['adjudicate-result-section'].hidden, false, '结果区可见');
    assert.strictEqual(findButton(c2.els['adjudicate-credential-body'], '解绑') != null, true,
      'ACTIVE 行有「解绑」按钮');
  });

  await step('C3', '换入后点查询 → 零查询请求、B-token 保留、只回登录页（T-V 型）', async () => {
    let queries = 0;
    const c3 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/api/admin/identities')) {
        queries++;
        return viewOk('ACTIVE', 'c3');
      }
      return okJson(meOk);
    });
    await sleep(50);
    c3.store.loopbase_token = 'admin-B';               // 另一标签页换入新管理员会话
    elOf(c3, 'adjudicate-phone').value = '13900000001';
    submitForm(c3, 'adjudicate-query-form', [['phone', '13900000001']]);
    await sleep(100);
    assert.strictEqual(queries, 0, '旧页不得以换入的 B 会话发出查询（凭证明细随 token 错置）');
    assert.strictEqual(c3.store.loopbase_token, 'admin-B', 'B-token 保留（不清共享 token）');
    assert.strictEqual(c3.location.href, 'login.html', '旧页只回登录页');
  });

  await step('C4', '查询在途换入 → 迟到成功回包不渲染（不写结果区）、B-token 保留（T-I 型变体）', async () => {
    const c4 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/api/admin/identities'))
        return new Promise(res => setTimeout(() => res(viewOk('ACTIVE', '旧页数据')), 1500));
      return okJson(meOk);
    });
    await sleep(50);
    elOf(c4, 'adjudicate-phone').value = '13900000001';
    submitForm(c4, 'adjudicate-query-form', [['phone', '13900000001']]);   // A 的查询在途
    c4.store.loopbase_token = 'admin-B';               // 在途期间换入新会话
    await sleep(1700);                                 // 迟到回包已到达
    assert.strictEqual(elOf(c4, 'adjudicate-result-section').hidden, true,
      '迟到查询回包不得展开结果区');
    assert.strictEqual(textOf(elOf(c4, 'adjudicate-credential-body')).includes('旧页数据'), false,
      '迟到查询回包不得把旧会话数据渲染到已换入的新会话页面');
    assert.strictEqual(elOf(c4, 'adjudicate-identity-summary').textContent, '',
      '迟到回包不写身份摘要');
    assert.strictEqual(c4.location.href, '', '200 回包不触发跳转');
    assert.strictEqual(c4.store.loopbase_token, 'admin-B', 'B-token 保留');
  });

  await step('C5', '解绑正向 → POST 携带本页 token、载荷正确、成功反馈、列表刷新为 UNBOUND', async () => {
    let posts = 0, auth = null, body = null, queries = 0, refreshStatus = null;
    const c5 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/api/admin/credentials/9/unbind') && options && options.method === 'POST') {
        posts++;
        auth = options.headers.Authorization;
        body = JSON.parse(options.body);
        return unbindOk();
      }
      if (s.includes('/api/admin/identities')) {
        queries++;
        refreshStatus = refreshStatus || 'ACTIVE';
        return viewOk(refreshStatus, 'c5');
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(c5, 'adjudicate-phone').value = '13900000001';
    submitForm(c5, 'adjudicate-query-form', [['phone', '13900000001']]);
    await sleep(100);
    const unbindButton = findButton(c5.els['adjudicate-credential-body'], '解绑');
    assert.ok(unbindButton, 'ACTIVE 行有「解绑」按钮');
    unbindButton.listeners.click();
    assert.strictEqual(c5.els['adjudicate-unbind-section'].hidden, false, '点解绑展开解绑表单');
    assert.ok(c5.els['adjudicate-unbind-target'].textContent.includes('#9'),
      '表单标注目标凭证编号');
    elOf(c5, 'adjudicate-evidence-type').value = 'WRITTEN_RECORD';
    elOf(c5, 'adjudicate-evidence-description').value = '携纸质营业执照到店核验';
    refreshStatus = 'UNBOUND';                          // 解绑成功后刷新视图返回 UNBOUND
    submitForm(c5, 'adjudicate-unbind-form', [['evidenceType', 'WRITTEN_RECORD'], ['description', '携纸质营业执照到店核验']]);
    await sleep(100);
    assert.strictEqual(posts, 1, '解绑 POST 已发出（正向对照）');
    assert.strictEqual(auth, 'Bearer admin-A', 'POST 携带本页持有的 token（归属锚 = pageToken）');
    assert.deepStrictEqual(body, { evidenceType: 'WRITTEN_RECORD', description: '携纸质营业执照到店核验' },
      '解绑载荷（证据类型 + 描述）');
    assert.strictEqual(c5.els['adjudicate-unbind-section'].hidden, true, '成功后解绑区收起');
    const success = c5.queryEls['[data-adjudicate-feedback="unbind-success"]'];
    assert.ok(success.textContent.includes('已解绑'), '成功反馈可见: ' + success.textContent);
    assert.strictEqual(success.hidden, false, '成功反馈展示');
    assert.strictEqual(queries, 2, '成功后刷新凭证列表（UNBOUND 留痕可见）');
    assert.ok(textOf(c5.els['adjudicate-credential-body']).includes('UNBOUND'), '刷新后凭证状态 UNBOUND');
    assert.ok(textOf(c5.els['adjudicate-credential-body']).includes('2026-09-18 11:00'), '解绑时间可见');
  });

  await step('C6', '换入后点凭证行「解绑」→ 零请求、B-token 保留、只回登录页', async () => {
    let requests = 0;
    const c6 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/api/admin/identities')) {
        requests++;
        return viewOk('ACTIVE', 'c6');
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(c6, 'adjudicate-phone').value = '13900000001';
    submitForm(c6, 'adjudicate-query-form', [['phone', '13900000001']]);
    await sleep(100);
    requests = 0;
    const unbindButton = findButton(c6.els['adjudicate-credential-body'], '解绑');
    assert.ok(unbindButton, 'ACTIVE 行有「解绑」按钮');
    c6.store.loopbase_token = 'admin-B';               // 换入新会话
    unbindButton.listeners.click();
    await sleep(100);
    assert.strictEqual(requests, 0, '换入后点解绑不得发出任何请求（含查询刷新）');
    assert.strictEqual(c6.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(c6.location.href, 'login.html', '旧页只回登录页');
  });

  await step('C7', '解绑在途换入 → 迟到成功回包不落地（不写反馈/不刷新）、B-token 保留', async () => {
    let posts = 0, queries = 0;
    const c7 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/unbind') && options && options.method === 'POST') {
        posts++;
        return new Promise(res => setTimeout(() => res(unbindOk()), 1500));
      }
      if (s.includes('/api/admin/identities')) {
        queries++;
        return viewOk('ACTIVE', 'c7');
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(c7, 'adjudicate-phone').value = '13900000001';
    submitForm(c7, 'adjudicate-query-form', [['phone', '13900000001']]);
    await sleep(100);
    queries = 0;
    const unbindButton = findButton(c7.els['adjudicate-credential-body'], '解绑');
    unbindButton.listeners.click();
    elOf(c7, 'adjudicate-evidence-type').value = 'IN_PERSON_VERIFICATION';
    elOf(c7, 'adjudicate-evidence-description').value = '当面核验身份证';
    submitForm(c7, 'adjudicate-unbind-form', [['evidenceType', 'IN_PERSON_VERIFICATION'], ['description', '当面核验身份证']]);
    c7.store.loopbase_token = 'admin-B';               // 解绑在途期间换入新会话
    await sleep(1700);                                 // 迟到成功回包已到达
    assert.strictEqual(posts, 1, '解绑 POST 在换入前已发出（对照）');
    assert.strictEqual(c7.queryEls['[data-adjudicate-feedback="unbind-success"]'].textContent, '',
      '迟到成功回包不写成功反馈（归属已失）');
    assert.strictEqual(c7.els['adjudicate-unbind-section'].hidden, false,
      '迟到成功回包不收起解绑区');
    assert.strictEqual(queries, 0, '迟到成功回包不触发列表刷新');
    assert.strictEqual(c7.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(c7.location.href, '', '200 回包不触发跳转');
  });

  await step('C8', '空证据描述 → 本地校验、零 POST', async () => {
    let posts = 0;
    const c8 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/unbind')) {
        posts++;
        return unbindOk();
      }
      return okJson(meOk);
    });
    await sleep(50);
    // 不经查询直接物化解绑表单（描述为空 → 本地拦截）
    elOf(c8, 'adjudicate-evidence-type').value = 'WRITTEN_RECORD';
    elOf(c8, 'adjudicate-evidence-description').value = '   ';
    submitForm(c8, 'adjudicate-unbind-form', [['evidenceType', 'WRITTEN_RECORD'], ['description', '   ']]);
    await sleep(100);
    assert.strictEqual(posts, 0, '空描述不发解绑 POST');
    const error = c8.queryEls['[data-adjudicate-field-error="description"]'];
    assert.strictEqual(error.hidden, false, '字段错误可见');
    assert.ok(error.textContent.includes('证据描述'), '校验文案: ' + error.textContent);
  });

  await step('C9', '解绑 409（凭证已解绑）→ 文案可见、刷新视图、不跳转', async () => {
    let posts = 0, queries = 0;
    const c9 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/unbind') && options && options.method === 'POST') {
        posts++;
        return { ok: false, status: 409, json: async () => (
          { error: 'conflict', message: '凭证不存在或已解绑' }) };
      }
      if (s.includes('/api/admin/identities')) {
        queries++;
        return viewOk('ACTIVE', 'c9');
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(c9, 'adjudicate-phone').value = '13900000001';
    submitForm(c9, 'adjudicate-query-form', [['phone', '13900000001']]);
    await sleep(100);
    queries = 0;
    const unbindButton = findButton(c9.els['adjudicate-credential-body'], '解绑');
    unbindButton.listeners.click();
    elOf(c9, 'adjudicate-evidence-type').value = 'WRITTEN_RECORD';
    elOf(c9, 'adjudicate-evidence-description').value = '重复解绑';
    submitForm(c9, 'adjudicate-unbind-form', [['evidenceType', 'WRITTEN_RECORD'], ['description', '重复解绑']]);
    await sleep(100);
    assert.strictEqual(posts, 1, '409 前 POST 已发出（对照）');
    const error = c9.queryEls['[data-adjudicate-feedback="unbind-error"]'];
    assert.strictEqual(error.textContent, '凭证不存在或已解绑', '409 文案如实展示');
    assert.strictEqual(error.hidden, false, '拒绝提示可见');
    assert.strictEqual(queries, 1, '409 后刷新视图（UNBOUND 状态可见）');
    assert.strictEqual(c9.location.href, '', '409 非会话失效，不跳登录');
  });

  await step('C10', '查询 401（本会话失效）→ token 清除、回登录页', async () => {
    const c10 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/api/admin/identities'))
        return { ok: false, status: 401, json: async () => ({ error: 'unauthorized', message: '需要有效会话' }) };
      return okJson(meOk);
    });
    await sleep(50);
    elOf(c10, 'adjudicate-phone').value = '13900000001';
    submitForm(c10, 'adjudicate-query-form', [['phone', '13900000001']]);
    await sleep(100);
    assert.strictEqual(c10.store.loopbase_token, undefined, 'api 按本请求 token 清除失效会话');
    assert.strictEqual(c10.location.href, 'login.html', '本会话失效 → 回登录页');
  });

  await step('C11', '解绑 401（本会话失效）→ token 清除、回登录页', async () => {
    const c11 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/unbind') && options && options.method === 'POST')
        return { ok: false, status: 401, json: async () => ({ error: 'unauthorized', message: '需要有效会话' }) };
      if (s.includes('/api/admin/identities'))
        return viewOk('ACTIVE', 'c11');
      return okJson(meOk);
    });
    await sleep(50);
    elOf(c11, 'adjudicate-phone').value = '13900000001';
    submitForm(c11, 'adjudicate-query-form', [['phone', '13900000001']]);
    await sleep(100);
    const unbindButton = findButton(c11.els['adjudicate-credential-body'], '解绑');
    unbindButton.listeners.click();
    elOf(c11, 'adjudicate-evidence-type').value = 'WRITTEN_RECORD';
    elOf(c11, 'adjudicate-evidence-description').value = '会话已失效';
    submitForm(c11, 'adjudicate-unbind-form', [['evidenceType', 'WRITTEN_RECORD'], ['description', '会话已失效']]);
    await sleep(100);
    assert.strictEqual(c11.store.loopbase_token, undefined, 'api 按本请求 token 清除失效会话');
    assert.strictEqual(c11.location.href, 'login.html', '本会话失效 → 回登录页');
  });

  await step('C12', '换入后点退出 → 零 logout、B-token 保留、只回登录页（T-P 型）', async () => {
    let logouts = 0;
    const c12 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/api/session/logout')) {
        logouts++;
        return okJson({});
      }
      return okJson(meOk);
    });
    await sleep(50);
    c12.store.loopbase_token = 'admin-B';
    c12.els['btn-logout'].listeners.click();
    await sleep(100);
    assert.strictEqual(logouts, 0, '不得携带 B-token 注销（服务端会吊销别人会话）');
    assert.strictEqual(c12.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(c12.location.href, 'login.html', '本页只回登录页');
  });

  await step('C13', '守卫后中途变值 → POST Authorization 仍锚定 pageToken；回包不落地（T-W 型）', async () => {
    let auth = null, queries = 0;
    const c13 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/unbind') && options && options.method === 'POST') {
        auth = options.headers.Authorization;
        return unbindOk();
      }
      if (s.includes('/api/admin/identities')) {
        queries++;
        return viewOk('ACTIVE', 'c13');
      }
      return okJson(meOk);
    });
    await sleep(50);                                   // 载入排干（此前均为诚实读取）
    elOf(c13, 'adjudicate-phone').value = '13900000001';
    submitForm(c13, 'adjudicate-query-form', [['phone', '13900000001']]);
    await sleep(100);
    const unbindButton = findButton(c13.els['adjudicate-credential-body'], '解绑');
    unbindButton.listeners.click();
    elOf(c13, 'adjudicate-evidence-type').value = 'WRITTEN_RECORD';
    elOf(c13, 'adjudicate-evidence-description').value = '守卫后变值';
    let reads = 0;
    c13.sandbox.localStorage.getItem = () => {          // 按读取次序变值：守卫读 A，其后读 B
      reads++;
      return reads === 1 ? 'admin-A' : 'admin-B';
    };
    submitForm(c13, 'adjudicate-unbind-form', [['evidenceType', 'WRITTEN_RECORD'], ['description', '守卫后变值']]);
    await sleep(100);
    assert.strictEqual(auth, 'Bearer admin-A',
      'POST Authorization 锚定本页 pageToken（不随守卫后的重读漂移）');
    assert.strictEqual(c13.queryEls['[data-adjudicate-feedback="unbind-success"]'].textContent, '',
      '事后 owns 失配（token 已变）→ 成功回包不落地');
    assert.strictEqual(c13.location.href, '', '守卫后变值不触发跳转（回包 200）');
  });

  await step('C14', '迟到 /api/me → 不覆盖换入后的新会话信息（T-I 型）', async () => {
    const c14 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/api/me'))
        return new Promise(res => setTimeout(() => res(okJson(
          { kind: 'PLATFORM', restricted: true, phoneTail: '1111' })), 1500));
      return okJson(meOk);
    });
    elOf(c14, 'me').textContent = 'BASE';              // 独立标记载入后状态
    c14.store.loopbase_token = 'admin-B';               // 期间换入新会话
    await sleep(1700);                                 // 旧 A 的 /api/me 成功回包已到达
    assert.strictEqual(c14.els['me'].textContent, 'BASE', '迟到 /api/me 不得覆盖新会话信息');
  });

  if (activeTimers.size !== 0) failures.push('TIMERS');
  assert.deepStrictEqual(activeTimers.size, 0, '页面无 timer 面——不得残留任何定时器');

  if (failures.length) {
    console.log('\n失败场景：' + failures.join('、'));
    console.log('T14 页面自检未通过（RED 或回归）');
    process.exit(1);
  }
  console.log('\n全部通过：T14 页面自检 OK（C 组 adjudicate：C1-C14；零残留定时器）');
})().catch(e => { console.error(e); process.exit(1); });
