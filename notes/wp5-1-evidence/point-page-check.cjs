const assert = require('node:assert/strict');
const config = require('../../miniapp/config.js');
const requests = [], navigation = [], storage = new Map();
let definition;
global.Page = p => { definition = p; };
global.getCurrentPages = () => [{}, {}];
global.wx = {
  getStorageSync: k => storage.get(k) || '', setStorageSync: (k, v) => storage.set(k, structuredClone(v)),
  removeStorageSync: k => storage.delete(k), request: r => requests.push(r),
  navigateBack: () => navigation.push('back'), reLaunch: r => navigation.push(r.url),
  navigateTo: r => navigation.push(r.url), showToast() {}
};
const pagePath = require.resolve('../../miniapp/pages/points/points.js');
if (process.env.POINT_UNSAFE_FLOW === '1') {
  const fs = require('node:fs'), Module = require('node:module');
  const source = fs.readFileSync(pagePath, 'utf8');
  const guard = 'return this._visible && this._generation === gen && wx.getStorageSync(config.storage.token) === token;';
  assert.ok(source.includes(guard));
  const loaded = new Module(pagePath, module);loaded.filename = pagePath;loaded.paths = module.paths;
  loaded._compile(source.replace(guard, 'return true;'), pagePath);
} else require(pagePath);
const page = () => Object.assign({}, definition, { data: structuredClone(definition.data), _trail: [], setData(x) { Object.assign(this.data, x); } });
const reply = (body, code = 200) => requests.at(-1).success({ statusCode: code, data: body });
const field = (p, name, value) => p.onField({ currentTarget: { dataset: { field: name } }, detail: { value } });
const ctx = { consumer: { id: 3, name: '李四' }, direct: { id: 2, name: '张三' }, indirect: { id: 1, name: '王五' } };
const capability = { canWrite: true, canViewPoints: true, allowDentistViewPoints: false };
const empty = { items: [], hasMore: false, nextBeforeId: null };
const me = { identityId: 7, tenantId: 1, kind: 'TENANT', roleType: 'OWNER', tenantName: '甲诊所' };
function enter(p, options = { patientId: '3', tab: 'source' }, identity = me, cap = capability) {
  p.onLoad(options);p.onShow();reply(identity);reply(cap);
  if (!cap.canViewPoints) return;
  if (options.settings === '1') { reply({ ...cap, history: empty });return; }
  reply({ id: 3, name: '李四' });
  if (p.data.unknown) return;
  reply(options.tab === 'source' ? ctx : { balance: '0', canWrite: cap.canWrite });reply(empty);
}
storage.set(config.storage.token, 'owner-A');
const p = page();enter(p);
p.startReward();reply(ctx);field(p, 'directPoints', '10.5');
let n = requests.length;p.submit();assert.equal(requests.length, n);assert.equal(p.data.form.directPoints, '10.5');
field(p, 'directPoints', '20');p.submit();p.submit();assert.equal(requests.length, n + 1);
const first = requests.at(-1);first.fail({ errMsg: 'timeout' });assert.equal(p.data.unknown, true);
p.submit();assert.deepEqual(requests.at(-1).data, first.data);
const saved = { id: 5, kind: 'REWARD', actorRole: 'OWNER', source: ctx, entries: [{ id: 8, patientId: 2, level: 'DIRECT', delta: '20', balanceAfter: '20' }] };
reply(saved);assert.equal(p.data.view, 'result');assert.equal(p.data.unknown, false);
assert.equal(storage.has(p._scope), false);
p.viewSaved();assert.equal(requests.at(-1).method, 'GET');reply({ message: '暂时无法读取' }, 500);
p.retry();reply(me);reply(capability);reply({ id: 3, name: '李四' });
assert.ok(requests.at(-1).url.endsWith('/rewards/5'), 'Retry detail GET without a second POST');
reply(saved);assert.equal(p.data.view, 'reward');
console.log('PASS U02/U03: invalid values retained, single in-flight save, same operation retry, GET-only detail recovery.');

