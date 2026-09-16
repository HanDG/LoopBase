#!/usr/bin/env node
/* T12 页面异步归属最小自检：node 直跑，mock wx/Page。
 * 运行：node notes/t12-evidence/t12-miniapp-profile-state-check.js
 * 覆盖：profile 页 /api/me 与换号提交在途时隐藏或身份切换，迟到回包不得换回旧会话、
 * 覆写新身份的页面状态或清掉新 token；401 归属跳转；防重入。若 success/fail 回调
 * 缺少 _isCurrent/_canHandleFailure 守卫，S2/S3/S6 会失败（迟到回包写隐藏页、
 * 清新 token、触发跳转）。 */
const assert = require('assert');

const store = {};
const requests = [];
const launches = [];
const navigations = [];
let pageDef;
global.Page = def => { pageDef = def; };
global.wx = {
  getStorageSync: key => store[key] || '',
  setStorageSync: (key, value) => { store[key] = value; },
  removeStorageSync: key => { delete store[key]; },
  request: options => requests.push(options),
  reLaunch: options => launches.push(options.url),
  navigateTo: options => navigations.push(options.url),
  showToast: () => {}
};

const config = require('../../miniapp/config.js');
require('../../miniapp/pages/profile/profile.js');
const profile = pageDef;
require('../../miniapp/pages/workbench/workbench.js');
const workbench = pageDef;

function page(def) {
  const instance = Object.assign({}, def, { data: JSON.parse(JSON.stringify(def.data)) });
  instance.setData = patch => Object.assign(instance.data, patch);
  return instance;
}

function reply(index, statusCode, data) {
  requests[index].success({ statusCode, data });
}

// 无 token 进入：不发请求，直接回登录页。
requests.length = 0;
launches.length = 0;
const noToken = page(profile);
noToken.onShow();
assert.equal(requests.length, 0, '无 token 不得发请求');
assert.equal(launches.pop(), '/pages/index/index');
console.log('S1 OK 无 token 进入直接回登录页');

// /api/me 在途后隐藏并切身份：迟到回包不得写 ready/phoneTail。
requests.length = 0;
store[config.storage.token] = 'tenant-A';
const loading = page(profile);
loading.onShow();
loading.onHide();
store[config.storage.token] = 'tenant-B';
reply(0, 200, { kind: 'TENANT', phoneTail: '8000' });
assert.equal(loading.data.state, 'loading', '迟到 /api/me 不得写隐藏页状态');
assert.equal(loading.data.phoneTail, '');
console.log('S2 OK 加载在途隐藏切身份，迟到回包不写状态');

// 换号提交在途后隐藏并切身份：迟到成功回包不得清输入、写成功、触发重载或跳转。
requests.length = 0;
store[config.storage.token] = 'tenant-A';
const changing = page(profile);
changing.onShow();
reply(0, 200, { kind: 'TENANT', phoneTail: '2001' });
changing.setData({ newPhone: '13800012009' });
changing.submitChangePhone({ detail: { value: { newPhone: '13800012009' } } });
assert(requests[1].url.endsWith('/api/identity/phone'));
assert.deepEqual(requests[1].data, { newPhone: '13800012009' });
assert.equal(changing.data.submitting, true);
changing.submitChangePhone({ detail: { value: { newPhone: '13800012009' } } });
assert.equal(requests.length, 2, '提交在途不得重复发起');
changing.onHide();
store[config.storage.token] = 'tenant-B';
reply(1, 200, { ok: true });
assert.equal(changing.data.newPhone, '13800012009', '迟到成功不得清输入');
assert.equal(changing.data.successMessage, '', '迟到成功不得写隐藏页');
assert.equal(requests.length, 2, '迟到成功不得触发 loadProfile 重载');
assert.equal(launches.length, 0, '迟到成功不得跳转');
console.log('S3 OK 提交在途隐藏切身份，迟到成功回包不覆写（含防重入）');

