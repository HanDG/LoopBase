const assert = require('node:assert/strict');
const path='/mnt/d/Project/LoopBase/miniapp/';
const config=require(path+'config.js');
const calls=[],requests=[],storage=new Map([[config.storage.token,'same-source']]);
let def;
global.Page=p=>def=p;
global.wx={getStorageSync:k=>storage.get(k)||'',setStorageSync:(k,v)=>storage.set(k,v),removeStorageSync:k=>storage.delete(k),login:r=>calls.push(r),request:r=>requests.push(r),showToast(){},reLaunch(){}};
require(path+'pages/member/member.js');
const p=Object.assign({},def,{data:structuredClone(def.data),setData(v){Object.assign(this.data,v);}});
p.onLoad({scene:'clinic-a'});p.onShow();
p.beginPhoneAuthorization();
const firstAttempt=p._phoneFlow.attempt;
p.cancel();
p.beginPhoneAuthorization();
const secondAttempt=p._phoneFlow.attempt;
assert.notEqual(firstAttempt,secondAttempt);
// The earlier getPhoneNumber event arrives after the new button tap. Storage and scene are unchanged.
p.authorizePhone({detail:{code:'old-attempt-phone-code'}});
console.log(JSON.stringify({differentAttempts:firstAttempt!==secondAttempt,loginRequestsFromStaleEvent:calls.length,newPhoneFlowConsumed:p._phoneFlow===null,state:p.data.state}));
if(calls.length) {
 calls[0].success({code:'second-attempt-login-code'});
 console.log(JSON.stringify({authorizationRequests:requests.length,submittedUnderNewAttempt:requests[0].data.operationId===secondAttempt,oldPhoneMaterialUsed:requests[0].data.phoneAuthorizationCode==='old-attempt-phone-code'}));
}
assert.equal(calls.length,0,'Old phone-number callback must not start a login in a new attempt');
