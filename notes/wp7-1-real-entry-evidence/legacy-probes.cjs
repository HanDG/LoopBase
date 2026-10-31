// Report obsolete harnesses without changing their historical assertions or the product to satisfy them.
const fs=require('node:fs'),path=require('node:path'),crypto=require('node:crypto');
const {spawnSync,execFileSync}=require('node:child_process');
const root=path.resolve(__dirname,'../..');
const probes=[['notes/wp2-2-evidence/owner-access-page-check.cjs','patient scope setup changed in later tasks'],
  ['notes/t10-evidence/t10-miniapp-page-state-check.js','first failure: fixed requests[1] no longer matches after briefing request added; later legacy administrator entry also removed'],
  ['notes/wp4-2-evidence/component-check.cjs','legacy home action goLoginConfirm removed by accepted web-only policy']];
const results=probes.map(([file,reason],i)=>{
 const run=spawnSync(process.execPath,['-r',path.join(__dirname,'page-fixture-config.cjs'),file],{cwd:root,encoding:'utf8'});
 fs.writeFileSync(path.join(__dirname,'legacy-'+(i+1)+'.log'),run.stdout+run.stderr);
 return {file,exitCode:run.status,reason,passed:run.status===0};
});
const products=['miniapp/pages/patients/patients.js','miniapp/pages/workbench/workbench.js'];
const unchanged=products.map(file=>{
 const old=execFileSync('git',['show','d8c0a90:'+file],{cwd:root,encoding:'utf8'}).replace(/\r\n/g,'\n');
 const current=fs.readFileSync(path.join(root,file),'utf8').replace(/\r\n/g,'\n');
 return {file,unchangedFromBase:old===current,sha256:crypto.createHash('sha256').update(current).digest('hex')};
});
fs.writeFileSync(path.join(__dirname,'legacy-probes.json'),JSON.stringify({results,unchanged},null,2)+'\n');
console.log('Legacy probes recorded as actual failures, not acceptance PASS; affected product files unchanged:',unchanged.every(f=>f.unchangedFromBase));
