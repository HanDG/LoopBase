const assert = require('node:assert/strict');
const fs = require('node:fs');
const fixture = JSON.parse(fs.readFileSync(__dirname + '/id-http.json', 'utf8'));
const config = require('../../miniapp/config.js');
let definition;const requests = [], storage = new Map([[config.storage.token, 'current-token']]), navigation = [];
global.Page = p => definition = p;global.getCurrentPages = () => [{}];
global.wx = { getStorageSync: k => storage.get(k) || '', setStorageSync: (k, v) => storage.set(k, structuredClone(v)), removeStorageSync: k => storage.delete(k), request: r => requests.push(r),
  showToast() {}, showModal() {}, navigateTo: p => navigation.push(p), redirectTo: p => navigation.push(p), reLaunch: p => navigation.push(p), navigateBack() {}, pageScrollTo() {} };
function page() {
  return Object.assign({}, definition, { data: structuredClone(definition.data), setData(patch) {
    for (const [key, value] of Object.entries(patch)) { const parts = key.split('.');let target = this.data;for (const part of parts.slice(0, -1)) target = target[part] ||= {};target[parts.at(-1)] = value; }
  } });
}
function reply(value) { requests.at(-1).success({ statusCode: 200, data: JSON.parse(JSON.stringify(value)) }); }
require('../../miniapp/pages/exchanges/exchanges.js');const exchange = definition;
function member(me, summary) { definition = exchange;const p = page();p.onLoad({ member: '1', action: 'apply' });p.onShow();reply(me);reply(summary);return p; }
assert.equal(fixture.memberMeA.patientId, fixture.memberMeB.patientId, 'Legacy JSON numbers actually collide after parsing');
const a = member(fixture.memberMeA, fixture.memberSummaryA);storage.set(a._scope, { scope: a._scope, path: '/api/member/exchange-requests', kind: 'apply', body: { operationId: 'unknown-first-customer' } });
const b = member(fixture.memberMeB, fixture.memberSummaryB);assert.notEqual(a._scope, b._scope);assert.equal(b._pending, null);
const scopes = [];
for (let n = 0; n < 2; n++) { definition = exchange;const p = page();p.onLoad({ member: '0' });p.onShow();reply(fixture['ownerMe' + n]);reply(fixture['ownerScope' + n]);reply({ items: [], hasMore: false });scopes.push(p._scope); }
assert.equal(fixture.ownerMe0.identityId, fixture.ownerMe1.identityId);assert.equal(fixture.ownerMe0.tenantId, fixture.ownerMe1.tenantId);assert.notEqual(scopes[0], scopes[1]);
require('../../miniapp/pages/patients/patients.js');const patients = page();patients.onLoad({});patients.onShow();reply(fixture.staffMe);reply(fixture.patients);
const id = fixture.patientA.id;const selected = patients.data.patients.find(x => x.id === id);assert.ok(selected);patients.openPatient({ currentTarget: { dataset: { id: selected.id } } });assert.ok(requests.at(-1).url.endsWith('/patients/' + id));
reply(fixture.patientA);patients.openPoints({ currentTarget: { dataset: {} } });assert.ok(navigation.at(-1).url.includes('patientId=' + id));
require('../../miniapp/pages/points/points.js');const points = page();points.onLoad({ patientId: id });points.onShow();reply(fixture.staffMe);reply(fixture.capability);reply(fixture.patientA);reply({ balance: fixture.memberSummaryA.balance });reply(fixture.entriesA);
assert.ok(fixture.entriesA.hasMore);points.loadMore();assert.ok(requests.at(-1).url.endsWith('beforeId=' + fixture.entriesA.nextBeforeId));reply({ items: [], hasMore: false });
const entry = points.data.items[0];points.openItem({ currentTarget: { dataset: { id: entry.id } } });assert.ok(requests.at(-1).url.endsWith('/point-entries/' + entry.id));
console.log('PASS actual HTTP JSON fixture: adjacent unsafe legacy numbers collide; exact scope separates member/owner pending, patient search/detail/Point and entry/cursor links retain every digit.');
