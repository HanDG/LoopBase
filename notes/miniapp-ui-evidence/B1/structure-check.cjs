// B1 static equivalence: compares the three member pages against a base commit (default 3f89442).
// Usage: node notes/miniapp-ui-evidence/B1/structure-check.cjs [baseCommit]
const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const base = process.argv[2] || '3f89442';
const pages = ['member', 'member-home', 'member-points'];
// Visible-text removals allowed in B1: the "›" glyph replaced by the CSS .lb-chevron on row buttons.
const allowedTextRemovals = { member: ['›'], 'member-home': [], 'member-points': ['›'] };
const tag = /<(\/?)([a-z-]+)\b((?:[^>"']|"[^"]*"|'[^']*')*?)(\/?)>/g;
const attr = /([a-zA-Z:_-]+)="([^"]*)"/g;
// Parses tags into a tree: bare attributes (e.g. wx:else) count as attributes with value '';
// each tag records its parent and its previous element sibling.
function parse(src) {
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
  return { tags, text: text.join('\u0000').split('\u0000').map(s => s.trim()).filter(Boolean) };
}
const behavioural = t => Object.entries(t.attrs).filter(([k]) => k !== 'class').sort(([a], [b]) => a.localeCompare(b)).map(([k, v]) => k + '=' + v).join(' ');
const signature = t => t.name + ' ' + behavioural(t);
const count = list => list.reduce((m, x) => m.set(x, (m.get(x) || 0) + 1), new Map());
function diff(a, b) { const out = [];const cb = count(b);for (const [k, n] of count(a)) if ((cb.get(k) || 0) !== n) out.push(`${k} (${n} -> ${cb.get(k) || 0})`);for (const [k, n] of cb) if (!count(a).has(k)) out.push(`${k} (0 -> ${n})`);return out; }
for (const page of pages) {
  const file = `miniapp/pages/${page}/${page}.wxml`;
  const before = parse(execFileSync('git', ['show', `${base}:${file}`], { encoding: 'utf8' }));
  const after = parse(fs.readFileSync(file, 'utf8'));
  // 1. Every tag that carries behaviour (non-class attributes) keeps the same name and attributes; only class may change.
  const withBehaviour = list => list.filter(t => behavioural(t)).map(signature);
  assert.deepEqual(diff(withBehaviour(before.tags), withBehaviour(after.tags)), [], `${page}: behaviour-bearing tags changed`);
  // 2. Order of behaviour-bearing tags (events, conditions, loops, dataset) is unchanged.
  assert.deepEqual(withBehaviour(after.tags), withBehaviour(before.tags), `${page}: behaviour-bearing tag order changed`);
  // 2a. Each behaviour-bearing tag keeps the same chain of behaviour-bearing ancestors (conditions/loops scope).
  const scoped = list => list.filter(t => behavioural(t)).map(t => { const path = [];for (let p = t.parent; p && p.name; p = p.parent) if (behavioural(p)) path.unshift(signature(p));return path.concat(signature(t)).join(' > '); });
  assert.deepEqual(scoped(after.tags), scoped(before.tags), `${page}: condition/loop scope changed`);
  // 2b. wx:elif / wx:else keep the same immediately preceding sibling (no tag inserted into or removed from the chain).
  const chains = list => list.filter(t => 'wx:elif' in t.attrs || 'wx:else' in t.attrs).map(t => (t.prev ? signature(t.prev) : '<none>') + ' => ' + signature(t));
  assert.deepEqual(chains(after.tags), chains(before.tags), `${page}: wx:if/elif/else chain changed`);
  // 2c. Dynamic class toggles other than lb-btn-off (checked in 5) keep the same condition and the same non-empty branch.
  const toggles = list => list.flatMap(t => [...(t.attrs.class || '').matchAll(/\{\{\s*(.*?)\s*\?\s*'([^']*)'\s*:\s*'([^']*)'\s*\}\}/g)].filter(m => m[2] !== 'lb-btn-off').map(m => `${signature(t)} :: ${m[1]} ? ${m[2] ? 'X' : '-'} : ${m[3] ? 'X' : '-'}`));
  assert.deepEqual(toggles(after.tags), toggles(before.tags), `${page}: dynamic class condition changed`);
  // 3. Visible text: identical after removing the allowed glyphs.
  const strip = s => allowedTextRemovals[page].reduce((x, g) => x.split(g).join(''), s).replace(/\s+/g, '');
  assert.equal(after.text.map(strip).join('|').replace(/\|+/g, '|'), before.text.map(strip).join('|').replace(/\|+/g, '|'), `${page}: visible text changed`);
  // 4. No old page class remains; root is lb-ui lb-page.
  const classes = after.tags.flatMap(t => (t.attrs.class || '').replace(/\{\{[^}]*\}\}/g, ' ').split(/\s+/).filter(Boolean));
  const dynamic = after.tags.flatMap(t => [...(t.attrs.class || '').matchAll(/\?\s*'([^']*)'\s*:\s*'([^']*)'/g)].flatMap(m => [m[1], m[2]]).filter(Boolean));
  for (const c of classes.concat(dynamic)) assert.match(c, /^(lb-[a-z-]+|member-entry__[a-z-]+|member-home__[a-z-]+|member-points__[a-z-]+)$/, `${page}: unexpected class ${c}`);
  assert.equal(after.tags[0].attrs.class, 'lb-ui lb-page');
  // 5. Every disabled expression has a matching lb-btn-off toggle with the identical expression, and vice versa.
  for (const t of after.tags) {
    const d = t.attrs.disabled, c = t.attrs.class || '';
    if (t.name === 'button' && d) assert.ok(c.includes(`{{${d.slice(2, -2)} ? 'lb-btn-off' : ''}}`), `${page}: ${signature(t)} lacks matching lb-btn-off`);
    if (c.includes('lb-btn-off')) assert.ok(d && c.includes(`{{${d.slice(2, -2)} ? 'lb-btn-off' : ''}}`), `${page}: lb-btn-off without identical disabled`);
  }
  // 6. Pure-style batch: JS and JSON untouched.
  for (const ext of ['js', 'json']) assert.equal(execFileSync('git', ['diff', '--name-only', base, '--', `miniapp/pages/${page}/${page}.${ext}`], { encoding: 'utf8' }).trim(), '', `${page}.${ext} changed`);
  console.log(`PASS ${page}: ${withBehaviour(after.tags).length} behaviour-bearing tags identical in order, attributes, condition/loop scope and if/elif/else chains; dynamic class conditions identical; visible text identical${allowedTextRemovals[page].length ? ' except removed ' + allowedTextRemovals[page].join(' ') : ''}; only lb-/page-prefixed classes; disabled<->lb-btn-off paired; JS/JSON unchanged.`);
}
// 7. Old selectors in the imported stylesheets are preserved byte-for-byte (only appended rules).
for (const page of pages) {
  const file = `miniapp/pages/${page}/${page}.wxss`, old = execFileSync('git', ['show', `${base}:${file}`], { encoding: 'utf8' }), now = fs.readFileSync(file, 'utf8');
  assert.ok(now.startsWith(old.replace(/\n$/, '')), `${file}: existing rules changed`);
  const added = now.slice(old.replace(/\n$/, '').length).replace(/\/\*[\s\S]*?\*\//g, '');
  const selectors = [...added.matchAll(/([^{}]+)\{/g)].map(m => m[1].trim());
  for (const s of selectors) for (const part of s.split(',')) assert.match(part.trim(), new RegExp(`^\\.${page === 'member' ? 'member-entry' : page}__[a-z-]+(\\s+\\.lb-[a-z-]+)?(::after)?$`), `${file}: unscoped selector ${part}`);
  console.log(`PASS ${file}: original rules kept as prefix; ${selectors.length} appended selectors all scoped to the page-only prefix.`);
}
