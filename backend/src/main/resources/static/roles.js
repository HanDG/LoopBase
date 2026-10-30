/* LoopBase 租户角色管理页控制器（计划 T12 收口：T11 管理员面接口接入页面）。
 * 复用 tenants.js 的会话守卫（Terra P1-2）与退出归属守卫（Sol 轮 12）：每个 await 后
 * 只在本页仍持有「发起时捕获的 token」时才写状态/跳转——另一标签页换入新会话或同页
 * 新动作接管后，本页迟到的回包不得覆盖/清除新会话。
 * 写入口归属守卫（M3 Astra P1，与 tenants.js 开通入口同型）：撤前台/转让/停用启用
 * 三个副作用入口在请求前要求 pageToken 非空且仍等于共享 token——失配零 POST、
 * 保留换入的 token、只回登录页；匹配时 api() 显式携带 pageToken（Authorization 与
 * 401 清除锚定本页会话，不随守卫后的重读漂移），回包归属锚同为 pageToken。 */
const el = id => document.getElementById(id);
const pageToken = localStorage.getItem(TOKEN_KEY);   // 本页进入时的会话（退出归属锚）
let flowSeq = 0;
let writeBusy=false;
function writeReady(){
  if(!writeBusy)return true;
  setFeedback('error','上一项操作正在保存，请稍后再操作。');return false;
}
function ownsWritePage(){
  if(pageToken && localStorage.getItem(TOKEN_KEY)===pageToken)return true;
  location.href='login.html';return false;
}

const params = new URLSearchParams(location.search);
const tenantIdParam = params.get('tenantId');
const tenantId = /^\d+$/.test(tenantIdParam || '') ? tenantIdParam : null;

let tenantActive = null;   // 最近一次加载到的租户状态（null = 未知/不存在）

function owns(token, seq) {
  return seq === flowSeq && localStorage.getItem(TOKEN_KEY) === token;
}

function setFeedback(kind, message) {
  const node = document.querySelector('[data-roles-feedback="' + kind + '"]');
  node.textContent = message || '';
  node.hidden = !message;
}

function setFieldError(name, message) {
  const node = document.querySelector('[data-roles-field-error="' + name + '"]');
  node.textContent = message || '';
  node.hidden = !message;
}

function showTenant(tenant) {
  tenantActive = tenant.status === 'ACTIVE';
  el('tenant-summary').textContent = tenant.name + ' · ' + (tenantActive ? '启用中' : '已停用');
  const toggle = el('btn-toggle-tenant');
  toggle.textContent = tenantActive ? '停用租户' : '启用租户';
  toggle.hidden = false;
  if(el('tenant-name-edit'))el('tenant-name-edit').value=tenant.name;
  if(el('tenant-basic-type'))el('tenant-basic-type').textContent=tenant.businessType;
  if(el('tenant-basic-status'))el('tenant-basic-status').textContent=tenantActive?'启用中':'已停用';
  if(el('tenant-audit-link'))el('tenant-audit-link').href='audit.html?tenantId='+tenantId;
}

function showRoles(entries) {
  const body = el('role-list-body');
  body.replaceChildren();
  if (!entries.length) {
    const row = document.createElement('tr');
    const cell = document.createElement('td');
    cell.colSpan = 3;
    cell.textContent = '暂无在册成员';
    row.append(cell);
    body.append(row);
    return;
  }
  for (const entry of entries) {
    const row = document.createElement('tr');
    for (const value of [entry.phone, entry.roleType === 'OWNER' ? '老板' : '前台']) {
      const cell = document.createElement('td');
      cell.textContent = value || '';
      row.append(cell);
    }
    const action = document.createElement('td');
    if (entry.roleType === 'FRONTDESK') {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'tenants-page__button tenants-page__button--secondary';
      button.textContent = '撤销前台权';
      button.addEventListener('click', () => revokeRole(entry.roleId, button));
      action.append(button);
    } else {
      action.textContent = '—';
    }
    row.append(action);
    body.append(row);
  }
}

/** 失败公共处理：401 且共享 token 已被清除 → 回登录页；迟到回包不打扰。
 * 返回 true 表示已接管（调用方直接 return）。 */
function handleFailure(e, token, seq, fallback) {
  if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
    location.href = 'login.html';
    return true;
  }
  if (!owns(token, seq)) return true;
  setFeedback('error', (e.body && e.body.message) || fallback);
  return false;
}

async function loadTenantAndRoles(token, seq) {
  el('role-list-status').textContent = '正在加载…';
  try {
    const tenants = await api('/api/admin/tenants');
    if (!owns(token, seq)) return;
    const tenant = (Array.isArray(tenants) ? tenants : [])
        .find(t => String(t.id) === tenantId);
    if (!tenant) {
      tenantActive = null;
      el('tenant-summary').textContent = '';
      el('btn-toggle-tenant').hidden = true;
      el('role-list-status').textContent = '该租户不存在';
      return;
    }
    showTenant(tenant);
    const entries = await api('/api/admin/tenants/' + tenantId + '/roles');
    if (!owns(token, seq)) return;
    showRoles(Array.isArray(entries) ? entries : []);
    el('role-list-status').textContent = '共 ' + (entries || []).length + ' 名在册成员';
  } catch (e) {
    if (handleFailure(e, token, seq, '在册成员加载失败')) return;
    el('role-list-status').textContent = '';
  }
}

