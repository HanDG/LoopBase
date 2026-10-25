const assert = require('node:assert/strict');
const config = require('../../miniapp/config.js');
const storage = new Map(), requests = [], modals = [], navigation = [];
let definition;
global.Page = p => definition = p;
global.getCurrentPages = () => [{}];
global.wx = {
  getStorageSync: k => storage.get(k) || '', setStorageSync: (k, v) => storage.set(k, structuredClone(v)), removeStorageSync: k => storage.delete(k),
  request: r => requests.push(r), showModal: r => modals.push(r), showToast() {}, pageScrollTo() {},
  navigateTo: r => navigation.push(r), redirectTo: r => navigation.push(r), reLaunch: r => navigation.push(r), navigateBack: r => navigation.push(r)
};
if (process.env.EXCHANGE_UNSAFE === '1') require('../../miniapp/utils/member-read.js').owns = () => true;
require('../../miniapp/pages/exchanges/exchanges.js');
const me = { name: '本人', roleType: 'MEMBER', patientId: 9007199254740992, verificationSource: 'FAKE' };
const summary = id => ({ balance: '100', activeRequest: null, scope: { role: 'MEMBER', patientId: id || '9007199254740992' } });
const owner = { kind: 'TENANT', roleType: 'OWNER', identityId: 9007199254740992, tenantId: 9007199254740992 };
const clinic = { scope: { role: 'OWNER', actorId: '9007199254740992', tenantId: '9007199254740993' }, openCount: '1' };
const r = { id: '9007199254740993', points: '60', pending: '60', redeemed: '0', state: 'OPEN', version: '1', history: { items: [], hasMore: false }, redemptions: { items: [], hasMore: false } };
const d = { id: '9007199254740994', actualPoints: '30', originalPoints: '50', version: '1', request: r, history: { items: [], hasMore: false }, patient: { id: '9007199254740992', name: '客户A' } };
function reply(body, status = 200, req = requests.at(-1)) { req.success({ statusCode: status, data: JSON.parse(JSON.stringify(body)) }); }
function create(options = {}) {
  const p = Object.assign({}, definition, { data: structuredClone(definition.data), setData(patch) {
    for (const [key, value] of Object.entries(patch)) { const parts = key.split('.');let target = this.data;for (const part of parts.slice(0, -1)) target = target[part] ||= {};target[parts.at(-1)] = value; }
  } });
  p.onLoad({ member: '1', scene: 'clinic-a', ...options });p.onShow();return p;
}
function reset() { storage.clear();storage.set(config.storage.token, 'same-token');requests.length = 0;modals.length = 0;navigation.length = 0; }
function ready(options = {}, currentSummary = summary()) {
  const p = create(options);reply(me);reply(currentSummary);
  if (options.requestId) reply(r);else if (options.redemptionId) reply(d);else if (!options.action) reply({ items: [], hasMore: false });
  return p;
}
function employeeReady(options = {}, record = d) {
  const p = create({ member: '0', patientId: '9007199254740992', kind: 'redemptions', ...options });reply(owner);reply(clinic);
  if (options.redemptionId) reply(record);
  else if (options.requestId) reply({ ...r, patient: { id: '9007199254740992', name: '客户A' } });
  reply({ ...clinic, patient: { id: '9007199254740992', name: '客户A' }, balance: '100', activeRequest: r });
  if (!options.action && !options.redemptionId && !options.requestId) reply({ items: [], hasMore: false });return p;
}
function field(p, key, value) { p.onField({ currentTarget: { dataset: { field: key } }, detail: { value } }); }
function confirm() { modals.at(-1).success({ confirm: true }); }
function prepare(kind) {
  let p;
  if (kind === 'apply') { p = ready({ action: 'apply' });field(p, 'points', '60');p.submit(); }
  if (kind === 'cancel') { p = ready({ requestId: r.id }, { ...summary(), activeRequest: r });p.cancelRequest(); }
  if (kind === 'redeem') { p = employeeReady({ action: 'redeem' });field(p, 'points', '30');p.submit(); }
  if (kind === 'correct') { p = employeeReady({ redemptionId: d.id });p.startCorrection();field(p, 'points', '20');field(p, 'reason', '内部第三人13900000000');p.submit(); }
  assert.equal(modals.length, 1);confirm();assert.equal(requests.at(-1).method, 'POST');return p;
}

