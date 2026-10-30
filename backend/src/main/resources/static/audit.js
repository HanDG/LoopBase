/* LoopBase 管理审计页控制器（计划 T13）。共享 fetch 封装见 api.js。
 * 会话守卫与 tenants.js 同型（Terra P1-2 / Sol 轮 12 / M2 复审 P1 / Sol 复审收口）：
 * 每个入口以载入时捕获的 pageToken 为本页会话——
 *   - 每个 await 后只在 owns(token, seq) 时渲染/写状态（迟到回包不覆盖新会话）；
 *   - 查询（含翻页）与退出在点击时若共享 token 已被换入新会话取代 → 不发请求、
 *     只回登录页：查询会在服务端落 AUDIT_QUERY 留痕，操作人随 token 错置即审计错置；
 *   - 守卫通过后 api() 显式携带 pageToken（Authorization 与 401 清除归属锚定本页会话）。
 * 查询与翻页均由用户点击驱动，无轮询/倒计时——本页无 timer 面。 */
const el = id => document.getElementById(id);
const pageToken = localStorage.getItem(TOKEN_KEY);   // 本页进入时的会话（归属锚）
let flowSeq = 0;
let page = 0;          // 当前页（0 起，服务端按 created_at DESC, id DESC 固定排序）
let hasMore = false;   // 最近一次查询结果是否还有下一页
let appliedQuery=null;

function captureQuery(){
  const query={scope:el('audit-scope').value,tenantId:String(el('audit-tenant-id').value || '').trim()};
  for(const key of ['operation','from','through'])query[key]=el('audit-'+key)?.value || '';
  return query;
}

function owns(token, seq) {
  return seq === flowSeq && localStorage.getItem(TOKEN_KEY) === token;
}

function setFeedback(kind, message) {
  const node = document.querySelector('[data-audit-feedback="' + kind + '"]');
  node.textContent = message || '';
  node.hidden = !message;
}

function setFieldError(name, message) {
  const node = document.querySelector('[data-audit-field-error="' + name + '"]');
  node.textContent = message || '';
  node.hidden = !message;
}

function formatTime(iso) {
  return iso ? new Date(iso).toLocaleString('sv-SE',{timeZone:'Asia/Shanghai',hour12:false}) : '—';
}

function operatorText(row) {
  if (row.operatorKind === 'SYSTEM_BOOTSTRAP') return '系统引导';
  return row.operatorPhone || (row.operatorIdentityId ? '身份 #' + row.operatorIdentityId : '—');
}

function targetText(row) {
  const parts = [];
  if (row.scope === 'TENANT' && row.targetTenantId != null) parts.push('租户 ' + row.targetTenantId);
  if (row.targetIdentityPhone) parts.push(row.targetIdentityPhone);
  else if (row.targetIdentityId != null) parts.push('身份 #' + row.targetIdentityId);
  if (Array.isArray(row.affectedTenantIds) && row.affectedTenantIds.length)
    parts.push('受影响租户 ' + row.affectedTenantIds.join(','));
  return parts.join(' · ') || '—';
}

function evidenceText(row) {
  if (!row.evidenceType) return '—';
  return row.evidenceType + (row.evidenceDescription ? '：' + row.evidenceDescription : '');
}

function showRows(rows) {
  const body = el('audit-list-body');
  body.replaceChildren();
  if (!rows.length) {
    const row = document.createElement('tr');
    const cell = document.createElement('td');
    cell.colSpan = 7;
    cell.textContent = '暂无记录';
    row.append(cell);
    body.append(row);
    return;
  }
  for (const entry of rows) {
    const row = document.createElement('tr');
    const cells = [
      formatTime(entry.createdAt), operatorText(entry),
      entry.scope === 'PLATFORM' ? '平台域' : '租户域',
      window.adminActionLabel?adminActionLabel(entry.opCode):(entry.opCode || '—'), targetText(entry),
      entry.paramsSummary || '—', evidenceText(entry)
    ];
    for (const value of cells) {
      const cell = document.createElement('td');
      cell.textContent = value;
      row.append(cell);
    }
    body.append(row);
  }
}

