const assert = require('node:assert/strict');
const config = require('../miniapp/config.js');
const storage = new Map([[config.storage.token, 'clinic-a']]);
const requests = [];
let definition;
global.Page = p => { definition = p; };
global.getCurrentPages = () => [{}, {}];
global.wx = {
  getStorageInfoSync: () => ({keys:[...storage.keys()]}),
  getStorageSync: key => storage.get(key) || '',
  setStorageSync: (key, value) => storage.set(key, structuredClone(value)),
  removeStorageSync: key => storage.delete(key),
  request: r => requests.push(r), reLaunch() {}, navigateBack() {}, showToast() {},
  showModal: r => r.success({ confirm: true })
};
require('../miniapp/pages/patients/patients.js');
const page = () => Object.assign({}, definition, {
  data: structuredClone(definition.data), setData(data) { Object.assign(this.data, data); }
});
const reply = (body, statusCode = 200) => requests.at(-1).success({ statusCode, data: body });
const field = (p, key, value) => p.onField({ currentTarget: { dataset: { field: key } }, detail: { value } });
const p = page(); p.onLoad({}); p.onShow();
reply({ actorId: '1', tenantId: '1', role: 'OWNER', tenantName: '人工测试诊所' });
reply({ patients: [], hasMore: false });
p.startNew(); field(p, 'name', '测试孩子'); p.submit();
assert.equal(requests.at(-1).data.recordOnly, true);
assert.equal(requests.at(-1).data.name, '测试孩子');
assert.equal(Object.hasOwn(requests.at(-1).data, 'phone'), false);
const registration = structuredClone(requests.at(-1).data);
requests.at(-1).fail({ errMsg: 'timeout' });
p.submit(); assert.deepEqual(requests.at(-1).data, registration, 'Unknown registration keeps the original operation');
reply({ id: '11' });
const child = { id: '11', name: '测试孩子', identityId: null, contacts: [], referrerId: null };
reply(child);
p.startFamily();
p.onFamilyField({ currentTarget: { dataset: { field: 'contactName' } }, detail: { value: '测试母亲' } });
p.onFamilyField({ currentTarget: { dataset: { field: 'contactPhone' } }, detail: { value: '13900009111' } });
p.saveFamily(); const contact = requests.at(-1), original = structuredClone(contact.data);
contact.fail({ errMsg: 'timeout' });
assert.equal(p.data.familyUnknown, true);
p.saveFamily(); assert.deepEqual(requests.at(-1).data, original, 'Unknown contact write replays exactly');
const late = requests.at(-1); p.onHide(); storage.set(config.storage.token, 'clinic-b');
late.success({ statusCode: 401, data: {} });
assert.equal(storage.get(config.storage.token), 'clinic-b', 'Late contact response cannot clear another session');
const other = page(); other.onLoad({}); other.onShow();
reply({ actorId: '2', tenantId: '2', role: 'OWNER', tenantName: '另一个诊所' }); reply({ patients: [] });
assert.equal(other.data.familyForm, null, 'Contacts draft is scoped to the staff identity and clinic');
console.log('PASS: name-only registration, original-operation retries, contact draft isolation and late-response protection');
