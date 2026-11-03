// B2–B4 static equivalence: compares the 10 pages + ai-summary against a base commit (default d82d4a4, product = 72a11c1).
// Usage: node notes/miniapp-ui-evidence/B2-B4/structure-check.cjs [baseCommit] [unit ...]
// Generalised from notes/miniapp-ui-evidence/B1/structure-check.cjs (tree parse, bare attributes, scope, if/elif/else chain, dynamic class).
const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const args = process.argv.slice(2);
const base = args[0] && !/^[a-z-]+$/.test(args[0]) ? args.shift() : 'd82d4a4';
// imported: other pages @import this wxss, so its original rules must stay byte-for-byte as a prefix.
const units = {
  patients: { batch: 'B2', path: 'pages/patients/patients', prefix: 'patients', imported: true },
  points: { batch: 'B2', path: 'pages/points/points', prefix: 'points' },
  exchanges: { batch: 'B2', path: 'pages/exchanges/exchanges', prefix: 'exchanges' },
  'visit-plans': { batch: 'B3', path: 'pages/visit-plans/visit-plans', prefix: 'visit-plans' },
  notices: { batch: 'B3', path: 'pages/notices/notices', prefix: 'notices', imported: true },
  briefing: { batch: 'B3', path: 'pages/briefing/briefing', prefix: 'briefing' },
  'ai-summary': { batch: 'B3', path: 'components/ai-summary/ai-summary', prefix: 'ai-summary', component: true },
  index: { batch: 'B4', path: 'pages/index/index', prefix: 'index' },
  tenants: { batch: 'B4', path: 'pages/tenants/tenants', prefix: 'tenants' },
  staff: { batch: 'B4', path: 'pages/staff/staff', prefix: 'staff' },
  profile: { batch: 'B4', path: 'pages/profile/profile', prefix: 'profile' },
};
// Visible-text removals allowed: the "›" glyph replaced by the CSS .lb-chevron on row buttons.
const allowedTextRemovals = ['›'];
const selected = args.length ? args : Object.keys(units);
for (const u of selected) assert.ok(units[u], `unknown unit ${u}`);
const show = file => execFileSync('git', ['show', `${base}:${file}`], { encoding: 'utf8' });
const tag = /<(\/?)([a-z-]+)\b((?:[^>"']|"[^"]*"|'[^']*')*?)(\/?)>/g;
const attr = /([a-zA-Z:_-]+)="([^"]*)"/g;
function parse(src) {
  src = src.replace(/<!--[\s\S]*?-->/g, '');
  const tags = [], text = [], root = { children: [] }, stack = [root];let last = 0;
  for (const m of src.matchAll(tag)) {
    text.push(src.slice(last, m.index));last = m.index + m[0].length;
    if (m[1]) { const i = stack.map(n => n.name).lastIndexOf(m[2]);if (i > 0) stack.length = i;continue; }
    const attrs = {};for (const a of m[3].matchAll(attr)) attrs[a[1]] = a[2];
    for (const b of m[3].replace(/[a-zA-Z:_-]+="[^"]*"/g, ' ').replace(/'[^']*'/g, ' ').matchAll(/[a-zA-Z:_-]+/g)) attrs[b[0]] = '';
    const parent = stack[stack.length - 1], t = { name: m[2], attrs, parent, prev: parent.children[parent.children.length - 1], children: [] };
    parent.children.push(t);tags.push(t);
    if (!m[4]) stack.push(t);
  }
  text.push(src.slice(last));
  return { tags, roots: root.children, text: text.join('\u0000').split('\u0000').map(s => s.trim()).filter(Boolean) };
}
const behavioural = t => Object.entries(t.attrs).filter(([k]) => k !== 'class').sort(([a], [b]) => a.localeCompare(b)).map(([k, v]) => k + '=' + v).join(' ');
const signature = t => t.name + ' ' + behavioural(t);
const count = list => list.reduce((m, x) => m.set(x, (m.get(x) || 0) + 1), new Map());
function diff(a, b) { const out = [], ca = count(a), cb = count(b);for (const [k, n] of ca) if ((cb.get(k) || 0) !== n) out.push(`${k} (${n} -> ${cb.get(k) || 0})`);for (const [k, n] of cb) if (!ca.has(k)) out.push(`${k} (0 -> ${n})`);return out; }
const allWxml = execFileSync('git', ['ls-files', 'miniapp/**/*.wxml'], { encoding: 'utf8' }).trim().split('\n');
const summary = [];
for (const u of selected) {
  const { path, prefix, component, imported, batch } = units[u];
  const file = `miniapp/${path}.wxml`;
  const before = parse(show(file)), after = parse(fs.readFileSync(file, 'utf8'));
  const withBehaviour = list => list.filter(t => behavioural(t)).map(signature);
  // 1. Every tag that carries behaviour (non-class attributes) keeps the same name and attributes; only class may change.
  assert.deepEqual(diff(withBehaviour(before.tags), withBehaviour(after.tags)), [], `${u}: behaviour-bearing tags changed`);
  // 2. Order of behaviour-bearing tags is unchanged.
  assert.deepEqual(withBehaviour(after.tags), withBehaviour(before.tags), `${u}: behaviour-bearing tag order changed`);
  // 2a. Same chain of behaviour-bearing ancestors (condition/loop scope).
  const scoped = list => list.filter(t => behavioural(t)).map(t => { const path = [];for (let p = t.parent; p && p.name; p = p.parent) if (behavioural(p)) path.unshift(signature(p));return path.concat(signature(t)).join(' > '); });
  assert.deepEqual(scoped(after.tags), scoped(before.tags), `${u}: condition/loop scope changed`);
  // 2b. wx:elif / wx:else keep the same immediately preceding sibling.
  const chains = list => list.filter(t => 'wx:elif' in t.attrs || 'wx:else' in t.attrs).map(t => (t.prev ? signature(t.prev) : '<none>') + ' => ' + signature(t));
  assert.deepEqual(chains(after.tags), chains(before.tags), `${u}: wx:if/elif/else chain changed`);
  // 2c. Dynamic class toggles other than lb-btn-off keep the same condition and the same non-empty branch, on the same tag.
  const toggle = /\{\{\s*(.*?)\s*\?\s*'([^']*)'\s*:\s*'([^']*)'\s*\}\}/g;
  const toggles = list => list.flatMap(t => [...(t.attrs.class || '').matchAll(toggle)].filter(m => m[2] !== 'lb-btn-off').map(m => `${signature(t)} :: ${m[1]} ? ${m[2] ? 'X' : '-'} : ${m[3] ? 'X' : '-'}`));
  assert.deepEqual(toggles(after.tags), toggles(before.tags), `${u}: dynamic class condition changed`);
  // 2d. No class expression other than ternary toggles (keeps 2c exhaustive).
  for (const t of after.tags) assert.equal((t.attrs.class || '').replace(toggle, '').includes('{{'), false, `${u}: unsupported class expression on ${signature(t)}`);
  // 3. Visible text identical after removing the allowed glyphs.
  const strip = s => allowedTextRemovals.reduce((x, g) => x.split(g).join(''), s).replace(/\s+/g, '');
  assert.equal(after.text.map(strip).join('|').replace(/\|+/g, '|'), before.text.map(strip).join('|').replace(/\|+/g, '|'), `${u}: visible text changed`);
  // 4. Only lb- and unit-prefixed classes; page roots are lb-ui lb-page, component roots carry lb-ui.
  const own = new RegExp(`^(lb-[a-z0-9-]+|${prefix}__[a-z0-9-]+)$`);
  const classes = after.tags.flatMap(t => (t.attrs.class || '').replace(/\{\{[^}]*\}\}/g, ' ').split(/\s+/).filter(Boolean));
  const dynamic = after.tags.flatMap(t => [...(t.attrs.class || '').matchAll(/\?\s*'([^']*)'\s*:\s*'([^']*)'/g)].flatMap(m => (m[1] + ' ' + m[2]).split(/\s+/)).filter(Boolean));
  for (const c of classes.concat(dynamic)) assert.match(c, own, `${u}: unexpected class ${c}`);
  for (const r of after.roots) { const rc = (r.attrs.class || '').split(/\s+/);assert.ok(rc.includes('lb-ui') && (component || rc.includes('lb-page')), `${u}: root ${signature(r)} must carry ${component ? 'lb-ui' : 'lb-ui lb-page'}`); }
  // 5. disabled <-> lb-btn-off with the identical expression, both ways.
  let pairs = 0;
  const offFor = d => `{{${d.slice(2, -2)} ? 'lb-btn-off' : ''}}`;
  for (const t of after.tags) {
    const d = t.attrs.disabled, c = t.attrs.class || '';
    if (t.name === 'button' && d !== undefined) { assert.ok(/^\{\{.*\}\}$/.test(d) ? c.includes(offFor(d)) : /(^|\s)lb-btn-off(\s|$)/.test(c), `${u}: ${signature(t)} lacks matching lb-btn-off`);pairs++; }
    if (c.includes('lb-btn-off')) assert.ok(d !== undefined && (!/^\{\{.*\}\}$/.test(d) || c.includes(offFor(d))), `${u}: lb-btn-off without identical disabled on ${signature(t)}`);
  }
  // 6. Pure-style task: JS and JSON untouched.
  for (const ext of ['js', 'json']) assert.equal(execFileSync('git', ['diff', '--name-only', base, '--', `miniapp/${path}.${ext}`], { encoding: 'utf8' }).trim(), '', `${u}.${ext} changed`);
  // 7. WXSS: @import lines unchanged (component may add ../../app.wxss); imported files keep old rules as a byte prefix,
  //    otherwise old rules are kept verbatim or deleted; every new selector is scoped to the unit prefix.
  const wxssFile = `miniapp/${path}.wxss`, oldCss = show(wxssFile), nowCss = fs.readFileSync(wxssFile, 'utf8');
  const imports = s => [...s.matchAll(/@import\s+"([^"]+)";/g)].map(m => m[1]);
  const extraImports = component ? ['../../app.wxss'] : [];
  assert.deepEqual(imports(nowCss).filter(i => !extraImports.includes(i)), imports(oldCss), `${wxssFile}: @import changed`);
  const rules = s => [...s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/@import[^;]*;/g, '').matchAll(/([^{}]+)\{([^{}]*)\}/g)].map(m => ({ sel: m[1].trim().replace(/\s+/g, ' '), body: m[2].trim().replace(/\s+/g, ' ') }));
  const media = /@media[^{]*\{((?:[^{}]*\{[^{}]*\})*)\s*\}/g;
  const flatRules = s => { s = s.replace(/\/\*[\s\S]*?\*\//g, '');return rules(s.replace(media, '')).concat([...s.matchAll(media)].flatMap(m => rules(m[1]))); };
  const scopedSel = new RegExp(`^\\.${prefix}__[a-z0-9-]+((\\.|\\s+\\.)(lb-|${prefix}__)[a-z0-9-]+)*(::after)?$`);
  let appended;
  if (imported) {
    assert.ok(nowCss.startsWith(oldCss.replace(/\n$/, '')), `${wxssFile}: existing rules changed (imported by other pages)`);
    appended = flatRules(nowCss.slice(oldCss.replace(/\n$/, '').length));
  } else {
    const oldSet = new Set(flatRules(oldCss).map(r => r.sel + '{' + r.body + '}'));
    appended = flatRules(nowCss).filter(r => !oldSet.has(r.sel + '{' + r.body + '}'));
  }
  for (const r of appended) for (const part of r.sel.split(',')) assert.match(part.trim(), scopedSel, `${wxssFile}: unscoped or modified selector "${part.trim()}"`);
  // 8. The unit prefix is not used by any other WXML, so importing consumers are unaffected by appended rules.
  for (const f of allWxml) if (f !== file) assert.equal(new RegExp(`(^|[\\s"'])${prefix}__`).test(fs.readFileSync(f, 'utf8')), false, `${f} uses ${prefix}__ classes`);
  summary.push(`PASS ${batch} ${u}: ${withBehaviour(after.tags).length} behaviour-bearing tags, ${chains(after.tags).length} elif/else links, ${toggles(after.tags).length} dynamic toggles, ${pairs} disabled pairs equal to base; text/classes/root/JS/JSON ok; wxss ${appended.length} new scoped rules${imported ? ' appended after verbatim original' : ''}.`);
}
// 9. Shared files outside the whitelist untouched.
for (const f of ['miniapp/app.json', 'miniapp/app.js']) assert.equal(execFileSync('git', ['diff', '--name-only', base, '--', f], { encoding: 'utf8' }).trim(), '', `${f} changed`);
console.log(summary.join('\n'));
