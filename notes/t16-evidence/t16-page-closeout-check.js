// Run: node notes/t16-evidence/t16-page-closeout-check.js
// Real request wrapper; mocked wx transport/lifecycle, no live database changes.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const store = {};
const requests = [], launches = [], dialogs = [];
let definition, loginCalls = 0, failures = 0, checks = 0;
global.Page = value => { definition = value; };
global.wx = {
  getStorageSync: key => store[key] || '',
  setStorageSync: (key, value) => { store[key] = value; },
  removeStorageSync: key => { delete store[key]; },
  request: options => requests.push(options),
  reLaunch: options => launches.push(options.url),
  showModal: options => dialogs.push(options),
  login: () => { loginCalls++; },
  showToast: () => {}
};
const config = require('../../miniapp/config.js');
function load(name) {
  require(`../../miniapp/pages/${name}/${name}.js`);
  return definition;
}
const profile = load('profile'), staff = load('staff'), index = load('index');
function page(def) {
  const result = { ...def, data: JSON.parse(JSON.stringify(def.data)) };
  result.setData = patch => Object.assign(result.data, patch);
  return result;
}
function reply(i, statusCode, data = {}) { requests[i].success({ statusCode, data }); }
function check(name, run) {
  requests.length = launches.length = dialogs.length = loginCalls = 0;
  for (const key of Object.keys(store)) delete store[key];
  store[config.storage.token] = 'tenant-A';
  checks++;
  try { run(); console.log('PASS', name); }
  catch (error) { failures++; console.error('FAIL', name, error.message); }
}
function ownerPage() {
  const p = page(staff);
  p.onShow();
  reply(0, 200, { kind: 'TENANT', roleType: 'OWNER' });
  reply(1, 200, { staff: [
    { roleId: 46, phone: '13800009001', roleType: 'OWNER' },
    { roleId: 47, phone: '13800009002', roleType: 'FRONTDESK' }
  ], pendingInvitations: [] });
  return p;
}
const revokeEvent = id => ({ currentTarget: { dataset: { roleId: id } } });

