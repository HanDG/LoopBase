(() => {
  const node=id=>document.getElementById(id);
  const token=localStorage.getItem(TOKEN_KEY);
  let generation=0,alive=true,busy=false;
  const owns=seq=>alive && seq===generation && token && localStorage.getItem(TOKEN_KEY)===token;
  const feedback=text=>{node('console-feedback').textContent=text;};
  const clearPasswords=()=>node('password-form')?.reset();
  function invalidate(){generation++;alive=false;clearPasswords();}
  window.addEventListener('pagehide',invalidate);
  window.addEventListener('pageshow',event=>{if(event.persisted) location.reload();});
  window.addEventListener('storage',event=>{if((event.key===TOKEN_KEY || event.key===null) && localStorage.getItem(TOKEN_KEY)!==token){invalidate();location.replace('login.html');}});
  function fail(error,seq){
    if(!alive || seq!==generation)return;
    if(error.status===401 && localStorage.getItem(TOKEN_KEY)===null){invalidate();location.replace('login.html');return;}
    if(owns(seq))feedback(error.body?.message || '操作未确认成功，请刷新核对结果后再操作。');
  }
  function begin(){if(busy || !owns(generation))return null;busy=true;return ++generation;}
  function mode(value){return ({disabled:'未启用',fake:'本地模拟',real:'真实模式（待核验）',synthetic:'人工虚构数据模式'})[value] || value;}
  function showServices(services){
    const target=node('service-status');target.replaceChildren();
    for(const [label,text] of [['公众号通知',mode(services.notifications)],['智能整理',mode(services.ai)],['备份记录',services.backup]]){
      const dt=document.createElement('dt'),dd=document.createElement('dd');dt.textContent=label;dd.textContent=text;target.append(dt,dd);
    }
  }
  async function load(){
    if(!token){location.replace('login.html');return;}
    const seq=++generation;
    try {
      const me=await api('/api/me',{token});if(!owns(seq))return;
      if(me.kind!=='PLATFORM_ADMIN' || me.restricted){invalidate();location.replace('login.html');return;}
      node('me').textContent='平台管理员 · admin';
      if(document.body.dataset.adminPage==='account'){
        const data=await api('/api/admin/account',{token});if(!owns(seq))return;
        node('account-username').textContent=data.username;
        node('account-login').textContent=data.lastLoginAt?new Date(data.lastLoginAt).toLocaleString():'暂无成功登录记录';
        node('account-sessions').textContent=data.activeWebSessions+' 笔（含当前）';
      }else{
        const data=await api('/api/admin/overview',{token});if(!owns(seq))return;
        for(const key of ['total','active','disabled'])node('stat-'+key).textContent=data.tenants[key];
        const list=node('recent-actions');list.replaceChildren();
        for(const item of data.recentActions){const li=document.createElement('li'),time=document.createElement('time');li.textContent=adminActionLabel(item.opCode)+(item.tenantId?' · 诊所 #'+item.tenantId:'');time.textContent=new Date(item.createdAt).toLocaleString();li.append(time);list.append(li);}
        if(!data.recentActions.length){const li=document.createElement('li');li.textContent='暂无操作记录';list.append(li);}
        showServices(data.services);
      }
    }catch(error){fail(error,seq);}
  }
  node('password-form')?.addEventListener('submit',async event=>{
    event.preventDefault();const form=event.currentTarget;
    if(form.newPassword.value!==form.confirmPassword.value){feedback('两次输入的新密码不一致。');return;}
    if(form.currentPassword.value===form.newPassword.value){feedback('新密码须与当前密码不同。');return;}
    if(!confirm('确认修改密码并结束全部网页登录？保存后需要重新登录。'))return;
    const seq=begin();if(seq===null)return;
    const submit=form.querySelector('button');submit.disabled=true;feedback('正在保存…');
    try {
      await api('/api/admin/account/password',{method:'POST',token,body:{currentPassword:form.currentPassword.value,newPassword:form.newPassword.value}});
      if(!owns(seq))return;
      clearPasswords();localStorage.removeItem(TOKEN_KEY);invalidate();location.replace('login.html?passwordChanged=1');
    }catch(error){fail(error,seq);}finally{if(owns(seq)){busy=false;submit.disabled=false;}}
  });
  node('end-other-sessions')?.addEventListener('click',async event=>{
    if(!confirm('结束其他网页登录？当前网页登录和诊所小程序登录将保留。'))return;
    const seq=begin();if(seq===null)return;const button=event.currentTarget;button.disabled=true;
    try{await api('/api/admin/account/end-other-sessions',{method:'POST',token});if(!owns(seq))return;feedback('其他网页登录已结束。');busy=false;button.disabled=false;await load();}
    catch(error){fail(error,seq);}finally{if(owns(seq)){busy=false;button.disabled=false;}}
  });
  node('btn-logout').addEventListener('click',async()=>{
    if(!owns(generation))return;const seq=++generation;busy=true;clearPasswords();
    try{await api('/api/session/logout',{method:'POST',token});}catch(error){if(error.status!==401){fail(error,seq);if(owns(seq)){busy=false;}return;}}
    if(!alive || seq!==generation || (localStorage.getItem(TOKEN_KEY)!==token && localStorage.getItem(TOKEN_KEY)!==null))return;
    localStorage.removeItem(TOKEN_KEY);invalidate();location.replace('login.html');
  });
  load();
})();