reset();const apply = prepare('apply');const submitted = requests.at(-1), stored = structuredClone(apply._pending);
apply.submit();assert.equal(requests.at(-1), submitted);reply({}, 500);assert.equal(apply.data.unknown, true);
field(apply, 'points', '20');assert.equal(apply.data.form.points, '60');apply.reconcile();assert.deepEqual(requests.at(-1).data, submitted.data);
reply(r);assert.equal(storage.has(stored.scope), false);assert.equal(requests.at(-1).method, 'GET');reply(me);reply({ ...summary(), activeRequest: r });reply({}, 500);
assert.equal(apply.data.state, 'error');const count = requests.filter(x => x.method === 'POST').length;apply.reload();assert.equal(requests.filter(x => x.method === 'POST').length, count);
console.log('PASS unknown result reuses the same operation and payload; confirmed POST followed by failed GET retries only GET.');

for (const kind of ['apply', 'cancel', 'redeem', 'correct']) {
  reset();const p = prepare(kind), original = structuredClone(requests.at(-1).data);reply({}, 500);
  assert.equal(p.data.view, 'form');assert.equal(p.data.formKind, kind);
  const restored = create({ member: ['apply', 'cancel'].includes(kind) ? '1' : '0' });
  reply(['apply', 'cancel'].includes(kind) ? me : owner);reply(['apply', 'cancel'].includes(kind) ? summary() : clinic);
  if (kind === 'cancel') reply(r);
  if (kind === 'correct') reply(d);
  if (kind === 'redeem' || kind === 'correct') reply({ balance: '100', activeRequest: r, patient: { id: '9007199254740992', name: '客户A' } });
  assert.equal(restored.data.unknown, true);assert.equal(restored.data.formKind, kind);
  assert.deepEqual(restored._pending.body, original);assert.equal(requests.filter(x => x.method === 'POST').length, 1);
  restored.reconcile();assert.deepEqual(requests.at(-1).data, original);
  const remove = wx.removeStorageSync;wx.removeStorageSync = () => { throw Error('disk clear'); };
  reply(kind === 'apply' || kind === 'cancel' ? r : d);wx.removeStorageSync = remove;
  assert.equal(restored.data.unknown, true);assert.equal(restored.data.view, 'form');assert.equal(restored.data.formKind, kind);
  assert.deepEqual(restored._pending.body, original);assert.match(restored.data.errorMessage, /已保存/);
  restored.reconcile();assert.deepEqual(requests.at(-1).data, original);
  reply(kind === 'apply' || kind === 'cancel' ? r : d);assert.equal(restored._pending, null);assert.equal(requests.at(-1).method, 'GET');
}
console.log('PASS all four forms restore original minimal pending after verified scope, never auto-POST; successful write/local-clear failure reconciles the same operation.');

reset();const cancel = ready({ action: 'apply' });field(cancel, 'points', '10');cancel.submit();modals.at(-1).success({ confirm: false });
assert.equal(requests.filter(x => x.method === 'POST').length, 0);assert.equal(cancel.data.form.points, '10');
for (const value of ['0', '-1', '1.1', '1e2', '101', '9223372036854775808']) { field(cancel, 'points', value);cancel.submit();assert.equal(requests.filter(x => x.method === 'POST').length, 0); }
console.log('PASS validation, duplicate clicks and cancelled confirmation do not save or lose typed input.');

