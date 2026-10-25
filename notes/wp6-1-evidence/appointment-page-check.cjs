const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const config = require('../../miniapp/config.js');
const storage = new Map(), requests = [], modals = [], navigation = [];
let definition, clearFails = false, stack = [{}];
global.Page = p => definition = p;
global.getCurrentPages = () => stack;
global.wx = { getStorageSync: k => storage.get(k) || '', setStorageSync: (k,v) => storage.set(k,structuredClone(v)),
  removeStorageSync: k => { if (clearFails && k.startsWith('appointment-pending:')) throw Error('storage failure');storage.delete(k); },
  request: r => requests.push(r), showModal: r => modals.push(r), showToast() {}, pageScrollTo() {},
  navigateTo: r => navigation.push(r), redirectTo: r => navigation.push(r), reLaunch: r => navigation.push(r), navigateBack: r => navigation.push(r) };
if (process.env.APPOINTMENT_UNSAFE === '1') require('../../miniapp/utils/member-read.js').owns = () => true;
require('../../miniapp/pages/appointments/appointments.js');
const id = '9007199254740993';
const httpScopes = JSON.parse(fs.readFileSync(__dirname + '/scope-http.json','utf8'));
const httpPage = JSON.parse(fs.readFileSync(__dirname + '/id-http.json','utf8')).page;
assert.equal(httpScopes.a.actorId,'9007199254740992');assert.equal(httpScopes.a.tenantId,'9007199254740992');assert.equal(httpScopes.b.tenantId,'9007199254740993');
assert.equal(httpPage.items[0].id,'9007199254740992');assert.equal(httpPage.items[1].id,id);assert.notEqual(httpPage.items[0].id,httpPage.items[1].id);
const scope = { ...httpScopes.b, patientId: '9007199254740994', today: '2026-12-10' };
const opening = { configured: true, version: '9007199254740993', durationMinutes: '30', weekly: Array.from({length:7},()=>[{start:'09:00',end:'17:00'}]), closedDates:[] };
const row = { id, patientId: '9007199254740994', patientName:'客户甲',date:'2026-12-12',time:'10:00',durationMinutes:'30',state:'BOOKED',version:'9007199254740993',actualDate:null,history:[],notifications:[] };
function reset() { storage.clear();storage.set(config.storage.token,'same-token');requests.length=0;modals.length=0;navigation.length=0;clearFails=false;stack=[{}]; }
function reply(body,status=200,req=requests.at(-1)) { req._replied=true;req.success({statusCode:status,data:structuredClone(body)}); }
function setData(patch) { for (const [path,value] of Object.entries(patch)) { const keys=path.replace(/\[(\d+)\]/g,'.$1').split('.');let target=this.data;for(const key of keys.slice(0,-1)) { if(!target[key])target[key]={};target=target[key]; }target[keys.at(-1)]=value; } }
function create(options={}) { const p=Object.assign({},definition,{data:structuredClone(definition.data),setData});p.onLoad({member:'0',scene:'clinic-a',...options});p.onShow();return p; }
function pump(p) { for(let i=0;i<10;i++){const r=requests.find(r=>!r._replied && r.method!=='POST');if(!r)return;if(r.url.includes('appointment-context'))reply({...scope,role:p._member?'MEMBER':'OWNER'},200,r);else if(r.url.endsWith('/opening'))reply(opening,200,r);else if(r.url.includes('/patients/'))reply({id:row.patientId,name:row.patientName},200,r);else if(/\/appointments\/\d+/.test(r.url))reply(row,200,r);else if(r.url.includes('/patients?'))reply({patients:[{id:row.patientId,name:row.patientName,phone:'13800006101'}],coverageText:'本诊所'},200,r);else reply({items:[],hasMore:false,nextCursor:null},200,r);}throw Error('too many reads'); }
function ready(options={}) { const p=create(options);pump(p);return p; }
function prepare(action) {
  let p;
  if(action==='opening') { p=ready({opening:'1'});p.saveOpening(); }
  else if(action==='book') { p=ready({action:'book',patientId:row.patientId});p.onField({currentTarget:{dataset:{field:'date'}},detail:{value:'2026-12-12'}});p.submit(); }
  else { p=ready({id});p.startChange({currentTarget:{dataset:{action}}});pump(p);if(action==='reschedule')p.onConsent({detail:{value:['consent']}});p.submit(); }
  assert.ok(modals.length,action+' opens explicit confirmation');modals.at(-1).success({confirm:true});assert.equal(requests.at(-1).method,'POST');return p;
}
function visible(page,binding) { const source=fs.readFileSync('miniapp/pages/appointments/appointments.wxml','utf8');const stack=[];for(const match of source.matchAll(/<(\/?)(view|block|button)\b([^>]*?)(\/?)>/g)){if(match[1]){stack.pop();continue;}const condition=/wx:(?:if|elif)="([^"]+)"/.exec(match[3]);const active=(!stack.length||stack.at(-1))&&(!condition||!!vm.runInNewContext(condition[1].replace(/^{{|}}$/g,''),page.data));if(match[2]==='button'&&match[3].includes('bindtap="'+binding+'"')&&active)return true;if(!match[4])stack.push(active);}return false; }
const kinds=['book','reschedule','cancel','arrive','no-show','opening'];
for(const kind of kinds)for(const failure of ['500','network','clear']){reset();const p=prepare(kind),body=structuredClone(requests.at(-1).data);if(failure==='500')reply({},500);else if(failure==='network')requests.at(-1).fail({errMsg:'timeout'});else{clearFails=true;reply(kind==='opening'?opening:row);clearFails=false;}assert.equal(p.data.unknown,true);assert.equal(visible(p,'reconcile'),true,kind+' visible original-op recovery');p.reconcile();assert.deepEqual(requests.at(-1).data,body);reply(kind==='opening'?opening:row);assert.equal(requests.at(-1).method,'GET');const count=requests.filter(r=>r.method==='POST').length;reply({},500);p.reload();assert.equal(count,requests.filter(r=>r.method==='POST').length);}
console.log('PASS six writes x network/500/local-clear: actual WXML recovery reachable, same op/payload; successful POST/failed GET only re-reads.');
let boundaries=0;
for(const kind of kinds)for(const boundary of ['reload','onHide','onUnload','logout','goEntry'])for(const result of [200,401,500,'network']){reset();const p=prepare(kind),old=requests.at(-1);p[boundary]();storage.set(config.storage.token,'same-token');const before=JSON.stringify(p.data),length=requests.length,nav=navigation.length;if(result==='network')old.fail({errMsg:'late'});else reply(row,result,old);assert.equal(JSON.stringify(p.data),before,kind+'/'+boundary+'/'+result);assert.equal(requests.length,length);assert.equal(navigation.length,nav);assert.equal(storage.get(config.storage.token),'same-token');boundaries++;}
console.log('PASS '+boundaries+' same-token in-flight POST boundaries, stale401/network cannot mutate view/token/navigation.');
for(const boundary of ['reload','onHide','onUnload','logout','goEntry'])for(const result of [200,401,500]){reset();const p=create(),old=requests.at(-1);p[boundary]();storage.set(config.storage.token,'same-token');const before=JSON.stringify(p.data),nav=navigation.length;reply(scope,result,old);assert.equal(JSON.stringify(p.data),before);assert.equal(navigation.length,nav);assert.equal(storage.get(config.storage.token),'same-token');}
reset();let p=ready({action:'book',member:'1'});p.submit();modals.at(-1).success({confirm:false});assert.equal(requests.filter(r=>r.method==='POST').length,0);assert.equal(p.data.form.date,'2026-12-10');p.startBook();assert.match(navigation.at(-1).url,/action=book/);
reset();p=ready({id,member:'1'});p.startChange({currentTarget:{dataset:{action:'reschedule'}}});assert.equal(p.data.view,'detail');p.back();assert.match(navigation.at(-1).url,/member-home/);
reset();p=ready({id});assert.equal(p.data.historyExpanded,false);p.toggleHistory();assert.equal(p.data.historyExpanded,true);p.toggleHistory();assert.equal(p.data.historyExpanded,false);p.back();assert.match(navigation.at(-1).url,/workbench/);
reset();p=ready({action:'book'});assert.equal(p.data.view,'choose');p.choose({currentTarget:{dataset:{id:row.patientId}}});pump(p);assert.equal(p.data.patient.name,'客户甲');p.onField({currentTarget:{dataset:{field:'note'}},detail:{value:'旧身份内部备注'}});p.reload();reply({...scope,actorId:'9007199254740993'});reply(opening);reply({items:[],hasMore:false});assert.equal(p.data.form.note,'');assert.equal(p._patient,'');
reset();p=prepare('cancel');const pending=structuredClone(p._pending);reply({},500);p=create({});pump(p);assert.deepEqual(p._pending.body,pending.body);assert.equal(visible(p,'reconcile'),true);
reset();p=ready({action:'book',member:'1'});const f=structuredClone(p.data.form);p.submit();modals.at(-1).success({confirm:true});reply({message:'范围已变化'},409);assert.equal(p.data.unknown,false);assert.deepEqual(p.data.form,f);assert.equal(p.data.formKind,'book');assert.equal(p.data.rangeChanged,true);
console.log('PASS explicit confirmations/cancel, current scope-only pending, canonical large IDs, choose patient, role/empty-stack navigation and 409 draft preservation.');
console.log('PASS appointment Page self-check complete; no page timer exists.');
