/* LoopBase 凭证解绑裁决页控制器（计划 T14；T15 增身份合并区）。共享 fetch 封装见 api.js。
 * 会话守卫与 audit.js 同型（T13 收口模式）：每个入口以载入时捕获的 pageToken 为本页
 * 会话——
 *   - 每个 await 后只在 owns(token, seq) 时渲染/写状态（迟到回包不覆盖新会话）；
 *   - 查询/解绑/合并预检/合并执行在点击时若共享 token 已被换入新会话取代 → 不发请求、
 *     只回登录页（解绑与合并会落审计，操作人随 token 错置即审计错置）；
 *   - 守卫通过后 api() 显式携带 pageToken（Authorization 与 401 清除归属锚定本页会话）。
 * 全部操作均由用户点击驱动，无轮询/倒计时——本页无 timer 面。 */
const el = id => document.getElementById(id);
const pageToken = localStorage.getItem(TOKEN_KEY);   // 本页进入时的会话（归属锚）
let flowSeq = 0;
let pendingCredentialId = null;   // 解绑表单当前目标凭证（由凭证行「解绑」按钮选定）

function owns(token, seq) {
  return seq === flowSeq && localStorage.getItem(TOKEN_KEY) === token;
}

function setFeedback(kind, message) {
  const node = document.querySelector('[data-adjudicate-feedback="' + kind + '"]');
  node.textContent = message || '';
  node.hidden = !message;
}

function setFieldError(name, message) {
  const node = document.querySelector('[data-adjudicate-field-error="' + name + '"]');
  node.textContent = message || '';
  node.hidden = !message;
}

function formatTime(iso) {
  return iso ? String(iso).replace('T', ' ').slice(0, 19) : '—';
}

/** 渲染身份摘要（textContent，不用 innerHTML）。 */
function renderIdentity(identity, affectedTenantIds) {
  const parts = ['身份 #' + identity.id, '手机号 ' + identity.phone, '状态 ' + identity.status];
  if (Array.isArray(affectedTenantIds) && affectedTenantIds.length) {
    parts.push('受影响租户 ' + affectedTenantIds.join(','));
  }
  el('adjudicate-identity-summary').textContent = parts.join(' · ');
}

/** 渲染凭证列表：ACTIVE 行给「解绑」按钮；UNBOUND 行只展示（留痕可见，不可再解绑）。 */
function showCredentials(credentials) {
  const body = el('adjudicate-credential-body');
  body.replaceChildren();
  if (!credentials.length) {
    const row = document.createElement('tr');
    const cell = document.createElement('td');
    cell.colSpan = 7;
    cell.textContent = '暂无凭证记录';
    row.append(cell);
    body.append(row);
    return;
  }
  for (const credential of credentials) {
    const row = document.createElement('tr');
    const cells = [
      '#' + credential.id, credential.application || '—', credential.openid || '—',
      credential.status || '—', formatTime(credential.boundAt), formatTime(credential.unboundAt)
    ];
    for (const value of cells) {
      const cell = document.createElement('td');
      cell.textContent = value;
      row.append(cell);
    }
    const actionCell = document.createElement('td');
    if (credential.status === 'ACTIVE') {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'tenants-page__button tenants-page__button--secondary';
      button.textContent = '解绑';
      button.addEventListener('click', () => startUnbind(credential));
      actionCell.append(button);
    } else {
      actionCell.textContent = '—';
    }
    row.append(actionCell);
    body.append(row);
  }
}

/** 点击凭证行「解绑」：选定目标凭证、展开解绑表单（纯本地状态；入口仍受归属守卫）。 */
function startUnbind(credential) {
  if (!ownedAction()) return;
  pendingCredentialId = credential.id;
  el('adjudicate-unbind-target').textContent = '目标凭证 #' + credential.id + ' · ' +
    (credential.application || '—') + ' · openid ' + (credential.openid || '—') +
    '（解绑后该身份可被新的微信 openid 重新绑定，既有角色保留）';
  el('adjudicate-evidence-description').value = '';
  setFieldError('description', '');
  setFeedback('unbind-error', '');
  setFeedback('unbind-success', '');
  el('adjudicate-unbind-section').hidden = false;
}