for (const kind of ['apply', 'cancel', 'redeem', 'correct']) for (const boundary of ['refresh', 'hide', 'unload', 'logout', 'entry']) for (const status of [200, 401, 500, 0]) {
  reset();const p = prepare(kind), old = requests.at(-1);
  if (boundary === 'refresh') p.reload();else if (boundary === 'hide') { p.onHide();p.onShow(); }else if (boundary === 'unload') p.onUnload();else if (boundary === 'logout') p.logout();else p.goEntry();
  storage.set(config.storage.token, 'same-token');const before = structuredClone(p.data), n = requests.length, nav = navigation.length, persisted = JSON.stringify([...storage]);
  if (status) reply(kind === 'apply' || kind === 'cancel' ? r : d, status, old);else old.fail({ errMsg: 'lost' });
  assert.deepEqual(p.data, before, kind + '/' + boundary + '/' + status);assert.equal(requests.length, n);assert.equal(navigation.length, nav);assert.equal(JSON.stringify([...storage]), persisted);
}
console.log('PASS 80 same-token POST boundaries: apply/cancel/redeem/correct x refresh/hide/unload/logout/entry x success/401/500/network.');

for (const stage of ['me', 'scope', 'list', 'request', 'redemption']) for (const boundary of ['refresh', 'hide', 'unload', 'logout', 'entry']) for (const status of [200, 401, 500, 0]) {
  reset();const p = create(stage === 'request' ? { requestId: r.id } : stage === 'redemption' ? { redemptionId: d.id } : {});
  if (stage !== 'me') reply(me);if (!['me', 'scope'].includes(stage)) reply(summary());const old = requests.at(-1);
  if (boundary === 'refresh') p.reload();else if (boundary === 'hide') { p.onHide();p.onShow(); }else if (boundary === 'unload') p.onUnload();else if (boundary === 'logout') p.logout();else p.goEntry();
  storage.set(config.storage.token, 'same-token');const before = structuredClone(p.data), n = requests.length, nav = navigation.length;
  if (status) reply(stage === 'me' ? me : stage === 'scope' ? summary() : stage === 'request' ? r : stage === 'redemption' ? d : { items: [], hasMore: false }, status, old);else old.fail({ errMsg: 'network' });
  assert.deepEqual(p.data, before, stage + '/' + boundary + '/' + status);assert.equal(requests.length, n);assert.equal(navigation.length, nav);assert.equal(storage.get(config.storage.token), 'same-token');
}
console.log('PASS 100 same-token GET boundaries across me/scope/list/request/redemption; old 401 never clears the new flow.');

reset();const modal = ready({ action: 'apply' });field(modal, 'points', '60');modal.submit();const oldModal = modals.at(-1);modal.onHide();modal.onShow();oldModal.success({ confirm: true });
assert.equal(requests.filter(x => x.method === 'POST').length, 0);assert.equal([...storage.keys()].filter(x => x.startsWith('loopbase_exchange_')).length, 0);

reset();const first = prepare('apply');reply({}, 500);const keyA = first._scope;
const second = ready({ action: 'apply' }, summary('9007199254740993'));assert.notEqual(first._scope, second._scope);assert.equal(second._pending, null);assert.equal(second.data.unknown, false);assert.ok(storage.has(keyA));
const invalidScope = create();reply(me);reply({ ...summary(), scope: { role: 'MEMBER', patientId: 9007199254740992 } });assert.equal(invalidScope.data.state, 'error');assert.equal(invalidScope._scope, '');
console.log('PASS legacy me numeric collision cannot choose pending: current exact server scope is required, invalid scope fails closed.');

reset();const exact = employeeReady({ redemptionId: d.id });exact.setData({ balance: '9223372036854775807', detail: { ...d, actualPoints: '1' } });exact.startCorrection();field(exact, 'points', '2');assert.equal(exact.data.preview, '9223372036854775806');
exact.onHide();exact.startCorrection();assert.equal(exact.data.detail, null);assert.equal(exact.data.canWrite, false);
reset();const storageFail = ready({ action: 'apply' });field(storageFail, 'points', '20');storageFail.submit();const save = wx.setStorageSync;wx.setStorageSync = () => { throw Error('disk'); };confirm();wx.setStorageSync = save;
assert.equal(requests.filter(x => x.method === 'POST').length, 0);
console.log('PASS correction uses net exact difference without interim overflow; hidden views and failed local operation persistence cannot write.');

