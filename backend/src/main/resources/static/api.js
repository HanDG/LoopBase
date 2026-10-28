/* LoopBase PC 共享 fetch 封装（计划 T7）：Bearer 注入、token 存取、401 统一清除。
 * 401 清除按「本请求实际使用的 token」守卫（Terra P1-1）：旧请求（已被新登录替代）
 * 迟到的 401 不得清掉新 token。登录页等待轮询把 401 当「确认已失效」信号
 * （§8a v19.1 收口——新发起已在同事务撤销旧受限会话），由 app.js pollOnce 处理，
 * 不跳通用登录、不继续轮询。
 * 显式 token（Sol 复审收口）：options.token 传入时以其为 Authorization 与 401 清除
 * 的归属锚，不重读共享存储——调用方守卫过的归属不因守卫后的重读漂移。 */
const TOKEN_KEY = 'loopbase_token';

async function api(path, options = {}) {
  const headers = { 'Content-Type': 'application/json' };
  const auth = options.needAuth !== false;
  const token = options.token !== undefined ? options.token : localStorage.getItem(TOKEN_KEY);
  if (auth && token) {
    headers.Authorization = 'Bearer ' + token;
  }
  // Keep PC pages inside the approved reverse-proxy prefix without changing root deployments.
  const prefix = typeof location !== 'undefined' && location.pathname?.startsWith('/loopbase/') ? '/loopbase' : '';
  const res = await fetch(path.startsWith('/api/') ? prefix + path : path, {
    method: options.method || 'GET',
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined
  });
  let body = null;
  try { body = await res.json(); } catch (e) { /* 非 JSON 响应 */ }
  if (auth && res.status === 401) {
    // 只清本请求实际使用的 token：旧请求（已被新登录替代）迟到的 401 不得清掉新 token
    if (localStorage.getItem(TOKEN_KEY) === token) {
      localStorage.removeItem(TOKEN_KEY);
    }
  }
  if (!res.ok) {
    const err = new Error((body && body.message) || ('请求失败 (' + res.status + ')'));
    err.status = res.status;
    err.body = body;
    throw err;
  }
  return body;
}
