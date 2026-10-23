const fs=require('node:fs'), path=require('node:path'), Module=require('node:module');
const root='/mnt/d/Project/LoopBase';
const target=path.join(root,'miniapp/pages/member/member.js');
const mode=process.argv[2]||'guard';
const original=Module._extensions['.js'];
Module._extensions['.js']=function(module,filename){
 if(filename!==target) return original(module,filename);
 let source=fs.readFileSync(filename,'utf8');
 if(mode==='baseline') source=require('node:child_process').execFileSync('git',['show','9cd3da7:miniapp/pages/member/member.js'],{cwd:root,encoding:'utf8'});
 else {
  const guard=' || !e.currentTarget || e.currentTarget.dataset.phoneAttempt !== ctx.phoneAttempt';
  if(!source.includes(guard)) throw new Error('target guard not found');
  source=source.replace(guard,'');
 }
 module._compile(source,filename);
};
console.log('CONTROL: '+mode+'; repository remains unchanged');
require(path.join(root,'notes/wp2-2-evidence/phone-event-check.cjs'));
