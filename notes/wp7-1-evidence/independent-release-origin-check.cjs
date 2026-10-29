const assert = require('node:assert/strict');
const check = require('../../scripts/loopbase-release-check.cjs');
const base = { baseUrl: 'https://techspacex.tech/loopbase', fakeIdentity: false, fakeMemberAuthorization: false };
const project = { setting: { urlCheck: true } };
assert.equal(check(base, project), true);
const accepted = [];
for (const port of [444, 8443, 18090]) {
  const url = `https://techspacex.tech:${port}/loopbase`;
  try { check({ ...base, baseUrl: url }, project); accepted.push(url); } catch (_) { }
}
console.log(JSON.stringify({ approvedOrigin: 'https://techspacex.tech', unapprovedOriginsAccepted: accepted }, null, 2));
assert.deepEqual(accepted, [], 'P3: release configuration accepts ports outside the approved HTTPS origin');
