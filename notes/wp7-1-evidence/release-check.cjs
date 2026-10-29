const assert = require('node:assert/strict');
const check = require('../../scripts/loopbase-release-check.cjs');
const config = { baseUrl: 'https://techspacex.tech/loopbase', fakeIdentity: false, fakeMemberAuthorization: false, simIdentities: [], memberFixtures: [] };
const project = { setting: { urlCheck: true } };
assert.equal(check(config, project), true);
assert.equal(check({ ...config, baseUrl: 'https://techspacex.tech:443/loopbase/' }, project), true);
for (const changed of [
  { baseUrl: 'http://techspacex.tech/loopbase' }, { baseUrl: 'https://example.com/loopbase' },
  { baseUrl: 'https://techspacex.tech/' }, { fakeIdentity: true }, { fakeMemberAuthorization: true },
  { memberFixtures: [{}] }, { simIdentities: ['test'] }, { api_key: 'artificial' }
]) assert.throws(() => check({ ...config, ...changed }, project));
assert.throws(() => check(config, { setting: { urlCheck: false } }));
assert.throws(() => check(require('../../miniapp/config.js'), require('../../miniapp/project.config.json')));
console.log('PASS 12 frontend release configuration checks, including explicit default443 and current development configuration rejection.');
