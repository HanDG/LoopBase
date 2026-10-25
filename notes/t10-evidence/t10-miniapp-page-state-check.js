#!/usr/bin/env node
/* T10 页面异步归属最小自检：node 直跑，mock wx/Page。
 * 运行：node notes/t10-evidence/t10-miniapp-page-state-check.js
 * 覆盖：登录后的平台页跳转；选择/返回/邀请在途时隐藏或身份切换，迟到回包不得
 * 换回旧会话、跳转或覆写新身份的页面状态。前两项在 T10 修改前会失败：登录仍停
 * 留占位页，且新增页面没有代次守卫。 */
const assert = require('assert');
const fs = require('fs');

const store = {};
const requests = [];
const exchangeBellRequests = [];
const appointmentSummaryRequests = [];
const launches = [];
const navigations = [];
let pageDef;
let loginCalls = 0;
global.Page = def => { pageDef = def; };
global.wx = {
  getStorageSync: key => store[key] || '',
  setStorageSync: (key, value) => { store[key] = value; },
  removeStorageSync: key => { delete store[key]; },
  request: options => options.url.endsWith('/api/clinic/appointment-summary') ? appointmentSummaryRequests.push(options) : options.url.endsWith('/api/clinic/exchange-context') ? exchangeBellRequests.push(options) : requests.push(options),
  reLaunch: options => launches.push(options.url),
  navigateTo: options => navigations.push(options.url),
  navigateBack: () => {},
  login: () => { loginCalls++; },
  showToast: () => {}
};

const config = require('../../miniapp/config.js');
require('../../miniapp/pages/index/index.js');
const index = pageDef;
require('../../miniapp/pages/tenants/tenants.js');
const tenants = pageDef;
require('../../miniapp/pages/workbench/workbench.js');
const workbench = pageDef;
require('../../miniapp/pages/staff/staff.js');
const staff = pageDef;

function page(def) {
  const instance = Object.assign({}, def, { data: JSON.parse(JSON.stringify(def.data)) });
  instance.setData = patch => Object.assign(instance.data, patch);
  return instance;
}

function reply(index, statusCode, data) {
  requests[index].success({ statusCode, data });
}

// fake 联调未选身份时只能等待用户选择，绝不能回退 wx.login 的默认 fake 身份并跳走。
const originalFakeIdentity = config.fakeIdentity;
config.fakeIdentity = true;
delete store[config.storage.simIdentity];
const fakeChooser = page(index);
fakeChooser.onLoad();
fakeChooser.onShow();
assert.equal(loginCalls, 0, '未选模拟身份不得调用 wx.login');
assert.equal(requests.length, 0, '未选模拟身份不得发起 session 请求');
assert.equal(fakeChooser._loginInFlight, false, '未选模拟身份不得留下登录处理中标志');
fakeChooser.onSelectIdentity({ currentTarget: { dataset: { id: 'sim-frontdesk' } } });
assert.equal(requests.length, 1);
assert.equal(requests[0].data.code, 'dev:openid:sim-frontdesk');
config.fakeIdentity = originalFakeIdentity;
requests.length = 0;
console.log('S0 OK fake 未选身份停在选择面板，选择后才以指定身份登录');

// 登录成功必须进入服务端商户选择路径（修复前仍停留 index 的 bound 占位）。
const login = page(index);
login.loginGen = 1;
login.onLoginSuccess({ token: 'platform-A' }, 1);
assert.equal(store[config.storage.token], 'platform-A');
assert.equal(launches.pop(), '/pages/tenants/tenants');
console.log('S1 OK 登录成功进入商户选择页');

// 单商户自动选择在途后身份换成 B：A 的迟到换发不得覆盖 B 或跳工作台。
requests.length = 0;
store[config.storage.token] = 'platform-A';
const tenantPage = page(tenants);
tenantPage.onShow();
reply(0, 200, { kind: 'PLATFORM' });
reply(1, 200, [{ tenantId: 1, name: 'A诊所', roleType: 'OWNER' }]);
assert(requests[2].url.endsWith('/api/session/select-tenant'));
tenantPage.onHide();
store[config.storage.token] = 'platform-B';
reply(2, 200, { token: 'tenant-A' });
assert.equal(store[config.storage.token], 'platform-B');
assert(!launches.includes('/pages/workbench/workbench?name=A%E8%AF%8A%E6%89%80'));
console.log('S2 OK 选择商户在途被切换身份收口，迟到回包不覆盖 B');

