const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '../..');
const file = path.join(root, 'miniapp/components/ai-summary/ai-summary.js');
const endpoint = '/api/clinic/patients/9007199254740993/summary';
const hash = 'a'.repeat(64);
let count = 0;
function harness(options = {}) {
  const store = { loopbase_token: 'token-a' }, queue = [], events = [], modals = [], moves = [];
  let throws = '';
  global.wx = {
    getStorageSync(k) { if (throws === 'read') throw Error('storage'); return store[k]; },
    setStorageSync(k, value) { if (throws === 'write') throw Error('storage'); store[k] = JSON.parse(JSON.stringify(value)); },
    removeStorageSync(k) { if (throws === 'remove') throw Error('storage'); delete store[k]; },
    request(r) { queue.push(r); }, showToast() {}, showModal(r) { modals.push(r); }, navigateTo(r) { moves.push(r.url); }
  };
  let definition;
  vm.runInNewContext(fs.readFileSync(file, 'utf8'), { Component(d) { definition = d; }, require(p) { return require(path.resolve(path.dirname(file), p)); }, wx: global.wx, console, Date, Math });
  const c = { data: JSON.parse(JSON.stringify(definition.data)), properties: { endpoint, scope: '9007199254740993:1:OWNER', revision: 1, autoStart: false, ...options }, _mounted: true, _shown: true, _seq: 0,
    setData(v) { Object.assign(this.data, v); }, triggerEvent(name) { events.push(name); } };
  Object.assign(c, definition.methods);
  if (process.env.WP42_UNSAFE_OWNERSHIP) c.owns = () => true;
  function answer(body, statusCode = 200) { const r = queue.shift(); assert(r, 'expected pending request'); r.success({ statusCode, data: body }); return r; }
  function context() { answer({ actorId: '9007199254740993', tenantId: '1', role: 'OWNER', allowBriefing: true }); }
  function ready(state = 'NOT_REQUESTED', extra = {}) { answer({ state, sourceHash: hash, canGenerate: true, ...extra }); }
  function initial() { c.load(); context(); ready(); }
  return { c, store, queue, events, modals, moves, answer, context, ready, initial, definition, throwing(v) { throws = v; } };
}
for (const stage of ['context', 'status', 'post', 'recovery']) for (const boundary of ['hide', 'detach', 'cancel', 'restart', 'token', 'endpoint', 'revision', 'scope']) for (const response of [200, 401, 403, 0]) {
  const h = harness(); h.c.load();
  if (stage !== 'context') h.context();
  if (['post', 'recovery'].includes(stage)) { h.ready(); h.c.submit(); }
  if (stage === 'recovery') { const old = h.queue.shift(); old.fail({ errMsg: 'synthetic disconnect' }); h.c.check(); }
  const old = h.queue.shift(); assert(old, `${stage}/${boundary}/${response} ${h.c.data.error}`);
  if (boundary === 'hide') h.definition.pageLifetimes.hide.call(h.c);
  if (boundary === 'detach') h.definition.lifetimes.detached.call(h.c);
  if (boundary === 'cancel') h.c.cancel();
  if (boundary === 'restart') h.c.load();
  if (boundary === 'token') h.store.loopbase_token = 'token-b';
  if (boundary === 'endpoint') h.c.properties.endpoint = '/api/clinic/patients/2/summary';
  if (boundary === 'revision') h.c.properties.revision++;
  if (boundary === 'scope') h.c.properties.scope = '2:2:OWNER';
  const before = JSON.stringify({ data: h.c.data, store: h.store, events: h.events, moves: h.moves });
  if (response) old.success({ statusCode: response, data: { state: 'READY', sourceHash: hash, result: { summary: 'old private reply' } } }); else old.fail({ errMsg: 'late failure' });
  assert.equal(JSON.stringify({ data: h.c.data, store: h.store, events: h.events, moves: h.moves }), before, `${stage}/${boundary}/${response}`); count++;
}
{
  const h = harness(); h.initial(); h.c.submit(); const post = h.queue.shift(); const pendingKey = Object.keys(h.store).find(k => k.startsWith('loopbase_ai_pending:'));
  assert(pendingKey.includes('9007199254740993')); const original = { ...h.store[pendingKey] }; assert.deepEqual(Object.keys(original).sort(), ['expectedSourceHash', 'operationId']);
  post.fail({ errMsg: 'unknown' }); h.c.load(); h.context(); assert(h.queue[0].url.includes('/interpretation-operations/' + original.operationId));
  h.ready('READY', { operationId: original.operationId, result: { summary: 'known result' } }); assert.equal(h.store[pendingKey], undefined); assert.equal(h.c.data.unknown, false); count++;
}
for (const failure of ['write', 'remove']) {
  const h = harness(); h.initial(); h.throwing(failure); h.c.submit();
  if (failure === 'write') assert.equal(h.queue.length, 0);
  else { const operationId = h.c._pending.operationId; h.ready('READY', { operationId, result: { summary: 'saved' } }); assert.equal(h.c.data.unknown, true); h.throwing(''); h.c.check(); assert(h.queue[0].url.includes(operationId)); h.ready('READY', { operationId }); assert.equal(h.c._pending, null); }
  count++;
}
{
  const h = harness(); h.c.load(); h.answer({ actorId: '2', tenantId: '1', role: 'OWNER', allowBriefing: true }); assert.equal(h.queue.length, 0); assert.equal(h.c.data.status, null); h.c.submit(); assert.equal(h.queue.length, 0); count++;
}
{
  const h = harness(); h.initial(); h.c.submit(); h.queue.shift().fail({ errMsg: 'unknown' }); h.c.abandon(); h.store.loopbase_token = 'new-login'; const before = JSON.stringify(h.store); h.modals[0].success({ confirm: true }); assert.equal(JSON.stringify(h.store), before); count++;
}
{
  const h = harness({ autoStart: true }); h.c.load(); h.context(); h.ready(); assert.equal(h.queue.shift().method, 'POST'); h.c.cancel(); h.c.check(); h.context(); assert(h.queue[0].url.includes('/interpretation-operations/')); count++;
}
for (const action of ['editContact', 'editReferral', 'switchTab', 'openPoints', 'startNew', 'goBack']) {
  let page, invalidated = 0;
  const source = path.join(root, 'miniapp/pages/patients/patients.js');
  vm.runInNewContext(fs.readFileSync(source, 'utf8'), { Page(d) { page = d; }, require(p) { return require(path.resolve(path.dirname(source), p)); }, wx: global.wx, getCurrentPages() { return []; } });
  page.data = { ...page.data, view: 'detail', tab: 'overview', patient: { note: '原话' }, busy: false };
  page._visible = true; page._verifiedToken = 'token-a'; page._patientId = '1'; page._pending = null;
  page.setData = patch => Object.assign(page.data, patch);
  page.selectComponent = () => ({ invalidate() { invalidated++; } });
  page.loadList = () => {};
  global.wx.getStorageSync = () => 'token-a'; global.wx.navigateTo = () => {}; global.wx.reLaunch = () => {};
  page[action]({ currentTarget: { dataset: { tab: 'overview', source: false } } });
  assert(invalidated > 0, `${action} must synchronously invalidate AI before the parent action`); count++;
  if (action === 'editContact') {
    const original = '人工原话'.repeat(100);
    page._api = (_path, _method, _body, success) => success({ note: original });
    page.loadDetail('1'); assert.equal(page.data.patient.note, original); assert.equal(page.data.patient.notePreview, original.slice(0, 120) + '…');
    assert.equal(page.data.noteExpanded, false); page.toggleNote(); assert.equal(page.data.noteExpanded, true); count++;
  }
}
const homeMarkup = fs.readFileSync(path.join(root, 'miniapp/pages/workbench/workbench.wxml'), 'utf8');
assert(homeMarkup.indexOf('<ai-summary') > homeMarkup.indexOf('当天来诊'), 'home business facts must precede optional interpretation'); count++;
// Current web-only administrator policy removed goLoginConfirm; retain all current home actions.
for (const action of ['registerPatient', 'openPatients', 'openStaff', 'openProfile', 'openPointSettings', 'backToTenants']) {
  let page, invalidated = 0;
  const source = path.join(root, 'miniapp/pages/workbench/workbench.js');
  vm.runInNewContext(fs.readFileSync(source, 'utf8'), { Page(d) { page = d; }, require(p) { return require(path.resolve(path.dirname(source), p)); }, wx: global.wx });
  page.data = { ...page.data, state: 'ready', isOwner: true, canConfirmLogin: true }; page._visible = true;
  page.setData = patch => Object.assign(page.data, patch); page.selectComponent = () => ({ invalidate() { invalidated++; } });
  page[action](); assert(invalidated > 0, `${action} must stop the home interpretation synchronously`); count++;
}
console.log(`PASS ${count} component ownership/recovery checks; no real network, preserved exact scope/target IDs, independent from business pending.`);
