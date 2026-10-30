/* Shared navigation only: existing controllers retain ownership of their requests. */
(() => {
  const labels={ADMIN_PASSWORD_LOGIN:'管理员登录',ADMIN_INITIAL_PASSWORD_CHANGED:'首次设置密码',ADMIN_PASSWORD_CHANGED:'修改登录密码',ADMIN_OTHER_WEB_SESSIONS_ENDED:'结束其他网页登录',TENANT_PROFILE_CHANGED:'修改诊所名称',TENANT_CREATE:'开通诊所',TENANT_DISABLE:'停用诊所',TENANT_ENABLE:'启用诊所',OWNER_TRANSFER:'转让老板',ROLE_REVOKE:'撤销员工权限',AUDIT_QUERY:'查看操作记录',CREDENTIAL_UNBIND:'解除微信关联',IDENTITY_MERGE:'合并身份',IDENTITY_MERGE_REJECTED:'拒绝身份合并',ADMIN_BOOTSTRAP:'初始化管理员',ADMIN_GRANT:'授予管理员',ADMIN_REVOKE:'停用管理员'};
  window.adminActionLabel=code => labels[code] || code || '—';
  const current=location.pathname.split('/').pop();
  document.body.classList.add('admin-console');
  const sidebar=document.createElement('aside');sidebar.className='admin-sidebar';
  sidebar.innerHTML='<a class="admin-brand" href="dashboard.html">LoopBase<span>平台管理</span></a><nav aria-label="平台管理导航"></nav><p class="admin-sidebar-note">诊所运营管理<br>网页管理端</p>';
  for (const [href,label] of [['dashboard.html','工作台'],['tenants.html','租户管理'],['audit.html','操作记录']]) {
    const link=document.createElement('a');link.href=href;link.textContent=label;
    if(current===href || (href==='tenants.html' && ['roles.html','adjudicate.html'].includes(current))) link.setAttribute('aria-current','page');
    sidebar.querySelector('nav').append(link);
  }
  document.body.prepend(sidebar);
  const session=document.querySelector('.tenants-page__session');
  if(session) {
    const account=document.createElement('a');account.href='account.html';account.textContent='账号与安全';account.className='admin-account-link';session.prepend(account);
  }
  // Native details keeps low-frequency actions reachable without adding another dialog system.
  for(const group of document.querySelectorAll('[data-admin-tab]')) group.hidden=group.dataset.adminTab!== 'basic';
  document.querySelectorAll('[data-admin-tab-button]').forEach(button=>button.addEventListener('click',()=>{
    document.querySelectorAll('[data-admin-tab-button]').forEach(item=>item.setAttribute('aria-pressed',String(item===button)));
    document.querySelectorAll('[data-admin-tab]').forEach(group=>group.hidden=group.dataset.adminTab!==button.dataset.adminTabButton);
  }));
})();
