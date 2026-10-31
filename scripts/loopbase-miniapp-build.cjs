const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { execFileSync } = require('node:child_process');
const check = require('./loopbase-release-check.cjs');
const scene = require('../miniapp/utils/entry-scene.js');
const root = path.resolve(__dirname, '..');
const source = fs.realpathSync(path.join(root, 'miniapp'));
const sha = bytes => crypto.createHash('sha256').update(bytes).digest('hex');

function build(output, appid, scenes) {
  if (!/^wx[0-9a-f]{16}$/.test(appid || '')) throw Error('Explicit candidate AppID required; ownership must be verified separately');
  if (!scenes.length || scenes.some(s => scene.parse(s) !== s)) throw Error('At least one valid, already registered scene required');
  const requested = path.resolve(output);
  const target = path.join(fs.realpathSync(path.dirname(requested)), path.basename(requested));
  if (target === source || target.startsWith(source + path.sep) || fs.existsSync(target))
    throw Error('Output must be a new directory outside the source project');
  const files = [];
  function collect(dir, prefix = '') {
    for (const item of fs.readdirSync(dir, { withFileTypes: true }).sort((a,b) => a.name.localeCompare(b.name))) {
      if (item.name === 'project.private.config.json') continue;
      if (item.name.startsWith('.') || /\.(env|pem|key)$/i.test(item.name) || item.name === 'node_modules')
        throw Error('Private files and dependencies cannot enter the candidate');
      if (item.isSymbolicLink() || !item.isDirectory() && !item.isFile()) throw Error('Unsupported source entry');
      const relative = prefix + item.name;
      if (item.isDirectory()) collect(path.join(dir, item.name), relative + '/');
      else files.push({ path: relative, bytes: fs.readFileSync(path.join(dir, item.name)) });
    }
  }
  collect(source);
  const config = { ...require(path.join(source, 'config.js')), baseUrl: 'https://techspacex.tech/loopbase',
    fakeIdentity: false, fakeMemberAuthorization: false, phoneAuthorizationEnabled: false, memberFixtures: [], simIdentities: [] };
  const project = JSON.parse(fs.readFileSync(path.join(source, 'project.config.json'), 'utf8'));
  project.appid = appid; project.projectname = 'LoopBase-account-pending';
  project.setting.urlCheck = true;
  check(config, project, appid);
  const commit = execFileSync('git', ['rev-parse', 'HEAD'], { cwd: root, encoding: 'utf8' }).trim();
  const sourceDirty = !!execFileSync('git', ['status', '--porcelain', '--', 'miniapp'], { cwd: root, encoding: 'utf8' }).trim();
  const sourceFiles = files.map(f => ({ path: f.path, sha256: sha(f.bytes) }));
  // Hash every source byte as well as HEAD: a local uncommitted candidate is never called an exact commit build.
  const sourceSha256 = sha(JSON.stringify(sourceFiles));
  for (const file of files) {
    if (file.path === 'config.js') file.bytes = Buffer.from('module.exports = ' + JSON.stringify(config, null, 2) + ';\n');
    if (file.path === 'project.config.json') file.bytes = Buffer.from(JSON.stringify(project, null, 2) + '\n');
  }
  const manifest = { schema: 1, sourceCommit: commit, sourceDirty, sourceSha256, sourceFiles,
    appidSha256: sha(appid), baseUrl: config.baseUrl, scenes: [...new Set(scenes)],
    entryPaths: [...new Set(scenes)].map(s => 'pages/index/index?scene=' + encodeURIComponent(s)),
    files: files.map(f => ({ path: f.path, sha256: sha(f.bytes) })),
    accountVerified: false, uploaded: false, deviceVerified: false };
  manifest.payloadSha256 = sha(JSON.stringify(manifest.files));
  fs.mkdirSync(target); // Never overwrite a prior candidate or the development project.
  for (const file of files) {
    const dest = path.join(target, file.path);
    fs.mkdirSync(path.dirname(dest), { recursive: true }); fs.writeFileSync(dest, file.bytes, { flag: 'wx' });
  }
  fs.writeFileSync(path.join(target, 'candidate-manifest.json'), JSON.stringify(manifest, null, 2) + '\n', { flag: 'wx' });
  return manifest;
}
module.exports = build;
if (require.main === module) {
  try {
    if (process.argv.length < 5) throw Error('Usage: node loopbase-miniapp-build.cjs NEW_OUTPUT_DIR APPID SCENE [SCENE...]');
    const manifest = build(process.argv[2], process.argv[3], process.argv.slice(4));
    console.log('PASS isolated candidate', manifest.payloadSha256, '; account/permissions/upload/device are NOT verified.');
  } catch (error) { console.error(error.message); process.exitCode = 1; }
}
