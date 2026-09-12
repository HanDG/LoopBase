/* LoopBase PC 登录页控制器（计划 T7 / D12）。共享 fetch 封装与 token 存取见 api.js。
 * 401 由 api.js 统一按「本请求实际使用的 token」清除；等待页轮询把 401 当「确认已失效」
 * 信号（§8a v19.1 收口——新发起已在同事务撤销旧受限会话），不跳通用登录、不继续轮询。
 * 轮询为串行自续（上次完成才排下次），杜绝并发 complete（Sol 复审高项 2）。
 * token 清理（Sol P1-B 跨标签）：本流程获得 token 后捕获 ownedToken，所有失效/重启/
 * 取消清理只删「捕获值仍等于当前 localStorage」的 token——旧标签页失效收口不得删除
 * 另一标签页已换入的新会话 token。
 * 受限请求归属守卫（Sol 累计 P1）：旧流程发出受限请求前核对 ownsCurrentToken()——
 * 不再拥有 token 时不得携带别标签的新 token 请求旧 attempt（api.js 会按「本请求
 * 使用的 token」合法清掉它），只收口本标签页的 attempt/timer/视图；complete 成功
 * 回包后同样核对——在途期间换入新 token 时不得覆盖它、不得跳转。
 * 轮询代次守卫（Terra 轮 13 P1）：pollOnce 发起时捕获本代 flowSeq，status 回包后
 * 任何副作用前核对代次与 attemptId——用户已取消（cancel 在途）时，旧 status 回包
 * CONFIRMED 不得触发 complete；completeLogin 发请求前与成功回包后同样核对代次——
 * 取消后的旧 complete 请求/回包不得换发全权 token、不得跳转。
 * 取消点击即停轮询（Sol 轮 14 P1）：cancel 点击在 ++flowSeq 后立即 stopTimers()——
 * 已排定的下一轮 status 到点不得以点击后代次发起（其 CONFIRMED 回包可换发全权
 * token）；与 startLogin 接管时同纪律——用户动作即收口旧流程的 timer。
 * 发起免鉴权（M1 修复 Astra P2）：startLogin 对 login/pc 设 needAuth:false——
 * 不携带也不因 401 清除其他标签页的现有 token（三查失败的 401 是业务拒绝，
 * 非 token 失效；api.js 的 401 清除语义只应用于携带 token 的请求）。 */

const el = id => document.getElementById(id);
const VIEWS = ['idle', 'waiting', 'failed', 'invalid'];
const state = { attemptId: null, pollTimer: null, countdownTimer: null };
let flowSeq = 0;   // 流程代次：start/cancel 共用（退出在 tenants 页），每次用户动作自增；
                   // 每个 await 后、任何 UI 副作用前核对（迟到旧回包一律不覆盖/不清除新流程）
let ownedToken = null;   // 本流程实际捕获的 token（Sol P1-B：跨标签共享 localStorage，
                         // 清理只认「捕获值仍等于当前值」的自己）

/** 条件清理（Sol P1-B）：仅当本流程捕获的 token 仍等于当前 localStorage 值才删除；
 *  另一标签页已换入新 token → 不动；本流程未获得过 token → 不动。始终复位捕获值。 */
function clearOwnedToken() {
  if (ownedToken && localStorage.getItem(TOKEN_KEY) === ownedToken) {
    localStorage.removeItem(TOKEN_KEY);
  }
  ownedToken = null;
}

/* 归属检查（Sol 累计 P1）：仅当本流程捕获的 token 非空且仍严格等于当前 localStorage
 * 值才拥有会话。false = 另一标签页已换入新 token（或 token 已被移除）——旧流程的
 * status/complete/cancel 一律不得再发（否则 401 会让 api.js 合法清掉新 token）；
 * startLogin 不查（用户在当前标签页主动新发起）。 */
function ownsCurrentToken() {
  return ownedToken !== null && localStorage.getItem(TOKEN_KEY) === ownedToken;
}

function resetFlow() {
  stopTimers();
  state.attemptId = null;
  clearOwnedToken();
}

function showView(name) {
  for (const v of VIEWS) {
    el('view-' + v).hidden = v !== name;
  }
}

function stopTimers() {
  if (state.pollTimer) { clearTimeout(state.pollTimer); state.pollTimer = null; }
  if (state.countdownTimer) { clearInterval(state.countdownTimer); state.countdownTimer = null; }
}

/* --- 发起（仅手机号声明；三查失败统一文案，防枚举） --- */
el('btn-start').addEventListener('click', startLogin);
el('phone').addEventListener('keydown', e => { if (e.key === 'Enter') startLogin(); });

