const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const config = require('../../miniapp/config.js');
const storage = new Map(), requests = [], modals = [], navigation = [];
let definition, clearFails = false, stack = [{}];
global.Page = p => definition = p;
global.getCurrentPages = () => stack;
global.wx = {
  getStorageSync: k => storage.get(k) || '', setStorageSync: (k, v) => storage.set(k, structuredClone(v)),
  removeStorageSync: k => { if (clearFails && k.startsWith('notice-pending:')) throw Error('local write failure');storage.delete(k); },
  request: r => requests.push(r), showModal: r => modals.push(r), showToast() {}, pageScrollTo() {},
  navigateTo: r => navigation.push(r), redirectTo: r => navigation.push(r), reLaunch: r => navigation.push(r), navigateBack: r => navigation.push(r)
};
if (process.env.NOTICE_UNSAFE === '1') require('../../miniapp/utils/member-read.js').owns = () => true;
require('../../miniapp/pages/notices/notices.js');
const scope = { role: 'OWNER', actorId: '9007199254740992', tenantId: '9007199254740993' };
const row = { id: '9007199254740993', content: { title: 'Point补加', delta: '100', balance: '100' }, recordedAt: '2026-10-25T08:00:00',
  latestTarget: { type: 'ENTRY', id: '9007199254740993', patientId: '9007199254740992' }, state: 'UNKNOWN', version: '5', needsContact: true, attempts: [], actions: [], simulated: true };
function reply(body, status = 200, req = requests.at(-1)) { req.success({ statusCode: status, data: structuredClone(body) }); }
function reset() { storage.clear();storage.set(config.storage.token, 'same-token');requests.length = 0;modals.length = 0;navigation.length = 0;clearFails = false;stack = [{}]; }
function create(options = {}) {
  const p = Object.assign({}, definition, { data: structuredClone(definition.data), setData(patch) { Object.assign(this.data, patch); } });
  p.onLoad({ member: '0', id: row.id, scene: 'clinic-a', ...options });p.onShow();return p;
}
function ready(options = {}) { const p = create(options);reply(options.member === '1' ? { name: '本人' } : scope);reply(options.id === '' ? { items: [row], hasMore: false, simulated: true } : row);return p; }
function prepare(action) { const p = ready();p.form({ currentTarget: { dataset: { action } } });p.onNote({ detail: { value: '已核实未收到' } });p.submit();modals.at(-1).success({ confirm: true });assert.equal(requests.at(-1).method, 'POST');return p; }
// Check the real WXML ancestor conditions, not only whether a JS method exists.
function visibleButton(page, binding) {
  const source = fs.readFileSync('miniapp/pages/notices/notices.wxml', 'utf8');
  const tags = /<(\/?)(view|block|button)\b([^>]*?)(\/?)>/g, stack = [];
  function evaluate(value) { return vm.runInNewContext(value.replace(/^{{|}}$/g, ''), page.data); }
  for (const m of source.matchAll(tags)) {
    if (m[1]) { stack.pop();continue; }
    const attr = m[3], expression = /wx:if="([^"]+)"/.exec(attr) || /wx:elif="([^"]+)"/.exec(attr);
    const active = (!stack.length || stack.at(-1)) && (!expression || !!evaluate(expression[1]));
    if (m[2] === 'button' && attr.includes('bindtap="' + binding + '"') && active) return true;
    if (!m[4]) stack.push(active);
  }
  return false;
}
for (const action of ['contact', 'retry']) for (const failure of ['500', 'network', 'clear']) {
  reset();const p = prepare(action), req = requests.at(-1), body = structuredClone(req.data);
  if (failure === '500') reply({}, 500);else if (failure === 'network') req.fail({ errMsg: 'timeout' });else { clearFails = true;reply(row);clearFails = false; }
  assert.equal(p.data.unknown, true);assert.equal(visibleButton(p, 'reconcile'), true);
  p.reconcile();assert.deepEqual(requests.at(-1).data, body);reply(row);assert.equal(requests.at(-1).method, 'GET');
  reply(scope);reply({}, 500);const posts = requests.filter(r => r.method === 'POST').length;p.reload();assert.equal(posts, requests.filter(r => r.method === 'POST').length);
}
console.log('PASS both OWNER actions x500/network/local-clear: actual WXML reconcile visible, same operation and payload; saved POST/failed GET never auto-POST.');
let boundaries = 0;
for (const action of ['contact', 'retry']) for (const boundary of ['reload', 'onHide', 'onUnload', 'logout', 'goEntry']) for (const result of ['200', '401', '500', 'network']) {
  reset();const p = prepare(action), req = requests.at(-1);p[boundary]();if (['logout', 'goEntry'].includes(boundary)) storage.set(config.storage.token, 'same-token');
  const before = JSON.stringify(p.data), count = requests.length, nav = navigation.length;
  if (result === 'network') req.fail({ errMsg: 'timeout' });else reply(row, Number(result), req);
  assert.equal(JSON.stringify(p.data), before);assert.equal(requests.length, count);assert.equal(navigation.length, nav);assert.equal(storage.get(config.storage.token), 'same-token');boundaries++;
}
console.log('PASS ' + boundaries + ' same-token POST boundaries, including stale 401; no view/token/navigation/timer effects.');
for (const boundary of ['reload', 'onHide', 'onUnload', 'logout', 'goEntry']) for (const result of [200, 401, 500]) {
  reset();const p = create(), req = requests.at(-1);p[boundary]();storage.set(config.storage.token, 'same-token');const before = JSON.stringify(p.data), nav = navigation.length;
  reply(scope, result, req);assert.equal(JSON.stringify(p.data), before);assert.equal(storage.get(config.storage.token), 'same-token');assert.equal(navigation.length, nav);
}
console.log('PASS stale context GETs and same-token ownership; no asynchronous timer is scheduled in notice views.');
reset();const p = ready();p.form({ currentTarget: { dataset: { action: 'retry' } } });p.submit();assert.equal(modals.length, 0);p.onNote({ detail: { value: '已核实' } });p.submit();modals.at(-1).success({ confirm: false });assert.equal(requests.filter(r => r.method === 'POST').length, 0);assert.equal(p.data.note, '已核实');
for (const member of ['0', '1']) { reset();const p = ready({ member });p.back();assert.match(navigation.at(-1).url, member === '1' ? /member-home/ : /workbench/); }
reset();const own = ready();own.latest();assert.match(navigation.at(-1).url, /entryId=9007199254740993&patientId=9007199254740992/);
reset();const privatePage = ready({ member: '1' });assert.equal(privatePage.data.member, true);privatePage.form({ currentTarget: { dataset: { action: 'contact' } } });assert.equal(privatePage.data.formKind, '');
reset();const pending = prepare('contact')._pending;reply({}, 500);const restored = create({ id: '' });reply(scope);reply(row);assert.equal(restored._id, row.id);assert.deepEqual(restored._pending.body, pending.body);assert.equal(visibleButton(restored, 'reconcile'), true);
reset();const invalid = create();reply({ role: 'OWNER', actorId: 9007199254740992, tenantId: 9007199254740992 });assert.equal(invalid.data.state, 'error');
console.log('PASS explicit verification, cancel, role/empty-stack back, owner latest target, pending recovery and canonical string scope.');
console.log('PASS notice Page self-check complete.');
