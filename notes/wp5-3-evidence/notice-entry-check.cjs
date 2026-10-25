const assert = require('node:assert/strict');
const fs = require('node:fs');
const config = require('../../miniapp/config.js');
const fixture = JSON.parse(fs.readFileSync(__dirname + '/id-http.json', 'utf8'));
const storage = new Map(), requests = [], logins = [], navigation = [];
let definition;
global.Page = p => definition = p;
global.wx = { getStorageSync: k => storage.get(k) || '', setStorageSync: (k, v) => storage.set(k, v), removeStorageSync: k => storage.delete(k),
  request: r => requests.push(r), login: r => logins.push(r), showToast() {}, reLaunch: r => navigation.push(r), redirectTo: r => navigation.push(r), navigateTo: r => navigation.push(r) };
const make = () => Object.assign({}, definition, { data: structuredClone(definition.data), setData(value) { Object.assign(this.data, value); } });
const reply = (body, status = 200, r = requests.at(-1)) => r.success({ statusCode: status, data: JSON.parse(JSON.stringify(body)) });
const reset = () => { storage.clear();requests.length = 0;logins.length = 0;navigation.length = 0; };
const noticeId = '9007199254740993';
require('../../miniapp/pages/index/index.js');const index = definition;
reset();let p = make();p.onLoad({ noticeId });p.onShow();logins.at(-1).success({ code: 'new-code' });reply({ token: 'platform', kind: 'PLATFORM' });
assert.match(navigation.at(-1).url, /tenants\?noticeId=9007199254740993$/);
require('../../miniapp/pages/tenants/tenants.js');const tenants = definition;
for (const multiple of [false, true]) {
  reset();storage.set(config.storage.token, 'platform');definition = tenants;p = make();p.onLoad({ noticeId });p.onShow();reply({ kind: 'PLATFORM' });
  const roles = fixture.roles.filter(r => multiple || r.tenantId === fixture.issued.tenantId);
  reply(roles);
  if (multiple) p.selectTenant({ currentTarget: { dataset: { tenantId: fixture.issued.tenantId } } });
  assert.equal(requests.at(-1).data.tenantId, '9007199254740993');assert.equal(typeof requests.at(-1).data.tenantId, 'string');
  reply({ ...fixture.issued, token: 'tenant' });assert.match(navigation.at(-1).url, /notices\/notices\?member=0&id=9007199254740993$/);
}
for (const action of ['onHide', 'onUnload', 'loadTenants']) {
  reset();storage.set(config.storage.token, 'platform');definition = tenants;p = make();p.onLoad({ noticeId });p.onShow();reply({ kind: 'PLATFORM' });reply(fixture.roles);
  p.selectTenant({ currentTarget: { dataset: { tenantId: fixture.issued.tenantId } } });const old = requests.at(-1);p[action]();storage.set(config.storage.token, 'platform');const before = JSON.stringify(p.data), count = navigation.length;
  reply({ ...fixture.issued, token: 'old' }, 200, old);assert.equal(storage.get(config.storage.token), 'platform');assert.equal(JSON.stringify(p.data), before);assert.equal(navigation.length, count);
}
console.log('PASS actual HTTP unsafe tenant JSON -> unauthenticated owner notice link -> one automatic/multiple explicit selection -> string POST/response -> bounded notice return.');
reset();definition = index;p = make();p.onLoad({ noticeId });p.onShow();const oldLogin = logins.at(-1);p.onHide();oldLogin.success({ code: 'late' });assert.equal(requests.length, 0);
reset();definition = index;p = make();p.onLoad({ noticeId: 'https://evil.example/token' });p.onShow();logins.at(-1).success({ code: 'new' });reply({ token: 'platform', kind: 'PLATFORM' });assert.equal(navigation.at(-1).url, '/pages/tenants/tenants');
require('../../miniapp/pages/member/member.js');const member = definition;
reset();storage.set(config.storage.token, 'member');p = make();p.onLoad({ noticeId, scene: 'clinic-a' });p.onShow();let ctx = p._begin();p._readMe(ctx);reply({ name: '本人' });assert.match(navigation.at(-1).url, /notices\/notices\?member=1&id=9007199254740993&scene=clinic-a/);
reset();storage.set(config.storage.token, 'member');p = make();p.onLoad({ noticeId, scene: 'clinic-a' });p.onShow();ctx = p._begin();p._readMe(ctx);const oldRead = requests.at(-1);p.cancel();reply({ name: 'old' }, 200, oldRead);assert.equal(navigation.length, 0);assert.equal(p._noticeId, '');
console.log('PASS MEMBER authorized completion returns only to an allowlisted notice; cancelled/hidden login response cannot restore old intent; arbitrary URLs rejected.');
require('../../miniapp/pages/points/points.js');definition = definition;
reset();storage.set(config.storage.token, 'owner');p = make();p.onLoad({ noticeId, entryId: '9007199254740993', patientId: '9007199254740992' });p.onShow();assert.match(requests.at(-1).url, /notice-context$/);
reply(fixture.scope);assert.equal(p._scope, 'loopbase_point_pending_' + fixture.scope.actorId + '_' + fixture.scope.tenantId);
console.log('PASS owner notice -> existing Point page uses canonical protected scope before touching any pending storage.');
