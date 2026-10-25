const assert=require('node:assert/strict');
const config=require('../../miniapp/config.js');
const storage=new Map(),requests=[],navigation=[];let definition;
global.Page=p=>definition=p;global.getCurrentPages=()=>[{}];
global.wx={getStorageSync:k=>storage.get(k)||'',setStorageSync:(k,v)=>storage.set(k,v),removeStorageSync:k=>storage.delete(k),request:r=>requests.push(r),navigateTo:r=>navigation.push(r),redirectTo:r=>navigation.push(r),reLaunch:r=>navigation.push(r),navigateBack:r=>navigation.push(r),showToast(){}};
const reply=(body,status=200,r=requests.at(-1))=>r.success({statusCode:status,data:body});
for(const route of ['member-home','workbench']){
 require('../../miniapp/pages/'+route+'/'+route+'.js');
 const def=definition;
 const make=()=>{storage.clear();storage.set(config.storage.token,'same-token');requests.length=0;navigation.length=0;const p=Object.assign({},def,{data:structuredClone(def.data),setData(v){Object.assign(this.data,v);}});if(p.onLoad)p.onLoad({scene:'clinic-a'});p.onShow();reply(route==='member-home'?{name:'本人'}:{kind:'TENANT',roleType:'OWNER'});if(route==='member-home')reply({balance:'0',activeRequest:null});return p;};
 const boundaries=route==='member-home'?['reload','onHide','onUnload','logout','goEntry']:['loadWorkbench','onHide','onUnload','backToTenants'];
 for(const boundary of boundaries)for(const status of [200,401,403,500]){const p=make(),old=requests.findLast(r=>r.url.endsWith('/appointment-summary'));assert.ok(old);p[boundary]();storage.set(config.storage.token,'same-token');const before=JSON.stringify(p.data),nav=navigation.length;reply({next:{id:'old-private',date:'wrong'},items:[{patientName:'wrong'}]},status,old);assert.equal(JSON.stringify(p.data),before,route+boundary+status);assert.equal(navigation.length,nav);assert.equal(storage.get(config.storage.token),'same-token');}
 const p=make(),current=requests.findLast(r=>r.url.endsWith('/appointment-summary'));reply({message:'unauthorized'},401,current);assert.equal(p.data.visitSummary,null);assert.ok(['expired','error'].includes(p.data.state));
 console.log('PASS '+route+' new visit summary: stale success/401/403/500 after every owner boundary has no effect; current401 clears private summary.');
}