// 提交在途回 400：服务端消息原样显示，submitting 复位。
requests.length = 0;
store[config.storage.token] = 'tenant-A';
const occupied = page(profile);
occupied.onShow();
reply(0, 200, { kind: 'TENANT', phoneTail: '2001' });
occupied.submitChangePhone({ detail: { value: { newPhone: '13800012002' } } });
reply(1, 400, { message: '新手机号已被其他账号使用，如属同一人请联系平台处理' });
assert.equal(occupied.data.errorMessage, '新手机号已被其他账号使用，如属同一人请联系平台处理');
assert.equal(occupied.data.submitting, false);
console.log('S4 OK 占用拒绝显示服务端消息并复位 submitting');

// 本会话 401（token 已被封装清除）：回登录页。
requests.length = 0;
launches.length = 0;
store[config.storage.token] = 'tenant-A';
const expired = page(profile);
expired.onShow();
reply(0, 200, { kind: 'TENANT', phoneTail: '2001' });
expired.submitChangePhone({ detail: { value: { newPhone: '13800012009' } } });
reply(1, 401, { message: '需要有效会话' });
assert.equal(store[config.storage.token], undefined, '401 清除本请求 token');
assert.equal(launches.pop(), '/pages/index/index');
console.log('S5 OK 本会话 401 清 token 后回登录页');

// 已切身份 B 后迟到的 401：不得清 B、不得跳转。
requests.length = 0;
launches.length = 0;
store[config.storage.token] = 'tenant-A';
const stale = page(profile);
stale.onShow();
reply(0, 200, { kind: 'TENANT', phoneTail: '2001' });
stale.submitChangePhone({ detail: { value: { newPhone: '13800012009' } } });
stale.onHide();
store[config.storage.token] = 'tenant-B';
reply(1, 401, { message: '需要有效会话' });
assert.equal(store[config.storage.token], 'tenant-B', '迟到 401 不得清新身份 token');
assert.equal(launches.length, 0, '迟到 401 不得跳转');
assert.equal(stale.data.errorMessage, '', '迟到 401 不得写隐藏页');
console.log('S6 OK 身份已切换的迟到 401 不清新 token 不跳转');

// 成功路径：清输入、写成功、loadProfile(true) 重载新尾号且保留成功提示。
requests.length = 0;
store[config.storage.token] = 'tenant-A';
const happy = page(profile);
happy.onShow();
reply(0, 200, { kind: 'TENANT', phoneTail: '2001' });
happy.submitChangePhone({ detail: { value: { newPhone: '13800012009' } } });
reply(1, 200, { ok: true });
assert(requests[2].url.endsWith('/api/me'), '成功后须重载尾号');
reply(2, 200, { kind: 'TENANT', phoneTail: '2009' });
assert.equal(happy.data.phoneTail, '2009');
assert.equal(happy.data.newPhone, '');
assert.equal(happy.data.successMessage, '手机号已更新');
console.log('S7 OK 成功后重载新尾号并保留成功提示');

// 本地校验失败：不发起请求。
requests.length = 0;
store[config.storage.token] = 'tenant-A';
const invalid = page(profile);
invalid.onShow();
reply(0, 200, { kind: 'TENANT', phoneTail: '2001' });
invalid.submitChangePhone({ detail: { value: { newPhone: '123' } } });
assert.equal(requests.length, 1, '校验失败不得发起换号请求');
assert.equal(invalid.data.errorMessage, '请输入正确的手机号');
console.log('S8 OK 非法手机号本地拒绝不发请求');

// 工作台「我的」入口跳 profile。
requests.length = 0;
store[config.storage.token] = 'tenant-A';
const workbenchPage = page(workbench);
workbenchPage.onShow();
reply(0, 200, { kind: 'TENANT', tenantName: 'A诊所', roleType: 'OWNER' });
workbenchPage.openProfile();
assert.equal(navigations.pop(), '/pages/profile/profile');
console.log('S9 OK 工作台「我的」入口跳转 profile');

console.log('T12 profile 页异步归属自检全部通过');
