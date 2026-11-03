// Companion to notes/wp6-2-evidence/booked-label-check.cjs (kept unchanged).
// The historical script anchors on the old class names "section-title" / "preview", which B3 replaced.
// Same five assertions; the class attribute in the anchors is generalised, and the preview anchor is pinned to its
// expression start (item.actualCompletedDate) because other <text wx:if="{{!templates}}"> tags no longer differ by class. Runs on both the base and the working file.
// Usage: node notes/miniapp-ui-evidence/B2-B4/booked-label-check.cjs [baseCommit]
const assert = require('node:assert/strict'), fs = require('node:fs'), vm = require('node:vm'), { execFileSync } = require('node:child_process');
const file = 'miniapp/pages/visit-plans/visit-plans.wxml', base = process.argv[2] || 'd82d4a4';
function run(label, source) {
  function expression(scope, form = false) {
    const pattern = form ? /<text wx:if="{{!templates}}" class="[^"]*">{{(item\.actualCompletedDate[^<]*?)}}<\/text>/ : /<text class="[^"]*">当前：{{detail.current.title}}<\/text><text(?: class="[^"]*")?>{{([^<]*?)}}<\/text>/;
    const match = source.match(pattern);assert.ok(match, `${label}: current step time expression reachable`);return vm.runInNewContext(match[1], scope);
  }
  const detail = { currentStepId: '2', current: { expectedDate: '2026-11-01' }, bookedAppointment: { stepId: '2', date: '2026-10-31', time: '13:00' } };
  assert.equal(expression({ detail }), '已预约 2026-10-31 13:00');
  assert.equal(expression({ templates: false, detail, item: { id: '2', previewDate: '2026-11-01' } }, true), '已预约 2026-10-31 13:00');
  detail.bookedAppointment.stepId = '1';assert.equal(expression({ detail }), '预计 2026-11-01，尚未预约');
  detail.bookedAppointment = null;assert.equal(expression({ detail }), '预计 2026-11-01，尚未预约');
  assert.equal(expression({ templates: false, detail, item: { actualCompletedDate: '2026-10-25' } }, true), '实际完成 2026-10-25');
  return [source.match(/<text class="[^"]*">当前：{{detail.current.title}}<\/text><text(?: class="[^"]*")?>{{([^<]*?)}}<\/text>/)[1], source.match(/<text wx:if="{{!templates}}" class="[^"]*">{{(item\.actualCompletedDate[^<]*?)}}<\/text>/)[1]];
}
const before = run(`base ${base}`, execFileSync('git', ['show', `${base}:${file}`], { encoding: 'utf8' }));
const after = run('working', fs.readFileSync(file, 'utf8'));
assert.deepEqual(after, before, 'label expressions differ from base');
console.log(`PASS base ${base} and working visit-plans.wxml: same current-step/preview label expressions; booking-priority assertions hold on both.`);
