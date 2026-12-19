const assert = require('node:assert/strict');
const config = require('../miniapp/config.js');
const ui = require('../miniapp/utils/clinic-ui.js');
const contactAction = require('../miniapp/utils/contact-action.js');
const storage = new Map([[config.storage.token, 'ui-owner']]);
const requests = [], navigation = [], calls = [], copies = [], modals = [], toasts = [];
let definition, count = 0;
global.Page = p => { definition = p; };
global.getCurrentPages = () => [{}, {}];
global.wx = {
  getStorageInfoSync: () => ({ keys: [...storage.keys()] }),
  getStorageSync: k => storage.get(k) || '', setStorageSync: (k,v) => storage.set(k,structuredClone(v)), removeStorageSync: k => storage.delete(k),
  request: r => requests.push(r), navigateTo: r => navigation.push(r.url), reLaunch: r => navigation.push(r.url), navigateBack() {},
  showModal: r => modals.push(r), showToast: r => toasts.push(r.title), makePhoneCall: r => calls.push(r), setClipboardData: r => copies.push(r.data)
};
function load(name) {
  const file = '../miniapp/pages/'+name+'/'+name+'.js'; delete require.cache[require.resolve(file)]; require(file);
  return Object.assign({}, definition, { data: structuredClone(definition.data), setData(x) { Object.assign(this.data,x); } });
}
const event = data => ({ currentTarget:{dataset:data} });
const reply = data => requests.at(-1).success({statusCode:200,data});
const field = (page,key,value) => page.onField({currentTarget:{dataset:{field:key}},detail:{value}});
function check(name, fn) { fn();count++;console.log('PASS '+name); }
function followup() {
  storage.clear();storage.set(config.storage.token,'ui-owner');const p=load('followups');p.onLoad({patientId:'11',action:'new'});p.onShow();
  reply({actorId:'1',tenantId:'1',role:'OWNER'});reply({id:'11',name:'小林',contacts:[]});return p;
}
function patient() {
  storage.clear();storage.set(config.storage.token,'ui-owner');const p=load('patients');p.onLoad({});p.onShow();
  reply({actorId:'1',tenantId:'1',role:'OWNER',tenantName:'测试诊所'});reply({patients:[]});p.startNew();return p;
}
check('explicit date choices follow Beijing midnight, month and year boundaries',()=>{
  assert.equal(ui.chinaDate(0,Date.parse('2026-11-30T16:00:00Z')),'2026-12-01');
  assert.equal(ui.chinaDate(1,Date.parse('2026-12-31T15:59:59Z')),'2027-01-01');
  assert.equal(ui.timestamp('2026-11-30T16:00:00Z'),'2026-12-01 00:00');
  assert.equal(ui.timestamp('not-a-date'),'not-a-date');
  assert.equal(ui.task({state:'OPEN'}).stateText,'待跟进');
});
check('draft expansion keeps manual notes and never schedules or sends a request',()=>{
  const p=followup(),before=requests.length;field(p,'title','确认下次来诊');field(p,'note','妈妈说本周忙');
  p.toggleDraftPanel();p.toggleDraftPanel();p.toggleOptions();p.toggleOptions();
  assert.equal(p.data.form.note,'妈妈说本周忙');assert.equal(p.data.form.dueDate,'');assert.equal(requests.length,before);
});
check('clearing a new date also clears its time and period without inventing another date',()=>{
  const p=followup();p.quickDate(event({field:'dueDate',days:'1'}));assert.equal(p.data.form.dueDate,ui.chinaDate(1));
  field(p,'duePeriod','AFTERNOON');field(p,'dueTime','15:00');p.clearDate(event({field:'dueDate'}));
  assert.equal(p.data.form.dueDate,'');assert.equal(p.data.form.dueTime,'');assert.equal(p.data.form.duePeriod,'ANY');assert.equal(p.data.periodIndex,0);
});
check('unknown saves disable date editing and retain the exact original operation',()=>{
  const p=followup();field(p,'title','电话回访');p.submit();const body=structuredClone(requests.at(-1).data);
  requests.at(-1).fail({errMsg:'timeout'});p.quickDate(event({field:'dueDate',days:'1'}));p.clearDate(event({field:'dueDate'}));p.toggleDraftPanel();
  assert.equal(p.data.form.dueDate,'');assert.equal(p.data.draftPanelOpen,false);p.submit();assert.deepEqual(requests.at(-1).data,body);
});
check('an appointment result does not carry a hidden date from a previous contact result',()=>{
  const p=followup();p.setData({mode:'result',task:{id:'21',patientId:'11',patientName:'小林',version:'1'}});
  p.pickResult(event({index:1}));field(p,'nextDate','2026-12-07');field(p,'nextTime','15:00');
  p.pickResult(event({index:2}));reply({items:[{id:'31',date:'2026-12-08',time:'10:00'}]});reply({version:'1'});
  p.chooseAppointment({detail:{value:'1'}});p.submit();const body=requests.at(-1).data;
  assert.equal(body.result,'BOOKED');assert.equal(body.appointmentId,'31');assert.equal(Object.hasOwn(body,'nextDate'),false);
});
check('a newly chosen period without a new date cannot be silently applied',()=>{
  const p=followup();p.setData({mode:'result',task:{id:'21',patientId:'11',version:'1'}});field(p,'nextPeriod','AFTERNOON');
  const before=requests.length;p.submit();assert.equal(requests.length,before);assert.ok(p.data.errorMessage.includes('日期'));
});
check('copying or dialing a follow-up contact never writes a contact result',()=>{
  const p=followup();p.detail('21');reply({id:'21',patientId:'11',patientName:'小林',state:'OPEN',contactName:'林女士',contactPhone:'13900009111',history:[]});
  const before=requests.length;p.contact(event({action:'copy'}));p.contact(event({action:'call'}));
  assert.equal(copies.at(-1),'13900009111');assert.equal(calls.at(-1).phoneNumber,'13900009111');assert.equal(requests.length,before);assert.equal(p.data.task.state,'OPEN');
});
check('do-not-contact asks explicitly and a stale confirmation cannot dial',()=>{
  const p=followup();p.detail('21');reply({id:'21',patientId:'11',state:'OPEN',contactPhone:'13900009111',contactPreference:'DO_NOT_CONTACT',history:[]});
  const before=calls.length;p.contact(event({action:'call'}));assert.equal(calls.length,before);modals.at(-1).success({confirm:false});assert.equal(calls.length,before);
  p.contact(event({action:'call'}));const old=modals.at(-1);p.onHide();storage.set(config.storage.token,'another-clinic');old.success({confirm:true});assert.equal(calls.length,before);
});
check('contact device actions reject incomplete numbers',()=>{
  const before=calls.length;contactAction('call',{phone:'12'},()=>true);assert.equal(calls.length,before);assert.ok(toasts.at(-1).includes('补充'));
});
check('a short customer form keeps optional data when folded',()=>{
  const p=patient();assert.equal(p.data.registrationDetails,false);field(p,'name','小安');p.toggleRegistrationDetails();field(p,'note','妈妈介绍');p.toggleRegistrationDetails();
  assert.equal(p.data.registrationDetails,false);assert.equal(p.data.form.note,'妈妈介绍');p.submit();assert.equal(requests.at(-1).data.note,'妈妈介绍');assert.equal(requests.at(-1).data.recordOnly,true);
});
check('unknown registration keeps the selected contact label and original request',()=>{
  const p=patient();field(p,'name','小安');p.setData({contactOptions:[{id:null,label:'暂不填写'},{id:'9',label:'林女士 · 13900009111'}]});p.chooseContact({detail:{value:'1'}});
  p.submit();const original=structuredClone(requests.at(-1).data);requests.at(-1).fail({errMsg:'timeout'});p.onHide();p.onShow();reply({actorId:'1',tenantId:'1',role:'OWNER',tenantName:'测试诊所'});
  assert.equal(p.data.contactOptions[p.data.contactIndex].id,'9');p.clearPatientDate(event({field:'contactDate'}));p.submit();assert.deepEqual(requests.at(-1).data,original);
});
check('customer dates can be cleared explicitly, including an unknown historical referral date',()=>{
  const p=patient();field(p,'referralDate','2026-11-20');p.clearPatientDate(event({field:'referralDate'}));assert.equal(p.data.form.referralDate,'');assert.equal(p.data.form.dateSpecified,true);
});
check('a contact confirmation cannot follow navigation to another customer',()=>{
  const p=patient();p.loadDetail('11');reply({id:'11',name:'小林',contacts:[{id:'9',name:'林女士',phone:'13900009111',preference:'DO_NOT_CONTACT'}]});
  const before=calls.length;p.contact(event({id:'9',action:'call'}));const old=modals.at(-1);p.loadDetail('12');old.success({confirm:true});assert.equal(calls.length,before);
});
check('switching clinics clears old contact search results',()=>{
  const p=patient();p.setData({contactOptions:[{id:'9',label:'甲诊所联系人'}],contactIndex:0});p.onHide();storage.set(config.storage.token,'clinic-b');p.onShow();reply({actorId:'2',tenantId:'2',role:'OWNER',tenantName:'乙诊所'});
  assert.equal(p.data.contactOptions.length,1);assert.equal(p.data.contactOptions[0].id,null);
});
check('workbench areas are local and appointment rows navigate to the chosen appointment',()=>{
  storage.set(config.storage.token,'ui-owner');const w=load('workbench');w.onShow();reply({kind:'TENANT',roleType:'OWNER',tenantName:'测试诊所'});
  const before=requests.length;w.showArea(event({area:'more'}));assert.equal(w.data.area,'more');assert.equal(requests.length,before);
  w.showArea(event({area:'today'}));const n=navigation.length;w.openVisit(event({id:'../bad'}));assert.equal(navigation.length,n);w.openVisit(event({id:'31'}));assert.equal(navigation.at(-1),'/pages/appointments/appointments?id=31');
});
check('a contact result is chosen explicitly instead of silently recording unanswered',()=>{
  const p=followup();p.setData({task:{id:'21',patientId:'11',version:'1'}});p.record();assert.equal(p.data.resultIndex,-1);assert.equal(p.data.form.result,'');
  const before=requests.length;p.submit();assert.equal(requests.length,before);assert.ok(p.data.errorMessage.includes('请选择'));
  p.pickResult(event({index:0}));p.submit();assert.equal(requests.at(-1).data.result,'NO_ANSWER');
});
for(const name of ['appointments','visit-plans'])check(name+' person labels are authenticated and late labels cannot cross sessions',()=>{
  storage.clear();storage.set(config.storage.token,'child-a');const p=load(name);p.onLoad({member:'1',scene:'clinic-a'});p.onShow();
  reply({actorId:'3',tenantId:'1',role:'MEMBER',patientId:'11',today:'2026-11-30'});
  const current=requests.findLast(r=>r.url.endsWith('/api/member/me'));assert.ok(current);
  current.success({statusCode:200,data:{patientId:'11',name:'小林',proxy:true}});assert.equal(p.data.selectedPerson.name,'小林');
  p.onHide();storage.set(config.storage.token,'child-b');current.success({statusCode:200,data:{patientId:'11',name:'旧名字',proxy:true}});assert.equal(p.data.selectedPerson,null);
});
for(const name of ['appointments','visit-plans'])check(name+' mismatched person data expires the page instead of labeling another child',()=>{
  storage.clear();storage.set(config.storage.token,'child-a');const p=load(name);p.onLoad({member:'1',scene:'clinic-a'});p.onShow();
  reply({actorId:'3',tenantId:'1',role:'MEMBER',patientId:'11',today:'2026-11-30'});
  const me=requests.findLast(r=>r.url.endsWith('/api/member/me')),other=requests.at(-1);
  me.success({statusCode:200,data:{patientId:'12',name:'另一个孩子',proxy:true}});assert.equal(p.data.state,'expired');assert.equal(p.data.selectedPerson,null);
  other.success({statusCode:200,data:{items:[],weekly:[],configured:true,version:'1'}});assert.equal(p.data.state,'expired');
});
check('follow-up period and exact time are mutually exclusive and prevent 400 conflicts',()=>{
  const p=followup();p.quickDate(event({field:'dueDate',days:'1'}));
  p.choosePeriod({currentTarget:{dataset:{}},detail:{value:'2'}});assert.equal(p.data.form.duePeriod,'AFTERNOON');
  field(p,'dueTime','14:30');assert.equal(p.data.form.dueTime,'14:30');assert.equal(p.data.form.duePeriod,'ANY');assert.equal(p.data.periodIndex,0);
  p.choosePeriod({currentTarget:{dataset:{}},detail:{value:'1'}});assert.equal(p.data.form.duePeriod,'MORNING');assert.equal(p.data.form.dueTime,'');
  p.setData({mode:'result',task:{id:'21',patientId:'11',version:'1'}});p.record();p.pickResult(event({index:1}));
  const before=requests.length;p.submit();assert.equal(requests.length,before);assert.ok(p.data.errorMessage.includes('下次联系日期'));
  field(p,'nextDate','2026-12-08');p.choosePeriod({currentTarget:{dataset:{next:'1'}},detail:{value:'2'}});field(p,'nextTime','15:00');
  assert.equal(p.data.form.nextPeriod,'ANY');assert.equal(p.data.nextPeriodIndex,0);
  p.pickResult(event({index:2}));assert.equal(p.data.busy,true);reply({items:[]});reply({version:'1'});assert.equal(p.data.busy,false);
  const beforeBook=requests.length;p.submit();assert.equal(requests.length,beforeBook);assert.ok(p.data.errorMessage.includes('来诊日期'));
});
check('patient detail supports linking existing contacts without overriding primary and guards storage failure',()=>{
  const p=patient();p.loadDetail('11');reply({id:'11',name:'小林',contacts:[{id:'9',name:'林女士',phone:'13900009111',primary:true}]});
  p.startFamily();assert.equal(p.data.familyForm.primary,false);
  p.toggleFamilyContactLookup();p.onFamilyContactQuery({detail:{value:'林'}});p.findFamilyContacts();
  reply([{id:'10',name:'林先生',phone:'13900009112',linkedCount:'1'}]);
  p.chooseFamilyContact({detail:{value:'1'}});assert.equal(p.data.familyForm.contactId,'10');
  p.saveFamily();const body=requests.at(-1).data;assert.equal(body.contactId,'10');assert.equal(body.primary,false);
  const origRemove=wx.removeStorageSync;wx.removeStorageSync=()=>{throw new Error('disk');};
  try{reply([]);assert.equal(p.data.familyUnknown,true);}finally{wx.removeStorageSync=origRemove;}
  p.onHide();storage.set(config.storage.token,'clinic-other');p.onShow();reply({actorId:'2',tenantId:'2',role:'OWNER',tenantName:'乙诊所'});
  assert.equal(p.data.familyContactOptions.length,1);assert.equal(p.data.familyContactOptions[0].id,null);
});
check('grant form supports preset confirmation reasons',()=>{
  const p=patient();p.loadDetail('11');reply({id:'11',name:'小林',contacts:[{id:'9',name:'林女士',phone:'13900009111'}]});
  p.switchTab(event({tab:'access'}));reply({status:'UNASSOCIATED',statusText:'未关联',history:[]});reply([]);
  p.startGrant();p.pickGrantReason(event({reason:'诊所现场核实家长/家属'}));
  assert.equal(p.data.grantForm.reason,'诊所现场核实家长/家属');
});
check('workbench preserves selected area on return and falls back to exchange bell on briefing error',()=>{
  storage.clear();storage.set(config.storage.token,'ui-owner');const w=load('workbench');w.onShow();
  reply({kind:'TENANT',roleType:'OWNER',tenantName:'测试诊所'});
  const briefingCtx=requests.findLast(r=>r.url.endsWith('/api/clinic/briefing-context'));
  briefingCtx.success({statusCode:200,data:{allowBriefing:true,actorId:'1',tenantId:'1',role:'OWNER'}});
  const briefingReq=requests.findLast(r=>r.url.endsWith('/api/clinic/briefing'));
  briefingReq.success({statusCode:500,data:{message:'err'}});
  const bellReq=requests.findLast(r=>r.url.endsWith('/api/clinic/exchange-context'));assert.ok(bellReq);
  bellReq.success({statusCode:200,data:{openCount:'3'}});assert.equal(w.data.exchangeCount,'3');
  w.showArea(event({area:'more'}));w.onHide();w.onShow();assert.equal(w.data.area,'more');
  w.onHide();storage.set(config.storage.token,'ui-owner-2');w.onShow();assert.equal(w.data.area,'today');
});
check('member entry hides duplicate self button when self grant is already listed',()=>{
  storage.clear();storage.set(config.storage.token,'mem-tok');const m=load('member');m.onLoad({scene:'clinic-a'});m.onShow();
  const ctx=m._begin();m._loadSubjects(ctx);
  reply({items:[{grantId:'1',patientId:'11',version:'1',name:'林女士',type:'SELF'}]});
  assert.equal(m.data.hasSelfSubject,true);
  m.refreshSubjects();reply({items:[{grantId:'2',patientId:'12',version:'1',name:'小林',type:'PROXY'}]});
  assert.equal(m.data.hasSelfSubject,false);
});
console.log('PASS '+count+' UI/UX behavior scenarios');
