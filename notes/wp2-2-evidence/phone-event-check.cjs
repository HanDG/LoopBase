const assert = require('node:assert/strict');
const config = require('../../miniapp/config.js');
const requests = [], logins = [], storage = new Map();
let definition;
global.Page = p => definition = p;
global.wx = { getStorageSync: k => storage.get(k) || '', setStorageSync: (k, v) => storage.set(k, v),
  removeStorageSync: k => storage.delete(k), login: r => logins.push(r), request: r => requests.push(r), showToast() {}, reLaunch() {} };
require('../../miniapp/pages/member/member.js');
const event = (p, detail = {}) => ({ currentTarget: { dataset: { phoneAttempt: p.data.phoneAttempt } }, detail });
for (const boundary of ['cancel', 'hide', 'scene', 'identity', 'restart', 'denial']) for (const consent of [true, false]) {
  const p = Object.assign({}, definition, { data: structuredClone(definition.data), setData(v) { Object.assign(this.data, v); } });
  p.onLoad({ scene: 'clinic-a' }); p.onShow(); storage.set(config.storage.token, 'same-source');
  const oldEvent = event(p, consent ? { code: 'old-phone' } : { errMsg: 'getPhoneNumber:fail user deny' });
  p.beginPhoneAuthorization(oldEvent);
  if (boundary === 'hide') { p.onHide(); p.onShow(); }
  else if (boundary === 'scene') { p.changeScene('clinic-b'); p.changeScene('clinic-a'); }
  else if (boundary === 'identity') p.onFixture({ detail: { value: 0 } });
  else if (boundary === 'denial') p.authorizePhone({ ...oldEvent, detail: { errMsg: 'getPhoneNumber:fail user deny' } });
  else p.cancel();
  const freshEvent = event(p, { code: 'fresh-phone' }); p.beginPhoneAuthorization(freshEvent);
  const active = p._phoneFlow, before = structuredClone(p.data), loginCount = logins.length, requestCount = requests.length;
  p.authorizePhone(oldEvent);
  assert.equal(logins.length, loginCount, boundary + ': old consent must not start wx.login');
  assert.equal(requests.length, requestCount, boundary + ': old event must not submit materials');
  assert.equal(p._phoneFlow, active, boundary + ': old event must not consume the new phone flow');
  assert.deepEqual(p.data, before, boundary + ': old denial must not repaint the new flow');
  assert.equal(storage.get(config.storage.token), 'same-source');
  p.authorizePhone(freshEvent); p.authorizePhone(freshEvent);
  assert.equal(logins.length, loginCount + 1, 'fresh event works exactly once');
  logins.at(-1).success({ code: 'fresh-login' });
  assert.equal(requests.length, requestCount + 1);
  assert.equal(requests.at(-1).data.operationId, active.attempt);
  assert.equal(requests.at(-1).data.phoneAuthorizationCode, 'fresh-phone');
}
const wxml = require('node:fs').readFileSync(require('node:path').join(__dirname, '../../miniapp/pages/member/member.wxml'), 'utf8');
assert.match(wxml, /wx:for="\{\{phoneButtons\}\}" wx:key="attempt" data-phone-attempt="\{\{item.attempt\}\}"/);
console.log('PASS: 12 same-token/same-scene restarts reject stale consent and denial; keyed fresh callback works once.');
