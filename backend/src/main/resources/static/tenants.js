/* LoopBase 租户占位页控制器（计划 T7，T11 前）。共享 fetch 封装见 api.js。
 * 会话守卫（Terra P1-2）：每个 await 后只在本页仍持有「发起时捕获的 token」时才写
 * 状态/跳转——另一标签页换入新会话后，本页迟到的 /api/me 或退出回包不得覆盖/清除新会话。
 * 退出归属守卫（Sol 轮 12）：本页以载入时捕获的 pageToken 为自己的会话——点击退出时
 * 共享 token 已被其他标签页换入新会话 → 不得携带它注销（服务端会吊销别人会话）、
 * 不得清除它，只回登录页。 */
const el = id => document.getElementById(id);
const pageToken = localStorage.getItem(TOKEN_KEY);   // 本页进入时的会话（退出归属锚）

async function loadMe() {
  const token = localStorage.getItem(TOKEN_KEY);
  if (!token) { location.href = 'login.html'; return; }
  let me;
  try {
    me = await api('/api/me');
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';   // 本会话 401（api 已按守卫清除）→ 回登录页
      return;
    }
    if (localStorage.getItem(TOKEN_KEY) !== token) return;   // 已换新会话 → 迟到失败不打扰
    el('me').textContent = '会话信息加载失败，请刷新重试';
    return;
  }
  if (localStorage.getItem(TOKEN_KEY) !== token) return;   // 迟到 /api/me 成功回包：不覆盖新会话信息
  el('me').textContent = '当前会话：' + me.kind + (me.restricted ? '（受限）' : '') +
    ' · 身份尾号 ' + me.phoneTail;
}

el('btn-logout').addEventListener('click', async () => {
  if (!pageToken || localStorage.getItem(TOKEN_KEY) !== pageToken) {
    location.href = 'login.html';   // 本页会话已被其他标签页换入的新会话取代：不得携带它注销/清除
    return;
  }
  const token = pageToken;
  try { await api('/api/session/logout', { method: 'POST' }); } catch (e) { /* 本地仍清除 */ }
  if (localStorage.getItem(TOKEN_KEY) !== token && localStorage.getItem(TOKEN_KEY) !== null) {
    return;   // 期间被换成另一有效 token → 旧退出不清新会话、不跳转（401 已被 api 清除则仍退出）
  }
  localStorage.removeItem(TOKEN_KEY);
  location.href = 'login.html';
});

loadMe();