function renderPager() {
  el('audit-prev').disabled = page <= 0;
  el('audit-next').disabled = !hasMore;
  el('audit-page-indicator').textContent = '第 ' + (page + 1) + ' 页';
}

async function runQuery(seq) {
  el('audit-list-status').textContent = '正在查询…';
  setFeedback('error', '');
  try {
    const query=appliedQuery || captureQuery();
    const {scope,tenantId}=query;
    let path = scope === 'PLATFORM'
      ? '/api/admin/audit?scope=PLATFORM&page=' + page
      : '/api/admin/audit?tenantId=' + encodeURIComponent(tenantId) + '&page=' + page;
    for(const key of ['operation','from','through']){
      const value=query[key];
      if(value)path+='&'+key+'='+encodeURIComponent(value);
    }
    const result = await api(path, { token: pageToken });   // 归属锚 = 本页会话（AUDIT_QUERY 操作人）
    if (!owns(pageToken, seq)) return;
    hasMore = !!result.hasMore;
    showRows(Array.isArray(result.rows) ? result.rows : []);
    renderPager();
    el('audit-list-status').textContent = '共显示 ' + (result.rows || []).length + ' 条' +
      (hasMore ? '（还有更多）' : '');
  } catch (e) {
    if (e.status === 401 && localStorage.getItem(TOKEN_KEY) === null) {
      location.href = 'login.html';   // 本会话 401（api 已按守卫清除）→ 回登录页
      return;
    }
    if (!owns(pageToken, seq)) return;
    hasMore = false;
    renderPager();
    el('audit-list-status').textContent='查询未完成，以下保留上次结果';
    setFeedback('error', (e.body && e.body.message) || '查询失败，请重试');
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
  if(document.body?.dataset?.adminAudit==='true'){
    try{
      const tenants=await api('/api/admin/tenants',{token:pageToken});
      if(!owns(pageToken,seq))return;
      for(const tenant of tenants){const option=document.createElement('option');option.value=String(tenant.id);option.textContent=tenant.name+'（#'+tenant.id+'）';el('audit-tenant-id').append(option);}
    }catch(error){
      if(error.status===401 && localStorage.getItem(TOKEN_KEY)===null){location.href='login.html';return;}
      if(!owns(pageToken,seq))return;
      setFeedback('error','诊所列表未加载，请刷新后重试。');return;
    }
    const target=new URLSearchParams(location.search).get('tenantId');
    if(target && /^\d+$/.test(target)){el('audit-scope').value='TENANT';el('audit-tenant-id').value=target;}
    for(const code of ['TENANT_CREATE','TENANT_PROFILE_CHANGED','TENANT_ENABLE','TENANT_DISABLE','OWNER_TRANSFER','ROLE_REVOKE','ADMIN_PASSWORD_LOGIN','ADMIN_PASSWORD_CHANGED','ADMIN_OTHER_WEB_SESSIONS_ENDED','CREDENTIAL_UNBIND','IDENTITY_MERGE','AUDIT_QUERY']){
      const option=document.createElement('option');option.value=code;option.textContent=adminActionLabel(code);el('audit-operation').append(option);
    }
    appliedQuery=captureQuery();runQuery(seq);
  }
}

el('audit-query-form').addEventListener('submit', async event => {
  event.preventDefault();
  const scope = el('audit-scope').value;
  const tenantId = String(el('audit-tenant-id').value || '').trim();
  if (scope !== 'PLATFORM' && !/^\d+$/.test(tenantId)) {
    setFieldError('tenantId', '请先选择要查询的诊所');
    return;
  }
  setFieldError('tenantId', '');
  if (!ownedAction()) return;
  appliedQuery=captureQuery();
  page = 0;   // 新查询条件从第 0 页起
  runQuery(++flowSeq);
});

el('audit-prev').addEventListener('click', () => {
  if (page <= 0) return;
  if (!ownedAction()) return;
  page--;
  runQuery(++flowSeq);
});

el('audit-next').addEventListener('click', () => {
  if (!hasMore) return;
  if (!ownedAction()) return;
  page++;
  runQuery(++flowSeq);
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

window.addEventListener('beforeunload', () => { flowSeq++; });
loadPage();
