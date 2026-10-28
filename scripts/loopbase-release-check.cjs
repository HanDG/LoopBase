const fs = require('node:fs');
const path = require('node:path');
function check(config, project) {
  const url = new URL(config.baseUrl);
  if (url.protocol !== 'https:' || url.hostname !== 'techspacex.tech' || url.pathname.replace(/\/$/, '') !== '/loopbase' || url.search || url.hash || url.username || url.password)
    throw Error('Expected approved HTTPS LoopBase route');
  if (config.fakeIdentity !== false || config.fakeMemberAuthorization !== false ||
      (config.memberFixtures || []).length || (config.simIdentities || []).length)
    throw Error('Simulated identity/authorization fixtures cannot ship');
  if (project.setting?.urlCheck !== true) throw Error('Legal-domain checking must be enabled');
  function credentials(value) {
    if (value && typeof value === 'object') for (const [key, item] of Object.entries(value)) {
      if (/secret|api[-_]?key|password/i.test(key)) throw Error('Credential field in frontend configuration');
      credentials(item);
    }
  }
  credentials(config);
  return true;
}
module.exports = check;
if (require.main === module) {
  try {
    if (process.argv.length !== 4) throw Error('Usage: node loopbase-release-check.cjs config.js project.config.json');
    check(require(path.resolve(process.argv[2])), JSON.parse(fs.readFileSync(process.argv[3], 'utf8').replace(/^\uFEFF/, '')));
    console.log('PASS frontend release configuration; no credentials printed. Does not upload or prove real authorization.');
  } catch (error) { console.error(error.message); process.exitCode = 1; }
}
