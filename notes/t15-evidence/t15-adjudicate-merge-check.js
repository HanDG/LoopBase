#!/usr/bin/env node
/* T15：adjudicate 页面最小自检（node + vm，mock fetch/localStorage/DOM）——合并区扩展。
 * 覆盖（AGENTS.md 异步流程验收）：异步在途回包 + 登出/身份切换归属守卫；反例形态沿用
 * T14 既有同型（T-I 迟到渲染 / T-P 退出归属 / T-V 提交归属 / T-W 守卫后中途变值
 * Authorization 锚），针对本任务新增页面入口面：
 *   M1  预检正向（GET /api/admin/identities/merge/precheck 携带本页 token、summary/
 *       conflicts/tenants 渲染、mergeable → 「执行合并」可见、零 merge POST）；
 *   M2  换入后点预检（零请求、B-token 保留、只回登录页）；
 *   M3  预检在途换入 → 迟到成功回包不渲染（结果区/执行按钮保持隐藏、B-token 保留）；
 *   M4  预检不满足（keep 已合并等）→ 冲突逐条渲染、「执行合并」隐藏；
 *   M5  预检 400 → 错误反馈可见、执行按钮隐藏、不跳转；
 *   M6  执行正向（POST /api/admin/identities/merge 携带本页 token、载荷正确、成功反馈、
 *       执行按钮收起）；
 *   M7  换入后点执行（零请求、B-token 保留、只回登录页）；
 *   M8  执行在途换入 → 迟到成功回包不落地（不写成功反馈）；
 *   M9  执行 409（凭证冲突处置提示）→ 服务端文案如实展示 + 重新预检刷新视图 + 不跳转；
 *   M10/M11 预检/执行 401 → token 清除 + 回登录页；
 *   M12 执行在途 beforeunload → 页面已卸载（flowSeq 递增）→ 迟到回包不落地；
 *   M13 守卫后中途变值 → POST Authorization 锚定 pageToken（T-W 型）；
 *   M14 空手机号点预检 → 本地字段校验、零请求；
 *   M-Q/M-U 回归：查询与解绑在合并区加入后仍工作。
 * 页面无 timer 面（预检与执行为用户点击驱动，无轮询/倒计时）——尾部断言零残留定时器。
 * 逐场景独立运行、失败不中断：RED 证据须完整列出修复前失败的反例集。
 * 用法：node notes/t15-evidence/t15-adjudicate-merge-check.js
 */
const assert = require('assert');
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const staticDir = path.join(__dirname, '../../backend/src/main/resources/static');
const apiSrc = fs.readFileSync(path.join(staticDir, 'api.js'), 'utf8');
// RED 基线（守卫前形态）覆盖：T15_ADJUDICATE_SRC=<path> 指向无守卫变体（仅用于反例判别，不随任务提交）
const adjudicateSrc = fs.readFileSync(
  process.env.T15_ADJUDICATE_SRC || path.join(staticDir, 'adjudicate.js'), 'utf8');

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

/** 独立页面上下文（api.js + adjudicate.js，各自独立 localStorage/DOM）。
 * window.addEventListener 捕获监听器（T15 增：beforeunload 归属递增可被测试触发）。 */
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
    window: {
      listeners: {},
      addEventListener(type, fn) { this.listeners[type] = fn; }
    },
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
const mergeableOk = () => okJson({
  from: { id: 5, phone: '13900000001', status: 'ACTIVE' },
  keep: { id: 8, phone: '13900000002', status: 'ACTIVE' },
  conflicts: [], mergeable: true, affectedTenantIds: [3, 7]
});
const notMergeableOk = () => okJson({
  from: { id: 5, phone: '13900000001', status: 'ACTIVE' },
  keep: { id: 8, phone: '13900000002', status: 'MERGED' },
  conflicts: [{ type: 'KEEP_MERGED', message: '保留身份已合并（终态），不可重复合并' }],
  mergeable: false, affectedTenantIds: [3]
});
const submitForm = (page, formId, values) => {
  const form = page.els[formId];
  form.values = values;
  form.listeners.submit({ preventDefault() {}, currentTarget: form });
};

