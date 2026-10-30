const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const source=fs.readFileSync('backend/src/main/resources/static/admin-console.js','utf8');
assert.match(fs.readFileSync('backend/src/main/resources/static/account.html','utf8'),/<form[^>]+method="post"/);
function page(){
  let token='original',confirm=true;
  const elements=new Map(),events={},requests=[],navigation=[];
  const element=id=>{
    if(!elements.has(id))elements.set(id,{textContent:'',value:'',disabled:false,handlers:{},
      addEventListener(event,fn){this.handlers[event]=fn;},querySelector(){return element('submit');},
      reset(){for(const name of ['currentPassword','newPassword','confirmPassword'])element(name).value='';}});
    return elements.get(id);
  };
  const form=element('password-form');for(const key of ['currentPassword','newPassword','confirmPassword'])form[key]=element(key);
  form.currentPassword.value='Synthetic-Current-Password';form.newPassword.value=form.confirmPassword.value='Synthetic-New-Password';
  const context={TOKEN_KEY:'loopbase_token',document:{getElementById:element,body:{dataset:{adminPage:'account'}}},
    localStorage:{getItem:()=>token,removeItem:()=>{token=null;}},
    location:{replace:path=>navigation.push(path),reload:()=>navigation.push('reload')},
    window:{addEventListener:(event,fn)=>{events[event]=fn;}},confirm:()=>confirm,
    api:(path,options)=>new Promise((resolve,reject)=>requests.push({path,options,resolve,reject}))};
  vm.runInNewContext(source,context);
  return{element,events,requests,navigation,token:()=>token,replace:value=>{token=value;},confirm:value=>{confirm=value;},
    submit:()=>form.handlers.submit({preventDefault(){},currentTarget:form}),
    click:id=>element(id).handlers.click({currentTarget:element(id)})};
}
const tick=()=>new Promise(resolve=>setImmediate(resolve));
async function ready(p){p.requests[0].resolve({kind:'PLATFORM_ADMIN',restricted:false});await tick();p.requests[1].resolve({username:'admin',activeWebSessions:2,lastLoginAt:'2026-10-30T01:00:00Z'});await tick();}
(async()=>{
  let checks=0;
  {const p=page();await ready(p);p.element('confirmPassword').value='different';await p.submit();assert.equal(p.requests.length,2);assert.match(p.element('console-feedback').textContent,/不一致/);checks++;}
  {const p=page();await ready(p);p.confirm(false);await p.submit();assert.equal(p.requests.length,2);assert.equal(p.token(),'original');checks++;}
  {const p=page();await ready(p);const pending=p.submit();await p.submit();assert.equal(p.requests.length,3);assert.equal(p.requests[2].options.token,'original');p.requests[2].resolve({ok:true});await pending;assert.equal(p.token(),null);assert.deepEqual(p.navigation,['login.html?passwordChanged=1']);assert.equal(p.element('newPassword').value,'');checks++;}
  for(const result of ['success','error'])for(const boundary of ['storage','pagehide','new-token']){
    const p=page();await ready(p);const pending=p.submit();
    if(boundary==='pagehide')p.events.pagehide();else {p.replace('replacement');if(boundary==='storage')p.events.storage({key:'loopbase_token',newValue:'replacement'});}
    const before=p.navigation.length;
    if(result==='success')p.requests[2].resolve({ok:true});else p.requests[2].reject({status:401,body:{message:'old'}});
    await pending;assert.equal(p.token(),boundary==='pagehide'?'original':'replacement');assert.equal(p.navigation.length,before);
    if(boundary!=='new-token')assert.equal(p.element('newPassword').value,'');checks++;
  }
  {const p=page();await ready(p);const pending=p.submit();p.requests[2].reject({status:400,body:{message:'当前密码不正确'}});await pending;assert.equal(p.token(),'original');assert.equal(p.element('submit').disabled,false);assert.match(p.element('console-feedback').textContent,/当前密码/);assert.equal(p.requests.length,3);checks++;}
  {const p=page();await ready(p);const pending=p.click('end-other-sessions');await p.click('end-other-sessions');assert.equal(p.requests.length,3);p.requests[2].resolve({ok:true});await tick();p.requests[3].resolve({kind:'PLATFORM_ADMIN'});await tick();p.requests[4].resolve({username:'admin',activeWebSessions:1});await pending;assert.equal(p.token(),'original');assert.match(p.element('account-sessions').textContent,/1 笔/);checks++;}
  {const p=page();await ready(p);const pending=p.submit();const logout=p.click('btn-logout');p.requests[3].resolve({ok:true});await logout;p.requests[2].resolve({ok:true});await pending;assert.equal(p.token(),null);assert.deepEqual(p.navigation,['login.html']);checks++;}
  {const p=page();const pending=p.requests[0];p.events.pagehide();pending.resolve({kind:'PLATFORM_ADMIN'});await tick();assert.equal(p.requests.length,1);checks++;}
  {const p=page();await ready(p);p.replace(null);p.events.storage({key:null,newValue:null});assert.equal(p.element('newPassword').value,'');assert.deepEqual(p.navigation,['login.html']);checks++;}
  console.log(`PASS ${checks} account ownership/confirmation/duplicate/error/logout checks; no timers or retries are scheduled.`);
})().catch(error=>{console.error(error);process.exitCode=1;});
