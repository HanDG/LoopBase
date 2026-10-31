const assert = require('node:assert/strict');
const vm = require('node:vm');
const { execFileSync } = require('node:child_process');
const config = require('../../miniapp/config.js');
config.phoneAuthorizationEnabled = true; // Explicit in-memory fixture for the mocked consent path.
const parse = require('../../miniapp/utils/entry-scene.js').parse;
const storage = new Map(), requests = [], logins = [], navigation = [], toasts = [];
let definition, app, pages = [];
global.Page = p => definition = p;
global.App = p => app = p;
global.getCurrentPages = () => pages;
global.wx = { getStorageSync:k => storage.get(k) || '', setStorageSync:(k,v) => storage.set(k,v), removeStorageSync:k => storage.delete(k),
  request:r => requests.push(r), login:r => logins.push(r), reLaunch:r => navigation.push(r), showToast:r => toasts.push(r) };
function page(file) {
  delete require.cache[require.resolve(file)]; require(file);
  return {...definition, data:structuredClone(definition.data), setData(v) { Object.assign(this.data,v); }};
}
if (process.env.ENTRY_BASELINE === '1') {
  vm.runInThisContext(execFileSync('git',['show','d8c0a90:miniapp/app.js'],{encoding:'utf8'}));
} else require('../../miniapp/app.js');
const a = {...app};
const q = page('../../miniapp/pages/member/member.js'); q.onLoad({scene:'clinic-a'}); q.onShow(); pages=[q];
const tap = {currentTarget:{dataset:{phoneAttempt:q.data.phoneAttempt}}, detail:{code:'artificial-phone'}};
q.beginPhoneAuthorization(tap); q.authorizePhone(tap); logins.at(-1).success({code:'artificial-login'});
const pending=requests.at(-1); assert.equal(pending.timeout,30000);
const event = scene => ({path:'pages/index/index',scene:1011,query:{scene}});
if(a.onShow) a.onShow(event('clinic-b'));
assert.equal(navigation.length,1,'warm external entry must route before the prior authorization can return');
const before=storage.get(config.storage.token);
pending.success({statusCode:200,data:{status:'AUTHORIZED',token:'stale-platform'}});
assert.equal(storage.get(config.storage.token),before); assert.equal(q.data.me,null);
assert.equal(navigation.at(-1).url,'/pages/member/member?scene=clinic-b');
assert.equal(q._visible,false);
console.log('PASS C06/C07: warm entry synchronously invalidates the actual member Page and its in-flight success.');

assert.equal(parse('%63linic-a'),'clinic-a');
for(const value of ['%ZZ','%2563linic-a','a&tenantId=2','',123,'a'.repeat(81),'a/b']) assert.equal(parse(value),null);
assert.equal(parse(undefined),'');
a.onShow(event('clinic-b')); assert.equal(navigation.length,1,'ordinary resume must not restart authorization');
a.onShow({scene:1089,query:{}}); assert.equal(navigation.length,1,'numeric platform scene is not a clinic');
a.onShow(event('%63linic-a')); assert.equal(navigation.at(-1).url,'/pages/member/member?scene=clinic-a');
const failed = navigation.at(-1); a.onShow(event('clinic-c')); failed.fail(); assert.equal(toasts.length,0);
navigation.at(-1).fail(); assert.equal(toasts.length,1); const n=navigation.length;
assert.equal(q._visible,true,'failed warm navigation must restore the still-owned previous page');
a.onShow(event('clinic-c')); assert.equal(navigation.length,n+1,'failed navigation can retry');
console.log('PASS C05/C06: bounded scene decode, platform-scene separation, resume deduplication and stale navigation failure.');

a.onShow(event('clinic-token-change')); const tokenFailure=navigation.at(-1); storage.set(config.storage.token,'new-owner-token');
const toastCount=toasts.length; tokenFailure.fail(); assert.equal(toasts.length,toastCount);
a.onShow(event('clinic-hidden')); const hiddenFailure=navigation.at(-1); a.onHide(); hiddenFailure.fail();
assert.equal(toasts.length,toastCount);
console.log('PASS C07/C09: failed navigation restores only its current page/token; identity change or app hide discards the callback.');

const bad=page('../../miniapp/pages/member/member.js'); bad.onLoad({scene:'%oops'}); bad.onShow();
const oldRequests=requests.length; bad.reconnect(); assert.equal(requests.length,oldRequests); assert.equal(bad.data.scene,'');
assert.match(bad.data.errorMessage,/入口无效/);
const index=page('../../miniapp/pages/index/index.js'); const loginCount=logins.length;
index.onLoad({scene:'%oops'}); index.onShow(); assert.equal(logins.length,loginCount);
navigation.at(-1).fail(); index.retry(); assert.equal(logins.length,loginCount); assert.equal(navigation.at(-1).url,'/pages/member/member?scene=');
index.onHide(); navigation.at(-1).fail(); assert.equal(index.data.state,'loading');
console.log('PASS C05/C07: invalid customer entry never falls into staff login; retry/hide own navigation errors.');

// Reuse an actual timer-bearing Page boundary: its timer must stop before routing starts.
const confirmation=page('../../miniapp/pages/login-confirm/login-confirm.js');
confirmation._visible=true; confirmation._flowSeq=0;
let cleared=false; const oldClear=global.clearTimeout;
global.clearTimeout=handle=>{if(handle==='queued-fixture')cleared=true;};
confirmation._refreshTimer='queued-fixture'; pages=[confirmation];
a.onShow(event('clinic-d')); global.clearTimeout=oldClear;
assert.equal(cleared,true); assert.equal(confirmation._visible,false);
console.log('PASS C07: queued timer is synchronously cancelled at the entry boundary; no timer added to production.');

const patient=page('../../miniapp/pages/patients/patients.js'); let aiStopped=0;
patient.selectComponent=()=>({invalidate(){aiStopped++;}}); pages=[patient];
a.onShow(event('clinic-e')); assert.equal(aiStopped,1); assert.equal(patient._visible,false);
console.log('PASS C07: external entry invalidates the registered patient Page and its active AI component synchronously.');

// A request timeout is opt-in, not a global change to business/AI requests.
const request=require('../../miniapp/utils/request.js');
request({url:'/api/me',success(){}}); assert.equal(Object.hasOwn(requests.at(-1),'timeout'),false);
console.log('PASS: ordinary request timeout remains unchanged.');
config.phoneAuthorizationEnabled=false;
const closed=page('../../miniapp/pages/member/member.js'); closed.onLoad({scene:'clinic-a'});closed.onShow();
const countBeforeClosed=requests.length;
closed.beginPhoneAuthorization({currentTarget:{dataset:{phoneAttempt:closed.data.phoneAttempt}}});
assert.equal(closed._phoneFlow,null); assert.equal(requests.length,countBeforeClosed);assert.equal(closed.data.phoneAvailable,false);
console.log('PASS A11: closed real capability does not start a consent attempt or an HTTP request; FAKE is separate.');
