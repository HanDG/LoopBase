// Mutation regression for B2-B4 structure-check.cjs: every mutation must make the check fail.
// Mutations are applied to working files one at a time and always restored (verified by content at the end).
// Usage: node notes/miniapp-ui-evidence/B2-B4/mutation-check.cjs
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const check = 'notes/miniapp-ui-evidence/B2-B4/structure-check.cjs';
const W = p => `miniapp/${p}.wxml`, S = p => `miniapp/${p}.wxss`;
const P = { patients: 'pages/patients/patients', points: 'pages/points/points', exchanges: 'pages/exchanges/exchanges', 'visit-plans': 'pages/visit-plans/visit-plans', notices: 'pages/notices/notices', briefing: 'pages/briefing/briefing', 'ai-summary': 'components/ai-summary/ai-summary', index: 'pages/index/index', tenants: 'pages/tenants/tenants', staff: 'pages/staff/staff', profile: 'pages/profile/profile' };
// Replace the first regex match; fail loudly when the anchor is missing so a mutation can never silently be a no-op.
const re = (pattern, to) => s => { const m = s.match(pattern);assert.ok(m, `mutation anchor missing: ${pattern}`);return typeof to === 'function' ? s.slice(0, m.index) + to(...m) + s.slice(m.index + m[0].length) : s.replace(pattern, to); };
// Moves the last behaviour-free-after child out of its conditional parent: keeps tag order, changes scope only.
const hoistLastChild = parentPattern => s => {
  const m = s.match(parentPattern);assert.ok(m, `scope anchor missing: ${parentPattern}`);
  const name = m[1], start = m.index;let depth = 0, i = start;const tagRe = new RegExp(`<(/?)${name}\\b[^>]*?(/?)>`, 'g');tagRe.lastIndex = start;
  for (let t; (t = tagRe.exec(s));) { if (t[2]) continue;depth += t[1] ? -1 : 1;if (!depth) { i = t.index;break; } }
  const inner = s.slice(start, i), close = `</${name}>`;
  const lastOpen = inner.lastIndexOf('<button');assert.ok(lastOpen > 0, 'scope mutation needs a trailing <button> in the parent');
  const endBtn = inner.indexOf('</button>', lastOpen) + '</button>'.length;assert.ok(endBtn > lastOpen && !/bind|wx:|data-|disabled/.test(inner.slice(endBtn)), 'trailing button must be last behaviour node');
  return s.slice(0, start) + inner.slice(0, lastOpen) + inner.slice(endBtn) + close + inner.slice(lastOpen, endBtn) + s.slice(i + close.length);
};
const mutations = [
  // WXML behaviour
  ['patients: drop a bare wx:else', W(P.patients), re(/\swx:else(?=[\s>\/])/, '')],
  ['notices: empty view before an elif/else', W(P.notices), re(/<([a-z-]+)(?=[^>]*\swx:(?:elif|else)[\s=>\/])/, (m0) => '<view></view>' + m0)],
  ['briefing: swap Tab toggle branches', W(P.briefing), re(/\?\s*'(lb-tab-on)'\s*:\s*''/, "? '' : '$1'")],
  ['points: negate a toggle condition', W(P.points), re(/\{\{(tab|filter) === /, '{{$1 !== ')],
  ['ai-summary: flip the collapsed toggle', W(P['ai-summary']), re(/\{\{expanded \? '' : '([^']+)'\}\}/, "{{expanded ? '$1' : ''}}")],
  ['exchanges: change a disabled expression', W(P.exchanges), re(/disabled="\{\{/, 'disabled="{{!')],
  ['staff: lb-btn-off on a button without disabled', W(P.staff), re(/<button(?![^>]*disabled)([^>]*?)class="/, '<button$1class="lb-btn-off ')],
  ['visit-plans: rename an event handler', W(P['visit-plans']), re(/bindtap="([A-Za-z]+)"/, 'bindtap="$1X"')],
  ['points: drop a data-* attribute', W(P.points), re(/\sdata-[a-z-]+="[^"]*"/, '')],
  ['tenants: change hover-class', W(P.tenants), re(/hover-class="[^"]*"/, 'hover-class="tenants__x"')],
  ['index: mix in an old class', W(P.index), re(/class="lb-ui lb-page"/, 'class="lb-ui lb-page page"')],
  ['index: change visible text', W(P.index), re(/>([^<>{}\s]*[\u4e00-\u9fa5][^<>{}]*)</, (m0, t) => '>' + t + '改<')],
  ['patients: root without lb-page', W(P.patients), re(/class="lb-ui lb-page"/, 'class="lb-ui"')],
  ['briefing: dynamic class outside a ternary', W(P.briefing), re(/class="lb-ui lb-page"/, 'class="lb-ui lb-page {{tab}}"')],
  ['notices: move last button out of its conditional (order kept)', W(P.notices), hoistLastChild(/<(view|block)\b[^>]*wx:if="[^"]*"[^>]*>(?=(?:(?!<\/?(?:view|block)\b)[\s\S])*<button)/)],
  // WXSS / scope
  ['patients.wxss: edit an original (imported) rule', S(P.patients), re(/\d+rpx/, m0 => (parseInt(m0) + 1) + 'rpx')],
  ['notices.wxss: append an element selector', S(P.notices), s => s + '\ntext{color:red}\n'],
  ['points.wxss: append another unit prefix', S(P.points), s => s + '\n.patients__x{color:red}\n'],
  ['exchanges.wxss: change the @import', S(P.exchanges), re(/@import "[^"]+";/, '@import "../member/member.wxss";')],
  ['ai-summary.wxss: unscoped class rule', S(P['ai-summary']), s => s + '\n.collapsed{color:red}\n'],
  ['tenants.wxss: modify the kept hover-class rule', S(P.tenants), re(/(\.tenants-page__merchant--hover\s*\{)/, '$1color:red;')],
  ['tenants.wxss: global button::after', S(P.tenants), s => s + '\nbutton::after{border:none}\n'],
  // Files outside WXML/WXSS
  ['profile.js changed', `miniapp/${P.profile}.js`, s => s + '\n// x\n'],
  ['workbench.wxml uses a B2-B4 prefix', 'miniapp/pages/workbench/workbench.wxml', re(/class="lb-ui lb-page"/, 'class="lb-ui lb-page notices__x"')],
];
const run = () => spawnSync(process.execPath, [check], { encoding: 'utf8' });
const first = run();
assert.equal(first.status, 0, 'structure-check must pass before mutation:\n' + first.stderr);
let caught = 0;
for (const [name, file, mutate] of mutations) {
  const original = fs.readFileSync(file, 'utf8');
  try {
    const mutated = mutate(original);
    assert.notEqual(mutated, original, `${name}: mutation had no effect`);
    fs.writeFileSync(file, mutated);
    const r = run();
    assert.notEqual(r.status, 0, `${name}: NOT caught`);
    caught++;
    console.log(`caught: ${name} -> ${(r.stderr.match(/AssertionError[^:]*: ([^\n]*)/) || [, 'failed'])[1]}`);
  } finally { fs.writeFileSync(file, original); }
}
assert.equal(run().status, 0, 'structure-check must pass after restore');
console.log(`PASS ${caught}/${mutations.length} mutations caught; files restored.`);