async function startLogin() {
  const phone = el('phone').value.trim();
  el('idle-error').hidden = true;
  if (!/^\d{6,20}$/.test(phone)) {
    el('idle-error').textContent = '请输入正确的手机号';
    el('idle-error').hidden = false;
    return;
  }
  const seq = ++flowSeq;   // 校验通过后才递增（无效输入不得作废在途动作）
  try {
    // 免鉴权请求（M1 修复 Astra P2）：login/pc 三查失败返回 401（防枚举统一文案）——
    // 不设 needAuth:false 时会携带其他标签页的现有 token 发出，且 api.js 按
    // 「本请求实际使用的 token」把 401 解释为 token 失效并清除它（合法但误伤跨标签）
    const data = await api('/api/auth/login/pc', { method: 'POST', body: { phone }, needAuth: false });
    if (seq !== flowSeq) return;   // 已被更新的动作取代 → 旧响应丢弃
    stopTimers();   // 新发起接管：清旧流程的轮询/倒计时定时器，避免双轮询链
    localStorage.setItem(TOKEN_KEY, data.token);
    ownedToken = data.token;   // 本流程拥有该受限会话（Sol P1-B：只清自己的）
    state.attemptId = data.attemptId;
    el('code').textContent = data.confirmCode;
    el('phone-tail').textContent = '管理员手机尾号 ' + data.phoneTail;
    el('poll-status').textContent = '等待小程序确认…';
    showView('waiting');
    startCountdown(data.expiresAt);
    pollOnce();   // 首次立即轮询；后续由 pollOnce 尾部串行 setTimeout 自续（2500ms）
  } catch (e) {
    if (seq !== flowSeq) return;   // 旧发起失败不得遮蔽新流程（Sol 复审 P1）
    if (e.status === 401) {
      failWith((e.body && e.body.message) || '登录失败：请确认手机号正确且已完成小程序绑定');
    } else if (e.status === 429) {
      failWith('尝试过于频繁，请稍后再试');
    } else {
      failWith('网络或服务异常，请稍后重试');
    }
  }
}

function failWith(message) {
  el('fail-message').textContent = message;
  showView('failed');
}

el('btn-back-failed').addEventListener('click', () => showView('idle'));

/* --- 轮询：串行自续（上次完成才排下次，杜绝并发 complete）---
 *     代次纪律（Sol 复审 P1-1 + Terra 轮 13）：pollOnce 捕获 attemptId 与 flowSeq
 *     双代次，每次 await 后、任何副作用前校验两者仍为捕获值（cancel 只增 flowSeq
 *     不改 attemptId，单核 attemptId 会漏掉取消在途的交错）——旧 status/complete
 *     响应（VOIDED/EXPIRED/401/4xx/完整回包/取消在途时的 CONFIRMED）一律不得
 *     影响新流程或取消后流程的 token、attemptId 与视图；
 *     PENDING 继续等待；CONFIRMED → complete(attemptId)；EXPIRED → 过期；
 *     VOIDED/CANCELLED → 失效；轮询 401 → 被新发起替代（失效信号，不跳通用登录）；
 *     其余 4xx（403/404 等）→ 非瞬时，停止轮询并提示；网络错误 / 5xx / 408 / 429 → 瞬时继续 */
async function pollOnce() {
  const attemptId = state.attemptId;
  const seq = flowSeq;   // 本轮询的流程代次（Terra 轮 13）：发起后用户取消/新发起 → 旧回包不得续行
  if (!attemptId) return;
  if (!ownsCurrentToken()) {   // B 标签已换入新 token：下一轮不得携带它请求旧 attempt
    invalidate('该确认已失效，请重新发起登录');
    return;
  }
  let terminal = false;
  try {
    const data = await api('/api/auth/login-confirmation/status?attemptId=' +
      encodeURIComponent(attemptId));
    if (seq !== flowSeq) return;   // 期间用户已取消/重新发起（cancel 在途）：旧 status 回包丢弃（Terra 轮 13）
    if (state.attemptId !== attemptId) return;   // 旧 status 响应：新流程已接管 → 丢弃
    switch (data.status) {
      case 'CONFIRMED':
        terminal = true;
        stopTimers();
        await completeLogin(attemptId, seq);
        return;
      case 'EXPIRED':
        terminal = true;
        invalidate('确认码已过期，请重新发起登录');
        return;
      case 'VOIDED':
      case 'CANCELLED':
        terminal = true;
        invalidate('该确认已失效，请重新发起登录');
        return;
      default: // PENDING → 继续等待
    }
  } catch (e) {
    if (seq !== flowSeq) return;   // 期间用户已取消/重新发起：旧失败回包不打扰（Terra 轮 13）
    if (state.attemptId !== attemptId) return;   // 旧响应失败：不打扰新流程
    if (e.status === 401) {
      terminal = true;
      invalidate('该确认已失效，请重新发起登录');
    } else if (e.status >= 400 && e.status < 500 && e.status !== 408 && e.status !== 429) {
      terminal = true;
      invalidate('登录确认已不可用，请重新发起登录');
    }
    // 其余（网络错误 / 5xx / 408 / 429）→ 瞬时，保持轮询，不中断
  }
  if (!terminal && seq === flowSeq && state.attemptId === attemptId) {
    state.pollTimer = setTimeout(pollOnce, 2500);   // 2–3s 串行轮询（取消在途时不再排下一轮）
  }
}

