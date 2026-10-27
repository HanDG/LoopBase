// Adapt only the old workbench response fixture to WP4.1's shared briefing/bell source.
const fs=require('node:fs'),path=require('node:path'),Module=require('node:module');
const file=path.resolve('notes/wp5-2-evidence/exchange-page-check.cjs');let code=fs.readFileSync(file,'utf8');
const find="const bell = requests.findLast(r => r.url.endsWith('/exchange-context'));assert.ok(bell);";
const finish="reply({ openCount: '1' }, 200, requests.findLast(r => r.url.endsWith('/exchange-context')));";
if(!code.includes(find)||!code.includes(finish))throw Error('legacy fixture changed');
const context="reply({actorId:'1',tenantId:'1',role:'OWNER',allowBriefing:true,allowPoints:true});";
code=code.replace(find,context+"const bell = requests.findLast(r => r.url.endsWith('/briefing'));assert.ok(bell);")
 .replace(finish,context+"reply({requestsCount:'1'},200,requests.findLast(r=>r.url.endsWith('/briefing')));");
const m=new Module(file,module);m.filename=file;m.paths=Module._nodeModulePaths(path.dirname(file));m._compile(code,file);