// A form recovered after a page resume needs its original source, not an empty context.
const q = page();enter(q);q.startReward();reply(ctx);field(q, 'directPoints', '20');q.onHide();q.onShow();reply(me);reply(capability);reply({ id: 3, name: '李四' });
assert.equal(q.data.view, 'form');assert.equal(q.data.form.directPoints, '20');assert.deepEqual(q.data.context, ctx);
console.log('PASS U04: same-scope unsent form recovers on resume.');

// Unknown operation from another patient must never be displayed under this patient's name.
q.submit();requests.at(-1).fail({ errMsg: 'timeout' });q.onHide();
const r = page();r.onLoad({ patientId: '99' });r.onShow();reply(me);reply(capability);
assert.ok(requests.at(-1).url.endsWith('/patients/3'), 'Unknown write restores its own patient before displaying the form');
reply({ id: 3, name: '李四' });assert.equal(r.data.patient.id, 3);assert.equal(r.data.unknown, true);
console.log('PASS U03: pending write is always restored under its original patient.');

// A late reply from the old visible flow must not clear a reused token or repaint a resumed page.
r.submit();const old = requests.at(-1);r.onHide();r.onShow();
const beforeLate = structuredClone(r.data);old.success({ statusCode: 401, data: {} });
assert.equal(storage.get(config.storage.token), 'owner-A', 'Late old-flow 401 must not clear the same token used by a new flow');
assert.deepEqual(r.data, beforeLate);reply(me);reply(capability);reply({ id: 3, name: '李四' });
assert.equal(r.data.unknown, true);
r.submit();const interrupted = requests.at(-1);r.onHide();storage.set(config.storage.token, 'owner-B');r.onShow();
assert.equal(r.data.patient, null);assert.equal(r.data.form.directPoints, '');
interrupted.success({ statusCode: 200, data: saved });assert.equal(storage.get(config.storage.token), 'owner-B');assert.equal(r.data.result, null);
reply({ ...me, identityId: 9, tenantId: 2, tenantName: '乙诊所' });reply(capability);
assert.equal(r._pending, null, 'Another actor/clinic never recovers the old write');reply({ message: '未找到本诊所客户' }, 404);
assert.equal(r.data.patient, null);assert.equal(r.data.form.directPoints, '');
console.log('PASS U04: old-flow same-token 401 and switched-identity success cannot clear or repaint the current flow.');

storage.set(config.storage.token, 'dentist-A');
const d = page();enter(d, { patientId: '3' }, { ...me, identityId: 8, roleType: 'FRONTDESK' }, { ...capability, canWrite: false, allowDentistViewPoints: true });
n = requests.length;d.startReward();d.startAdjustment({ currentTarget: { dataset: { direction: 'ADD' } } });d.submit();assert.equal(requests.length, n);
d.onHide();d.onShow();assert.equal(d.data.balance, '0');assert.equal(d.data.items.length, 0);
reply({ ...me, identityId: 8, roleType: 'FRONTDESK' });reply({ canWrite: false, canViewPoints: false, allowDentistViewPoints: false });
assert.equal(d.data.state, 'error');assert.equal(d.data.patient, null);assert.equal(d.data.detail, null);assert.deepEqual(d.data.form, definition.data.form);
console.log('PASS U05: dentist is read-only; disabling access clears cached Point, source and form data on resume.');

storage.set(config.storage.token, 'owner-A');storage.clear();storage.set(config.storage.token, 'owner-A');
const a = page();enter(a, { patientId: '3' });
a.startAdjustment({ currentTarget: { dataset: { direction: 'DEDUCT', original: 8 } } });reply({ balance: '20', canWrite: true });
field(a, 'points', '5');assert.equal(a.data.previewBalance, '15');n = requests.length;a.submit();assert.equal(requests.length, n);
field(a, 'reason', '核对后少给5');a.submit();assert.equal(requests.at(-1).data.originalRewardEntryId, '8');assert.equal(requests.at(-1).data.points, '5');
reply({ id: 6, kind: 'DEDUCT', actorRole: 'OWNER', source: { patient: { id: 3, name: '李四' }, reason: '核对后少给5' }, entries: [{ id: 9, patientId: 3, delta: '-5', balanceAfter: '15' }] });
assert.equal(a.data.view, 'result');a.viewSaved();reply({ id: 9, patientId: 3, kind: 'DEDUCT', delta: '-5', originalRewardEntryId: 8, operation: { kind: 'DEDUCT', source: { reason: '核对后少给5' } }, adjustments: [] });
a.openOriginal();assert.ok(requests.at(-1).url.endsWith('/point-entries/8'));
reply({ id: 8, patientId: 3, kind: 'REWARD', operation: { source: ctx }, adjustments: [] });a.goBack();assert.ok(requests.at(-1).url.endsWith('/point-entries/9'));
console.log('PASS U01/U02: exact adjustment preview, required reason, original reward link and source-aware back navigation.');