async function loadPage() {
  if (!tenantId) { location.href = 'tenants.html'; return; }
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
  loadTenantAndRoles(token, seq);
}

async function revokeRole(roleId, button) {
  if(!writeReady())return;
  if (!pageToken || localStorage.getItem(TOKEN_KEY) !== pageToken) {
    location.href = 'login.html';   // 本页会话已被换入的新会话取代：不得以其身份撤销（治理与审计操作人随 token 错置）
    return;
  }
  if(!confirm('确认撤销这位员工的诊所权限？相关登录将立即失效。'))return;
  if(!ownsWritePage())return;
  const seq = ++flowSeq;
  button.disabled = true;
  writeBusy=true;
  setFeedback('error', '');
  setFeedback('success', '');
  try {
    await api('/api/admin/tenants/' + tenantId + '/roles/' + roleId + '/revoke',
        { method: 'POST', token: pageToken });   // 归属锚 = 本页会话
    if (!owns(pageToken, seq)) return;
    setFeedback('success', '前台权已撤销');
    await loadTenantAndRoles(pageToken, seq);
  } catch (e) {
    if (handleFailure(e, pageToken, seq, '撤销失败，请重试')) return;
  } finally {
    if (owns(pageToken, seq)){button.disabled = false;writeBusy=false;}
  }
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

el('transfer-owner-form').addEventListener('submit', async event => {
  event.preventDefault();
  if(!writeReady())return;
  const form = event.currentTarget;
  const values = Object.fromEntries(new FormData(form));
  const fields = ['newOwnerPhone'];
  let valid = true;
  for (const field of fields) {
    const value = String(values[field] || '').trim();
    values[field] = value;
    const message = value ? '' : '此项必填';
    setFieldError(field, message);
    valid = valid && !message;
  }
  if (!valid) return;
  if (!pageToken || localStorage.getItem(TOKEN_KEY) !== pageToken) {
    location.href = 'login.html';   // 本页会话已被换入的新会话取代：不得以其身份转让（同撤销守卫）
    return;
  }
  if(!confirm('确认将诊所转让给 '+values.newOwnerPhone+'？旧老板权限、邀请和登录将失效，新老板立即生效。'))return;
  if(!ownsWritePage())return;
  const seq = ++flowSeq;
  const button = document.querySelector('[data-roles-submit]');
  button.disabled = true;
  writeBusy=true;
  setFeedback('error', '');
  setFeedback('success', '');
  try {
    await api('/api/admin/tenants/' + tenantId + '/transfer-owner',
        { method: 'POST', body: values, token: pageToken });   // 归属锚 = 本页会话
    if (!owns(pageToken, seq)) return;
    form.reset();
    setFeedback('success', '老板已转让');
    await loadTenantAndRoles(pageToken, seq);
  } catch (e) {
    if (handleFailure(e, pageToken, seq, '转让失败，请重试')) return;
  } finally {
    if (owns(pageToken, seq)){button.disabled = false;writeBusy=false;}
  }
});

el('btn-toggle-tenant').addEventListener('click', async () => {
  if(!writeReady())return;
  if (tenantActive === null) return;
  if (!pageToken || localStorage.getItem(TOKEN_KEY) !== pageToken) {
    location.href = 'login.html';   // 本页会话已被换入的新会话取代：不得以其身份停用/启用（同撤销守卫）
    return;
  }
  if(!confirm(tenantActive?'确认停用诊所？业务记录将保留，该诊所全部登录将失效。':'确认启用诊所？人员需重新登录，原登录不会恢复。'))return;
  if(!ownsWritePage())return;
  const seq = ++flowSeq;
  const button = el('btn-toggle-tenant');
  button.disabled = true;
  writeBusy=true;
  setFeedback('error', '');
  setFeedback('success', '');
  try {
    await api('/api/admin/tenants/' + tenantId + '/' + (tenantActive ? 'disable' : 'enable'),
        { method: 'POST', token: pageToken });   // 归属锚 = 本页会话
    if (!owns(pageToken, seq)) return;
    setFeedback('success', tenantActive ? '租户已停用' : '租户已启用');
    await loadTenantAndRoles(pageToken, seq);
  } catch (e) {
    if (handleFailure(e, pageToken, seq, '操作失败，请重试')) return;
  } finally {
    if (owns(pageToken, seq)){button.disabled = false;writeBusy=false;}
  }
});

el('tenant-profile-form')?.addEventListener('submit',async event=>{
  event.preventDefault();
  if(!writeReady())return;
  if(!pageToken || localStorage.getItem(TOKEN_KEY)!==pageToken){location.href='login.html';return;}
  const seq=++flowSeq,button=event.currentTarget.querySelector('button');button.disabled=true;
  writeBusy=true;
  setFeedback('error','');setFeedback('success','');
  try{
    await api('/api/admin/tenants/'+tenantId+'/profile',{method:'POST',token:pageToken,body:{name:el('tenant-name-edit').value.trim()}});
    if(!owns(pageToken,seq))return;
    setFeedback('success','诊所名称已保存。');await loadTenantAndRoles(pageToken,seq);
  }catch(error){handleFailure(error,pageToken,seq,'名称未确认保存，请刷新核对。');}
  finally{if(owns(pageToken,seq)){button.disabled=false;writeBusy=false;}}
});
window.addEventListener('beforeunload', () => { flowSeq++; });
loadPage();
