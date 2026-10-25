const fs=require('node:fs');
const original=fs.readFileSync;
fs.readFileSync=function(path,...args){let p=String(path);for(const name of ['id-http.json','scope-http.json'])if(p.endsWith('/notes/wp6-1-evidence/'+name))path='/tmp/wp61-independent-20261025/notes/wp6-1-evidence/'+name;return original.call(this,path,...args);};
require('/mnt/d/Project/LoopBase/notes/wp6-1-evidence/appointment-page-check.cjs');
console.log('PASS appointment Page used independent HTTP JSON fixtures from /tmp, repository fixtures untouched.');