(async () => {
  /* ================= S1：静态 id 契约（直接读真实 HTML，不依赖 mock DOM） =================
   * P1（2026-09-20 现场）：adjudicate.js 全部 el('...') 目标必须在真实 adjudicate.html 中
   * 存在对应 id。T15 合并区只写 data-* 属性漏写 id → el() = getElementById 返回 null →
   * 页面加载顶层 addEventListener 抛 TypeError，后续 submit/logout/beforeunload/loadPage
   * 全不注册（DevTools 确认）。mock DOM 按需物化 id 无法暴露此缺陷——本契约逐字读真实
   * HTML/JS 源核对，不维护手工 id 清单。 */

  await step('S1', '静态契约：adjudicate.js 每个 el(\'...\') 目标在真实 adjudicate.html 中都有对应 id', async () => {
    const htmlSrc = fs.readFileSync(path.join(staticDir, 'adjudicate.html'), 'utf8');
    // adjudicateSrc 默认即真实 adjudicate.js（T15_ADJUDICATE_SRC 仅历史 RED 变体复现用，本契约不依赖它）
    const elTargets = [...new Set(
      [...adjudicateSrc.matchAll(/el\('([^']+)'\)/g)].map(m => m[1])
    )];
    assert.ok(elTargets.length > 0, 'adjudicate.js 至少含一个 el() 调用（契约非空）');
    const missing = elTargets.filter(id => !htmlSrc.includes('id="' + id + '"'));
    assert.deepStrictEqual(missing, [],
      '真实 HTML 缺失的 id（getElementById 返回 null → 顶层/交互崩溃）: ' + missing.join('、'));
  });

  /* ================= M 组：adjudicate.js 合并区 ================= */

  await step('M1', '预检正向 → GET 携带本页 token、三行结果渲染、执行按钮可见、零 merge POST', async () => {
    let url = null, auth = null, merges = 0;
    const m1 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/merge/precheck')) {
        url = s;
        auth = options.headers.Authorization;
        return mergeableOk();
      }
      if (s.includes('/api/admin/identities/merge')) { merges++; return okJson({ ok: true }); }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m1, 'adjudicate-merge-from').value = '13900000001';
    elOf(m1, 'adjudicate-merge-keep').value = '13900000002';
    m1.els['adjudicate-merge-precheck'].listeners.click();
    await sleep(100);
    assert.strictEqual(url, '/api/admin/identities/merge/precheck?fromPhone=13900000001&keepPhone=13900000002',
      '预检 URL（显式双参数）');
    assert.strictEqual(auth, 'Bearer admin-A', '预检携带本页持有的 token（归属锚 = pageToken）');
    assert.ok(m1.els['adjudicate-merge-summary'].textContent.includes('来源身份 #5'),
      '渲染来源身份: ' + m1.els['adjudicate-merge-summary'].textContent);
    assert.ok(m1.els['adjudicate-merge-summary'].textContent.includes('保留身份 #8'),
      '渲染保留身份');
    assert.strictEqual(m1.els['adjudicate-merge-conflicts'].textContent, '合并条件满足',
      '无冲突渲染');
    assert.strictEqual(m1.els['adjudicate-merge-tenants'].textContent, '受影响租户：3,7',
      '受影响租户并集渲染');
    assert.strictEqual(m1.els['adjudicate-merge-result'].hidden, false, '结果区可见');
    assert.strictEqual(m1.els['adjudicate-merge-submit'].hidden, false,
      'mergeable → 「执行合并」按钮可见');
    assert.strictEqual(merges, 0, '预检不得触发执行 POST');
  });

  await step('M2', '换入后点预检 → 零请求、B-token 保留、只回登录页（T-V 型）', async () => {
    let prechecks = 0;
    const m2 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/merge/precheck')) { prechecks++; return mergeableOk(); }
      return okJson(meOk);
    });
    await sleep(50);
    m2.store.loopbase_token = 'admin-B';               // 另一标签页换入新管理员会话
    elOf(m2, 'adjudicate-merge-from').value = '13900000001';
    elOf(m2, 'adjudicate-merge-keep').value = '13900000002';
    m2.els['adjudicate-merge-precheck'].listeners.click();
    await sleep(100);
    assert.strictEqual(prechecks, 0, '旧页不得以换入的 B 会话发出预检（视图随 token 错置）');
    assert.strictEqual(m2.store.loopbase_token, 'admin-B', 'B-token 保留（不清共享 token）');
    assert.strictEqual(m2.location.href, 'login.html', '旧页只回登录页');
  });

  await step('M3', '预检在途换入 → 迟到成功回包不渲染、执行按钮不现、B-token 保留（T-I 型变体）', async () => {
    const m3 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/merge/precheck'))
        return new Promise(res => setTimeout(() => res(mergeableOk()), 1500));
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m3, 'adjudicate-merge-from').value = '13900000001';
    elOf(m3, 'adjudicate-merge-keep').value = '13900000002';
    m3.els['adjudicate-merge-precheck'].listeners.click();   // A 的预检在途
    m3.store.loopbase_token = 'admin-B';               // 在途期间换入新会话
    await sleep(1700);                                 // 迟到回包已到达
    assert.strictEqual(elOf(m3, 'adjudicate-merge-result').hidden, true,
      '迟到预检回包不得展开结果区');
    assert.strictEqual(elOf(m3, 'adjudicate-merge-summary').textContent, '',
      '迟到回包不写摘要');
    assert.strictEqual(elOf(m3, 'adjudicate-merge-submit').hidden, true,
      '迟到回包不得放行「执行合并」');
    assert.strictEqual(m3.location.href, '', '200 回包不触发跳转');
    assert.strictEqual(m3.store.loopbase_token, 'admin-B', 'B-token 保留');
  });

  await step('M4', '预检不满足（keep 已合并）→ 冲突逐条渲染、「执行合并」隐藏', async () => {
    const m4 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/merge/precheck')) return notMergeableOk();
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m4, 'adjudicate-merge-from').value = '13900000001';
    elOf(m4, 'adjudicate-merge-keep').value = '13900000002';
    m4.els['adjudicate-merge-precheck'].listeners.click();
    await sleep(100);
    assert.ok(m4.els['adjudicate-merge-conflicts'].textContent.includes('合并条件不满足'),
      '不满足前缀: ' + m4.els['adjudicate-merge-conflicts'].textContent);
    assert.ok(m4.els['adjudicate-merge-conflicts'].textContent.includes('保留身份已合并'),
      '冲突逐条渲染服务端文案');
    assert.strictEqual(m4.els['adjudicate-merge-submit'].hidden, true,
      'mergeable=false → 「执行合并」隐藏');
  });

  await step('M5', '预检 400 → 错误反馈可见、执行按钮隐藏、不跳转', async () => {
    const m5 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/merge/precheck'))
        return { ok: false, status: 400, json: async () => (
          { error: 'bad_request', message: '来源与保留手机号不能相同' }) };
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m5, 'adjudicate-merge-from').value = '13900000001';
    elOf(m5, 'adjudicate-merge-keep').value = '13900000001';
    m5.els['adjudicate-merge-precheck'].listeners.click();
    await sleep(100);
    const error = m5.queryEls['[data-adjudicate-feedback="merge-error"]'];
    assert.strictEqual(error.textContent, '来源与保留手机号不能相同', '400 文案如实展示');
    assert.strictEqual(error.hidden, false, '拒绝提示可见');
    assert.strictEqual(m5.els['adjudicate-merge-submit'].hidden, true, '执行按钮隐藏');
    assert.strictEqual(m5.location.href, '', '400 非会话失效，不跳登录');
  });

  await step('M6', '执行正向 → POST 携带本页 token、载荷正确、成功反馈、执行按钮收起', async () => {
    let posts = 0, auth = null, body = null;
    const m6 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/api/admin/identities/merge') && options && options.method === 'POST'
          && !s.includes('precheck')) {
        posts++;
        auth = options.headers.Authorization;
        body = JSON.parse(options.body);
        return okJson({ ok: true });
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m6, 'adjudicate-merge-from').value = '13900000001';
    elOf(m6, 'adjudicate-merge-keep').value = '13900000002';
    elOf(m6, 'adjudicate-merge-submit').hidden = false;   // 预检已放行（前置动作由 M1/M4 覆盖）
    submitForm(m6, 'adjudicate-merge-form', [['mergeFrom', '13900000001'], ['mergeKeep', '13900000002']]);
    await sleep(100);
    assert.strictEqual(posts, 1, '合并 POST 已发出（正向对照）');
    assert.strictEqual(auth, 'Bearer admin-A', 'POST 携带本页持有的 token（归属锚 = pageToken）');
    assert.deepStrictEqual(body, { fromPhone: '13900000001', keepPhone: '13900000002' },
      '合并载荷（fromPhone + keepPhone）');
    assert.strictEqual(m6.els['adjudicate-merge-submit'].hidden, true, '成功后执行按钮收起');
    const success = m6.queryEls['[data-adjudicate-feedback="merge-success"]'];
    assert.ok(success.textContent.includes('合并成功'), '成功反馈: ' + success.textContent);
    assert.strictEqual(success.hidden, false, '成功反馈展示');
  });

  await step('M7', '换入后点执行 → 零请求、B-token 保留、只回登录页（T-V 型）', async () => {
    let merges = 0;
    const m7 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/api/admin/identities/merge')) { merges++; return okJson({ ok: true }); }
      return okJson(meOk);
    });
    await sleep(50);
    m7.store.loopbase_token = 'admin-B';               // 换入新会话
    submitForm(m7, 'adjudicate-merge-form', [['mergeFrom', '13900000001'], ['mergeKeep', '13900000002']]);
    await sleep(100);
    assert.strictEqual(merges, 0, '换入后点执行不得发出合并 POST（审计随 token 错置即错置）');
    assert.strictEqual(m7.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(m7.location.href, 'login.html', '旧页只回登录页');
  });

  await step('M8', '执行在途换入 → 迟到成功回包不落地（不写成功反馈、执行按钮保留）', async () => {
    let posts = 0;
    const m8 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/api/admin/identities/merge') && options && options.method === 'POST'
          && !s.includes('precheck')) {
        posts++;
        return new Promise(res => setTimeout(() => res(okJson({ ok: true })), 1500));
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m8, 'adjudicate-merge-from').value = '13900000001';
    elOf(m8, 'adjudicate-merge-keep').value = '13900000002';
    elOf(m8, 'adjudicate-merge-submit').hidden = false;
    submitForm(m8, 'adjudicate-merge-form', [['mergeFrom', '13900000001'], ['mergeKeep', '13900000002']]);
    m8.store.loopbase_token = 'admin-B';               // 合并在途期间换入新会话
    await sleep(1700);                                 // 迟到成功回包已到达
    assert.strictEqual(posts, 1, '合并 POST 在换入前已发出（对照）');
    assert.strictEqual(m8.queryEls['[data-adjudicate-feedback="merge-success"]'].textContent, '',
      '迟到成功回包不写成功反馈（归属已失）');
    assert.strictEqual(m8.els['adjudicate-merge-submit'].hidden, false,
      '迟到成功回包不收起执行按钮');
    assert.strictEqual(m8.store.loopbase_token, 'admin-B', 'B-token 保留');
    assert.strictEqual(m8.location.href, '', '200 回包不触发跳转');
  });

  await step('M9', '执行 409（凭证冲突处置提示）→ 重新预检刷新冲突视图、处置文案由冲突节点承载、不跳转', async () => {
    let posts = 0, prechecks = 0;
    const m9 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/api/admin/identities/merge') && options && options.method === 'POST'
          && !s.includes('precheck')) {
        posts++;
        return { ok: false, status: 409, json: async () => (
          { error: 'conflict',
            message: '同应用凭证冲突（MINIAPP）：请先在凭证解绑裁决中解绑一方凭证后重新合并' }) };
      }
      if (s.includes('/merge/precheck')) {
        prechecks++;
        return okJson({                          // 重新预检：冲突仍在（同应用双 ACTIVE）
          from: { id: 5, phone: '13900000001', status: 'ACTIVE' },
          keep: { id: 8, phone: '13900000002', status: 'ACTIVE' },
          conflicts: [{ type: 'SAME_APP_BOTH_ACTIVE',
            message: '同应用凭证冲突（MINIAPP）：请先在凭证解绑裁决中解绑一方凭证后重新合并' }],
          mergeable: false, affectedTenantIds: [3, 7]
        });
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m9, 'adjudicate-merge-from').value = '13900000001';
    elOf(m9, 'adjudicate-merge-keep').value = '13900000002';
    elOf(m9, 'adjudicate-merge-submit').hidden = false;
    submitForm(m9, 'adjudicate-merge-form', [['mergeFrom', '13900000001'], ['mergeKeep', '13900000002']]);
    await sleep(100);
    assert.strictEqual(posts, 1, '409 前 POST 已发出（对照）');
    assert.strictEqual(prechecks, 1, '409 后重新预检刷新冲突视图');
    const conflicts = m9.els['adjudicate-merge-conflicts'];
    assert.ok(conflicts.textContent.includes('合并条件不满足'), '刷新后冲突视图前缀');
    assert.ok(conflicts.textContent.includes('解绑一方凭证后重新合并'),
      '处置提示（先解绑再合并）由冲突节点承载: ' + conflicts.textContent);
    assert.ok(conflicts.textContent.includes('同应用凭证冲突'), '服务端文案如实展示');
    assert.strictEqual(m9.els['adjudicate-merge-submit'].hidden, true,
      '刷新后（仍不满足）执行按钮隐藏');
    assert.strictEqual(m9.location.href, '', '409 非会话失效，不跳登录');
  });

  await step('M10', '预检 401（本会话失效）→ token 清除、回登录页', async () => {
    const m10 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/merge/precheck'))
        return { ok: false, status: 401, json: async () => ({ error: 'unauthorized', message: '需要有效会话' }) };
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m10, 'adjudicate-merge-from').value = '13900000001';
    elOf(m10, 'adjudicate-merge-keep').value = '13900000002';
    m10.els['adjudicate-merge-precheck'].listeners.click();
    await sleep(100);
    assert.strictEqual(m10.store.loopbase_token, undefined, 'api 按本请求 token 清除失效会话');
    assert.strictEqual(m10.location.href, 'login.html', '本会话失效 → 回登录页');
  });

  await step('M11', '执行 401（本会话失效）→ token 清除、回登录页', async () => {
    const m11 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/api/admin/identities/merge') && options && options.method === 'POST'
          && !s.includes('precheck'))
        return { ok: false, status: 401, json: async () => ({ error: 'unauthorized', message: '需要有效会话' }) };
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m11, 'adjudicate-merge-from').value = '13900000001';
    elOf(m11, 'adjudicate-merge-keep').value = '13900000002';
    elOf(m11, 'adjudicate-merge-submit').hidden = false;
    submitForm(m11, 'adjudicate-merge-form', [['mergeFrom', '13900000001'], ['mergeKeep', '13900000002']]);
    await sleep(100);
    assert.strictEqual(m11.store.loopbase_token, undefined, 'api 按本请求 token 清除失效会话');
    assert.strictEqual(m11.location.href, 'login.html', '本会话失效 → 回登录页');
  });

  await step('M12', '执行在途 beforeunload → 页面已卸载（flowSeq 递增）→ 迟到回包不落地', async () => {
    let posts = 0;
    const m12 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/api/admin/identities/merge') && options && options.method === 'POST'
          && !s.includes('precheck')) {
        posts++;
        return new Promise(res => setTimeout(() => res(okJson({ ok: true })), 1500));
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m12, 'adjudicate-merge-from').value = '13900000001';
    elOf(m12, 'adjudicate-merge-keep').value = '13900000002';
    elOf(m12, 'adjudicate-merge-submit').hidden = false;
    submitForm(m12, 'adjudicate-merge-form', [['mergeFrom', '13900000001'], ['mergeKeep', '13900000002']]);
    m12.sandbox.window.listeners['beforeunload']();    // 页面卸载（归属 seq 递增）
    await sleep(1700);                                 // 迟到成功回包已到达
    assert.strictEqual(posts, 1, '合并 POST 在卸载前已发出（对照）');
    assert.strictEqual(m12.queryEls['[data-adjudicate-feedback="merge-success"]'].textContent, '',
      '卸载后迟到回包不写成功反馈');
    assert.strictEqual(m12.els['adjudicate-merge-submit'].hidden, false, '卸载后迟到回包不收起执行按钮');
  });

  await step('M13', '守卫后中途变值 → POST Authorization 仍锚定 pageToken；回包不落地（T-W 型）', async () => {
    let auth = null, posts = 0;
    const m13 = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/api/admin/identities/merge') && options && options.method === 'POST'
          && !s.includes('precheck')) {
        posts++;
        auth = options.headers.Authorization;
        return okJson({ ok: true });
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m13, 'adjudicate-merge-from').value = '13900000001';
    elOf(m13, 'adjudicate-merge-keep').value = '13900000002';
    elOf(m13, 'adjudicate-merge-submit').hidden = false;
    let reads = 0;
    m13.sandbox.localStorage.getItem = () => {          // 按读取次序变值：守卫读 A，其后读 B
      reads++;
      return reads === 1 ? 'admin-A' : 'admin-B';
    };
    submitForm(m13, 'adjudicate-merge-form', [['mergeFrom', '13900000001'], ['mergeKeep', '13900000002']]);
    await sleep(100);
    assert.strictEqual(posts, 1, '守卫通过后 POST 已发出（对照）');
    assert.strictEqual(auth, 'Bearer admin-A',
      'POST Authorization 锚定本页 pageToken（不随守卫后的重读漂移）');
    assert.strictEqual(m13.queryEls['[data-adjudicate-feedback="merge-success"]'].textContent, '',
      '事后 owns 失配（token 已变）→ 成功回包不落地');
    assert.strictEqual(m13.location.href, '', '守卫后变值不触发跳转（回包 200）');
  });

  await step('M14', '空手机号点预检 → 本地字段校验、零请求', async () => {
    let prechecks = 0;
    const m14 = makePage(adjudicateSrc, 'admin-A', u => {
      if (String(u).includes('/merge/precheck')) { prechecks++; return mergeableOk(); }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(m14, 'adjudicate-merge-from').value = '   ';
    elOf(m14, 'adjudicate-merge-keep').value = '';
    m14.els['adjudicate-merge-precheck'].listeners.click();
    await sleep(100);
    assert.strictEqual(prechecks, 0, '空手机号不发预检请求');
    const fromError = m14.queryEls['[data-adjudicate-field-error="mergeFrom"]'];
    const keepError = m14.queryEls['[data-adjudicate-field-error="mergeKeep"]'];
    assert.strictEqual(fromError.hidden, false, '来源字段错误可见');
    assert.ok(fromError.textContent.includes('来源手机号'), '来源校验文案: ' + fromError.textContent);
    assert.strictEqual(keepError.hidden, false, '保留字段错误可见');
    assert.ok(keepError.textContent.includes('保留手机号'), '保留校验文案: ' + keepError.textContent);
  });

  /* ================= 回归：查询与解绑在合并区加入后仍工作 ================= */

  await step('M-Q', '回归：查询正向仍携带本页 token、身份摘要/凭证行渲染', async () => {
    let url = null, auth = null;
    const mq = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      if (String(u).includes('/api/admin/identities')) {
        url = String(u);
        auth = options.headers.Authorization;
        return viewOk('ACTIVE', 'mq');
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(mq, 'adjudicate-phone').value = '13900000001';
    submitForm(mq, 'adjudicate-query-form', [['phone', '13900000001']]);
    await sleep(100);
    assert.strictEqual(url, '/api/admin/identities?phone=13900000001', '查询 URL');
    assert.strictEqual(auth, 'Bearer admin-A', '查询携带本页 token');
    assert.ok(mq.els['adjudicate-identity-summary'].textContent.includes('身份 #5'), '身份摘要渲染');
    assert.ok(textOf(mq.els['adjudicate-credential-body']).includes('o-mq'), '凭证行渲染');
    assert.strictEqual(findButton(mq.els['adjudicate-credential-body'], '解绑') != null, true,
      'ACTIVE 行仍有「解绑」按钮');
  });

  await step('M-U', '回归：解绑正向仍 POST 携带本页 token、成功反馈', async () => {
    let posts = 0, auth = null, views = 0;
    const mu = makePage(adjudicateSrc, 'admin-A', (u, options) => {
      const s = String(u);
      if (s.includes('/unbind') && options && options.method === 'POST') {
        posts++;
        auth = options.headers.Authorization;
        return unbindOk();
      }
      if (s.includes('/api/admin/identities')) {
        views++;                       // 首次查询 ACTIVE（解绑按钮可点）；解绑后重查 UNBOUND
        return viewOk(views === 1 ? 'ACTIVE' : 'UNBOUND', 'mu');
      }
      return okJson(meOk);
    });
    await sleep(50);
    elOf(mu, 'adjudicate-phone').value = '13900000001';
    submitForm(mu, 'adjudicate-query-form', [['phone', '13900000001']]);
    await sleep(100);
    findButton(mu.els['adjudicate-credential-body'], '解绑').listeners.click();
    elOf(mu, 'adjudicate-evidence-type').value = 'WRITTEN_RECORD';
    elOf(mu, 'adjudicate-evidence-description').value = '回归验证';
    submitForm(mu, 'adjudicate-unbind-form', [['evidenceType', 'WRITTEN_RECORD'], ['description', '回归验证']]);
    await sleep(100);
    assert.strictEqual(posts, 1, '解绑 POST 已发出');
    assert.strictEqual(auth, 'Bearer admin-A', '解绑携带本页 token');
    assert.ok(mu.queryEls['[data-adjudicate-feedback="unbind-success"]'].textContent.includes('已解绑'),
      '解绑成功反馈');
  });

  if (activeTimers.size !== 0) failures.push('TIMERS');
  assert.deepStrictEqual(activeTimers.size, 0, '页面无 timer 面——不得残留任何定时器');

  if (failures.length) {
    console.log('\n失败场景：' + failures.join('、'));
    console.log('T15 页面自检未通过（RED 或回归）');
    process.exit(1);
  }
  console.log('\n全部通过：T15 页面自检 OK（M 组合并 M1-M14 + 回归 M-Q/M-U；零残留定时器）');
})().catch(e => { console.error(e); process.exit(1); });