// 返回商户选择在途后页面隐藏：旧 TENANT 回包不得把新会话改回平台 A。
requests.length = 0;
store[config.storage.token] = 'tenant-A';
const workbenchPage = page(workbench);
workbenchPage.onShow();
reply(0, 200, { kind: 'TENANT', tenantName: 'A诊所', roleType: 'OWNER' });
assert.equal(workbenchPage.data.tenantName, 'A诊所');
workbenchPage.backToTenants();
assert(requests[1].url.endsWith('/api/session/back-to-platform'));
workbenchPage.onHide();
store[config.storage.token] = 'tenant-B';
reply(1, 200, { token: 'platform-A' });
assert.equal(store[config.storage.token], 'tenant-B');
console.log('S3 OK 返回在途被隐藏收口，迟到回包不覆盖 B');

// 邀请在途离页：迟到重复邀请错误不写隐藏页；重新可见复位 submitting。
requests.length = 0;
store[config.storage.token] = 'tenant-A';
const staffPage = page(staff);
staffPage.onShow();
reply(0, 200, { kind: 'TENANT', roleType: 'OWNER', phoneTail: '8000' });
reply(1, 200, { staff: [], pendingInvitations: [] });
staffPage.submitInvite({ detail: { value: { phone: '13800138000' } } });
assert(requests[2].url.endsWith('/api/tenant/staff/invite'));
staffPage.onHide();
store[config.storage.token] = 'tenant-B';
reply(2, 400, { message: '已有待消费邀请' });
assert.equal(store[config.storage.token], 'tenant-B');
assert.equal(staffPage.data.errorMessage, '');
staffPage.onShow();
assert.equal(staffPage.data.submitting, false);
assert.equal(staffPage.data.pendingInvitations.length, 0);
console.log('S4 OK 邀请在途离页收口，重显不残留 submitting');

// FRONTDESK 只能进工作台，不能出现员工管理入口；直达 staff 也只得到拒绝态。
requests.length = 0;
store[config.storage.token] = 'tenant-frontdesk';
const frontdeskWorkbench = page(workbench);
frontdeskWorkbench.onShow();
reply(0, 200, { kind: 'TENANT', tenantName: 'B诊所', roleType: 'FRONTDESK' });
assert.equal(frontdeskWorkbench.data.isOwner, false);
const navigationCount = navigations.length;
frontdeskWorkbench.openStaff();
assert.equal(navigations.length, navigationCount);
const frontdeskStaff = page(staff);
frontdeskStaff.onShow();
reply(1, 200, { kind: 'TENANT', roleType: 'FRONTDESK' });
assert.equal(frontdeskStaff.data.state, 'error');
assert.equal(frontdeskStaff.data.errorMessage, '仅老板可管理员工');
console.log('S5 OK FRONTDESK 无员工管理入口，直达 staff 被拒绝');

// 服务端已存在 PENDING 的 400 必须原样显示，而非泛化为网络错误。
requests.length = 0;
store[config.storage.token] = 'tenant-owner';
const duplicateInvite = page(staff);
duplicateInvite.onShow();
reply(0, 200, { kind: 'TENANT', roleType: 'OWNER', phoneTail: '8000' });
reply(1, 200, { staff: [], pendingInvitations: [] });
duplicateInvite.submitInvite({ detail: { value: { phone: '13800138000' } } });
reply(2, 400, { message: '已有待消费邀请' });
assert.equal(duplicateInvite.data.errorMessage, '已有待消费邀请');
assert.equal(duplicateInvite.data.submitting, false);
console.log('S6 OK 重复 PENDING 邀请显示已有待消费邀请');

// 员工页不再拼本地身份或本地邀请，完整列表只采纳服务端响应。
requests.length = 0;
store[config.storage.token] = 'tenant-owner';
const serverStaff = page(staff);
serverStaff.onShow();
reply(0, 200, { kind: 'TENANT', roleType: 'OWNER' });
reply(1, 200, {
  staff: [{ phone: '13800138000', roleType: 'OWNER' }, { phone: '13800138001', roleType: 'FRONTDESK' }],
  pendingInvitations: [{ phone: '13800138002', roleType: 'FRONTDESK' }]
});
assert.deepEqual(serverStaff.data.staff, [
  { phone: '13800138000', roleType: 'OWNER' },
  { phone: '13800138001', roleType: 'FRONTDESK' }
]);
assert.deepEqual(serverStaff.data.pendingInvitations, [{ phone: '13800138002', roleType: 'FRONTDESK' }]);
console.log('S7 OK 员工与待加入列表只使用服务端读取模型');

