const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
function page(name){
  const elements=new Map(),events={},requests=[];let token='admin-A',confirmation=()=>true;
  const element=id=>{
    if(!elements.has(id))elements.set(id,{value:'',textContent:'',disabled:false,hidden:false,children:[],handlers:{},
      addEventListener(event,fn){this.handlers[event]=fn;},append(...items){this.children.push(...items);},
      replaceChildren(...items){this.children=items;},querySelector(){return element('profile-submit');},reset(){}});
    return elements.get(id);
  };
  element('audit-scope').value='PLATFORM';element('audit-tenant-id').value='1';element('tenant-name-edit').value='虚构新诊所';
  const context={TOKEN_KEY:'loopbase_token',document:{getElementById:element,
    querySelector:selector=>element(selector),createElement:tag=>element('generated-'+elements.size),body:{dataset:{}}},
    localStorage:{getItem:()=>token,removeItem:()=>{token=null;}},window:{addEventListener:(key,fn)=>events[key]=fn},
    location:{search:'?tenantId=1',href:''},URLSearchParams,confirm:()=>confirmation(),
    api:(path,options)=>new Promise((resolve,reject)=>requests.push({path,options,resolve,reject})),
    FormData:class {constructor(){return [['newOwnerPhone','13800009992']];}}};
  vm.runInNewContext(fs.readFileSync('backend/src/main/resources/static/'+name+'.js','utf8'),context);
  const submit=id=>element(id).handlers.submit({preventDefault(){},currentTarget:element(id)});
  return{element,requests,submit,context,replace:value=>{token=value;},confirm:fn=>{confirmation=fn;},click:id=>element(id).handlers.click({currentTarget:element(id)})};
}
const tick=()=>new Promise(resolve=>setImmediate(resolve));
(async()=>{
  let checks=0;
  {
    const p=page('audit');p.requests[0].resolve({kind:'PLATFORM_ADMIN',phoneTail:'9991'});await tick();
    assert.equal(p.context.formatTime('2026-10-30T04:45:14Z'),'2026-10-30 12:45:14');
    p.element('audit-operation').value='TENANT_CREATE';p.submit('audit-query-form');
    p.requests[1].resolve({rows:[],hasMore:true});await tick();
    p.element('audit-operation').value='TENANT_DISABLE';p.element('audit-from').value='2026-10-30';p.click('audit-next');
    assert.match(p.requests[2].path,/page=1&operation=TENANT_CREATE$/);assert.doesNotMatch(p.requests[2].path,/from=/);
    p.requests[2].resolve({rows:[],hasMore:true});await tick();
    p.submit('audit-query-form');assert.match(p.requests[3].path,/page=0&operation=TENANT_DISABLE&from=2026-10-30$/);
    p.requests[3].resolve({rows:[],hasMore:false});await tick();checks++;
  }
  {
    const p=page('roles');p.requests[0].resolve({kind:'PLATFORM_ADMIN',phoneTail:'9991'});await tick();
    p.requests[1].resolve([{id:1,name:'虚构诊所',businessType:'CLINIC',status:'ACTIVE'}]);await tick();p.requests[2].resolve([]);await tick();
    const error=p.element('[data-roles-feedback="error"]');error.textContent='旧错误';error.hidden=false;
    p.element('tenant-name-edit').value='虚构新诊所';const pending=p.submit('tenant-profile-form');
    assert.equal(error.hidden,true);assert.equal(error.textContent,'');
    assert.equal(p.element('profile-submit').disabled,true);await p.click('btn-toggle-tenant');await p.submit('transfer-owner-form');await p.submit('tenant-profile-form');
    assert.equal(p.requests.length,4,'conflicting tab writes must not start a second POST');
    p.requests[3].resolve({ok:true});await tick();p.requests[4].resolve([{id:1,name:'虚构新诊所',businessType:'CLINIC',status:'ACTIVE'}]);await tick();p.requests[5].resolve([]);await pending;
    assert.equal(p.element('profile-submit').disabled,false);
    const toggle=p.click('btn-toggle-tenant');assert.match(p.requests[6].path,/disable$/);p.requests[6].resolve({ok:true});await tick();p.requests[7].resolve([{id:1,name:'虚构新诊所',businessType:'CLINIC',status:'DISABLED'}]);await tick();p.requests[8].resolve([]);await toggle;checks++;
    p.confirm(()=>false);await p.click('btn-toggle-tenant');assert.equal(p.requests.length,9);assert.equal(p.element('btn-toggle-tenant').disabled,false);checks++;
    p.confirm(()=>{p.replace('other-token');return true;});await p.click('btn-toggle-tenant');assert.equal(p.requests.length,9);assert.equal(p.context.location.href,'login.html');checks++;
  }
  {
    const p=page('roles');p.confirm(()=>false);await p.submit('transfer-owner-form');
    assert.equal(p.requests.length,1);
    p.requests[0].resolve({kind:'PLATFORM_ADMIN',phoneTail:'9991'});await tick();assert.equal(p.requests.length,2);
    p.requests[1].resolve([{id:1,name:'虚构加载诊所',businessType:'CLINIC',status:'ACTIVE'}]);await tick();
    p.requests[2].resolve([]);await tick();assert.match(p.element('tenant-summary').textContent,/虚构加载诊所/);checks++;
  }
  console.log(`PASS ${checks} independent-review regression cases: frozen audit filters and serialized tenant writes.`);
})().catch(error=>{console.error(error);process.exitCode=1;});
