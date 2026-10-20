const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const target = path.resolve(__dirname, '../../miniapp/pages/patients/patients.js');
assert.ok(fs.existsSync(target), 'The approved first flow must have an actual miniapp patient page');
const config = require('../../miniapp/config.js');
const requests = [], navigation = [], storage = new Map();
let pageDepth = 2;
global.getCurrentPages = () => Array.from({ length: pageDepth }, () => ({}));
let definition;
global.Page = p => { definition = p; };
global.wx = {
  getStorageSync: k => storage.get(k) || '',
  setStorageSync: (k, v) => storage.set(k, structuredClone(v)),
  removeStorageSync: k => storage.delete(k),
  request: r => requests.push(r),
  navigateBack: () => navigation.push('back'),
  reLaunch: r => navigation.push(r.url),
  showModal: r => r.success({ confirm: true }),
  showToast: () => {}
};
require(target);
function page() { return Object.assign({}, definition, { data: structuredClone(definition.data), setData(v) { Object.assign(this.data, v); } }); }
function reply(i, body, statusCode = 200) { requests[i].success({ statusCode, data: body }); }
const field = (p, name, value) => p.onField({ currentTarget: { dataset: { field: name } }, detail: { value } });
storage.set(config.storage.token, 'clinic-A');
const p = page(); p.onLoad({}); p.onShow();
reply(0, { identityId: 1, tenantId: 7, tenantName: '演示诊所', kind: 'TENANT', roleType: 'OWNER' });
reply(1, { patients: [], hasMore: false, coverageText: '仅本诊所资料' });
p.startNew(); field(p, 'name', '李四'); field(p, 'phone', '13800000002');
p.submit();
const firstWrite = requests[2];
assert.equal(firstWrite.method, 'POST');
assert.equal(firstWrite.data.name, '李四');
firstWrite.fail({ errMsg: 'timeout' });
assert.equal(p.data.unknown, true);
assert.equal(p.data.form.name, '李四');
p.submit();
assert.deepEqual(requests[3].data, firstWrite.data, 'Unknown-result retry must use the same operation and payload');
reply(3, { id: 25, name: '李四', phone: '13800000002' });
reply(4, { id: 25, name: '李四', phone: '13800000002', note: '', historical: false, referrerId: null });
assert.equal(p.data.view, 'detail');
assert.equal(p.data.patient.id, 25);
assert.equal(p.data.unknown, false);
console.log('PASS: actual miniapp handlers create, keep unknown-result form, retry same operation, and read saved patient.');

p.startNew(); p.findReferrer();
reply(5, { patients: [{ id: 25, name: '李四', phone: '13800000002' }], hasMore: false });
assert.ok(p.data.referrerOptions.some(r => r.id === 25), 'A previous patient remains eligible to refer a new patient');
console.log('PASS: starting another registration does not exclude the previously viewed patient as referrer.');

const beforeInvalid = requests.length;
field(p, 'phone', 'bad'); p.submit();
assert.equal(requests.length, beforeInvalid);
assert.equal(p.data.form.phone, 'bad', 'Invalid input is retained');
field(p, 'name', '赵六'); field(p, 'phone', '13800000003'); p.submit(); p.submit();
assert.equal(requests.length, beforeInvalid + 1, 'Repeated save during request sends one operation');
const interrupted = requests.at(-1), interruptedPayload = structuredClone(interrupted.data);
p.onHide(); interrupted.success({ statusCode: 401, data: {} });
assert.equal(storage.get(config.storage.token), 'clinic-A', 'Old page 401 must not clear even a reused same token');
p.onShow(); reply(requests.length - 1, { identityId: 1, tenantId: 7, kind: 'TENANT', roleType: 'OWNER' });
assert.equal(p.data.unknown, true, 'Re-entering restores the unresolved operation');
assert.equal(p.data.form.name, '赵六');
p.submit(); assert.deepEqual(requests.at(-1).data, interruptedPayload);
reply(requests.length - 1, { id: 26, name: '赵六', phone: '13800000003' });
reply(requests.length - 1, { id: 26, name: '赵六', phone: '13800000003', referrerId: null });
assert.equal(p.data.patient.id, 26);
console.log('PASS: invalid input, repeated clicks, same-token late 401 and re-entering an unresolved save.');

p.startNew(); field(p, 'name', '甲诊所待核对'); field(p, 'phone', '13800000004'); p.submit();
const oldSave = requests.at(-1); p.onHide();
storage.set(config.storage.token, 'clinic-B');
const other = page(); other.onLoad({}); other.onShow();
reply(requests.length - 1, { identityId: 2, tenantId: 8, tenantName: '乙诊所', kind: 'TENANT', roleType: 'FRONTDESK' });
reply(requests.length - 1, { patients: [], hasMore: false, coverageText: '仅乙诊所' });
assert.equal(other.data.view, 'list'); assert.equal(other.data.form.name, ''); assert.equal(other.data.unknown, false);
oldSave.success({ statusCode: 200, data: { id: 99, name: '旧患者' } });
assert.equal(other.data.patient, null); assert.equal(storage.get(config.storage.token), 'clinic-B');
console.log('PASS: another identity/clinic sees no prior draft and late save does not update the new session.');

