const fs = require('node:fs');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const source = fs.readFileSync('backend/src/main/resources/static/api.js', 'utf8');
(async () => {
  for (const [pathname, expected] of [['/loopbase/login.html', '/loopbase/api/me'], ['/login.html', '/api/me']]) {
    let actual, token = 'original';
    const context = { location: { pathname }, localStorage: { getItem: () => token, removeItem: () => { token = null; } },
      fetch: async path => { actual = path; return { ok: true, status: 200, json: async () => ({}) }; } };
    vm.runInNewContext(source, context);
    await context.api('/api/me'); assert.equal(actual, expected);
    context.fetch = async () => { token = 'new-session'; return { ok: false, status: 401, json: async () => ({ message: 'expired' }) }; };
    await assert.rejects(context.api('/api/me'), /expired/); assert.equal(token, 'new-session');
  }
  console.log('PASS 4 PC prefix/root-path and late401 token-ownership checks.');
})().catch(error => { console.error(error); process.exitCode = 1; });
