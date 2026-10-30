/* LoopBase 租户管理页控制器（计划 T8/T10）。共享 fetch 封装见 api.js。
 * 会话守卫（Terra P1-2）：每个 await 后只在本页仍持有「发起时捕获的 token」时才写
 * 状态/跳转——另一标签页换入新会话或同页新动作接管后，本页迟到的 /api/me 或退出回包
 * 不得覆盖/清除新会话。
 * 退出归属守卫（Sol 轮 12）：本页以载入时捕获的 pageToken 为自己的会话——点击退出时
 * 共享 token 已被其他标签页换入新会话 → 不得携带它注销（服务端会吊销别人会话）、
 * 不得清除它，只回登录页。
 * 开通归属守卫（M2 复审 P1）：同型防线覆盖开通提交入口——提交时共享 token 已被
 * 换入新会话 → 不得以新会话身份发出本页表单的 POST（载荷与审计操作人随 token
 * 错置），只回登录页。
 * 开通 POST 归属锚（Sol 复审收口）：守卫通过后 api() 不再重读共享 token——开通
 * POST 显式携带本页 pageToken，Authorization 与 401 清除归属均锚定本页会话。 */
const el = id => document.getElementById(id);
const pageToken = localStorage.getItem(TOKEN_KEY);   // 本页进入时的会话（退出归属锚）
let flowSeq = 0;
let registeredTenants=[];

function filterTenants(){
  const query=el('tenant-search')?.value.trim().toLowerCase() || '';
  const status=el('tenant-status-filter')?.value || '';
  const matches=registeredTenants.filter(item=>(!status || item.status===status) && (!query || (item.name+' '+item.id).toLowerCase().includes(query)));
  showTenants(matches);
  el('tenant-list-status').textContent='显示 '+matches.length+' / '+registeredTenants.length+' 个租户';
}

function owns(token, seq) {
  return seq === flowSeq && localStorage.getItem(TOKEN_KEY) === token;
}

function setFeedback(kind, message) {
  const node = document.querySelector('[data-tenant-feedback="' + kind + '"]');
  node.textContent = message || '';
  node.hidden = !message;
}

function setFieldError(name, message) {
  const node = document.querySelector('[data-tenant-field-error="' + name + '"]');
  node.textContent = message || '';
  node.hidden = !message;
}

function showTenants(tenants) {
  const body = el('tenant-list-body');
  body.replaceChildren();
  if (!tenants.length) {
    const row = document.createElement('tr');
    const cell = document.createElement('td');
    cell.colSpan = 4;
    cell.textContent = registeredTenants.length?'没有符合条件的诊所':'暂无租户';
    row.append(cell);
    body.append(row);
    return;
  }
  for (const tenant of tenants) {
    const row = document.createElement('tr');
    for (const value of [tenant.name, tenant.businessType, tenant.status==='ACTIVE'?'启用中':'已停用']) {
      const cell = document.createElement('td');
      cell.textContent = value || '';
      row.append(cell);
    }
    row.append(actionCell(tenant));
    body.append(row);
  }
}

/** 操作列（T12 收口）：角色管理入口，携带 tenantId 进 roles.html。 */
function actionCell(tenant) {
  const cell = document.createElement('td');
  const link = document.createElement('a');
  link.href = 'roles.html?tenantId=' + tenant.id;
  link.textContent = '查看详情';
  cell.append(link);
  return cell;
}

async function loadTenants(token, seq) {
  el('tenant-list-status').textContent = '正在加载…';
  try {
    const tenants = await api('/api/admin/tenants');
    if (!owns(token, seq)) return;
    registeredTenants=Array.isArray(tenants)?tenants:[];
    filterTenants();
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';
      return;
    }
    if (!owns(token, seq)) return;
    el('tenant-list-status').textContent = (e.body && e.body.message) || '租户列表加载失败';
  }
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
  el('me').textContent = (me.kind==='PLATFORM_ADMIN'?'平台管理员 · admin':'当前会话：'+me.kind)+' · 身份尾号 '+me.phoneTail;
  loadTenants(token, seq);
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

el('tenant-create-form').addEventListener('submit', async event => {
  event.preventDefault();
  const form = event.currentTarget;
  const values = Object.fromEntries(new FormData(form));
  const fields = ['name', 'businessType', 'ownerPhone'];
  let valid = true;
  for (const field of fields) {
    const value = String(values[field] || '').trim();
    values[field] = value;
    const message = value ? '' : '此项必填';
    setFieldError(field, message);
    valid = valid && !message;
  }
  if (!valid) return;
  const seq = ++flowSeq;
  if (!pageToken || localStorage.getItem(TOKEN_KEY) !== pageToken) {
    location.href = 'login.html';   // 本页会话已被其他标签页换入的新会话取代：不得以新会话身份提交本页表单（M2 复审 P1，与退出归属守卫同型）
    return;
  }
  const token = pageToken;   // 本页自己的会话（开通与审计操作人的归属锚）
  const button = document.querySelector('[data-tenant-submit]');
  button.disabled = true;
  setFeedback('error', '');
  setFeedback('success', '');
  try {
    await api('/api/admin/tenants', { method: 'POST', body: values, token: pageToken });   // 归属锚 = 本页会话（Sol 复审收口：不随 api() 重读漂移）
    if (!owns(token, seq)) return;
    form.reset();
    setFeedback('success', '诊所已开通');
    await loadTenants(token, seq);
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';
      return;
    }
    if (!owns(token, seq)) return;
    setFeedback('error', (e.body && e.body.message) || '开通失败，请重试');
  } finally {
    if (owns(token, seq)) button.disabled = false;
  }
});

el('tenant-search')?.addEventListener('input',filterTenants);
el('tenant-status-filter')?.addEventListener('change',filterTenants);
if(location.hash==='#create' && el('tenant-create-panel'))el('tenant-create-panel').open=true;
window.addEventListener('beforeunload', () => { flowSeq++; });
loadPage();