other.openPatient({ currentTarget: { dataset: { id: 7 } } });
reply(requests.length - 1, { id: 7, name: '乙诊所患者', phone: '13800000007', referrerId: null, note: '原情况' });
other.editContact(); field(other, 'note', '已保存的新情况'); other.submit();
const writesBeforeReadFailure = requests.filter(r => r.method === 'PUT').length;
reply(requests.length - 1, { id: 7, note: '已保存的新情况' });
reply(requests.length - 1, { message: '详情暂时无法读取' }, 500);
assert.equal(other.data.view, 'detail', 'A successful save must leave the form even when its follow-up read fails');
other.retry();
assert.ok(requests.at(-1).url.endsWith('/api/clinic/patients/7'));
assert.equal(requests.at(-1).method, 'GET');
assert.equal(requests.filter(r => r.method === 'PUT').length, writesBeforeReadFailure);
reply(requests.length - 1, { id: 7, name: '乙诊所患者', phone: '13800000007', referrerId: null, note: '已保存的新情况' });
assert.equal(other.data.patient.note, '已保存的新情况');
console.log('PASS: successful PUT plus failed detail read retries only GET, never a new write.');

other.goBack(); reply(requests.length - 1, { patients: [], hasMore: false });
pageDepth = 1; other.goBack();
assert.equal(navigation.at(-1), '/pages/workbench/workbench', 'A directly opened patient page must have a working home route');
console.log('PASS: direct entry with a single page returns to workbench.');

other.openPatient({ currentTarget: { dataset: { id: 7 } } });
reply(requests.length - 1, { id: 7, name: '乙诊所患者', phone: '13800000007', referrerId: 25,
  referrerName: '推荐人', referrerPhoneTail: '0002', referralDate: '2026-10-01' });
other.editReferral(); other.chooseReferrer({ detail: { value: 0 } }); other.submit();
assert.equal(requests.at(-1).data.referrerId, null);
assert.equal(requests.at(-1).data.referralDate, null, 'Clearing the referrer must clear its old date in the same form');
reply(requests.length - 1, { id: 7 });
reply(requests.length - 1, { id: 7, name: '乙诊所患者', phone: '13800000007', referrerId: null });
console.log('PASS: clearing a referrer clears its old date without a confusing rejected save.');

other.onHide(); storage.set(config.storage.token, 'clinic-C'); other.onShow();
assert.equal(other.data.tenantName, '', 'Old clinic heading must clear before the new authority request completes');
reply(requests.length - 1, { message: '新会话读取失败' }, 500);
assert.equal(other.data.tenantName, ''); assert.equal(other.data.actorLabel, '');
console.log('PASS: old clinic name and role are hidden during new-session load and failure.');

storage.set(config.storage.token, 'verify-A');
const verifying = page(); verifying.onLoad({}); verifying.onShow();
reply(requests.length - 1, { identityId: 3, tenantId: 9, kind: 'TENANT', roleType: 'OWNER' });
reply(requests.length - 1, { patients: [], hasMore: false });
verifying.startNew(); field(verifying, 'name', '上次待核对'); field(verifying, 'phone', '13800000009'); verifying.submit();
requests.at(-1).fail({ errMsg: 'timeout' });
verifying.onHide(); storage.set(config.storage.token, 'verify-B'); verifying.onShow();
reply(requests.length - 1, { message: '会话核对失败' }, 500);
verifying.retry();
assert.ok(requests.at(-1).url.endsWith('/api/me'), 'Retry after failed scope revalidation must revalidate, never replay the old write');
const beforeUnverified = requests.length;
verifying.startNew(); verifying.submit(); verifying.findReferrer();
assert.equal(requests.length, beforeUnverified, 'Business actions remain unavailable until the current scope is verified');
verifying.goBack();
assert.equal(navigation.at(-1), '/pages/workbench/workbench', 'Returning during scope validation safely leaves for workbench');
reply(beforeUnverified - 1, { identityId: 4, tenantId: 10, kind: 'TENANT', roleType: 'OWNER' });
assert.equal(requests.length, beforeUnverified, 'An abandoned validation cannot restart business work');
verifying.onShow();
reply(requests.length - 1, { identityId: 4, tenantId: 10, kind: 'TENANT', roleType: 'OWNER' });
reply(requests.length - 1, { patients: [], hasMore: false });
verifying.startNew();
assert.equal(verifying.data.form.name, '', 'Verified new scope cannot restore another scope pending form');
console.log('PASS: failed or abandoned scope validation cannot replay an earlier identity or clinic pending write.');

require('../../miniapp/pages/workbench/workbench.js');
const workbench = page(); workbench.onShow();
reply(requests.length - 1, { kind: 'TENANT', tenantName: '旧诊所', roleType: 'OWNER' });
workbench.onHide(); storage.set(config.storage.token, 'clinic-D'); workbench.onShow();
assert.equal(workbench.data.tenantName, '', 'Workbench must also clear the old clinic before revalidation');
assert.equal(workbench.data.roleType, ''); assert.equal(workbench.data.isOwner, false);
console.log('PASS: workbench header and management permissions clear before a changed session loads.');
const obsoleteMe = requests.at(-1);
workbench.backToTenants();
const returnRequest = requests.at(-1);
obsoleteMe.success({ statusCode: 401, data: {} });
assert.equal(storage.get(config.storage.token), 'clinic-D', 'Old workbench me must not clear the token owned by a newer return flow');
returnRequest.success({ statusCode: 200, data: { token: 'platform-D' } });
assert.equal(storage.get(config.storage.token), 'platform-D');
assert.equal(navigation.at(-1), '/pages/tenants/tenants?mode=choose');
workbench.onHide(); storage.set(config.storage.token, 'clinic-E'); workbench.onShow();
workbench.backToTenants();
const obsoleteReturn = requests.at(-1);
workbench.onHide(); workbench.onShow();
obsoleteReturn.success({ statusCode: 401, data: {} });
assert.equal(storage.get(config.storage.token), 'clinic-E', 'Old return request must not clear a reused token in a new workbench flow');
reply(requests.length - 1, { kind: 'TENANT', tenantName: '当前诊所', roleType: 'OWNER' });
assert.equal(workbench.data.state, 'ready');
console.log('PASS: late same-token 401 from old workbench reads and returns cannot cancel the new flow.');
