// Keep historical evidence immutable; isolate the new background request from T10's indexed legacy queue.
const fs=require('node:fs'),path=require('node:path'),Module=require('node:module');
const file=path.resolve('notes/t10-evidence/t10-miniapp-page-state-check.js');
const code=fs.readFileSync(file,'utf8').replace("request: options => options.url.endsWith('/api/clinic/appointment-summary')", "request: options => options.url.includes('/api/clinic/briefing') ? undefined : options.url.endsWith('/api/clinic/appointment-summary')");
const m=new Module(file,module);m.filename=file;m.paths=Module._nodeModulePaths(path.dirname(file));m._compile(code,file);
