// T-POINT: stored legacy system titles are renamed only for display; everything else stays byte-identical.
const assert = require('node:assert/strict');
const config = require('../../../miniapp/config.js');
const storage = new Map(), requests = [];
let definition;
global.Page = p => definition = p;
global.getCurrentPages = () => [{}];
global.wx = {
  getStorageSync: k => storage.get(k) || '', setStorageSync: (k, v) => storage.set(k, v), removeStorageSync: k => storage.delete(k),
  request: r => requests.push(r), showModal() {}, showToast() {}, pageScrollTo() {},
  navigateTo() {}, redirectTo() {}, reLaunch() {}, navigateBack() {}
};
require('../../../miniapp/pages/notices/notices.js');
const scope = { role: 'OWNER', actorId: '9007199254740992', tenantId: '9007199254740993' };
const userText = 'Point补加 13800000000 备注原文';
function row(id, title, delta) {
  return { id, content: { title, delta, balance: '9007199254740993', patientName: userText }, recordedAt: '2026-10-25T08:00:00',
    state: 'FAILED', version: '5', needsContact: true, attempts: [], actions: [{ note: userText }], simulated: true };
}
const cases = [
  ['Point补加', '补加积分', '100'], ['Point扣减', '扣减积分', '-9007199254740993'],
  ['补加积分', '补加积分', '1'], ['扣减积分', '扣减积分', '-1'],
  ['Point补加 ', 'Point补加 ', '1'], [' Point扣减', ' Point扣减', '1'], ['point补加', 'point补加', '1'],
  ['constructor', 'constructor', '1'], ['__proto__', '__proto__', '1'], ['toString', 'toString', '1'],
  ['推荐奖励', '推荐奖励', '10'], [userText, userText, '1']
];
function page(options) {
  const p = Object.assign({}, definition, { data: structuredClone(definition.data), setData(patch) { Object.assign(this.data, patch); } });
  p.onLoad({ member: '0', scene: 'clinic-a', ...options });p.onShow();return p;
}
function reply(body) { requests.at(-1).success({ statusCode: 200, data: structuredClone(body) }); }
function reset() { storage.clear();storage.set(config.storage.token, 'same-token');requests.length = 0; }
function check(view, src, expected) {
  assert.equal(view.content.title, expected);
  assert.equal(view.content.patientName, userText);
  assert.equal(view.actions[0].note, userText);
  assert.equal(view.content.balance, '9007199254740993');
  assert.equal(view.content.delta, src.content.delta);
  assert.equal(view.content.signedDelta, src.content.delta.startsWith('-') ? src.content.delta : '+' + src.content.delta);
}

// List path (owner and member).
for (const member of ['0', '1']) {
  reset();
  const rows = cases.map(([t, , d], i) => row(String(9007199254740000n + BigInt(i)), t, d)), frozen = structuredClone(rows);
  const p = page({ member, id: '' });reply(member === '1' ? { name: '本人' } : scope);
  const body = { items: rows, hasMore: false, simulated: true };reply(body);
  assert.equal(p.data.state, 'ready');assert.equal(p.data.items.length, cases.length);
  p.data.items.forEach((v, i) => { assert.equal(v.id, rows[i].id);check(v, rows[i], cases[i][1]); });
  assert.deepEqual(body.items, frozen, 'source rows must not be mutated');
}
console.log('PASS list (owner/member): only exact Point补加/Point扣减 are renamed; new, unknown, prototype-key and user-text titles unchanged.');

// Detail path (owner and member).
for (const member of ['0', '1']) for (const [t, expected, d] of cases) {
  reset();const src = row('9007199254740993', t, d), frozen = structuredClone(src);
  const p = page({ member, id: src.id });reply(member === '1' ? { name: '本人' } : scope);reply(src);
  assert.equal(p.data.state, 'ready');check(p.data.detail, src, expected);assert.deepEqual(src, frozen);
}
console.log('PASS detail (owner/member): same mapping; patientName, note, exact large balance/delta and signedDelta preserved; input not mutated.');

// display() must not mutate the stored row object it receives.
const raw = row('1', 'Point扣减', '-5'), copy = structuredClone(raw);
const shown = definition.display.call(definition, raw);
assert.equal(shown.content.title, '扣减积分');assert.deepEqual(raw, copy);assert.notEqual(shown.content, raw.content);
console.log('PASS display(): returns a new content object; original row keeps legacy title Point扣减.');