check('WXML exposes logout and FRONTDESK revoke with roleId', () => {
  const read = name => fs.readFileSync(path.join(__dirname, '../../miniapp/pages', name, name + '.wxml'), 'utf8');
  assert.match(read('profile'), /bindtap="logout"/);
  assert.match(read('staff'), /wx:if="\{\{item.roleType === 'FRONTDESK'\}\}"[\s\S]*?data-role-id="\{\{item.roleId\}\}"[\s\S]*?bindtap="revokeFrontdesk"/);
  assert.match(read('index'), /state === 'signed-out'/);
});
for (const status of [200, 401]) check(`logout ${status} clears token and lands signed out`, () => {
  const p = page(profile); p.onShow(); reply(0, 200, { phoneTail: '9001' });
  p.logout(); p.logout();
  assert.equal(requests.length, 2, 'no duplicate logout');
  assert.ok(requests[1].url.endsWith('/api/session/logout'));
  assert.equal(requests[1].method, 'POST');
  reply(1, status);
  assert.equal(store[config.storage.token], undefined);
  assert.deepEqual(launches, ['/pages/index/index?loggedOut=1']);
});
check('signed-out landing waits for deliberate login', () => {
  const p = page(index); p.onLoad({ loggedOut: '1' }); p.onShow(); p.onShow();
  assert.equal(p.data.state, 'signed-out'); assert.equal(loginCalls, 0);
  p.retry(); assert.equal(loginCalls, 1);
});
check('logout transport failure retains session and allows retry', () => {
  const p = page(profile); p.onShow(); reply(0, 200);
  p.logout(); requests[1].fail({ errMsg: 'offline' });
  assert.equal(p.data.loggingOut, false); assert.ok(p.data.errorMessage);
  assert.equal(store[config.storage.token], 'tenant-A'); assert.equal(launches.length, 0);
  p.logout(); assert.equal(requests.length, 3);
});
check('logout invalidates in-flight profile/change callbacks before their 401 cleanup', () => {
  const p = page(profile); p.onShow();
  p.submitChangePhone({ detail: { value: { newPhone: '13800009003' } } });
  p.logout();
  reply(0, 401); reply(1, 200);
  assert.equal(store[config.storage.token], 'tenant-A'); assert.equal(launches.length, 0);
  assert.equal(requests.length, 3); assert.equal(p.data.successMessage, '');
  reply(2, 200); assert.equal(launches.length, 1);
});
for (const status of [200, 401]) for (const token of ['tenant-A', 'tenant-B']) {
  check(`late logout ${status} cannot affect resumed flow with ${token}`, () => {
    const p = page(profile); p.onShow(); reply(0, 200); p.logout();
    p.onHide(); store[config.storage.token] = token; p.onShow(); reply(2, 200, { phoneTail: '9002' });
    reply(1, status);
    assert.equal(store[config.storage.token], token); assert.equal(launches.length, 0);
    assert.equal(p.data.phoneTail, '9002'); assert.equal(p.data.loggingOut, false);
  });
}
check('revoke only current FRONTDESK; cancel and duplicate clicks do not POST', () => {
  const p = ownerPage(); p.revokeFrontdesk(revokeEvent(46)); p.revokeFrontdesk(revokeEvent(999));
  assert.equal(dialogs.length, 0);
  p.revokeFrontdesk(revokeEvent(47)); p.revokeFrontdesk(revokeEvent(47));
  p.submitInvite({ detail: { value: { phone: '13800009003' } } });
  assert.equal(dialogs.length, 1); assert.equal(requests.length, 2);
  assert.match(dialogs[0].content, /13800009002/);
  dialogs[0].success({ confirm: false });
  assert.equal(p.data.submitting, false); assert.equal(requests.length, 2);
});
check('confirmed revoke POSTs roleId then reloads authoritative staff', () => {
  const p = ownerPage(); p.revokeFrontdesk(revokeEvent(47)); dialogs[0].success({ confirm: true });
  assert.ok(requests[2].url.endsWith('/api/tenant/staff/revoke'));
  assert.equal(requests[2].method, 'POST'); assert.deepEqual(requests[2].data, { roleId: 47 });
  reply(2, 200); reply(3, 200, { kind: 'TENANT', roleType: 'OWNER' });
  reply(4, 200, { staff: [{ roleId: 46, roleType: 'OWNER' }], pendingInvitations: [] });
  assert.equal(p.data.staff.length, 1); assert.equal(p.data.successMessage, '已撤销牙医权限');
});
check('hidden-page confirmation cannot submit revoke', () => {
  const p = ownerPage(); p.revokeFrontdesk(revokeEvent(47)); p.onHide();
  dialogs[0].success({ confirm: true }); assert.equal(requests.length, 2);
});
check('confirmation after identity switch cannot submit revoke', () => {
  const p = ownerPage(); p.revokeFrontdesk(revokeEvent(47)); store[config.storage.token] = 'tenant-B';
  dialogs[0].success({ confirm: true }); assert.equal(requests.length, 2);
});
for (const status of [200, 401]) check(`late revoke ${status} leaves resumed same-token flow untouched`, () => {
  const p = ownerPage(); p.revokeFrontdesk(revokeEvent(47)); dialogs[0].success({ confirm: true });
  p.onHide(); p.onShow(); reply(3, 200, { kind: 'TENANT', roleType: 'OWNER' });
  reply(4, 200, { staff: [], pendingInvitations: [] }); reply(2, status);
  assert.equal(store[config.storage.token], 'tenant-A'); assert.equal(requests.length, 5);
  assert.equal(launches.length, 0); assert.equal(p.data.successMessage, '');
});
check('revoke rejection shows error; current 401 returns to login', () => {
  const p = ownerPage(); p.revokeFrontdesk(revokeEvent(47)); dialogs[0].success({ confirm: true });
  reply(2, 403, { message: '仅老板可撤权' });
  assert.equal(p.data.errorMessage, '仅老板可撤权'); assert.equal(p.data.submitting, false);
  p.revokeFrontdesk(revokeEvent(47)); dialogs[1].success({ confirm: true }); reply(3, 401);
  assert.equal(store[config.storage.token], undefined); assert.deepEqual(launches, ['/pages/index/index']);
});
check('confirmation failure allows another operation', () => {
  const p = ownerPage(); p.revokeFrontdesk(revokeEvent(47)); dialogs[0].fail({ errMsg: 'failed' });
  assert.equal(p.data.submitting, false); assert.ok(p.data.errorMessage);
});
console.log(`PAGE_CLOSEOUT: checks=${checks}, failures=${failures}`);
process.exitCode = failures ? 1 : 0;
