/* LoopBase 管理员授权页控制器（计划 T13）。共享 fetch 封装见 api.js。
 * 会话守卫与 tenants.js 同型（Terra P1-2 / Sol 轮 12 / M2 复审 P1 / Sol 复审收口）：
 * 每个入口以载入时捕获的 pageToken 为本页会话——
 *   - 每个 await 后只在 owns(token, seq) 时写状态/跳转（迟到回包不覆盖新会话）；
 *   - 提交（授予/停用）与退出在点击时若共享 token 已被换入新会话取代 →
 *     不发请求（载荷与审计操作人随 token 错置）、不清 token，只回登录页；
 *   - 守卫通过后 api() 显式携带 pageToken：Authorization 与 401 清除归属锚定本页会话，
 *     不随守卫后的重读漂移。 */
const el = id => document.getElementById(id);
const pageToken = localStorage.getItem(TOKEN_KEY);   // 本页进入时的会话（归属锚）
let flowSeq = 0;

function owns(token, seq) {
  return seq === flowSeq && localStorage.getItem(TOKEN_KEY) === token;
}

function setFeedback(kind, message) {
  const node = document.querySelector('[data-admins-feedback="' + kind + '"]');
  node.textContent = message || '';
  node.hidden = !message;
}

function setFieldError(name, message) {
  const node = document.querySelector('[data-admins-field-error="' + name + '"]');
  node.textContent = message || '';
  node.hidden = !message;
}

async function loadPage() {
  const token = localStorage.getItem(TOKEN_KEY);
  if (!token) { location.href = 'login.html'; return; }
  const seq = ++flowSeq;
  let me;
  try {
    me = await api('/api/me');
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';   // 本会话 401（api 已按守卫清除）→ 回登录页
      return;
    }
    if (!owns(token, seq)) return;   // 已换新会话/新动作 → 迟到失败不打扰
    el('me').textContent = '会话信息加载失败，请刷新重试';
    return;
  }
  if (!owns(token, seq)) return;   // 迟到 /api/me 成功回包：不覆盖新会话信息
  el('me').textContent = '当前会话：' + me.kind + (me.restricted ? '（受限）' : '') +
    ' · 身份尾号 ' + me.phoneTail;
}

el('btn-logout').addEventListener('click', async () => {
  const seq = ++flowSeq;
  if (!pageToken || localStorage.getItem(TOKEN_KEY) !== pageToken) {
    location.href = 'login.html';   // 本页会话已被其他标签页换入的新会话取代：不得携带它注销/清除
    return;
  }
  const token = pageToken;
  try { await api('/api/session/logout', { method: 'POST' }); } catch (e) { /* 本地仍清除 */ }
  if (!owns(token, seq)) return;  // 新动作或新 token 已接管；旧退出不得清除/跳转
  localStorage.removeItem(TOKEN_KEY);
  location.href = 'login.html';
});

el('admin-grant-form').addEventListener('submit', async event => {
  event.preventDefault();
  const form = event.currentTarget;
  const values = Object.fromEntries(new FormData(form));
  const phone = String(values.phone || '').trim();
  setFieldError('phone', phone ? '' : '此项必填');
  if (!phone) return;
  const seq = ++flowSeq;
  if (!pageToken || localStorage.getItem(TOKEN_KEY) !== pageToken) {
    location.href = 'login.html';   // 换入新会话后旧页不得以其身份提交本页表单
    return;
  }
  const button = document.querySelector('[data-admins-grant-submit]');
  button.disabled = true;
  setFeedback('grant-error', '');
  setFeedback('grant-success', '');
  try {
    const granted = await api('/api/admin/grants', { method: 'POST', body: { phone }, token: pageToken });   // 归属锚 = 本页会话
    if (!owns(pageToken, seq)) return;
    form.reset();
    setFeedback('grant-success', '已授予管理员：授权 #' + granted.grantId + ' · ' +
      (granted.phone || phone) + '（停用时需此授权编号）');
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';
      return;
    }
    if (!owns(pageToken, seq)) return;
    setFeedback('grant-error', (e.body && e.body.message) || '授予失败，请重试');
  } finally {
    if (owns(pageToken, seq)) button.disabled = false;
  }
});

el('admin-revoke-form').addEventListener('submit', async event => {
  event.preventDefault();
  const form = event.currentTarget;
  const values = Object.fromEntries(new FormData(form));
  const grantId = String(values.grantId || '').trim();
  const valid = /^\d+$/.test(grantId);
  setFieldError('grantId', valid ? '' : '请填写授权编号（正整数）');
  if (!valid) return;
  const seq = ++flowSeq;
  if (!pageToken || localStorage.getItem(TOKEN_KEY) !== pageToken) {
    location.href = 'login.html';   // 换入新会话后旧页不得以其身份停用（同提交守卫）
    return;
  }
  const button = document.querySelector('[data-admins-revoke-submit]');
  button.disabled = true;
  setFeedback('revoke-error', '');
  setFeedback('revoke-success', '');
  try {
    await api('/api/admin/grants/' + encodeURIComponent(grantId) + '/revoke', { method: 'POST', token: pageToken });   // 归属锚 = 本页会话
    if (!owns(pageToken, seq)) return;
    form.reset();
    setFeedback('revoke-success', '授权已停用');
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';
      return;
    }
    if (!owns(pageToken, seq)) return;
    setFeedback('revoke-error', (e.body && e.body.message) || '停用失败，请重试');
  } finally {
    if (owns(pageToken, seq)) button.disabled = false;
  }
});

window.addEventListener('beforeunload', () => { flowSeq++; });
loadPage();