storage.clear();storage.set(config.storage.token, 'owner-A');
const s = page();enter(s, { settings: '1' });s.togglePermission({ detail: { value: true } });s.submit();
const settingWrite = requests.at(-1);assert.equal(settingWrite.method, 'PUT');settingWrite.fail({ errMsg: 'lost response' });assert.equal(s.data.unknown, true);
s.onHide();s.onShow();reply(me);reply(capability);reply({ ...capability, history: empty });assert.equal(s.data.settingDraft, true);assert.equal(s.data.unknown, true);
s.submit();assert.deepEqual(requests.at(-1).data, settingWrite.data);
reply({ id: 7, kind: 'SETTING', allowDentistViewPoints: true });reply({ ...capability, allowDentistViewPoints: true, history: empty });
assert.equal(s.data.settingDraft, true);assert.equal(s.data.unknown, false);
console.log('PASS U03: permission writes preserve and recover the exact original operation after a lost result.');

const number = require('../../miniapp/utils/point-number.js');
assert.equal(number.preview('9223372036854775806', '1', false), '9223372036854775807');
assert.equal(number.preview('9223372036854775807', '1', false), null);
assert.equal(number.preview('9223372036854775807', '9223372036854775807', true), '0');
assert.equal(number.preview('15', '16', true), null);assert.equal(number.valid('10.5'), false);
console.log('PASS: integer strings remain exact at 64-bit limits; no whole-balance floating conversion.');

storage.clear();storage.set(config.storage.token, 'owner-A');
const back = page();enter(back);
for (let i = 0; i < 2; i++) {
  back.startReward();reply(ctx);field(back, 'directPoints', '20');back.submit();reply({ ...saved, id: 10 + i });
}
back.viewSaved();reply({ ...saved, id: 11 });back.goBack();reply(ctx);reply({ ...empty, items: [{ ...saved, id: 10 }, { ...saved, id: 11 }] });
assert.equal(back.data.view, 'account');
const navCount = navigation.length;back.goBack();assert.equal(navigation.length, navCount + 1, 'Returning from reward history must leave for the original patient, not revisit an intermediate result route');
assert.equal(navigation.at(-1), 'back');
console.log('PASS U01: repeated new rewards do not accumulate unreturnable intermediate result routes.');

storage.clear();storage.set(config.storage.token, 'owner-A');
const resumedAdjustment = page();enter(resumedAdjustment, { patientId: '3' });
resumedAdjustment.startAdjustment({ currentTarget: { dataset: { direction: 'DEDUCT', original: 8 } } });reply({ balance: '20' });
field(resumedAdjustment, 'points', '5');field(resumedAdjustment, 'reason', '保留未提交输入');
resumedAdjustment.onHide();resumedAdjustment.onShow();reply(me);reply(capability);reply({ id: 3, name: '李四' });
assert.ok(requests.at(-1).url.endsWith('/point'), 'Resuming an adjustment must reload its current balance');
reply({ balance: '30' });
assert.equal(resumedAdjustment.data.balance, '30');assert.equal(resumedAdjustment.data.previewBalance, '25');
assert.equal(resumedAdjustment.data.form.points, '5');assert.equal(resumedAdjustment.data.form.reason, '保留未提交输入');
assert.equal(resumedAdjustment.data.originalEntryId, '8');assert.equal(resumedAdjustment.data.unknown, false);
console.log('PASS U02/U04: resuming an unsent adjustment preserves inputs and refreshes the balance and preview.');

