const assert = require('node:assert/strict');
const fs = require('node:fs');
const root = '/mnt/d/Project/LoopBase/';
const config = require(root + 'miniapp/config.js');
let definition;
const storage = new Map(), requests = [], modals = [], navigation = [];
global.Page = p => definition = p;
global.getCurrentPages = () => [{}];
global.wx = {getStorageSync:k=>storage.get(k)||'',setStorageSync:(k,v)=>storage.set(k,structuredClone(v)),removeStorageSync:k=>storage.delete(k),request:r=>requests.push(r),showModal:r=>modals.push(r),showToast(){},pageScrollTo(){},navigateTo:r=>navigation.push(r),redirectTo:r=>navigation.push(r),reLaunch:r=>navigation.push(r),navigateBack:r=>navigation.push(r)};
require(root + 'miniapp/pages/exchanges/exchanges.js');
function make(member) {
  storage.clear();storage.set(config.storage.token,'current-token');requests.length=modals.length=navigation.length=0;
  const p=Object.assign({},definition,{data:structuredClone(definition.data),setData(v){Object.assign(this.data,v);}});
  p.onLoad({member:member?'1':'0',requestId:'10'});p.onShow();
  reply({roleType:member?'MEMBER':'OWNER'});
  reply({scope:member?{role:'MEMBER',patientId:'1'}:{role:'OWNER',actorId:'2',tenantId:'3'},balance:'100',activeRequest:{id:'10'}});
  reply({id:'10',state:'OPEN',version:'1',patient:member?undefined:{id:'1',name:'A'},history:{items:[],hasMore:false},redemptions:{items:[],hasMore:false}});
  if(!member)reply({patient:{id:'1',name:'A'},balance:'100',activeRequest:{id:'10'}});
  return p;
}
function reply(data,statusCode=200){requests.at(-1).success({statusCode,data});}
const template=fs.readFileSync(root+'miniapp/pages/exchanges/exchanges.wxml','utf8');
function visible(label,data) {
  const stack=[];
  for(const match of template.matchAll(/<\/?([a-zA-Z][\w-]*)(?:\s[^<>]*?)?\s*\/?>/g)) {
    const tag=match[0];
    if(tag.startsWith('</')){stack.pop();continue;}
    const condition=tag.match(/wx:if="{{(.*?)}}"/);
    const enabled=(!stack.length || stack.at(-1)) && (!condition || !!Function('data','with(data){return ('+condition[1]+');}')(data));
    if(tag.includes('aria-label="'+label+'"'))return enabled;
    if(!tag.endsWith('/>'))stack.push(enabled);
  }
  return false;
}
let failures=0;
for(const member of [true,false])for(const failure of ['500','network','clear']){
  const p=make(member);p.cancelRequest();modals.at(-1).success({confirm:true});
  const original=structuredClone(requests.at(-1).data);const remove=wx.removeStorageSync;
  if(failure==='500')reply({},500);
  else if(failure==='network')requests.at(-1).fail({errMsg:'lost'});
  else {wx.removeStorageSync=()=>{throw Error('local clear failed');};reply({id:'10'});wx.removeStorageSync=remove;}
  assert.equal(p.data.unknown,true);assert.deepEqual(p._pending.body,original);
  try {assert.equal(visible('核对本次保存',p.data),true,'unknown cancellation must expose an actual WXML reconciliation control');}
  catch(e){failures++;console.log('EXPECTED FAIL '+(member?'MEMBER':'OWNER')+' cancel/'+failure+': view='+p.data.view+', formKind='+p.data.formKind+', unknown='+p.data.unknown);}
}
for(const member of [true,false]){
  const p=make(member);p.back();const expected=member?'/pages/member-home/member-home':'/pages/workbench/workbench';
  try {assert.equal(navigation.at(-1).url,expected);console.log('PASS MEMBER empty-stack back');}
  catch(e){failures++;console.log('EXPECTED FAIL OWNER empty-stack back: '+navigation.at(-1).url+'; expected '+expected);}
}
console.log('Independent probes: '+failures+' failed checks; MEMBER return positive passes; original pending payloads unchanged.');
process.exitCode=failures?1:0;