// 管理员兼商户角色：单商户自动进入后仍可进登录确认；多商户选择页也必须展示入口。
requests.length = 0;
store[config.storage.token] = 'platform-admin';
const adminTenants = page(tenants);
adminTenants.onShow();
reply(0, 200, { kind: 'PLATFORM_ADMIN' });
reply(1, 200, [{ tenantId: 1, name: 'A诊所', roleType: 'OWNER' }]);
reply(2, 200, { token: 'tenant-admin' });
const adminWorkbench = page(workbench);
adminWorkbench.onShow();
reply(3, 200, { kind: 'TENANT', tenantName: 'A诊所', roleType: 'OWNER', canConfirmLogin: true });
assert.equal(adminWorkbench.data.canConfirmLogin, true);
adminWorkbench.goLoginConfirm();
assert.equal(navigations.pop(), '/pages/login-confirm/login-confirm');
assert(/wx:elif="{{state === 'ready'}}"[\s\S]*bindtap="goLoginConfirm"/.test(
  fs.readFileSync(require.resolve('../../miniapp/pages/tenants/tenants.wxml'), 'utf8')));
console.log('S8 OK 管理员兼商户角色在单商户和多商户入口均可进入登录确认');

// 单商户首次登录仍自动进入；主动返回带本次页面选择语义，不得立即重新进入。
requests.length = 0;
store[config.storage.token] = 'tenant-single';
const singleWorkbench = page(workbench);
singleWorkbench.onShow();
reply(0, 200, { kind: 'TENANT', tenantName: 'A诊所', roleType: 'OWNER' });
singleWorkbench.backToTenants();
reply(1, 200, { token: 'platform-single' });
assert.equal(store[config.storage.token], 'platform-single');
assert.equal(launches.pop(), '/pages/tenants/tenants?mode=choose');
const returnedTenants = page(tenants);
returnedTenants.onLoad({ mode: 'choose' });
returnedTenants.onShow();
reply(2, 200, { kind: 'PLATFORM' });
reply(3, 200, [{ tenantId: 1, name: 'A诊所', roleType: 'OWNER' }]);
assert.equal(returnedTenants.data.state, 'ready');
assert.equal(requests.length, 4, '主动返回后不得自动 select-tenant');
returnedTenants.selectTenant({ currentTarget: { dataset: { tenantId: 1 } } });
assert(requests[4].url.endsWith('/api/session/select-tenant'));
console.log('S9 OK 单商户主动返回停在选择页，明确点击才再次进入');

// 返回按钮同步防重入：同一 TENANT token 只可换发一次，首个成功 token 必须落库。
requests.length = 0;
store[config.storage.token] = 'tenant-return';
const returningWorkbench = page(workbench);
returningWorkbench.onShow();
reply(0, 200, { kind: 'TENANT', tenantName: 'A诊所', roleType: 'OWNER' });
returningWorkbench.backToTenants();
returningWorkbench.backToTenants();
assert.equal(requests.length, 2, '连点只发一个 back-to-platform');
assert.equal(returningWorkbench.data.returning, true);
reply(1, 200, { token: 'platform-return' });
assert.equal(store[config.storage.token], 'platform-return');
assert.equal(returningWorkbench.data.returning, true, '成功后页面将 reLaunch，不应由迟到回包清空');
console.log('S10 OK 返回轮换防重入且首个成功 token 不丢失');

// 当前请求的 403 才可恢复按钮；离页后的旧请求 401 不得清新会话或跳登录。
requests.length = 0;
store[config.storage.token] = 'tenant-forbidden';
const forbiddenWorkbench = page(workbench);
forbiddenWorkbench.onShow();
reply(0, 200, { kind: 'TENANT', tenantName: 'A诊所', roleType: 'OWNER' });
forbiddenWorkbench.backToTenants();
reply(1, 403, { message: '暂不可返回' });
assert.equal(forbiddenWorkbench.data.returning, false);
assert.equal(forbiddenWorkbench.data.state, 'error');
forbiddenWorkbench.backToTenants();
assert.equal(requests.length, 3, '当前 403 后可重试');

requests.length = 0;
store[config.storage.token] = 'tenant-old';
const staleBack = page(workbench);
staleBack.onShow();
reply(0, 200, { kind: 'TENANT', tenantName: 'A诊所', roleType: 'OWNER' });
staleBack.backToTenants();
staleBack.onHide();
store[config.storage.token] = 'tenant-new';
reply(1, 401, { message: '会话已失效' });
assert.equal(store[config.storage.token], 'tenant-new');
assert(!launches.includes('/pages/index/index'));
console.log('S11 OK 当前失败才恢复，迟到 401 不影响新会话');