reset();const conflict = employeeReady({ action: 'redeem' });field(conflict, 'points', '10');conflict.submit();confirm();reply({ message: '申请已变化' }, 409);
assert.equal(conflict.data.form.points, '10');conflict.refreshForm();reply(owner);reply(clinic);reply({ ...clinic, balance: '100', patient: { id: '9007199254740992', name: '客户A' }, activeRequest: { ...r, id: '9007199254740995' } });
assert.equal(conflict.data.form.points, '10');assert.equal(conflict.data.associationChanged, true);let writes = requests.filter(x => x.method === 'POST').length;conflict.submit();assert.equal(requests.filter(x => x.method === 'POST').length, writes);
conflict.toggleLink();assert.equal(conflict.data.associationChanged, false);assert.equal(conflict.data.linked, true);
reset();const paging = ready();const arow = { ...r, id: '61' }, brow = { ...r, id: '11' };
paging.reload();reply(me);reply(summary());reply({ items: [arow], hasMore: true, nextBeforeId: '61' });paging.more();const pendingPage = requests.at(-1);paging.more();assert.equal(requests.at(-1), pendingPage);
reply({ items: [brow], hasMore: false, nextBeforeId: null });paging.onPageScroll({ scrollTop: 310 });paging.onHide();paging.onShow();reply(me);reply(summary());reply({ items: [arow], hasMore: true, nextBeforeId: '61' });
assert.match(requests.at(-1).url, /beforeId=61$/);reply({ items: [brow], hasMore: false });assert.deepEqual(paging.data.items.map(x => x.id), ['61', '11']);
console.log('PASS version/context conflict preserves input and requires explicit new association; returning restores loaded pages and cursor without repeated clicks.');

for (const member of [true, false]) {
  reset();const p = member ? ready({ requestId: r.id }) : employeeReady({ requestId: r.id });p.back();
  assert.equal(navigation.at(-1).url, member ? '/pages/member-home/member-home?scene=clinic-a' : '/pages/workbench/workbench');
  reset();const stacked = member ? ready({ requestId: r.id }) : employeeReady({ requestId: r.id });
  const back = wx.navigateBack;wx.navigateBack = options => navigation.push({ ...options, back: true });global.getCurrentPages = () => [{}, {}];
  stacked.back();assert.equal(navigation.at(-1).back, true);wx.navigateBack = back;global.getCurrentPages = () => [{}];
}
console.log('PASS empty-stack back uses the role home; both roles with a source page still navigate back normally.');

require('../../miniapp/pages/workbench/workbench.js');const workbench = Object.assign({}, definition, { data: structuredClone(definition.data), setData(patch) { Object.assign(this.data, patch); } });
reset();workbench.onShow();reply({ kind: 'TENANT', roleType: 'OWNER', tenantName: '甲' });const bell = requests.findLast(r => r.url.endsWith('/exchange-context'));assert.ok(bell);
workbench.onHide();workbench.onShow();const oldView = structuredClone(workbench.data);reply({ openCount: '999' }, 200, bell);assert.deepEqual(workbench.data, oldView);reply({}, 401, bell);assert.equal(storage.get(config.storage.token), 'same-token');
reply({ kind: 'TENANT', roleType: 'OWNER', tenantName: '甲' });reply({ openCount: '1' }, 200, requests.findLast(r => r.url.endsWith('/exchange-context')));assert.equal(workbench.data.exchangeCount, '1');
workbench.openExchanges();assert.ok(navigation.at(-1).url.includes('/pages/exchanges/exchanges'));
console.log('PASS real workbench bell reads one request count, has an actual entry, and stale count/401 cannot repaint or clear a new session.');