async function completeLogin(attemptId, seq) {
  if (seq !== flowSeq) return;   // 用户已取消/重新发起：旧 CONFIRMED 不得再发起 complete（Terra 轮 13）
  if (!ownsCurrentToken()) {   // CONFIRMED 响应与 complete 之间换入新 token：不得携带发出
    invalidate('该确认已失效，请重新发起登录');
    return;
  }
  let data;
  try {
    data = await api('/api/auth/login-confirmation/complete',
      { method: 'POST', body: { attemptId } });
  } catch (e) {
    if (seq !== flowSeq) return;   // 期间用户已取消/重新发起：旧 complete 失败不打扰（Terra 轮 13）
    if (state.attemptId !== attemptId) return;   // 新流程已接管：旧 complete 失败不打扰
    if (e.status >= 400 && e.status < 500) {
      invalidate('该确认已失效，请重新发起登录');
    } else {
      invalidate('网络或服务异常，请重新发起登录');
    }
    return;
  }
  if (seq !== flowSeq) return;   // complete 在途期间用户已取消/重新发起：不换发全权 token、不跳转（Terra 轮 13）
  if (state.attemptId !== attemptId) return;   // 新流程已接管：不覆盖新 token/状态
  if (!ownsCurrentToken()) {   // complete 在途期间换入新 token：不得覆盖它、不得跳转
    invalidate('该确认已失效，请重新发起登录');
    return;
  }
  localStorage.setItem(TOKEN_KEY, data.token);   // 换发全权会话（受限会话已撤销）
  ownedToken = data.token;   // 换发会话同样归属本流程（Sol P1-B）
  state.attemptId = null;
  location.href = 'tenants.html';   // 确认成功 → 租户占位页（T11 前；Terra P3 跳转，不再停留同页成功视图）
}

function invalidate(message) {
  stopTimers();
  resetFlow();
  el('invalid-message').textContent = message;
  showView('invalid');
}

/* --- 重新发起 / 取消 --- */
function restart() {
  resetFlow();
  showView('idle');
}
el('btn-restart').addEventListener('click', restart);
el('btn-back-invalid').addEventListener('click', restart);

el('btn-cancel').addEventListener('click', async () => {
  const seq = ++flowSeq;
  stopTimers();   // 点击即收口（Sol 轮 14 P1）：已排定的下一轮 status 立即停——否则它会以
                  // 点击后代次发起并通过全部守卫，CONFIRMED 可换发全权 token（与 startLogin 同纪律）
  if (!ownsCurrentToken()) {   // B 标签已换入新 token：不得携带它取消旧 attempt
    invalidate('该确认已失效，请重新发起登录');
    return;
  }
  try {
    await api('/api/auth/login-confirmation/cancel',
      { method: 'POST', body: { attemptId: state.attemptId } });
  } catch (e) { /* 取消失败也回表单（新发起会收口旧尝试） */ }
  if (seq !== flowSeq) return;   // 期间已有更新动作（新发起）→ 旧取消不清新流程
  restart();
});

/* --- 倒计时（expiresAt ISO → 剩余 mm:ss；归零后由下一次轮询读 EXPIRED 终态） --- */
function startCountdown(expiresAtIso) {
  const deadline = new Date(expiresAtIso).getTime();
  const render = () => {
    const remain = Math.max(0, deadline - Date.now());
    const mm = String(Math.floor(remain / 60000)).padStart(2, '0');
    const ss = String(Math.floor((remain % 60000) / 1000)).padStart(2, '0');
    el('countdown').textContent = remain > 0
      ? '确认码有效期 ' + mm + ':' + ss
      : '确认码已过期，等待服务端收口…';
  };
  render();
  state.countdownTimer = setInterval(render, 1000);
}

window.addEventListener('beforeunload', stopTimers);
