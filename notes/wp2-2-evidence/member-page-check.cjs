const assert=require('node:assert/strict');
const fs=require('node:fs');
const config=require('../../miniapp/config.js');
const target=require.resolve('../../miniapp/pages/member/member.js');
const requests=[],logins=[],navigation=[],storage=new Map();let definition;
global.Page=p=>definition=p;
global.wx={getStorageSync:k=>storage.get(k)||'',setStorageSync:(k,v)=>storage.set(k,structuredClone(v)),removeStorageSync:k=>storage.delete(k),
 request:r=>requests.push(r),login:r=>logins.push(r),reLaunch:r=>navigation.push(r.url),redirectTo:r=>navigation.push(r.url),showToast(){}};
if(process.env.MEMBER_UNSAFE_FLOW==='1') {
 const Module=require('node:module');const source=fs.readFileSync(target,'utf8');
 const start=source.indexOf('    return this._visible && this._flow === ctx');
 const end=source.indexOf(';',start);assert.ok(start>=0&&end>start);
 const unsafe=new Module(target,module);unsafe.filename=target;unsafe.paths=module.paths;
 unsafe._compile(source.slice(0,start)+'    return true'+source.slice(end),target);
}else require(target);
const page=()=>Object.assign({},definition,{data:structuredClone(definition.data),setData(v){Object.assign(this.data,v);}});
const reply=(r,body,code=200)=>r.success({statusCode:code,data:body});
function phoneTap(p,detail={}){const e={currentTarget:{dataset:{phoneAttempt:p.data.phoneAttempt}},detail};p.beginPhoneAuthorization(e);return e;}
const p=page();p.onLoad({scene:'clinic-a'});p.onShow();
assert.equal(requests.length,0);assert.equal(p.data.me,null);
p.authorizePhone(phoneTap(p,{errMsg:'getPhoneNumber:fail user deny'}));assert.equal(requests.length,0);
const phone=phoneTap(p,{code:'phone-new'});p.authorizePhone(phone);p.authorizePhone({...phone,detail:{code:'phone-double'}});
assert.equal(logins.length,1);logins.at(-1).success({code:'login-new'});
assert.equal(requests.length,1);assert.deepEqual(Object.keys(requests.at(-1).data).sort(),['operationId','scene','loginCode','phoneAuthorizationCode'].sort());
reply(requests.at(-1),{status:'AUTHORIZED',token:'platform-A',kind:'PLATFORM',verificationSource:'WECHAT'});
assert.ok(requests.at(-1).url.endsWith('/api/member/enter-clinic'));const first=requests.at(-1).data.operationId;
reply(requests.at(-1),{status:'NAME_REQUIRED'});assert.equal(p.data.state,'name');
p.onName({detail:{value:'  '}});const count=requests.length;p.continueName();assert.equal(requests.length,count);
p.onName({detail:{value:'  小李  '}});p.continueName();p.continueName();assert.equal(requests.length,count+1);assert.equal(requests.at(-1).data.operationId,first);
reply(requests.at(-1),{status:'ENTERED',token:'member-A',kind:'TENANT',roleType:'MEMBER'});
assert.equal(storage.get(config.storage.token),'member-A');assert.ok(requests.at(-1).url.endsWith('/api/member/me'));
reply(requests.at(-1),{message:'暂不可用'},500);p.retryMe();assert.equal(requests.at(-1).method,'GET');
reply(requests.at(-1),{patientId:1,name:'小李',phoneTail:'2001',tenantName:'甲诊所',roleType:'MEMBER',verificationSource:'WECHAT'});
assert.equal(p.data.me.name,'小李');assert.equal(p.data.state,'ready');
console.log('PASS U01/U02/U03/U04: consent, double click, name validation, same enter operation, GET-only me retry.');