storage.clear();storage.set(config.storage.token, 'owner-A');
const sourceList = page();enter(sourceList);
sourceList.loadAccount();reply(ctx);
reply({ ...empty, items: [
  { ...saved, id: 21, entries: [{ id: 31, level: 'DIRECT', delta: '20' }] },
  { ...saved, id: 22, entries: [{ id: 32, level: 'INDIRECT', delta: '10' }] },
  { ...saved, id: 23, entries: [{ id: 33, level: 'DIRECT', delta: '9223372036854775807' }, { id: 34, level: 'INDIRECT', delta: '10' }] }
] });
assert.deepEqual(sourceList.data.items.map(x => x.recordedRecipients), [
  [{ id: 31, name: '张三', points: '20', rewardName: '推荐奖励' }],
  [{ id: 32, name: '王五', points: '10', rewardName: '推荐带来的额外奖励' }],
  [{ id: 33, name: '张三', points: '9223372036854775807', rewardName: '推荐奖励' }, { id: 34, name: '王五', points: '10', rewardName: '推荐带来的额外奖励' }]
], 'Each source list item must identify only its actual reward recipients and exact integer quantities');
console.log('PASS U01: source reward list identifies actual one-level/two-level recipients and exact Point quantities.');

storage.clear();storage.set(config.storage.token, 'owner-A');
const originReward = page();enter(originReward);originReward.openItem({ currentTarget: { dataset: { id: 5 } } });reply(saved);
originReward.openRecipient({ currentTarget: { dataset: { patient: 2, entry: 8 } } });
assert.equal(navigation.at(-1), '/pages/points/points?patientId=2&entryId=8', 'Reward detail must link to the exact recipient entry');
originReward.onHide();
const exactEntry = page();exactEntry.onLoad({ patientId: '2', entryId: '8' });exactEntry.onShow();reply(me);reply(capability);reply({ id: 2, name: '张三' });
assert.ok(requests.at(-1).url.endsWith('/point-entries/8'), 'Direct entry route must not make users search account pages');
const recipientEntry = { id: 8, patientId: 2, kind: 'REWARD', delta: '20', operation: { source: ctx }, adjustments: [] };
reply(recipientEntry);assert.equal(exactEntry.data.patient.id, 2);assert.equal(exactEntry.data.detail.id, 8);
exactEntry.startAdjustment({ currentTarget: { dataset: { direction: 'DEDUCT', original: 8 } } });
assert.ok(requests.at(-1).url.endsWith('/patients/2/point'), 'Adjustment reads the recipient balance, never the consumer balance');
reply({ balance: '20' });field(exactEntry, 'points', '5');field(exactEntry, 'reason', '这笔取消');
exactEntry.goBack();assert.ok(requests.at(-1).url.endsWith('/point-entries/8'));reply(recipientEntry);
exactEntry.goBack();assert.equal(navigation.at(-1), 'back');
originReward.onShow();reply(me);reply(capability);reply({ id: 3, name: '李四' });
assert.ok(requests.at(-1).url.endsWith('/rewards/5'), 'Returning from the recipient entry restores the same consumer reward');
reply(saved);assert.equal(originReward.data.view, 'reward');assert.equal(originReward.data.detail.id, 5);
console.log('PASS U01/U02: reward detail opens the exact recipient entry; adjustment cancellation and back preserve the original reward.');

const mismatchedEntry = page();mismatchedEntry.onLoad({ patientId: '2', entryId: '8' });mismatchedEntry.onShow();reply(me);reply(capability);reply({ id: 2, name: '张三' });
reply({ ...recipientEntry, patientId: 3 });
assert.equal(mismatchedEntry.data.state, 'error');assert.equal(mismatchedEntry.data.detail, null);
assert.match(mismatchedEntry.data.errorMessage, /当前客户不一致/);
console.log('PASS U01/U04: direct entry routes reject mismatched patient context instead of displaying another patient record.');