/** 查询身份及凭证（显式 token：查询影响页面状态且暴露凭证明细，归属锚 = 本页会话）。 */
async function runQuery(seq) {
  el('adjudicate-result-status').textContent = '正在查询…';
  setFeedback('query-error', '');
  try {
    const phone = String(el('adjudicate-phone').value || '').trim();
    const result = await api('/api/admin/identities?phone=' + encodeURIComponent(phone),
      { token: pageToken });
    if (!owns(pageToken, seq)) return;
    el('adjudicate-result-section').hidden = false;
    renderIdentity(result.identity, result.affectedTenantIds);
    showCredentials(Array.isArray(result.credentials) ? result.credentials : []);
    el('adjudicate-result-status').textContent = '身份 #' + result.identity.id + ' 共 ' +
      result.credentials.length + ' 条凭证';
    // 新查询重置解绑区（上一凭证的目标选择不再有效）
    pendingCredentialId = null;
    el('adjudicate-unbind-section').hidden = true;
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';   // 本会话 401（api 已按守卫清除）→ 回登录页
      return;
    }
    if (!owns(pageToken, seq)) return;
    el('adjudicate-result-section').hidden = true;
    setFeedback('query-error', (e.body && e.body.message) || '查询失败，请重试');
  }
}

/** 点击时归属守卫：本页会话已被换入的新会话取代 → 不发请求，只回登录页。 */
function ownedAction() {
  if (!pageToken || localStorage.getItem(TOKEN_KEY) !== pageToken) {
    location.href = 'login.html';
    return false;
  }
  return true;
}

/** 渲染合并预检结果（textContent；conflicts 逐条列出，mergeable 时放行「执行合并」按钮）。 */
function renderMergePrecheck(result) {
  const container = el('adjudicate-merge-result');
  container.hidden = false;
  el('adjudicate-merge-summary').textContent = '来源身份 #' + result.from.id + '（' +
    result.from.phone + '，' + result.from.status + '）→ 保留身份 #' + result.keep.id + '（' +
    result.keep.phone + '，' + result.keep.status + '）';
  const conflicts = Array.isArray(result.conflicts) ? result.conflicts : [];
  el('adjudicate-merge-conflicts').textContent = conflicts.length
    ? '合并条件不满足：' + conflicts.map(c => c.message).join('；')
    : '合并条件满足';
  el('adjudicate-merge-tenants').textContent = '受影响租户：' +
    (Array.isArray(result.affectedTenantIds) && result.affectedTenantIds.length
      ? result.affectedTenantIds.join(',') : '无');
  el('adjudicate-merge-submit').hidden = !result.mergeable;
}

/** 合并预检（只读；显式 token：预检影响页面状态，归属锚 = 本页会话）。 */
async function runMergePrecheck(seq) {
  setFeedback('merge-error', '');
  setFeedback('merge-success', '');
  try {
    const fromPhone = String(el('adjudicate-merge-from').value || '').trim();
    const keepPhone = String(el('adjudicate-merge-keep').value || '').trim();
    const result = await api('/api/admin/identities/merge/precheck?fromPhone=' +
      encodeURIComponent(fromPhone) + '&keepPhone=' + encodeURIComponent(keepPhone),
      { token: pageToken });
    if (!owns(pageToken, seq)) return;
    renderMergePrecheck(result);
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';   // 本会话 401（api 已按守卫清除）→ 回登录页
      return;
    }
    if (!owns(pageToken, seq)) return;
    el('adjudicate-merge-result').hidden = true;
    el('adjudicate-merge-submit').hidden = true;
    setFeedback('merge-error', (e.body && e.body.message) || '预检失败，请重试');
  }
}

/** 执行合并（单事务；显式 token：合并落 IDENTITY_MERGE 审计，操作人归属锚 = 本页会话）。
 * 409 冲突展示服务端处置提示（如凭证冲突「先解绑再合并」），并重新预检刷新冲突视图。 */
async function submitMerge(seq) {
  setFeedback('merge-error', '');
  setFeedback('merge-success', '');
  try {
    const fromPhone = String(el('adjudicate-merge-from').value || '').trim();
    const keepPhone = String(el('adjudicate-merge-keep').value || '').trim();
    await api('/api/admin/identities/merge', {
      method: 'POST', body: { fromPhone, keepPhone }, token: pageToken
    });
    if (!owns(pageToken, seq)) return;
    el('adjudicate-merge-submit').hidden = true;
    setFeedback('merge-success', '合并成功：' + fromPhone + ' 的身份已并入 ' + keepPhone +
      '，IDENTITY_MERGE 审计已记录。');
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';   // 本会话 401（api 已按守卫清除）→ 回登录页
      return;
    }
    if (!owns(pageToken, seq)) return;
    setFeedback('merge-error', (e.body && e.body.message) || '合并失败，请重试');
    if (e.status === 409) runMergePrecheck(++flowSeq);   // 状态陈旧 → 重新预检刷新冲突视图
  }
}