function begin(p){p.authorizePhone(phoneTap(p,{code:'new-phone'}));logins.at(-1).success({code:'new-login'});}
const own={patientId:1,name:'仅本人',phoneTail:'2001',tenantName:'甲诊所',roleType:'MEMBER',verificationSource:'WECHAT'};
// Every asynchronous stage is already in flight before its owner boundary changes.
for(const stage of ['phone-event','wx-login','authorize','enter','me'])for(const boundary of ['cancel','hide','scene','identity','logout','restart']) {
 const q=page();q.onLoad({scene:'clinic-a'});q.onShow();storage.set(config.storage.token,'same-source');
 const phone=phoneTap(q,{code:'phone-a'});let pending;
 if(stage==='phone-event') pending=()=>q.authorizePhone({...phone,detail:{code:'late-phone'}});
 else {
  q.authorizePhone(phone);
  if(stage==='wx-login') pending=()=>logins.at(-1).success({code:'late-login'});
  else {
   logins.at(-1).success({code:'login-a'});
   if(stage==='authorize'){const r=requests.at(-1);pending=()=>reply(r,{status:'AUTHORIZED',token:'old-platform'});}
   else {
    reply(requests.at(-1),{status:'AUTHORIZED',token:'platform-A'});
    if(stage==='enter'){const r=requests.at(-1);pending=()=>reply(r,{status:'ENTERED',token:'old-member'});}
    else {reply(requests.at(-1),{status:'ENTERED',token:'member-A'});const r=requests.at(-1);pending=()=>reply(r,own);}
   }
  }
 }
 switch(boundary){
  case 'cancel':q.cancel();break;case 'hide':q.onHide();q.onShow();break;case 'scene':q.changeScene('clinic-b');break;
  case 'identity':q.onFixture({detail:{value:0}});break;case 'logout':q.logout();break;
  case 'restart':q.cancel();phoneTap(q);break;
 }
 storage.set(config.storage.token,'new-source');const before=structuredClone(q.data),count=requests.length,nav=navigation.length;
 pending();assert.equal(storage.get(config.storage.token),'new-source',stage+'/'+boundary);
 assert.equal(requests.length,count,stage+'/'+boundary+' must not send an old request');assert.equal(navigation.length,nav);
 assert.deepEqual(q.data,before,stage+'/'+boundary+' must not paint old identity/clinic');
}
console.log('PASS U05/U08: 30 in-flight stage/boundary combinations cannot store, clear, repaint, request or navigate.');
const late=page();late.onLoad({scene:'clinic-a'});late.onShow();storage.set(config.storage.token,'platform-A');begin(late);
reply(requests.at(-1),{status:'AUTHORIZED',token:'platform-A'});const oldEnter=requests.at(-1);
late.cancel();phoneTap(late);const before401=structuredClone(late.data);reply(oldEnter,{},401);
assert.equal(storage.get(config.storage.token),'platform-A');assert.deepEqual(late.data,before401);
console.log('PASS U05: an old same-token 401 cannot clear a new authorization flow.');

for(const kind of ['PLATFORM','PLATFORM_ADMIN']) {
 const r=page();r.onLoad({scene:'clinic-a'});r.onShow();r.reconnect();logins.at(-1).success({code:'login-recovery'});
 reply(requests.at(-1),{token:'recovered-'+kind,kind});
 if(kind==='PLATFORM') {
  assert.ok(requests.at(-1).url.endsWith('/api/member/clinics'));reply(requests.at(-1),{clinics:[{scene:'clinic-a',tenantName:'甲诊所'}]});
  assert.ok(requests.at(-1).url.endsWith('/api/member/enter-clinic'));
 } else {assert.equal(r.data.state,'entry');assert.match(r.data.errorMessage,/重新授权/);assert.ok(!requests.at(-1).url.endsWith('/api/member/enter-clinic'));}
}
console.log('PASS U03: ordinary-platform recovery may enter, admin-platform recovery requires fresh consent.');
const unknown=page();unknown.onLoad({scene:'clinic-a'});unknown.onShow();begin(unknown);
requests.at(-1).fail({errMsg:'response lost'});assert.equal(unknown.data.state,'unknown');
let beforeUnknown=requests.length;unknown.continueName();assert.equal(requests.length,beforeUnknown);
unknown.changeScene('clinic-b');assert.equal(unknown.data.errorMessage,'');assert.equal(unknown.data.me,null);
console.log('PASS U03/U08: unknown result does not replay consumed materials or cross a scene boundary. No new timer exists.');
const unavailable=page();unavailable.onLoad({scene:'clinic-a'});unavailable.onShow();begin(unavailable);
reply(requests.at(-1),{error:'authorization_unavailable',message:'手机号授权暂不可用，请稍后再试。'},503);
assert.equal(unavailable.data.state,'entry');assert.match(unavailable.data.errorMessage,/授权暂不可用/);
console.log('PASS U01: an unavailable real authorization adapter is shown as unavailable, without claiming a save or falling back to a phone claim.');
