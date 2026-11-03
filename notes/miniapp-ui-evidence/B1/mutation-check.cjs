// Mutation regression for structure-check.cjs: each mutation must make the check fail.
// Mutations are applied to the working files one at a time and always restored.
// Usage: node notes/miniapp-ui-evidence/B1/mutation-check.cjs
const assert = require('node:assert/strict');
const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const check = 'notes/miniapp-ui-evidence/B1/structure-check.cjs';
const P = p => `miniapp/pages/${p}/${p}`;
const sub = (from, to) => s => { assert.ok(s.includes(from), `mutation anchor missing: ${from}`);return s.replace(from, to); };
const entryRow = s => s.match(/ {4}<button wx:for="\{\{items\}\}"[^\n]*\n/)[0];
const mutations = [
  // Found by gpt-6.1-sol review (missed by the first version of the check).
  ['drop bare wx:else', P('member-home') + '.wxml', sub('<text wx:else class="lb-hint">暂无未来预约</text>', '<text class="lb-hint">暂无未来预约</text>')],
  ['empty view inside if/elif chain', P('member') + '.wxml', sub('<block wx:elif="{{phoneAvailable}}">', '<view></view><block wx:elif="{{phoneAvailable}}">')],
  ['move list out of !isDetail', P('member-points') + '.wxml', s => { const row = entryRow(s);return s.replace(row, '').replace('  </block>\n', '  </block>\n' + row); }],
  ['close !isDetail block early (order kept)', P('member-points') + '.wxml', s => { const row = entryRow(s);return s.replace('  </block>\n', '').replace(row, '  </block>\n' + row); }],
  ['swap tab toggle branches', P('member-points') + '.wxml', sub("{{tab === 'REWARD' ? 'lb-tab-on' : ''}}", "{{tab === 'REWARD' ? '' : 'lb-tab-on'}}")],
  ['negate tab toggle condition', P('member-points') + '.wxml', sub("{{tab === 'ALL' ? 'lb-tab-on' : ''}}", "{{tab !== 'ALL' ? 'lb-tab-on' : ''}}")],
  // Original author mutations.
  ['change disabled expression', P('member-points') + '.wxml', sub('disabled="{{busy}}"', 'disabled="{{!busy}}"')],
  ['change event handler', P('member-points') + '.wxml', sub('bindtap="goHome"', 'bindtap="back"')],
  ['mix in old class', P('member-points') + '.wxml', sub('class="lb-btn" aria-label="返回上一页"', 'class="lb-btn back" aria-label="返回上一页"')],
  ['change visible text', P('member-points') + '.wxml', sub('>本人首页</button>', '>首页</button>')],
  ['wx:else to wx:if', P('member-home') + '.wxml', sub('<text wx:else class="lb-hint">{{visitError', '<text wx:if="{{true}}" class="lb-hint">{{visitError')],
  ['append unscoped wxss rule', P('member-points') + '.wxss', s => s + '\nbutton{color:red}\n'],
  ['edit original wxss rule', P('member') + '.wxss', sub('18rpx', '20rpx')],
];
const run = () => spawnSync(process.execPath, [check], { encoding: 'utf8' });
assert.equal(run().status, 0, 'structure-check must pass before mutation');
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
