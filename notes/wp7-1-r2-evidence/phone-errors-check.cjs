const assert = require('node:assert/strict');
const requests = [], logins = [], storage = new Map();
let page;
global.Page = p => page = p;
global.wx = { getStorageSync: k => storage.get(k) || '', setStorageSync: (k,v) => storage.set(k,v),
  removeStorageSync: k => storage.delete(k), login: x => logins.push(x), request: x => requests.push(x),
  showToast() {}, reLaunch() {} };
require('../../miniapp/pages/member/member.js');
for (const errno of [1400001,112,103,104]) {
  const p = Object.assign({},page,{data: structuredClone(page.data),setData(v){Object.assign(this.data,v);}});
  p.onLoad({scene:'clinic-a'});p.onShow();
  const event={currentTarget:{dataset:{phoneAttempt:p.data.phoneAttempt}},detail:{errno,errMsg:'getPhoneNumber:fail'}};
  p.beginPhoneAuthorization(event);
  const beforeLogin=logins.length,beforeRequest=requests.length;
  p.authorizePhone(event);p.authorizePhone(event);
  assert.equal(logins.length,beforeLogin);assert.equal(requests.length,beforeRequest);
  assert.equal(p.data.state,'entry');assert.match(p.data.errorMessage,/未授权手机号/);
}
console.log('PASS simulated quota/privacy denial codes: no login, backend request, repeat callback or manual phone fallback; real SDK behavior not tested.');