el('adjudicate-query-form').addEventListener('submit', async event => {
  event.preventDefault();
  const phone = String(el('adjudicate-phone').value || '').trim();
  if (!phone) {
    setFieldError('phone', '请填写手机号');
    return;
  }
  setFieldError('phone', '');
  if (!ownedAction()) return;
  runQuery(++flowSeq);
});

el('adjudicate-unbind-form').addEventListener('submit', async event => {
  event.preventDefault();
  const description = String(el('adjudicate-evidence-description').value || '').trim();
  if (!description) {
    setFieldError('description', '证据描述必填');
    return;
  }
  setFieldError('description', '');
  if (pendingCredentialId == null) return;
  if (!ownedAction()) return;
  const seq = ++flowSeq;
  const token = pageToken;
  const evidenceType = el('adjudicate-evidence-type').value;
  setFeedback('unbind-error', '');
  setFeedback('unbind-success', '');
  try {
    await api('/api/admin/credentials/' + pendingCredentialId + '/unbind', {
      method: 'POST', body: { evidenceType, description }, token
    });
    if (!owns(token, seq)) return;
    el('adjudicate-unbind-section').hidden = true;
    setFeedback('unbind-success', '凭证 #' + pendingCredentialId +
      ' 已解绑，CREDENTIAL_UNBIND 审计已记录。');
    runQuery(++flowSeq);   // 刷新凭证列表（UNBOUND 留痕可见）
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';   // 本会话 401（api 已按守卫清除）→ 回登录页
      return;
    }
    if (!owns(token, seq)) return;
    setFeedback('unbind-error', (e.body && e.body.message) || '解绑失败，请重试');
    if (e.status === 409) runQuery(++flowSeq);   // 凭证已解绑/状态陈旧 → 刷新视图
  }
});

el('adjudicate-merge-precheck').addEventListener('click', async () => {
  const fromPhone = String(el('adjudicate-merge-from').value || '').trim();
  const keepPhone = String(el('adjudicate-merge-keep').value || '').trim();
  if (!fromPhone || !keepPhone) {
    // 本地空值校验（不发请求）；保留上一预检视图不清理——用户补齐后重新预检
    setFieldError('mergeFrom', fromPhone ? '' : '请填写来源手机号');
    setFieldError('mergeKeep', keepPhone ? '' : '请填写保留手机号');
    return;
  }
  setFieldError('mergeFrom', '');
  setFieldError('mergeKeep', '');
  if (!ownedAction()) return;
  runMergePrecheck(++flowSeq);
});

el('adjudicate-merge-form').addEventListener('submit', async event => {
  event.preventDefault();
  if (!ownedAction()) return;
  submitMerge(++flowSeq);
});

el('btn-logout').addEventListener('click', async () => {
  const seq = ++flowSeq;
  if (!pageToken || localStorage.getItem(TOKEN_KEY) !== pageToken) {
    location.href = 'login.html';   // 本页会话已被其他标签页换入的新会话取代：不得携带它注销/清除
    return;
  }
  const token = pageToken;
  try { await api('/api/session/logout', { method: 'POST' }); } catch (e) { /* 本地仍清除 */ }
  if (!owns(token, seq)) return;
  localStorage.removeItem(TOKEN_KEY);
  location.href = 'login.html';
});

async function loadPage() {
  const token = localStorage.getItem(TOKEN_KEY);
  if (!token) { location.href = 'login.html'; return; }
  const seq = ++flowSeq;
  let me;
  try {
    me = await api('/api/me');
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';
      return;
    }
    if (!owns(token, seq)) return;
    el('me').textContent = '会话信息加载失败，请刷新重试';
    return;
  }
  if (!owns(token, seq)) return;
  el('me').textContent = '当前会话：' + me.kind + (me.restricted ? '（受限）' : '') +
    ' · 身份尾号 ' + me.phoneTail;
}

window.addEventListener('beforeunload', () => { flowSeq++; });
loadPage();
