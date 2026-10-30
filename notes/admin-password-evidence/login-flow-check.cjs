const fs = require('node:fs');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const source = fs.readFileSync('backend/src/main/resources/static/admin-login.js', 'utf8');
const html = fs.readFileSync('backend/src/main/resources/static/login.html', 'utf8');
const forms = [...html.matchAll(/<form\b[^>]*>/g)].map(match => match[0]);
assert.equal(forms.length, 2);
for (const form of forms) assert.match(form, /method="post"/, 'Script failure must never submit a password in the URL');
function page() {
  let token = null;
  const elements = new Map(), events = {}, requests = [], navigations = [];
  const element = id => {
    if (!elements.has(id)) elements.set(id, { value: '', hidden: false, disabled: false, type: 'password',
      textContent: '', handlers: {}, attrs: {}, focus() {}, reportValidity() { return true; },
      addEventListener(name, handler) { this.handlers[name] = handler; },
      setAttribute(name, value) { this.attrs[name] = value; } });
    return elements.get(id);
  };
  const context = { TOKEN_KEY: 'loopbase_token',
    document: { getElementById: element, querySelectorAll: () => [] },
    localStorage: { getItem: () => token, setItem: (key,value) => { token = value; } },
    location: { assign: path => navigations.push(path) },
    window: { addEventListener: (name, fn) => { events[name] = fn; } },
    api: (path, options) => new Promise((resolve, reject) => requests.push({path, options, resolve, reject})) };
  element('username').value = 'admin'; element('password').value = '123456';
  element('change-view').hidden = true;
  vm.runInNewContext(source, context);
  const submit = id => element(id).handlers.submit({preventDefault() {}});
  return {element, events, requests, navigations, submit, token: () => token, replace: value => { token = value; }};
}
(async () => {
  let checks = 0;
  async function firstChange(p) {
    const pending = p.submit('login-form');
    p.requests.at(-1).resolve({requiresPasswordChange: true}); await pending;
    assert.equal(p.token(), null); assert.equal(p.element('change-view').hidden, false);
  }
  {
    const p = page(); await firstChange(p);
    p.element('new-password').value = 'Synthetic-New-Password'; p.element('confirm-password').value = 'different';
    await p.submit('change-form'); assert.equal(p.requests.length, 1);
    assert.match(p.element('change-error').textContent, /不一致/);
    p.element('confirm-password').value = 'Synthetic-New-Password';
    const change = p.submit('change-form'); await p.submit('change-form');
    assert.equal(p.requests.length, 2); assert.equal(p.requests[1].options.needAuth, false);
    assert.equal(p.requests[1].options.body.currentPassword, '123456');
    p.requests[1].resolve({token: 'changed', requiresPasswordChange: false}); await change;
    assert.equal(p.token(), 'changed'); assert.deepEqual(p.navigations, ['dashboard.html']);
    assert.equal(p.element('new-password').value, ''); checks++;
  }
  for (const result of ['success', 'error']) {
    const p = page(); await firstChange(p);
    p.element('new-password').value = p.element('confirm-password').value = 'Synthetic-New-Password';
    const old = p.submit('change-form'); p.element('back-login').handlers.click();
    assert.equal(p.element('change-view').hidden, true); assert.equal(p.element('password').value, '');
    p.element('password').value = 'Synthetic-New-Password';
    const newer = p.submit('login-form');
    p.requests[2].resolve({token: 'new-owner', requiresPasswordChange: false}); await newer;
    if (result === 'success') p.requests[1].resolve({token: 'old-owner'});
    else p.requests[1].reject(new Error('old failure'));
    await old; assert.equal(p.token(), 'new-owner'); assert.deepEqual(p.navigations, ['dashboard.html']); checks++;
  }
  for (const boundary of ['pagehide', 'storage']) {
    const p = page(); const old = p.submit('login-form');
    p.events[boundary]({key: 'loopbase_token'});
    p.requests[0].resolve({token: 'stale', requiresPasswordChange: false}); await old;
    assert.equal(p.token(), null); assert.equal(p.navigations.length, 0);
    assert.equal(p.element('change-view').hidden, true); assert.equal(p.element('login-submit').disabled, false); checks++;
  }
  {
    const p = page(); const old = p.submit('login-form');
    p.replace('another-tab'); p.requests[0].resolve({token: 'stale'}); await old;
    assert.equal(p.token(), 'another-tab'); assert.equal(p.navigations.length, 0); checks++;
  }
  {
    const p = page(); const old = p.submit('login-form'); await p.submit('login-form');
    assert.equal(p.requests.length, 1); p.requests[0].reject(Object.assign(new Error('凭据不正确'), {status: 401}));
    await old; assert.match(p.element('login-error').textContent, /凭据不正确/);
    assert.equal(p.element('password').value, '123456'); assert.equal(p.element('login-submit').disabled, false); checks++;
  }
  console.log(`PASS ${checks} password UI ownership/first-change/error/duplicate checks; no timers or retries are scheduled.`);
})().catch(error => { console.error(error); process.exitCode = 1; });
