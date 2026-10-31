const { execFileSync } = require('node:child_process');
const path = require('node:path');
const root = path.resolve(__dirname,'../..');
const tests = ['wp7-1-real-entry-evidence/entry-page-check.cjs','wp7-1-real-entry-evidence/build-check.cjs','wp7-1-real-entry-evidence/independent-findings-check.cjs',
  'wp2-2-evidence/member-page-check.cjs','wp2-2-evidence/phone-event-check.cjs',
  'wp3-2-evidence/entry-home-check.cjs','wp3-2-evidence/member-home-page-check.cjs','wp3-2-evidence/member-points-page-check.cjs',
  'wp5-3-evidence/notice-entry-check.cjs','wp7-1-evidence/release-check.cjs','wp7-1-evidence/independent-release-origin-check.cjs',
  't7-evidence/t7-miniapp-state-check.js','wp7-1-real-entry-evidence/component-check.cjs'];
for (const test of tests) {
  console.log('RUN',test);
  process.stdout.write(execFileSync(process.execPath,['-r',path.join(root,'notes/wp7-1-real-entry-evidence/page-fixture-config.cjs'),path.join('notes',test)],{cwd:root,encoding:'utf8'}));
}
console.log('PASS',tests.length,'Node scripts; simulated/Page/configuration checks only.');
